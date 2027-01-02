package com.taskcenter.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.taskcenter.exception.DatabaseUnavailable;
import com.taskcenter.model.User;
import com.taskcenter.service.AuthSessionService;
import java.util.UUID;
import com.taskcenter.repository.UserRepository;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import io.jsonwebtoken.ExpiredJwtException;

import java.io.IOException;
import java.util.ArrayList;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    static final String CHANNEL_REQUIRED_ATTRIBUTE = JwtAuthenticationFilter.class.getName() + ".channelRequired";

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);

    private final JwtTokenProvider tokenProvider;
    private final UserRepository userRepository;
    private final AuthSessionService sessions;
    private final ObjectMapper objectMapper;

    @Value("${SUPER_ADMIN_USER_ID:}")
    private String superAdminUserId;

    @Value("${GLOBAL_WORKSPACE_ADMIN_USER_ID:}")
    private String globalWorkspaceAdminUserId;

    public JwtAuthenticationFilter(JwtTokenProvider tokenProvider,
                                   UserRepository userRepository, AuthSessionService sessions,
                                   ObjectMapper objectMapper) {
        this.tokenProvider = tokenProvider;
        this.userRepository = userRepository;
        this.sessions = sessions;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        try {
            String jwt = getJwtFromRequest(request);

            if (StringUtils.hasText(jwt)) {
                String userId = tokenProvider.getUserIdFromJWT(jwt);
                User user = userRepository.findById(userId).filter(User::canAuthenticate).orElse(null);
                if (user != null && (user.getAuthEpoch() == 0 || tokenProvider.matchesAuthEpoch(jwt, user))) {
                    authenticateAccessToken(jwt, user, request);
                }
            }
        } catch (ExpiredJwtException ex) {
            log.warn("JWT token muddati tugagan: {}", ex.getMessage());
            request.setAttribute("token_expired", true);
            request.setAttribute("jwt_exception", ex);
        } catch (JwtException | IllegalArgumentException ex) {
            request.setAttribute("jwt_exception", ex);
        } catch (Exception ex) {
            if (DatabaseUnavailable.isAcquisitionTimeout(ex)) {
                SecurityContextHolder.clearContext();
                log.warn("JWT verification paused: database connection acquisition timed out");
                DatabaseUnavailable.write(request, response, objectMapper);
                return;
            }
            log.error("JWT autentifikatsiyada kutilmagan xatolik: {}", ex.getMessage(), ex);
            request.setAttribute("jwt_exception", ex);
        }

        filterChain.doFilter(request, response);
    }

    private void authenticateAccessToken(String jwt, User user, HttpServletRequest request) {
        if (tokenProvider.isChannelLinkToken(jwt) || (user.needsVerifiedChannel()
                && user.needsVerifiedChannelForSession(tokenProvider.legacyAccessExpiresAt(jwt)))) {
            request.setAttribute(CHANNEL_REQUIRED_ATTRIBUTE, true);
            return;
        }

        UUID sessionId = tokenProvider.sessionId(jwt);
        if (!sessions.active(user, sessionId, true)) return;
        request.setAttribute(AuthSessionService.CURRENT, sessionId);

        var authorities = new ArrayList<GrantedAuthority>(user.getAuthorities());
        if (user.getId().equals(superAdminUserId) && tokenProvider.isPasswordAuthenticated(jwt)) {
            authorities.add(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"));
        }
        if (user.getId().equals(globalWorkspaceAdminUserId) && tokenProvider.isPasswordAuthenticated(jwt)) {
            authorities.add(new SimpleGrantedAuthority("ROLE_GLOBAL_WORKSPACE_ADMIN"));
        }
        var authentication = new UsernamePasswordAuthenticationToken(user, null, authorities);
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }

    private String getJwtFromRequest(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");
        if (StringUtils.hasText(bearerToken) && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        return null;
    }
}
