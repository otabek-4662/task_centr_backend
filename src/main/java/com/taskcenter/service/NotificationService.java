package com.taskcenter.service;

import com.taskcenter.dto.NotificationDto;
import com.taskcenter.dto.WebSocketEvent;
import com.taskcenter.model.Notification;
import com.taskcenter.model.User;
import com.taskcenter.repository.NotificationRepository;
import com.taskcenter.repository.UserRepository;
import com.taskcenter.util.AppTime;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
public class NotificationService {
    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final WebSocketNotifier webSocketNotifier;
    private final EntityManager entityManager;

    public NotificationService(NotificationRepository notificationRepository, UserRepository userRepository, WebSocketNotifier webSocketNotifier, EntityManager entityManager) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.webSocketNotifier = webSocketNotifier;
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public Page<NotificationDto> getUserNotifications(User currentUser, Pageable pageable) {
        return notificationRepository.findByUserId(currentUser.getId(), pageable).map(this::toDto);
    }

    @Transactional(readOnly = true)
    public Page<NotificationDto> getUnreadNotifications(User currentUser, Pageable pageable) {
        return notificationRepository.findByUserIdAndReadFalse(currentUser.getId(), pageable).map(this::toDto);
    }

    @Transactional
    public void markAsRead(String id, User currentUser) {
        Notification notification = notificationRepository.findById(id).orElseThrow();
        if (notification.getUserId().equals(currentUser.getId())) {
            notification.setRead(true);
            notificationRepository.save(notification);
        }
    }

    @Transactional
    public void markAllAsRead(User currentUser) {
        notificationRepository.markAllAsReadByUserId(currentUser.getId());
    }

    @Transactional(readOnly = true)
    public List<User> resolveMentionRecipients(String workspaceId, User actor, String message) {
        return WorkspaceMentionRecipients.resolve(userRepository, workspaceId, actor, message);
    }

    @Transactional
    public void createMentionNotifications(User actor, List<User> recipients, String message, String refId) {
        if (recipients.isEmpty()) return;
        List<Notification> pending = new ArrayList<>();
        for (User recipient : recipients) {
            pending.add(Notification.builder()
                    .userId(recipient.getId())
                    .title("Sizni " + actor.getName() + " eslab o'tdi")
                    .message(message)
                    .type("MENTION")
                    .referenceId(refId)
                    .build());
        }
        for (Notification notification : notificationRepository.saveAll(pending)) {
            webSocketNotifier.notifyUser(notification.getUserId(), WebSocketEvent.builder()
                    .type("NEW_NOTIFICATION")
                    .data(toDto(notification))
                    .build());
        }
    }

    @Transactional
    public void notifyWatchers(java.util.Set<User> watchers, String actorId, String title, String message, String refId) {
        if (watchers == null) return;
        
        List<Notification> notifications = new ArrayList<>();
        List<User> targetWatchers = new ArrayList<>();
        
        for (User watcher : watchers) {
            if (watcher.getId().equals(actorId)) continue;
            
            Notification notification = Notification.builder()
                    .userId(watcher.getId())
                    .title(title)
                    .message(message)
                    .type("WATCH")
                    .referenceId(refId)
                    .build();
            notifications.add(notification);
            targetWatchers.add(watcher);
        }
        
        if (notifications.isEmpty()) return;
        
        List<Notification> savedList = notificationRepository.saveAll(notifications);
        
        for (int i = 0; i < savedList.size(); i++) {
            Notification saved = savedList.get(i);
            User watcher = targetWatchers.get(i);
            
            webSocketNotifier.notifyUser(watcher.getId(), WebSocketEvent.builder()
                    .type("NEW_NOTIFICATION")
                    .data(toDto(saved))
                    .build());
        }
    }

    @Transactional
    public void notifyUser(String userId, String title, String message) {
        userRepository.findById(userId).ifPresent(user -> {
            Notification notification = Notification.builder()
                    .userId(user.getId())
                    .title(title)
                    .message(message)
                    .type("SYSTEM")
                    .build();
            Notification saved = notificationRepository.save(notification);

            webSocketNotifier.notifyUser(user.getId(), WebSocketEvent.builder()
                    .type("NEW_NOTIFICATION")
                    .data(toDto(saved))
                    .build());
        });
    }

    @Transactional
    public int broadcastToActiveUsers(String title, String message) {
        int count = 0;
        String afterId = "";
        var createdAt = AppTime.nowUtc();
        var batch = PageRequest.of(0, 250);
        while (true) {
            List<String> ids = userRepository.findBroadcastRecipientIds(afterId, batch);
            if (ids.isEmpty()) return count;
            List<Notification> saved = notificationRepository.saveAllAndFlush(ids.stream()
                    .map(id -> Notification.builder()
                            .userId(id)
                            .title(title)
                            .message(message)
                            .type("SYSTEM")
                            .createdAt(createdAt)
                            .build())
                    .toList());
            saved.forEach(entityManager::detach);
            count += ids.size();
            afterId = ids.get(ids.size() - 1);
        }
    }

    private NotificationDto toDto(Notification n) {
        return NotificationDto.builder()
                .id(n.getId())
                .title(n.getTitle())
                .message(n.getMessage())
                .read(n.isRead())
                .type(n.getType())
                .referenceId(n.getReferenceId())
                .createdAt(n.getCreatedAt())
                .build();
    }
}
