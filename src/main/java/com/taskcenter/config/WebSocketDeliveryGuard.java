package com.taskcenter.config;

import com.taskcenter.model.User;
import com.taskcenter.repository.UserRepository;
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

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class WebSocketDeliveryGuard implements ExecutorChannelInterceptor {

    private final UserRepository userRepository;
    private final Map<String, String> accountBySession = new ConcurrentHashMap<>();

    public WebSocketDeliveryGuard(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @EventListener
    @Order(Ordered.HIGHEST_PRECEDENCE)
    public void onConnected(SessionConnectedEvent event) {
        String sessionId = SimpMessageHeaderAccessor.getSessionId(event.getMessage().getHeaders());
        if (sessionId != null && event.getUser() instanceof Authentication authentication
                && authentication.isAuthenticated() && authentication.getPrincipal() instanceof User user) {
            accountBySession.put(sessionId, user.getId());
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
        String userId = sessionId == null ? null : accountBySession.get(sessionId);
        if (userId == null) {
            return null;
        }
        // An existing subscription can receive data without another inbound STOMP frame.
        if (!userRepository.existsByIdAndDeletedAtIsNull(userId)) {
            accountBySession.remove(sessionId, userId);
            return null;
        }
        return message;
    }
}
