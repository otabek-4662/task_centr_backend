package com.taskcenter.service;

import com.taskcenter.dto.WebSocketEvent;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

@Service
public class WebSocketNotifier {

    private final SimpMessagingTemplate messagingTemplate;
    public WebSocketNotifier(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(WebSocketNotifier.class);

    public void notifyWorkspace(String workspaceId, WebSocketEvent<?> event) {
        try {
            publish("/topic/workspace/" + workspaceId, event);
        } catch (Exception e) {
            log.error("WebSocket notification failed for workspace {}: {}", workspaceId, e.getMessage());
        }
    }

    public void notifyUser(String userId, WebSocketEvent<?> event) {
        if (userId == null || userId.isBlank()) return;
        try {
            publishToUser(userId, "/queue/notifications", event);
        } catch (Exception e) {
            log.error("WebSocket user notification failed for user {}: {}", userId, e.getMessage());
        }
    }

    private void publish(String destination, Object payload) {
        AfterCommit.publish(() -> messagingTemplate.convertAndSend(destination, payload));
    }

    private void publishToUser(String userId, String destination, Object payload) {
        AfterCommit.publish(() -> messagingTemplate.convertAndSendToUser(userId, destination, payload));
    }
}
