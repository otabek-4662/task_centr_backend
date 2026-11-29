package com.taskcenter.config;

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
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WebSocketAuthInterceptorTest {

    @Mock
    private JwtTokenProvider jwtTokenProvider;

    @Mock
    private UserDetailsService userDetailsService;

    @Mock
    private MessageChannel messageChannel;

    private WebSocketAuthInterceptor interceptor;

    @BeforeEach
    void setUp() {
        interceptor = new WebSocketAuthInterceptor(jwtTokenProvider, userDetailsService);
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

        when(jwtTokenProvider.validateToken("valid-jwt-token")).thenReturn(true);
        when(jwtTokenProvider.getUserNameFromJWT("valid-jwt-token")).thenReturn("testuser");

        UserDetails userDetails = new User("testuser", "password", Collections.emptyList());
        when(userDetailsService.loadUserByUsername("testuser")).thenReturn(userDetails);

        Message<?> result = interceptor.preSend(message, messageChannel);
        assertNotNull(result);

        StompHeaderAccessor resultAccessor = StompHeaderAccessor.wrap(result);
        assertNotNull(resultAccessor.getUser());
        assertEquals("testuser", resultAccessor.getUser().getName());
        assertEquals(resultAccessor.getUser(), callbackUser.get());
        assertNull(resultAccessor.getFirstNativeHeader("token"));
        assertNull(resultAccessor.getPasscode());
        assertNull(resultAccessor.getFirstNativeHeader("Authorization"));
    }

    @Test
    void preSend_withValidPasscode_authenticatesUser() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setLeaveMutable(true);
        accessor.setPasscode("Bearer valid-passcode-token");
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        when(jwtTokenProvider.validateToken("valid-passcode-token")).thenReturn(true);
        when(jwtTokenProvider.getUserNameFromJWT("valid-passcode-token")).thenReturn("passcodeUser");

        UserDetails userDetails = new User("passcodeUser", "password", Collections.emptyList());
        when(userDetailsService.loadUserByUsername("passcodeUser")).thenReturn(userDetails);

        Message<?> result = interceptor.preSend(message, messageChannel);
        assertNotNull(result);

        StompHeaderAccessor resultAccessor = StompHeaderAccessor.wrap(result);
        assertNotNull(resultAccessor.getUser());
        assertEquals("passcodeUser", resultAccessor.getUser().getName());
        assertNull(resultAccessor.getFirstNativeHeader("passcode"));
        assertNull(resultAccessor.getPasscode());
    }

    @Test
    void preSend_withInvalidToken_doesNotAuthenticate() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setLeaveMutable(true);
        accessor.setNativeHeader("Authorization", "Bearer invalid-jwt");
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        when(jwtTokenProvider.validateToken("invalid-jwt")).thenReturn(false);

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
        verifyNoInteractions(jwtTokenProvider, userDetailsService);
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
        var scopedInterceptor = new WebSocketAuthInterceptor(jwtTokenProvider, userDetailsService, authorization);
        var user = com.taskcenter.model.User.builder().name("workspace-user").build();
        doThrow(new com.taskcenter.exception.ForbiddenException("denied")).when(authorization).checkAccess("private", user);
        var principal = new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(user, null);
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
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setUser(new org.springframework.security.authentication.UsernamePasswordAuthenticationToken("user", "pass"));
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        Message<?> result = interceptor.preSend(message, messageChannel);
        assertNotNull(result);
    }
}
