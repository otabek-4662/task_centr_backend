package com.taskcenter.service;

import com.taskcenter.dto.AuthResponse;
import com.taskcenter.dto.LoginRequest;
import com.taskcenter.dto.RegisterRequest;
import com.taskcenter.model.InvitationStatus;
import com.taskcenter.model.InvitationType;
import com.taskcenter.model.User;
import com.taskcenter.model.WorkspaceInvitation;
import com.taskcenter.model.WorkspaceMember;
import com.taskcenter.model.WorkspaceRole;
import com.taskcenter.util.AppTime;
import com.taskcenter.util.InvitationTokenUtil;
import com.taskcenter.repository.UserRepository;
import com.taskcenter.security.JwtTokenProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtTokenProvider tokenProvider;
    @Mock
    private com.taskcenter.repository.RefreshTokenRepository refreshTokenRepository;
    @Mock
    private com.taskcenter.repository.WorkspaceInvitationRepository invitationRepository;
    @Mock
    private com.taskcenter.repository.WorkspaceMemberRepository memberRepository;
    @Mock
    private com.taskcenter.repository.PasswordResetTokenRepository passwordResetTokenRepository;
    @Mock
    private EmailService emailService;
    @Mock
    private com.taskcenter.security.RateLimitingService rateLimitingService;

    @InjectMocks
    private AuthService authService;

    private RegisterRequest registerRequest(String name) {
        RegisterRequest req = new RegisterRequest();
        req.setName(name);
        req.setPassword("synthetic-test-password");
        return req;
    }

    @Test
    void register_encodesPasswordAndReturnsToken() {
        Authentication auth = new UsernamePasswordAuthenticationToken("tester", null);
        when(userRepository.existsByName("tester")).thenReturn(false);
        when(passwordEncoder.encode("synthetic-test-password")).thenReturn("ENC");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId("u-123");
            return u;
        });
        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(tokenProvider.generateToken(auth)).thenReturn("jwt-token");

        AuthResponse response = authService.register(registerRequest("tester"));

        assertThat(response.getToken()).isEqualTo("jwt-token");
        assertThat(response.getUser().getName()).isEqualTo("tester");
        verify(passwordEncoder).encode("synthetic-test-password");
    }

    @Test
    void register_duplicateNameThrows() {
        when(userRepository.existsByName("elshod")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(registerRequest("elshod")))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("allaqachon");
    }

    @Test
    void login_returnsTokenForKnownUser() {
        User user = User.builder().id("id1").name("elshod").fullName("Elshod T").role(User.Role.USER).build();
        Authentication auth = new UsernamePasswordAuthenticationToken(user, null);
        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(userRepository.findByNameOrEmail("elshod")).thenReturn(Optional.of(user));
        when(tokenProvider.generateToken(auth)).thenReturn("jwt-token");

        LoginRequest req = new LoginRequest();
        req.setName("elshod");
        req.setPassword("synthetic-test-password");

        when(rateLimitingService.checkUsernameFailedLimit("elshod")).thenReturn(0L);

        AuthResponse response = authService.login(req);

        assertThat(response.getToken()).isEqualTo("jwt-token");
        assertThat(response.getUser().getName()).isEqualTo("elshod");
    }

    @Test
    void login_badCredentialsPropagate() {
        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("Bad credentials"));

        LoginRequest req = new LoginRequest();
        req.setName("elshod");
        req.setPassword("wrong");

        when(rateLimitingService.checkUsernameFailedLimit("elshod")).thenReturn(0L);

        assertThatThrownBy(() -> authService.login(req))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void forgotPassword_whenUserExists_savesTokenAndSendsEmail() {
        User user = User.builder().id("u1").name("tester").email("test@example.com").build();
        when(userRepository.findByEmail("test@example.com")).thenReturn(Optional.of(user));

        com.taskcenter.dto.ForgotPasswordRequest req = new com.taskcenter.dto.ForgotPasswordRequest();
        req.setEmail("test@example.com");

        authService.forgotPassword(req);

        verify(passwordResetTokenRepository).save(any(com.taskcenter.model.PasswordResetToken.class));
        verify(emailService).sendPasswordResetEmail(org.mockito.ArgumentMatchers.eq("test@example.com"), any(String.class));
    }

    @Test
    void forgotPassword_whenUserNotFound_silentSuccess() {
        when(userRepository.findByEmail("unknown@example.com")).thenReturn(Optional.empty());

        com.taskcenter.dto.ForgotPasswordRequest req = new com.taskcenter.dto.ForgotPasswordRequest();
        req.setEmail("unknown@example.com");

        authService.forgotPassword(req);

        org.mockito.Mockito.verifyNoInteractions(passwordResetTokenRepository);
        org.mockito.Mockito.verifyNoInteractions(emailService);
    }

    @Test
    void resetPassword_withValidToken_updatesPasswordAndMarksUsed() {
        User user = User.builder().id("u1").name("tester").password("oldEnc").build();
        com.taskcenter.model.PasswordResetToken token = com.taskcenter.model.PasswordResetToken.builder()
                .token("valid-token")
                .user(user)
                .used(false)
                .expiryDate(java.time.LocalDateTime.now().plusMinutes(20))
                .build();

        when(passwordResetTokenRepository.findByToken("valid-token")).thenReturn(Optional.of(token));
        when(passwordEncoder.encode("newPassword123")).thenReturn("newEnc");

        com.taskcenter.dto.ResetPasswordRequest req = new com.taskcenter.dto.ResetPasswordRequest();
        req.setToken("valid-token");
        req.setNewPassword("newPassword123");

        authService.resetPassword(req);

        assertThat(user.getPassword()).isEqualTo("newEnc");
        assertThat(token.isUsed()).isTrue();
        verify(userRepository).save(user);
        verify(passwordResetTokenRepository).save(token);
    }

    @Test
    void resetPassword_withExpiredToken_throwsBadRequest() {
        User user = User.builder().id("u1").name("tester").build();
        com.taskcenter.model.PasswordResetToken token = com.taskcenter.model.PasswordResetToken.builder()
                .token("expired-token")
                .user(user)
                .used(false)
                .expiryDate(java.time.LocalDateTime.now().minusMinutes(5))
                .build();

        when(passwordResetTokenRepository.findByToken("expired-token")).thenReturn(Optional.of(token));

        com.taskcenter.dto.ResetPasswordRequest req = new com.taskcenter.dto.ResetPasswordRequest();
        req.setToken("expired-token");
        req.setNewPassword("newPassword123");

        assertThatThrownBy(() -> authService.resetPassword(req))
                .isInstanceOf(com.taskcenter.exception.BadRequestException.class)
                .hasMessageContaining("muddati tugagan");
    }

    @Test
    void resetPassword_withInvalidToken_throwsBadRequest() {
        when(passwordResetTokenRepository.findByToken("invalid-token")).thenReturn(Optional.empty());

        com.taskcenter.dto.ResetPasswordRequest req = new com.taskcenter.dto.ResetPasswordRequest();
        req.setToken("invalid-token");
        req.setNewPassword("newPassword123");

        assertThatThrownBy(() -> authService.resetPassword(req))
                .isInstanceOf(com.taskcenter.exception.BadRequestException.class)
                .hasMessageContaining("yaroqsiz yoki topilmadi");
    }

    @Test
    void resetPassword_withUsedToken_throwsBadRequest() {
        User user = User.builder().id("u1").name("tester").build();
        com.taskcenter.model.PasswordResetToken token = com.taskcenter.model.PasswordResetToken.builder()
                .token("used-token")
                .user(user)
                .used(true)
                .expiryDate(java.time.LocalDateTime.now().plusMinutes(20))
                .build();

        when(passwordResetTokenRepository.findByToken("used-token")).thenReturn(Optional.of(token));

        com.taskcenter.dto.ResetPasswordRequest req = new com.taskcenter.dto.ResetPasswordRequest();
        req.setToken("used-token");
        req.setNewPassword("newPassword123");

        assertThatThrownBy(() -> authService.resetPassword(req))
                .isInstanceOf(com.taskcenter.exception.BadRequestException.class)
                .hasMessageContaining("ishlatilgan");
    }

    private RegisterRequest newRegistration(String inviteToken) {
        RegisterRequest request = registerRequest("recipient@example.org");
        request.setInviteToken(inviteToken);
        when(userRepository.save(any(User.class))).thenAnswer(call -> {
            User user = call.getArgument(0);
            user.setId(java.util.UUID.randomUUID().toString());
            return user;
        });
        return request;
    }

    private WorkspaceInvitation emailInvite() {
        return WorkspaceInvitation.builder().id("invite").workspaceId("workspace")
                .type(InvitationType.EMAIL).receiverEmail("recipient@example.org")
                .status(InvitationStatus.PENDING).role(WorkspaceRole.MEMBER)
                .expiresAt(AppTime.nowUtc().plusDays(1)).build();
    }

    @Test
    void register_matchingLoginWithoutTokenDoesNotClaimAnyInvitation() {
        AuthResponse response = authService.register(newRegistration(null));

        assertThat(response.getUser().getName()).isEqualTo("recipient@example.org");
        verifyNoInteractions(invitationRepository, memberRepository);
    }

    @Test
    void register_invalidTokenDoesNotFallBackToInvitationId() {
        String invitationId = "invite";
        authService.register(newRegistration(invitationId));

        verify(invitationRepository).findByTokenHash(InvitationTokenUtil.hashToken(invitationId));
        verify(invitationRepository, never()).findById(any());
        verifyNoInteractions(memberRepository);
    }

    @Test
    void register_expiredInvitationCreatesNoMembership() {
        WorkspaceInvitation invitation = emailInvite();
        invitation.setExpiresAt(AppTime.nowUtc().minusSeconds(1));
        String token = InvitationTokenUtil.generateToken();
        when(invitationRepository.findByTokenHash(InvitationTokenUtil.hashToken(token)))
                .thenReturn(Optional.of(invitation));

        authService.register(newRegistration(token));

        verifyNoInteractions(memberRepository);
        verify(invitationRepository, never()).acceptEmailInvitationAtomic(any(), any(), any(), any());
    }

    @Test
    void register_onlySuccessfulAtomicClaimGrantsTheInvitedRole() {
        String token = InvitationTokenUtil.generateToken();
        String hash = InvitationTokenUtil.hashToken(token);
        RegisterRequest first = newRegistration(token);
        RegisterRequest second = registerRequest("second-account");
        second.setInviteToken(token);
        when(invitationRepository.findByTokenHash(hash)).thenReturn(Optional.of(emailInvite()));
        when(invitationRepository.acceptEmailInvitationAtomic(eq("invite"), any(), eq(hash), any()))
                .thenReturn(1, 0);

        String winner = authService.register(first).getUser().getId();
        authService.register(second);

        var members = org.mockito.ArgumentCaptor.forClass(WorkspaceMember.class);
        verify(memberRepository, times(1)).save(members.capture());
        assertThat(members.getValue().getUserId()).isEqualTo(winner);
        assertThat(members.getValue().getWorkspaceId()).isEqualTo("workspace");
        assertThat(members.getValue().getRole()).isEqualTo(WorkspaceRole.MEMBER);
    }
}
