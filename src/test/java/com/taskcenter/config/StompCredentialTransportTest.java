package com.taskcenter.config;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import com.taskcenter.security.JwtTokenProvider;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ExecutorSubscribableChannel;
import org.springframework.messaging.support.ImmutableMessageChannelInterceptor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.messaging.SessionConnectEvent;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.StompSubProtocolHandler;

import java.util.HashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StompCredentialTransportTest {
    private static final String AUTHORIZATION = "synthetic-authorization-jwt";
    private static final String TOKEN = "synthetic-token-jwt";
    private static final String PASSCODE = "synthetic-passcode-jwt";

    @Test
    void successfulAndRejectedConnectionsKeepCredentialsOutOfBrokerEventsLogsAndErrors() throws Exception {
        JwtTokenProvider jwt = mock(JwtTokenProvider.class);
        UserDetailsService users = mock(UserDetailsService.class);
        when(jwt.validateToken(AUTHORIZATION)).thenReturn(true, false);
        when(jwt.getUserNameFromJWT(AUTHORIZATION)).thenReturn("synthetic-user");
        when(users.loadUserByUsername("synthetic-user"))
                .thenReturn(new User("synthetic-user", "unused", List.of()));

        StompSubProtocolHandler handler = new StompSubProtocolHandler();
        handler.setErrorHandler(new StompClientErrorHandler());
        ExecutorSubscribableChannel inbound = new ExecutorSubscribableChannel();
        inbound.addInterceptor(new WebSocketAuthInterceptor(jwt, users));
        inbound.addInterceptor(new ImmutableMessageChannelInterceptor());

        AtomicReference<Message<?>> brokerConnect = new AtomicReference<>();
        AtomicReference<SessionConnectEvent> connectEvent = new AtomicReference<>();
        AtomicReference<SessionConnectedEvent> connectedEvent = new AtomicReference<>();
        AtomicReference<String> subscribedDestination = new AtomicReference<>();
        WebSocketSession accepted = session("accepted");
        inbound.subscribe(message -> {
            if (SimpMessageHeaderAccessor.getMessageType(message.getHeaders()) == SimpMessageType.CONNECT) {
                brokerConnect.set(message);
                var ack = SimpMessageHeaderAccessor.create(SimpMessageType.CONNECT_ACK);
                ack.setHeader(SimpMessageHeaderAccessor.CONNECT_MESSAGE_HEADER, message);
                ack.setSessionId(accepted.getId());
                handler.handleMessageToClient(accepted, MessageBuilder.createMessage(new byte[0], ack.getMessageHeaders()));
            } else {
                StompHeaderAccessor headers = StompHeaderAccessor.wrap(message);
                assertEquals("synthetic-user", headers.getUser().getName());
                subscribedDestination.set(headers.getDestination());
            }
        });
        handler.setApplicationEventPublisher((ApplicationEventPublisher) event -> {
            if (event instanceof SessionConnectEvent connecting) {
                connectEvent.set(connecting);
            } else if (event instanceof SessionConnectedEvent connected) {
                connectedEvent.set(connected);
                throw new IllegalStateException("forced presence listener failure");
            }
        });

        Logger logger = (Logger) LoggerFactory.getLogger(StompSubProtocolHandler.class);
        Level previousLevel = logger.getLevel();
        ListAppender<ILoggingEvent> logs = new ListAppender<>();
        logs.start();
        logger.addAppender(logs);
        logger.setLevel(Level.TRACE);
        try {
            handler.afterSessionStarted(accepted, inbound);
            handler.handleMessageFromClient(accepted, connectFrame(), inbound);
            assertSecretsAbsent(brokerConnect.get());
            assertSecretsAbsent(connectEvent.get().getMessage());
            assertSecretsAbsent(connectedEvent.get().getMessage());
            assertEquals("synthetic-user", connectedEvent.get().getUser().getName());
            handler.handleMessageFromClient(accepted,
                    new TextMessage("SUBSCRIBE\nid:private\ndestination:/user/queue/chat\n\n\0"), inbound);

            assertEquals("/user/queue/chat", subscribedDestination.get());

            WebSocketSession rejected = session("rejected");
            handler.afterSessionStarted(rejected, inbound);
            handler.handleMessageFromClient(rejected, connectFrame(), inbound);
            var frame = org.mockito.ArgumentCaptor.forClass(TextMessage.class);
            verify(rejected).sendMessage(frame.capture());
            assertTrue(frame.getValue().getPayload().startsWith("ERROR\n"));
            assertSecretsAbsent(frame.getValue().getPayload());
            assertTrue(logs.list.stream().anyMatch(entry -> entry.getThrowableProxy() != null
                    && ThrowableProxyUtil.asString(entry.getThrowableProxy()).contains("forced presence listener failure")));
            for (ILoggingEvent event : logs.list) {
                assertSecretsAbsent(event.getFormattedMessage());
                if (event.getThrowableProxy() != null) {
                    assertSecretsAbsent(ThrowableProxyUtil.asString(event.getThrowableProxy()));
                }
            }
        } finally {
            logger.detachAppender(logs);
            logger.setLevel(previousLevel);
            logs.stop();
        }
    }

    private static TextMessage connectFrame() {
        return new TextMessage("CONNECT\naccept-version:1.2\nAuthorization:Bearer " + AUTHORIZATION
                + "\ntoken:" + TOKEN + "\npasscode:" + PASSCODE + "\n\n\0");
    }

    private static WebSocketSession session(String name) {
        WebSocketSession session = mock(WebSocketSession.class);
        when(session.getId()).thenReturn(name);
        when(session.getAttributes()).thenReturn(new HashMap<>());
        when(session.isOpen()).thenReturn(true);
        return session;
    }

    private static void assertSecretsAbsent(Object value) {
        assertNotNull(value);
        String rendered = value.toString();
        for (String secret : List.of(AUTHORIZATION, TOKEN, PASSCODE)) {
            assertFalse(rendered.contains(secret), "STOMP credential was retained");
        }
        if (value instanceof Message<?> message) {
            assertNull(StompHeaderAccessor.getPasscode(message.getHeaders()));
        }
    }
}
