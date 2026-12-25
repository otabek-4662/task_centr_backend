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

    @Test
    void globalPresenceWithoutAVisibilityDecisionFailsClosed() {
        var users=mock(UserRepository.class);
        var guard=new WebSocketDeliveryGuard(users,null,activeSessions(),mock(WorkspaceRepository.class));
        var outbound=new ExecutorSubscribableChannel(Runnable::run);
        var client=mock(MessageHandler.class);
        outbound.addInterceptor(guard);outbound.subscribe(client);
        User viewer=User.builder().id("viewer").name("viewer").build();
        var principal=new UsernamePasswordAuthenticationToken(viewer,null,viewer.getAuthorities());
        guard.onConnected(new SessionConnectedEvent(this,message(SimpMessageType.CONNECT_ACK),principal));
        when(users.findById(viewer.getId())).thenReturn(Optional.of(viewer));
        var headers=SimpMessageHeaderAccessor.create(SimpMessageType.MESSAGE);
        headers.setSessionId("session-id");headers.setDestination("/topic/presence");
        outbound.send(MessageBuilder.createMessage("{\"type\":\"PRESENCE\",\"data\":{\"username\":\"hidden\",\"online\":true}}".getBytes(java.nio.charset.StandardCharsets.UTF_8),headers.getMessageHeaders()));
        verifyNoInteractions(client);
    }

    @Test
    void legacyPresenceIsDeliveredOnlyWhileCurrentPolicyAllowsIt() {
        var users=mock(UserRepository.class);
        var profiles=mock(com.taskcenter.service.ProfileService.class);
        var guard=new WebSocketDeliveryGuard(users,null,activeSessions(),mock(WorkspaceRepository.class),null,profiles);
        var outbound=new ExecutorSubscribableChannel(Runnable::run);
        var client=mock(MessageHandler.class);
        outbound.addInterceptor(guard);outbound.subscribe(client);
        User viewer=User.builder().id("viewer").name("viewer").build();
        var principal=new UsernamePasswordAuthenticationToken(viewer,null,viewer.getAuthorities());
        guard.onConnected(new SessionConnectedEvent(this,message(SimpMessageType.CONNECT_ACK),principal));
        when(users.findById(viewer.getId())).thenReturn(Optional.of(viewer));
        when(profiles.canReceiveLegacyPresence("viewer","peer")).thenReturn(true,false);
        var headers=SimpMessageHeaderAccessor.create(SimpMessageType.MESSAGE);
        headers.setSessionId("session-id");headers.setDestination("/topic/presence");
        var event=MessageBuilder.createMessage("{\"type\":\"PRESENCE\",\"data\":{\"username\":\"peer\",\"online\":false}}".getBytes(java.nio.charset.StandardCharsets.UTF_8),headers.getMessageHeaders());
        outbound.send(event);outbound.send(event);
        verify(client,times(1)).handleMessage(event);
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
