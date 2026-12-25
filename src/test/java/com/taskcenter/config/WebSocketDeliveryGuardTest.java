package com.taskcenter.config;

import com.taskcenter.model.User;
import static com.taskcenter.base.SessionFixture.activeSessions;
import com.taskcenter.repository.UserRepository;
import com.taskcenter.repository.WorkspaceRepository;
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
        var workspaces = mock(WorkspaceRepository.class);
        var guard = new WebSocketDeliveryGuard(users, null, activeSessions(), workspaces);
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
        when(workspaces.canReceive("project-id", "account-id")).thenReturn(true);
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
        var workspaces = mock(WorkspaceRepository.class);
        var guard = new WebSocketDeliveryGuard(users, null, activeSessions(), workspaces);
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

    @Test
    void membershipIsCheckedAgainOnTheSameSubscription() {
        var users = mock(UserRepository.class);
        var workspaces = mock(WorkspaceRepository.class);
        var guard = new WebSocketDeliveryGuard(users, null, activeSessions(), workspaces);
        User user = User.builder().id("a").name("reader").build();
        var principal = new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities());
        guard.onConnected(new SessionConnectedEvent(this, message(SimpMessageType.CONNECT_ACK), principal));
        when(users.findById("a")).thenReturn(Optional.of(user));
        when(workspaces.canReceive("w", "a")).thenReturn(true, false);
        var frame = delivery("/topic/workspace/w");
        org.junit.jupiter.api.Assertions.assertSame(frame, guard.beforeHandle(frame, null, null));
        org.junit.jupiter.api.Assertions.assertNull(guard.beforeHandle(frame, null, null));
    }

    @Test void groupSubscriptionLosesAccessImmediatelyAfterMembershipRemoval() {
        var users=mock(UserRepository.class);var workspaces=mock(WorkspaceRepository.class);
        var rooms=mock(com.taskcenter.service.ChatRoomService.class);
        var guard=new WebSocketDeliveryGuard(users,null,activeSessions(),workspaces,rooms);
        User user=User.builder().id("a").name("reader").build();
        var principal=new UsernamePasswordAuthenticationToken(user,null,user.getAuthorities());
        guard.onConnected(new SessionConnectedEvent(this,message(SimpMessageType.CONNECT_ACK),principal));
        when(users.findById("a")).thenReturn(Optional.of(user));
        when(rooms.canReceive(com.taskcenter.model.ChatMessageType.GROUP,"g","a")).thenReturn(true,false);
        var frame=delivery("/topic/chat-room/GROUP/g");
        org.junit.jupiter.api.Assertions.assertSame(frame,guard.beforeHandle(frame,null,null));
        org.junit.jupiter.api.Assertions.assertNull(guard.beforeHandle(frame,null,null));
        org.junit.jupiter.api.Assertions.assertNull(guard.beforeHandle(delivery("/topic/chat-room/GROUP/g/extra"),null,null));
    }
}
