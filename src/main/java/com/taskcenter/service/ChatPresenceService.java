package com.taskcenter.service;

import com.taskcenter.model.PresenceSession;
import com.taskcenter.model.User;
import com.taskcenter.model.UserPresence;
import com.taskcenter.repository.UserPresenceRepository;
import com.taskcenter.repository.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class ChatPresenceService {

    private static final Logger log = LoggerFactory.getLogger(ChatPresenceService.class);
    private static final Duration SESSION_LEASE = Duration.ofMinutes(2);

    private final UserPresenceRepository presenceRepository;
    private final UserRepository userRepository;
    private final EntityManager entityManager;
    private final ObjectProvider<ChatService> chatService;
    private final TransactionTemplate transaction;
    private final Map<SessionKey, Session> activeSessions = new HashMap<>();
    private final Set<Session> pendingDisconnects = new HashSet<>();

    private record SessionKey(String userId, String sessionId) {}
    private record Session(String leaseId, String userId, String username) {}
    private record ConnectionResult(Session session, boolean becameOnline) {}

    public ChatPresenceService(UserPresenceRepository presenceRepository, UserRepository userRepository,
                               EntityManager entityManager, PlatformTransactionManager transactionManager,
                               ObjectProvider<ChatService> chatService) {
        this.presenceRepository = presenceRepository;
        this.userRepository = userRepository;
        this.entityManager = entityManager;
        this.chatService = chatService;
        this.transaction = new TransactionTemplate(transactionManager);
        this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public synchronized boolean userConnected(String userId, String sessionId) {
        SessionKey key = new SessionKey(userId, sessionId);
        if (activeSessions.containsKey(key)) {
            return false;
        }

        ConnectionResult result = transaction.execute(status -> {
            User user = lockUser(userId);
            if (user == null || !user.canAuthenticate()) {
                return null;
            }
            Session session = new Session(UUID.randomUUID().toString(), userId, user.getName());
            entityManager.persist(new PresenceSession(session.leaseId(), session.userId(), Instant.now().plus(SESSION_LEASE)));
            return new ConnectionResult(session, markOnline(user));
        });
        if (result == null) {
            return false;
        }
        activeSessions.put(key, result.session());
        return result.becameOnline();
    }

    public synchronized boolean userDisconnected(String userId, String sessionId) {
        Session session = activeSessions.remove(new SessionKey(userId, sessionId));
        if (session == null) {
            return false;
        }
        try {
            return removeSession(session);
        } catch (RuntimeException ex) {
            pendingDisconnects.add(session);
            log.warn("Presence disconnect will be retried", ex);
            return false;
        }
    }

    @Scheduled(fixedDelay = 10000, initialDelay = 10000)
    public synchronized void maintainSessions() {
        try {
            renewActiveSessions();
            var pending = pendingDisconnects.iterator();
            while (pending.hasNext()) {
                Session session = pending.next();
                boolean changed;
                try {
                    changed = removeSession(session);
                } catch (RuntimeException ex) {
                    log.warn("Presence disconnect retry failed", ex);
                    continue;
                }
                pending.remove();
                if (changed) {
                    chatService.getObject().broadcastOnlineStatus(session.username(), false);
                }
            }
            for (String userId : transaction.execute(status -> entityManager.createQuery(
                    "select distinct s.userId from PresenceSession s where s.expiresAt <= :now", String.class)
                    .setParameter("now", Instant.now()).getResultList())) {
                String offlineUser = transaction.execute(status -> {
                    User user = lockUser(userId);
                    if (user == null) {
                        return null;
                    }
                    deleteExpiredSessions(userId);
                    return markOfflineIfIdle(user) ? user.getUsername() : null;
                });
                if (offlineUser != null) {
                    chatService.getObject().broadcastOnlineStatus(offlineUser, false);
                }
            }
        } catch (RuntimeException ex) {
            log.warn("Presence maintenance failed and will be retried", ex);
        }
    }

    private void renewActiveSessions() {
        if (activeSessions.isEmpty()) {
            return;
        }
        var ids = activeSessions.values().stream().map(Session::leaseId).toList();
        int renewed = transaction.execute(status -> entityManager.createQuery(
                "update PresenceSession s set s.expiresAt = :expiresAt where s.id in :ids")
                .setParameter("expiresAt", Instant.now().plus(SESSION_LEASE))
                .setParameter("ids", ids).executeUpdate());
        if (renewed == ids.size()) {
            return;
        }

        // An outage that outlasts the lease can remove a still-open session.
        for (Session session : activeSessions.values()) {
            boolean changed = Boolean.TRUE.equals(transaction.execute(status -> {
                User user = lockUser(session.userId());
                if (user == null || entityManager.find(PresenceSession.class, session.leaseId()) != null) {
                    return false;
                }
                entityManager.persist(new PresenceSession(
                        session.leaseId(), session.userId(), Instant.now().plus(SESSION_LEASE)));
                return markOnline(user);
            }));
            if (changed) {
                chatService.getObject().broadcastOnlineStatus(session.username(), true);
            }
        }
    }

    private boolean markOnline(User user) {
        UserPresence presence = presenceRepository.findById(user.getId()).orElse(null);
        if (presence == null) {
            entityManager.persist(UserPresence.builder()
                    .user(user).online(true).lastSeenAt(LocalDateTime.now()).build());
            return true;
        }
        if (!presence.isOnline()) {
            presence.setOnline(true);
            presence.setLastSeenAt(LocalDateTime.now());
            return true;
        }
        return false;
    }

    private boolean removeSession(Session session) {
        return Boolean.TRUE.equals(transaction.execute(status -> {
            User user = lockUser(session.userId());
            if (user == null) {
                return false;
            }
            entityManager.createQuery("delete from PresenceSession s where s.id = :id")
                    .setParameter("id", session.leaseId()).executeUpdate();
            deleteExpiredSessions(user.getId());
            return markOfflineIfIdle(user);
        }));
    }

    private User lockUser(String userId) {
        // Serialize session changes and the derived status across all instances.
        return entityManager.find(User.class, userId, LockModeType.PESSIMISTIC_WRITE);
    }

    private void deleteExpiredSessions(String userId) {
        entityManager.createQuery("delete from PresenceSession s where s.userId = :id and s.expiresAt <= :now")
                .setParameter("id", userId).setParameter("now", Instant.now()).executeUpdate();
    }

    private boolean markOfflineIfIdle(User user) {
        boolean hasSessions = !entityManager.createQuery(
                "select s.id from PresenceSession s where s.userId = :id", String.class)
                .setParameter("id", user.getId()).setMaxResults(1).getResultList().isEmpty();
        if (hasSessions) {
            return false;
        }
        UserPresence presence = presenceRepository.findById(user.getId()).orElse(null);
        if (presence == null || !presence.isOnline()) {
            return false;
        }
        LocalDateTime now = LocalDateTime.now();
        user.setLastSeenAt(now);
        presence.setOnline(false);
        presence.setLastSeenAt(now);
        return true;
    }

    @Transactional(readOnly = true)
    public boolean isOnline(String username) {
        return userRepository.findByName(username)
                .flatMap(user -> presenceRepository.findById(user.getId()))
                .map(UserPresence::isOnline)
                .orElse(false);
    }

    @Transactional(readOnly = true)
    public Set<String> getOnlineUsers() {
        return new HashSet<>(presenceRepository.findOnlineUsernames());
    }
}
