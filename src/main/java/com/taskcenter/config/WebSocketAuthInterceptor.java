package com.taskcenter.config;

import com.taskcenter.exception.ForbiddenException;
import com.taskcenter.exception.ResourceNotFoundException;
import com.taskcenter.model.User;
import com.taskcenter.model.PlatformSetting.Key;
import com.taskcenter.repository.UserRepository;
import com.taskcenter.security.JwtTokenProvider;
import com.taskcenter.service.WorkspaceAuthorizationService;
import com.taskcenter.service.PlatformControlService;
import io.jsonwebtoken.JwtException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

@Configuration
public class WebSocketAuthInterceptor implements ChannelInterceptor {

    private static final String WORKSPACE_TOPIC_PREFIX = "/topic/workspace/";
    private static final String WORKSPACE_APP_PREFIX = "/app/workspace/";

    private final JwtTokenProvider jwtTokenProvider;
    private final UserRepository userRepository;
    private final WorkspaceAuthorizationService workspaceAuthorizationService;
    private final PlatformControlService controls;

    public WebSocketAuthInterceptor(JwtTokenProvider jwtTokenProvider,
                                    UserRepository userRepository,
                                    WorkspaceAuthorizationService workspaceAuthorizationService) {
        this(jwtTokenProvider, userRepository, workspaceAuthorizationService, null);
    }

    @Autowired
    public WebSocketAuthInterceptor(JwtTokenProvider jwtTokenProvider, UserRepository userRepository,
                                    WorkspaceAuthorizationService workspaceAuthorizationService, PlatformControlService controls) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.userRepository = userRepository;
        this.workspaceAuthorizationService = workspaceAuthorizationService;
        this.controls = controls;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);

        if (accessor != null) {
            StompCommand cmd = accessor.getCommand();
            if (StompCommand.CONNECT.equals(cmd) || StompCommand.STOMP.equals(cmd)) {
                String token = extractToken(accessor);
                boolean originalMutable = accessor.isMutable();
                if (!originalMutable) {
                    accessor = StompHeaderAccessor.wrap(message);
                }
                accessor.removeNativeHeader("Authorization");
                accessor.removeNativeHeader("token");
                accessor.removeNativeHeader("passcode");
                // Spring stores the original passcode separately from the masked native header.
                accessor.removeHeader("stompCredentials");

                String userId;
                try {
                    userId = jwtTokenProvider.getUserIdFromJWT(token);
                } catch (JwtException | IllegalArgumentException ex) {
                    throw new IllegalArgumentException("Invalid or missing authentication token");
                }
                User user = requireActiveUser(userId);
                if (user.getAuthEpoch() != 0 && !jwtTokenProvider.matchesAuthEpoch(token, user)) {
                    throw new IllegalArgumentException("Revoked STOMP session");
                }
                accessor.setUser(new StompAccountAuthentication(user));
                if (!originalMutable) {
                    message = MessageBuilder.createMessage(message.getPayload(), accessor.getMessageHeaders());
                }
            } else if (StompCommand.SUBSCRIBE.equals(cmd) || StompCommand.SEND.equals(cmd)) {
                if (controls != null && controls.enabled(Key.MAINTENANCE)) {
                    throw new IllegalArgumentException("Platform is in maintenance mode");
                }
                if (!(accessor.getUser() instanceof StompAccountAuthentication authentication)) {
                    throw new IllegalArgumentException("Unauthenticated STOMP session");
                }
                User user = requireActiveUser(authentication.getName());
                if (user.getAuthEpoch() != authentication.authEpoch) {
                    throw new IllegalArgumentException("Revoked STOMP session");
                }
                String destination = accessor.getDestination();
                if (destination == null || destination.indexOf('*') >= 0 || destination.indexOf('?') >= 0
                        || destination.indexOf('{') >= 0 || destination.indexOf('}') >= 0
                        || (cmd == StompCommand.SEND && !destination.startsWith("/app/"))
                        || (cmd == StompCommand.SUBSCRIBE && !destination.startsWith("/topic/")
                        && !destination.startsWith("/user/queue/"))) {
                    throw new IllegalArgumentException("Invalid STOMP destination");
                }
                validateWorkspaceDestinationAccess(destination, user);
            }
        }
        return message;
    }

    private String extractToken(StompHeaderAccessor accessor) {
        String authHeader = accessor.getFirstNativeHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            return authHeader.substring(7);
        }
        if (authHeader != null && !authHeader.isBlank()) {
            return authHeader.trim();
        }
        if (accessor.getFirstNativeHeader("token") != null) {
            return accessor.getFirstNativeHeader("token");
        }
        if (accessor.getPasscode() != null && !accessor.getPasscode().isBlank()) {
            String passcode = accessor.getPasscode();
            return passcode.startsWith("Bearer ") ? passcode.substring(7) : passcode;
        }
        return null;
    }

    private User requireActiveUser(String userId) {
        return userRepository.findById(userId).filter(User::canAuthenticate)
                .orElseThrow(() -> new IllegalArgumentException("Invalid or inactive STOMP account"));
    }

    private void validateWorkspaceDestinationAccess(String destination, User domainUser) {
        if (destination == null || workspaceAuthorizationService == null) {
            return;
        }
        String workspaceId = extractWorkspaceId(destination);
        if (workspaceId == null || workspaceId.isBlank()) {
            return;
        }

        try {
            workspaceAuthorizationService.checkAccess(workspaceId, domainUser);
        } catch (ForbiddenException | ResourceNotFoundException ex) {
            throw new IllegalArgumentException("Workspace WebSocket kanaliga ruxsat yo'q: " + workspaceId);
        }
    }

    private String extractWorkspaceId(String destination) {
        String remainder = null;
        if (destination.startsWith(WORKSPACE_TOPIC_PREFIX)) {
            remainder = destination.substring(WORKSPACE_TOPIC_PREFIX.length());
        } else if (destination.startsWith(WORKSPACE_APP_PREFIX)) {
            remainder = destination.substring(WORKSPACE_APP_PREFIX.length());
        }
        if (remainder == null || remainder.isBlank()) {
            return null;
        }
        int slashIdx = remainder.indexOf('/');
        return slashIdx > 0 ? remainder.substring(0, slashIdx) : remainder;
    }

    private static final class StompAccountAuthentication extends UsernamePasswordAuthenticationToken {
        private final String userId;
        private final long authEpoch;

        private StompAccountAuthentication(User user) {
            super(user, null, user.getAuthorities());
            this.userId = user.getId();
            this.authEpoch = user.getAuthEpoch();
        }

        @Override
        public String getName() {
            return userId;
        }
    }
}
