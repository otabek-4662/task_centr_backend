package com.taskcenter.config;

import com.taskcenter.model.User;
import com.taskcenter.service.AuthSessionService;
import java.util.UUID;
import com.taskcenter.model.PlatformSetting.Key;
import com.taskcenter.repository.UserRepository;
import com.taskcenter.repository.WorkspaceRepository;
import com.taskcenter.service.PlatformControlService;
import org.springframework.context.event.EventListener;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageHandler;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.support.ExecutorChannelInterceptor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class WebSocketDeliveryGuard implements ExecutorChannelInterceptor {

    private final WorkspaceRepository workspaces;
    private final UserRepository userRepository;
    private final AuthSessionService sessions;
    private final PlatformControlService controls;
    private final com.taskcenter.service.ChatRoomService rooms;
    private final Map<String, Account> accountBySession = new ConcurrentHashMap<>();

    private record Account(String id, long authEpoch, Instant legacyAccessExpiresAt, UUID authSession) {}

    public WebSocketDeliveryGuard(UserRepository userRepository, PlatformControlService controls, AuthSessionService sessions,
                                  WorkspaceRepository workspaces) {
        this(userRepository,controls,sessions,workspaces,null);
    }
    @org.springframework.beans.factory.annotation.Autowired
    public WebSocketDeliveryGuard(UserRepository userRepository,PlatformControlService controls,AuthSessionService sessions,
                                  WorkspaceRepository workspaces,com.taskcenter.service.ChatRoomService rooms) {
        this.rooms=rooms;
        this.workspaces = workspaces;
        this.userRepository = userRepository;
        this.sessions = sessions;
        this.controls = controls;
    }

    @EventListener
    @Order(Ordered.HIGHEST_PRECEDENCE)
    public void onConnected(SessionConnectedEvent event) {
        String sessionId = SimpMessageHeaderAccessor.getSessionId(event.getMessage().getHeaders());
        if (sessionId != null && event.getUser() instanceof Authentication authentication
                && authentication.isAuthenticated() && authentication.getPrincipal() instanceof User user) {
            Instant legacyAccessExpiresAt = authentication instanceof WebSocketAuthInterceptor.StompAccountAuthentication stomp
                    ? stomp.legacyAccessExpiresAt() : null;
            UUID id = authentication instanceof WebSocketAuthInterceptor.StompAccountAuthentication stomp
                    ? stomp.sessionId : null;
            accountBySession.put(sessionId, new Account(user.getId(), user.getAuthEpoch(), legacyAccessExpiresAt, id));
        }
    }

    @EventListener
    @Order(Ordered.HIGHEST_PRECEDENCE)
    public void onDisconnected(SessionDisconnectEvent event) {
        accountBySession.remove(event.getSessionId());
    }

    @Override
    public Message<?> beforeHandle(Message<?> message, MessageChannel channel, MessageHandler handler) {
        if (SimpMessageHeaderAccessor.getMessageType(message.getHeaders()) != SimpMessageType.MESSAGE) {
            return message;
        }
        String sessionId = SimpMessageHeaderAccessor.getSessionId(message.getHeaders());
        Account account = sessionId == null ? null : accountBySession.get(sessionId);
        if (account == null) {
            return null;
        }
        if (controls != null && controls.enabled(Key.MAINTENANCE)) {
            return null;
        }
        // An existing subscription can receive data without another inbound STOMP frame.
        User user = userRepository.findById(account.id()).filter(User::canAuthenticate).orElse(null);
        if (user == null || user.getAuthEpoch() != account.authEpoch() || !sessions.active(user, account.authSession(), false)) {
            accountBySession.remove(sessionId, account);
            return null;
        }
        if (user.needsVerifiedChannelForSession(account.legacyAccessExpiresAt())) return null;
        String destination = SimpMessageHeaderAccessor.getDestination(message.getHeaders());
        if (destination == null) return null;
        if (destination.startsWith(ChatRoomTopic.PREFIX)) {
            var room=ChatRoomTopic.parse(destination);
            if (rooms==null||room==null||!rooms.canReceive(room.kind(),room.id(),account.id())) return null;
        }
        if (destination.startsWith("/topic/workspace/")) {
            String workspaceId = WebSocketAuthInterceptor.extractWorkspaceId(destination);
            if (workspaceId == null || !workspaces.canReceive(workspaceId, account.id())) return null;
        }
        return message;
    }
}
