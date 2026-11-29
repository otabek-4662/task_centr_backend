package com.taskcenter.config;

import com.taskcenter.model.User;
import com.taskcenter.service.ChatPresenceService;
import com.taskcenter.service.ChatService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

/**
 * WebSocket session hodisalarini tinglash: CONNECT va DISCONNECT.
 * Foydalanuvchi ulanganida "online", uzilganida "offline" holatini belgilaydi.
 */
@Component
public class WebSocketEventListener {

    private static final Logger log = LoggerFactory.getLogger(WebSocketEventListener.class);

    private final ChatPresenceService presenceService;
    private final ChatService chatService;

    public WebSocketEventListener(ChatPresenceService presenceService,
                                   ChatService chatService) {
        this.presenceService = presenceService;
        this.chatService = chatService;
    }

    @EventListener
    public void handleWebSocketConnectListener(SessionConnectedEvent event) {
        String username = extractUsername(event.getUser());
        String sessionId = SimpMessageHeaderAccessor.getSessionId(event.getMessage().getHeaders());
        if (username != null && sessionId != null && presenceService.userConnected(username, sessionId)) {
            chatService.broadcastOnlineStatus(username, true);
            log.info("WebSocket ulandi: {}", username);
        }
    }

    @EventListener
    public void handleWebSocketDisconnectListener(SessionDisconnectEvent event) {
        String username = extractUsername(event.getUser());
        if (username != null && presenceService.userDisconnected(username, event.getSessionId())) {
            chatService.broadcastOnlineStatus(username, false);
            log.info("WebSocket uzildi: {}", username);
        }
    }

    private String extractUsername(java.security.Principal principal) {
        if (principal == null) {
            return null;
        }
        if (principal instanceof UsernamePasswordAuthenticationToken auth) {
            Object userObj = auth.getPrincipal();
            if (userObj instanceof User user) {
                return user.getUsername();
            }
        }
        return principal.getName();
    }
}
