package com.taskcenter.security;

import com.taskcenter.model.User;
import static com.taskcenter.base.SessionFixture.activeSessions;
import com.taskcenter.repository.UserRepository;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.MalformedJwtException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import jakarta.servlet.FilterChain;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JwtAuthenticationFilterTest {


    @Mock
    private JwtTokenProvider tokenProvider;
    @Mock
    private UserRepository userRepository;
    @Mock
    private FilterChain filterChain;

    private JwtAuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        filter = new JwtAuthenticationFilter(tokenProvider, userRepository, activeSessions(), new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules());
        SecurityContextHolder.clearContext();
    }

    // ===== HAPPY PATH =====

    @Test
    void validToken_setsAuthentication() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer valid.jwt.token");
        MockHttpServletResponse response = new MockHttpServletResponse();

        User userDetails = User.builder().id("user-1").name("elshod").build();
        when(tokenProvider.getUserIdFromJWT("valid.jwt.token")).thenReturn("user-1");
        when(userRepository.findById("user-1")).thenReturn(Optional.of(userDetails));

        filter.doFilterInternal(request, response, filterChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication().getPrincipal()).isEqualTo(userDetails);
        verify(filterChain).doFilter(request, response);
    }

    // ===== NO TOKEN =====

    @Test
    void noAuthorizationHeader_doesNotAuthenticate() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(filterChain).doFilter(request, response);
        verifyNoInteractions(tokenProvider);
    }

    @Test
    void nonBearerHeader_doesNotAuthenticate() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Basic dXNlcjpwYXNz");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(filterChain).doFilter(request, response);
    }

    // ===== INVALID TOKEN =====

    @Test
    void invalidToken_doesNotAuthenticate_chainContinues() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer invalid.token");
        MockHttpServletResponse response = new MockHttpServletResponse();

        when(tokenProvider.getUserIdFromJWT("invalid.token")).thenThrow(new IllegalArgumentException("Invalid token"));

        filter.doFilterInternal(request, response, filterChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(filterChain).doFilter(request, response);
    }

    // ===== EXCEPTION CASES =====

    @Test
    void expiredJwtException_doesNotAuthenticate_chainContinues() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer expired.token");
        MockHttpServletResponse response = new MockHttpServletResponse();

        when(tokenProvider.getUserIdFromJWT("expired.token"))
                .thenThrow(new ExpiredJwtException(null, null, "Token expired"));

        filter.doFilterInternal(request, response, filterChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void malformedJwtException_doesNotAuthenticate_chainContinues() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer malformed");
        MockHttpServletResponse response = new MockHttpServletResponse();

        when(tokenProvider.getUserIdFromJWT("malformed"))
                .thenThrow(new MalformedJwtException("Bad format"));

        filter.doFilterInternal(request, response, filterChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void userIdNotFound_doesNotAuthenticate_chainContinues() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer valid.but.user.deleted");
        MockHttpServletResponse response = new MockHttpServletResponse();

        when(tokenProvider.getUserIdFromJWT("valid.but.user.deleted")).thenReturn("deleted-user-id");
        when(userRepository.findById("deleted-user-id")).thenReturn(Optional.empty());

        filter.doFilterInternal(request, response, filterChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void unexpectedException_doesNotAuthenticate_chainContinues() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer some.token");
        MockHttpServletResponse response = new MockHttpServletResponse();

        when(tokenProvider.getUserIdFromJWT("some.token"))
                .thenThrow(new RuntimeException("Unexpected DB error"));

        filter.doFilterInternal(request, response, filterChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void emptyBearerValue_doesNotAuthenticate() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer ");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(filterChain).doFilter(request, response);
    }
    @Test
    void globalWorkspaceAuthorityRequiresConfiguredIdAndPasswordAuthentication() throws Exception {
        org.springframework.test.util.ReflectionTestUtils.setField(filter, "globalWorkspaceAdminUserId", "admin-id");
        var user = User.builder().id("admin-id").build();
        var request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer password-token");
        when(tokenProvider.getUserIdFromJWT("password-token")).thenReturn("admin-id");
        when(userRepository.findById("admin-id")).thenReturn(Optional.of(user));
        when(tokenProvider.isPasswordAuthenticated("password-token")).thenReturn(true);
        filter.doFilterInternal(request, new MockHttpServletResponse(), filterChain);
        assertThat(SecurityContextHolder.getContext().getAuthentication().getAuthorities())
                .extracting(org.springframework.security.core.GrantedAuthority::getAuthority)
                .contains("ROLE_GLOBAL_WORKSPACE_ADMIN");
    }

    @Test
    void globalWorkspaceAuthorityDeniedForNonPasswordSession() throws Exception {
        org.springframework.test.util.ReflectionTestUtils.setField(filter, "globalWorkspaceAdminUserId", "admin-id");
        var request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer telegram-token");
        when(tokenProvider.getUserIdFromJWT("telegram-token")).thenReturn("admin-id");
        when(userRepository.findById("admin-id")).thenReturn(Optional.of(User.builder().id("admin-id").build()));
        when(tokenProvider.isPasswordAuthenticated("telegram-token")).thenReturn(false);
        filter.doFilterInternal(request, new MockHttpServletResponse(), filterChain);
        assertThat(SecurityContextHolder.getContext().getAuthentication().getAuthorities())
                .extracting(org.springframework.security.core.GrantedAuthority::getAuthority)
                .doesNotContain("ROLE_GLOBAL_WORKSPACE_ADMIN");
    }

}
