package com.taskcenter.config;

import com.taskcenter.model.User;
import static com.taskcenter.base.SessionFixture.activeSessions;
import com.taskcenter.repository.UserRepository;
import com.taskcenter.security.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.core.Authentication;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WebSocketAuthInterceptorTest {


    @Mock
    private JwtTokenProvider jwtTokenProvider;

    @Mock
    private UserRepository userRepository;

    @Mock
    private MessageChannel messageChannel;

    private WebSocketAuthInterceptor interceptor;

    @BeforeEach
    void setUp() {
        interceptor = new WebSocketAuthInterceptor(jwtTokenProvider, userRepository, null, null, activeSessions());
    }

    @Test
    void preSend_withValidAuthorizationHeader_authenticatesUser() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setLeaveMutable(true);
        accessor.setNativeHeader("Authorization", "Bearer valid-jwt-token");
        accessor.setNativeHeader("token", "unused-synthetic-token");
        accessor.setPasscode("unused-synthetic-passcode");
        var callbackUser = new java.util.concurrent.atomic.AtomicReference<java.security.Principal>();
        accessor.setUserChangeCallback(callbackUser::set);
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        User user = User.builder().id("user-1").name("renamed-user").build();
        when(jwtTokenProvider.getUserIdFromJWT("valid-jwt-token")).thenReturn(user.getId());
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

        Message<?> result = interceptor.preSend(message, messageChannel);
        assertNotNull(result);

        StompHeaderAccessor resultAccessor = StompHeaderAccessor.wrap(result);
        assertNotNull(resultAccessor.getUser());
        assertEquals(resultAccessor.getUser(), callbackUser.get());
        assertNull(resultAccessor.getFirstNativeHeader("token"));
        assertNull(resultAccessor.getPasscode());
        assertNull(resultAccessor.getFirstNativeHeader("Authorization"));
        Authentication authentication = (Authentication) resultAccessor.getUser();
        assertEquals("user-1", authentication.getName());
        assertSame(user, authentication.getPrincipal());
        assertFalse(authentication.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN")));
        verifyNoMoreInteractions(userRepository);
    }

    @Test
    void preSend_withValidPasscode_authenticatesUser() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setLeaveMutable(true);
        accessor.setPasscode("Bearer valid-passcode-token");
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        User user = User.builder().id("user-2").name("passcodeUser").build();
        when(jwtTokenProvider.getUserIdFromJWT("valid-passcode-token")).thenReturn(user.getId());
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

        Message<?> result = interceptor.preSend(message, messageChannel);
        assertNotNull(result);

        StompHeaderAccessor resultAccessor = StompHeaderAccessor.wrap(result);
        assertNotNull(resultAccessor.getUser());
        assertNull(resultAccessor.getFirstNativeHeader("passcode"));
        assertNull(resultAccessor.getPasscode());
        assertEquals("user-2", resultAccessor.getUser().getName());
    }

    @Test
    void preSend_withInvalidToken_doesNotAuthenticate() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setLeaveMutable(true);
        accessor.setNativeHeader("Authorization", "Bearer invalid-jwt");
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        when(jwtTokenProvider.getUserIdFromJWT("invalid-jwt")).thenThrow(new IllegalArgumentException("Invalid token"));

        assertThrows(IllegalArgumentException.class, () -> {
            interceptor.preSend(message, messageChannel);
        });
        assertNull(accessor.getFirstNativeHeader("Authorization"));
    }

    @Test
    void preSend_otherCommand_ignores() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.DISCONNECT);
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        Message<?> result = interceptor.preSend(message, messageChannel);
        assertNotNull(result);
        verifyNoInteractions(jwtTokenProvider, userRepository);
    }

    @Test
    void preSend_unauthenticatedSubscribe_throwsException() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        assertThrows(IllegalArgumentException.class, () -> {
            interceptor.preSend(message, messageChannel);
        });
    }

    @Test
    void preSend_workspaceDestinationsCheckMembershipForSubscribeAndSend() {
        var authorization = mock(com.taskcenter.service.WorkspaceAuthorizationService.class);
        var scopedInterceptor = new WebSocketAuthInterceptor(jwtTokenProvider, userRepository, authorization, null, activeSessions());
        var user = User.builder().id("workspace-user-id").name("workspace-user").build();
        doThrow(new com.taskcenter.exception.ForbiddenException("denied")).when(authorization).checkAccess("private", user);
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        var principal = connect(user);
        for (StompCommand command : java.util.List.of(StompCommand.SUBSCRIBE, StompCommand.SEND)) {
            StompHeaderAccessor accessor = StompHeaderAccessor.create(command);
            String prefix = command == StompCommand.SUBSCRIBE ? "/topic" : "/app";
            accessor.setDestination(prefix + "/workspace/private/chat");
            accessor.setUser(principal);
            Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
            assertThrows(IllegalArgumentException.class, () -> scopedInterceptor.preSend(message, messageChannel));
        }
        verify(authorization, times(2)).checkAccess("private", user);
    }

    @Test
    void preSend_authenticatedSubscribe_allows() {
        User user = User.builder().id("user-1").name("testuser").build();
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        var principal = connect(user);

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination("/user/queue/notifications");
        accessor.setUser(principal);
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        Message<?> result = interceptor.preSend(message, messageChannel);
        assertNotNull(result);
    }

    @Test
    void preSend_rejectsPatternsAndDirectBrokerAccess() {
        User user = User.builder().id("user-1").name("testuser").build();
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        var principal = connect(user);

        assertDestinationRejected(principal, StompCommand.SUBSCRIBE, "/topic/{pattern}");
        assertDestinationRejected(principal, StompCommand.SUBSCRIBE, "/queue/private-chat");
        assertDestinationRejected(principal, StompCommand.SEND, "/topic/public-chat");
    }

    private void assertDestinationRejected(java.security.Principal principal, StompCommand command, String destination) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(command);
        accessor.setDestination(destination);
        accessor.setUser(principal);
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
        assertThrows(IllegalArgumentException.class, () -> interceptor.preSend(message, messageChannel));
    }

    @Test
    void preSend_rejectsExistingSessionAfterAccountDeletion() {
        User user = User.builder().id("user-1").name("testuser").build();
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user), Optional.empty());
        var principal = connect(user);

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SEND);
        accessor.setUser(principal);
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        assertThrows(IllegalArgumentException.class, () -> interceptor.preSend(message, messageChannel));
    }

    private java.security.Principal connect(User user) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setNativeHeader("Authorization", "Bearer valid-token");
        when(jwtTokenProvider.getUserIdFromJWT("valid-token")).thenReturn(user.getId());
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
        return StompHeaderAccessor.wrap(interceptor.preSend(message, messageChannel)).getUser();
    }
}
