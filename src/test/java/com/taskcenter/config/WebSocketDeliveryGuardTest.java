package com.taskcenter.config;

import com.taskcenter.model.User;
import static com.taskcenter.base.SessionFixture.activeSessions;
import com.taskcenter.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageHandler;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.support.ExecutorSubscribableChannel;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import java.util.Optional;

import static org.mockito.Mockito.*;

class WebSocketDeliveryGuardTest {


    @Test
    void subscribedSessionStopsReceivingBrokerDataAfterAccountDeletion() {
        var users = mock(UserRepository.class);
        var guard = new WebSocketDeliveryGuard(users, null, activeSessions());
        var outbound = new ExecutorSubscribableChannel(Runnable::run);
        var client = mock(MessageHandler.class);
        outbound.addInterceptor(guard);
        outbound.subscribe(client);

        User account = User.builder().id("account-id").name("former-name").build();
        var principal = new UsernamePasswordAuthenticationToken(account, null, account.getAuthorities());
        guard.onConnected(new SessionConnectedEvent(this, message(SimpMessageType.CONNECT_ACK), principal));

        Message<?> publicMessage = delivery("/topic/workspace/project-id");
        Message<?> privateMessage = delivery("/queue/notifications-user-session-id");
        when(users.findById(account.getId())).thenReturn(Optional.of(account), Optional.empty());
        outbound.send(publicMessage);
        outbound.send(privateMessage);
        outbound.send(publicMessage);

        verify(client).handleMessage(publicMessage);
        verifyNoMoreInteractions(client);
        verify(users, times(2)).findById(account.getId());
    }

    @Test
    void disconnectedOrUnknownSessionsReceiveNoData() {
        var users = mock(UserRepository.class);
        var guard = new WebSocketDeliveryGuard(users, null, activeSessions());
        var outbound = new ExecutorSubscribableChannel(Runnable::run);
        var client = mock(MessageHandler.class);
        outbound.addInterceptor(guard);
        outbound.subscribe(client);

        User account = User.builder().id("account-id").name("name").build();
        var principal = new UsernamePasswordAuthenticationToken(account, null, account.getAuthorities());
        guard.onConnected(new SessionConnectedEvent(this, message(SimpMessageType.CONNECT_ACK), principal));
        guard.onDisconnected(new SessionDisconnectEvent(this, message(SimpMessageType.DISCONNECT),
                "session-id", CloseStatus.NORMAL, principal));

        outbound.send(delivery("/topic/public-chat"));

        verifyNoInteractions(users, client);
    }

    private Message<byte[]> delivery(String destination) {
        var headers = SimpMessageHeaderAccessor.create(SimpMessageType.MESSAGE);
        headers.setSessionId("session-id");
        headers.setDestination(destination);
        return MessageBuilder.createMessage(new byte[0], headers.getMessageHeaders());
    }

    private Message<byte[]> message(SimpMessageType type) {
        var headers = SimpMessageHeaderAccessor.create(type);
        headers.setSessionId("session-id");
        return MessageBuilder.createMessage(new byte[0], headers.getMessageHeaders());
    }
}
