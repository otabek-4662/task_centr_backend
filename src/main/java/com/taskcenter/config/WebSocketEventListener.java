package com.taskcenter.config;

import com.taskcenter.model.User;
import com.taskcenter.repository.UserRepository;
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
    private final UserRepository userRepository;

    public WebSocketEventListener(ChatPresenceService presenceService,
                                   ChatService chatService, UserRepository userRepository) {
        this.presenceService = presenceService;
        this.chatService = chatService;
        this.userRepository = userRepository;
    }

    @EventListener
    public void handleWebSocketConnectListener(SessionConnectedEvent event) {
        User user = extractUser(event.getUser());
        String sessionId = SimpMessageHeaderAccessor.getSessionId(event.getMessage().getHeaders());
        if (user != null && sessionId != null && presenceService.userConnected(user.getId(), sessionId)) {
            userRepository.findById(user.getId()).ifPresent(current -> chatService.broadcastOnlineStatus(current.getName(), true));
            log.info("WebSocket ulandi: {}", user.getId());
        }
    }

    @EventListener
    public void handleWebSocketDisconnectListener(SessionDisconnectEvent event) {
        User user = extractUser(event.getUser());
        if (user != null && presenceService.userDisconnected(user.getId(), event.getSessionId())) {
            userRepository.findById(user.getId()).ifPresent(current -> chatService.broadcastOnlineStatus(current.getName(), false));
            log.info("WebSocket uzildi: {}", user.getId());
        }
    }

    private User extractUser(java.security.Principal principal) {
        if (principal instanceof UsernamePasswordAuthenticationToken auth && auth.getPrincipal() instanceof User user) {
            return user;
        }
        return null;
    }
}
