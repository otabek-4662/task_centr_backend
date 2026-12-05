package com.taskcenter.security;

import com.taskcenter.model.User;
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

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);

    private final JwtTokenProvider tokenProvider;
    private final UserRepository userRepository;

    @Value("${SUPER_ADMIN_USER_ID:}")
    private String superAdminUserId;

    @Value("${GLOBAL_WORKSPACE_ADMIN_USER_ID:}")
    private String globalWorkspaceAdminUserId;

    public JwtAuthenticationFilter(JwtTokenProvider tokenProvider,
                                   UserRepository userRepository) {
        this.tokenProvider = tokenProvider;
        this.userRepository = userRepository;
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
                    var authorities = new ArrayList<GrantedAuthority>(user.getAuthorities());
                    if (userId.equals(superAdminUserId) && tokenProvider.isPasswordAuthenticated(jwt)) {
                        authorities.add(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"));
                    }
                    if (userId.equals(globalWorkspaceAdminUserId) && tokenProvider.isPasswordAuthenticated(jwt)) {
                        authorities.add(new SimpleGrantedAuthority("ROLE_GLOBAL_WORKSPACE_ADMIN"));
                    }
                    UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                            user, null, authorities);
                    authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));

                    SecurityContextHolder.getContext().setAuthentication(authentication);
                }
            }
        } catch (ExpiredJwtException ex) {
            log.warn("JWT token muddati tugagan: {}", ex.getMessage());
            request.setAttribute("token_expired", true);
            request.setAttribute("jwt_exception", ex);
        } catch (JwtException | IllegalArgumentException ex) {
            request.setAttribute("jwt_exception", ex);
        } catch (Exception ex) {
            log.error("JWT autentifikatsiyada kutilmagan xatolik: {}", ex.getMessage(), ex);
            request.setAttribute("jwt_exception", ex);
        }

        filterChain.doFilter(request, response);
    }

    private String getJwtFromRequest(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");
        if (StringUtils.hasText(bearerToken) && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        return null;
    }
}
