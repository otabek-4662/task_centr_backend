package com.taskcenter.service;

import com.taskcenter.dto.AuthResponse;
import com.taskcenter.dto.LoginRequest;
import com.taskcenter.dto.RegisterRequest;
import com.taskcenter.dto.ResetPasswordRequest;
import com.taskcenter.dto.TokenRefreshRequest;
import com.taskcenter.dto.TokenRefreshResponse;
import com.taskcenter.exception.BadRequestException;
import com.taskcenter.exception.ConflictException;
import com.taskcenter.exception.ForbiddenException;
import com.taskcenter.exception.RateLimitException;
import com.taskcenter.exception.ResourceNotFoundException;
import com.taskcenter.model.InvitationStatus;
import com.taskcenter.model.InvitationType;
import com.taskcenter.model.PasswordResetToken;
import com.taskcenter.model.RefreshToken;
import com.taskcenter.model.User;
import com.taskcenter.model.WorkspaceInvitation;
import com.taskcenter.model.WorkspaceMember;
import com.taskcenter.repository.PasswordResetTokenRepository;
import com.taskcenter.repository.RefreshTokenRepository;
import com.taskcenter.repository.UserRepository;
import com.taskcenter.repository.WorkspaceInvitationRepository;
import com.taskcenter.repository.WorkspaceMemberRepository;
import com.taskcenter.security.JwtTokenProvider;
import com.taskcenter.security.NewPasswordPolicy;
import io.jsonwebtoken.JwtException;
import com.taskcenter.security.RateLimitingService;
import com.taskcenter.util.AppTime;
import com.taskcenter.util.InvitationTokenUtil;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
public class AuthService {

    public static final String CHANNEL_REQUIRED = "AUTH_CHANNEL_REQUIRED";
    public static final String CHANNEL_REQUIRED_MESSAGE = "Davom etish uchun Gmail yoki Telegram hisobini tasdiqlang";

    public record LoginResult(AuthResponse session, String verificationToken, String nextAction,
                              UUID flowId, LocalDateTime expiresAt, java.util.List<LoginVerificationService.Channel> channels) {
        static LoginResult complete(AuthResponse session) {
            return new LoginResult(session, null, null, null, null, null);
        }
    }

    private final AuthSessionService sessions;
    private final LoginVerificationService verification;

    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider tokenProvider;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final WorkspaceInvitationRepository invitationRepository;
    private final WorkspaceMemberRepository memberRepository;
    private final RateLimitingService rateLimitingService;

    public AuthService(AuthenticationManager authenticationManager,
                       UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtTokenProvider tokenProvider,
                       RefreshTokenRepository refreshTokenRepository,
                       PasswordResetTokenRepository passwordResetTokenRepository,
                       WorkspaceInvitationRepository invitationRepository,
                       WorkspaceMemberRepository memberRepository,
                       RateLimitingService rateLimitingService,
                       AuthSessionService sessions, LoginVerificationService verification) {
        this.sessions = sessions;
        this.verification = verification;
        this.authenticationManager = authenticationManager;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenProvider = tokenProvider;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.invitationRepository = invitationRepository;
        this.memberRepository = memberRepository;
        this.rateLimitingService = rateLimitingService;
    }

    private String createRefreshToken(User user, UUID sessionId) {
        RefreshToken refreshToken = RefreshToken.builder()
                .userId(user.getId())
                .sessionId(sessionId)
                .authEpoch(user.getAuthEpoch())
                .token(UUID.randomUUID().toString())
                .expiryDate(AppTime.nowUtc().plusDays(30))
                .build();
        refreshTokenRepository.save(refreshToken);
        return refreshToken.getToken();
    }

    @Transactional
    @CacheEvict(value = "users", key = "#request.name")
    public AuthResponse register(RegisterRequest request) {
        User user = createRegistrationAccount(request, true);
        return passwordSession(user, request.getPassword());
    }

    User createRegistrationAccount(RegisterRequest request, boolean trial) {
        NewPasswordPolicy.validate(request.getPassword());
        if (userRepository.existsByName(request.getName())) {
            throw new ConflictException("Bu nom allaqachon ishlatilmoqda: " + request.getName());
        }

        LocalDateTime createdAt = AppTime.nowUtc().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        User user = User.builder()
                .createdAt(createdAt)
                .authTrialExpiresAt(trial ? createdAt.plusHours(24) : null)
                .authChannelRequired(true)
                .authCredentialsConfigured(true)
                .name(request.getName())
                .fullName(request.getName())
                .password(passwordEncoder.encode(request.getPassword()))
                .role(User.Role.USER)
                .build();

        User savedUser = userRepository.save(user);

        if (request.getInviteToken() != null && !request.getInviteToken().isBlank()) {
            acceptRegistrationInvite(request.getInviteToken(), savedUser);
        }

        return savedUser;
    }

    private void acceptRegistrationInvite(String rawToken, User user) {
        String tokenHash = InvitationTokenUtil.hashToken(rawToken);
        invitationRepository.findByTokenHash(tokenHash).ifPresent(invitation -> {
            LocalDateTime now = AppTime.nowUtc();
            if (invitation.getStatus() != InvitationStatus.PENDING
                    || (invitation.getExpiresAt() != null && !invitation.getExpiresAt().isAfter(now))) {
                return;
            }
            int claimed;
            if (invitation.getType() == InvitationType.EMAIL) {
                claimed = invitationRepository.acceptEmailInvitationAtomic(invitation.getId(), user.getId(), tokenHash, now);
            } else if (invitation.getType() == InvitationType.LINK) {
                claimed = invitationRepository.incrementUseCountAtomic(invitation.getId(), now);
            } else {
                return;
            }
            if (claimed == 1) {
                memberRepository.save(WorkspaceMember.builder()
                        .workspaceId(invitation.getWorkspaceId())
                        .userId(user.getId())
                        .role(invitation.getRole())
                        .build());
            }
        });
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        User user = authenticatePassword(request);
        requireVerifiedChannelOrTrial(user);
        if (sessions.requiresProof(user)) {
            if (user.isAuthChannelRequired()) throw new ForbiddenException(CHANNEL_REQUIRED, CHANNEL_REQUIRED_MESSAGE);
            throw deviceRequired();
        }
        return passwordSession(user, request.getPassword());
    }

    @Transactional
    public LoginResult loginWithChannelStep(LoginRequest request) {
        User user = authenticatePassword(request);
        boolean proofRequired = sessions.requiresProof(user);
        if (user.needsVerifiedChannel() || (user.isAuthChannelRequired() && proofRequired)) {
            return new LoginResult(null, tokenProvider.generateChannelLinkToken(user), "VERIFY_CHANNEL", null, null, null);
        }
        if (proofRequired) return verification.begin(user, adminEligible(request.getPassword()), null);
        return LoginResult.complete(passwordSession(user, request.getPassword()));
    }

    LoginResult telegramLogin(User user, boolean created, boolean legacy) {
        return channelLogin(user, created, legacy, user.getTelegramChatId());
    }

    LoginResult gmailLogin(User user) {
        return channelLogin(user, false, false, null);
    }

    private LoginResult channelLogin(User user, boolean created, boolean legacy, Long telegramSource) {
        requireVerifiedChannelOrTrial(user);
        if (!created && sessions.requiresProof(user)) {
            if (legacy) throw deviceRequired();
            return verification.begin(user, false, telegramSource);
        }
        user.setLastSeenAt(AppTime.nowUtc());
        return LoginResult.complete(issueSession(user, false));
    }

    private static ForbiddenException deviceRequired() {
        return new ForbiddenException("AUTH_DEVICE_REQUIRED", "Qurilmani /api/v2/auth orqali tasdiqlang");
    }

    @Transactional
    public RegistrationVerificationService.Verification verifyLogin(UUID id, String proof) {
        var verified = verification.verify(id, proof);
        if (verified.user() != null) verified.user().setLastSeenAt(AppTime.nowUtc());
        return new RegistrationVerificationService.Verification(verified.status(),
                verified.user() == null ? null : issueSession(verified.user(), verified.passwordAuth()));
    }

    private User authenticatePassword(LoginRequest request) {
        long waitTime = rateLimitingService.checkUsernameFailedLimit(request.getName());
        if (waitTime > 0) {
            throw new RateLimitException(waitTime);
        }

        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.getName(), request.getPassword()));
        } catch (AuthenticationException e) {
            rateLimitingService.recordFailedLogin(request.getName());
            throw e;
        }

        rateLimitingService.resetFailedLogin(request.getName());
        User principal = (User) authentication.getPrincipal();
        return userRepository.findForSecurityChange(principal.getId()).filter(User::canAuthenticate)
                .orElseThrow(() -> new BadCredentialsException("Foydalanuvchi hisobi faol emas"));
    }

    private static boolean adminEligible(String password) {
        return !com.taskcenter.config.DataSeeder.LEGACY_DEMO_PASSWORD.equals(password);
    }

    AuthResponse passwordSession(User user, String password) {
        return issueSession(user, adminEligible(password));
    }

    private AuthResponse issueSession(User user, boolean passwordAuth) {
        requireVerifiedChannelOrTrial(user);
        UUID id = sessions.open(user);
        String jwt = tokenProvider.sessionToken(user, passwordAuth, id);
        return new AuthResponse(jwt, createRefreshToken(user, id), AuthResponse.UserDto.fromEntity(user));
    }

    public User requireChannelLinkAccount(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw new BadCredentialsException("Tasdiqlash uchun avval tizimga kiring");
        }
        String token = authorization.substring(7);
        try {
            User user = userRepository.findById(tokenProvider.getUserIdFromJWT(token))
                    .filter(User::canAuthenticate)
                    .filter(account -> tokenProvider.matchesAuthEpoch(token, account))
                    .orElseThrow(() -> new BadCredentialsException("Foydalanuvchi hisobi faol emas"));
            if (tokenProvider.isChannelLinkToken(token)) {
                if (!user.isAuthChannelRequired()) {
                    throw new BadCredentialsException("Tasdiqlash uchun qayta kiring");
                }
            } else {
                requireVerifiedChannelOrTrial(user);
                if (!sessions.active(user, tokenProvider.sessionId(token), true)) throw deviceRequired();
            }
            return user;
        } catch (JwtException | IllegalArgumentException ex) {
            throw new BadCredentialsException("Tasdiqlash uchun qayta kiring");
        }
    }

    private static void requireVerifiedChannelOrTrial(User user) {
        if (user.needsVerifiedChannel()) {
            throw new ForbiddenException(CHANNEL_REQUIRED, CHANNEL_REQUIRED_MESSAGE);
        }
    }

    @Cacheable(value = "users", key = "#nameOrEmail")
    public User getUserByNameOrEmail(String nameOrEmail) {
        return userRepository.findByNameOrEmail(nameOrEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Foydalanuvchi topilmadi: " + nameOrEmail));
    }

    @Transactional(noRollbackFor = ForbiddenException.class)
    public TokenRefreshResponse refresh(TokenRefreshRequest request) {
        return rotateRefresh(request.getRefreshToken(), null);
    }

    @Transactional(noRollbackFor = ForbiddenException.class)
    public TokenRefreshResponse refreshAndroid(String refresh, String recoveryKey) {
        return rotateRefresh(refresh, InvitationTokenUtil.hashToken(recoveryKey));
    }

    private TokenRefreshResponse rotateRefresh(String requestRefreshToken, String recoveryHash) {
        RefreshToken token = refreshTokenRepository.findByToken(requestRefreshToken)
                .orElseThrow(() -> recoveryHash == null
                        ? new ResourceNotFoundException("Refresh token bazada topilmadi")
                        : sessionExpired("Sessiya tugagan. Qayta kiring"));

        if (Boolean.TRUE.equals(token.getRevoked()) && matchesRecovery(token, recoveryHash)) {
            return recoverRotation(token);
        }

        if (Boolean.TRUE.equals(token.getRevoked())) {
            // An explicitly ended session cannot invalidate the user's other devices.
            if (token.getSessionId() == null || !sessions.isLive(token.getUserId(), token.getSessionId())) {
                throw refreshExpired(recoveryHash, "Sessiya tugatilgan. Qayta kiring");
            }
            sessions.revokeAll(token.getUserId());
            refreshTokenRepository.deleteByUserId(token.getUserId());
            throw refreshExpired(recoveryHash,
                    "Xavfsizlik ogohlantirishi: Ushbu refresh token allaqachon ishlatilgan! " +
                    "Sessiya o'g'irlanishining oldini olish maqsadida barcha sessiyalar bekor qilindi. Qaytadan kiring.");
        }

        if (!token.getExpiryDate().isAfter(AppTime.nowUtc())) {
            refreshTokenRepository.delete(token);
            throw refreshExpired(recoveryHash, "Refresh token muddati tugagan. Iltimos, qaytadan tizimga kiring");
        }

        User user = refreshAccount(token, recoveryHash);
        if (token.getSessionId() == null) throw deviceRequired();
        LocalDateTime expiry = AppTime.nowUtc().plusDays(30);
        try {
            sessions.extend(user, token.getSessionId(), expiry);
        } catch (ForbiddenException expired) {
            throw refreshExpired(recoveryHash, expired.getMessage());
        }
        String newRefreshTokenStr = UUID.randomUUID().toString();
        token.setRevoked(true);
        token.setReplacedByToken(newRefreshTokenStr);
        token.setRecoveryKeyHash(recoveryHash);
        refreshTokenRepository.save(token);

        RefreshToken newRefreshToken = RefreshToken.builder()
                .userId(user.getId())
                .authEpoch(user.getAuthEpoch())
                .token(newRefreshTokenStr)
                .sessionId(token.getSessionId())
                .expiryDate(expiry)
                .revoked(false)
                .createdAt(AppTime.nowUtc())
                .build();
        refreshTokenRepository.save(newRefreshToken);

        String newAccessToken = tokenProvider.sessionToken(user, false, token.getSessionId());
        return new TokenRefreshResponse(newAccessToken, newRefreshTokenStr);
    }

    private TokenRefreshResponse recoverRotation(RefreshToken previous) {
        LocalDateTime now = AppTime.nowUtc();
        RefreshToken rotated = refreshTokenRepository.findByToken(previous.getReplacedByToken())
                .filter(next -> previous.getSessionId() != null
                        && previous.getSessionId().equals(next.getSessionId())
                        && previous.getUserId().equals(next.getUserId())
                        && previous.getAuthEpoch() == next.getAuthEpoch()
                        && !Boolean.TRUE.equals(next.getRevoked())
                        && next.getExpiryDate().isAfter(now))
                .orElseThrow(() -> sessionExpired("Sessiya tugatilgan. Qayta kiring"));
        if (!sessions.isLive(previous.getUserId(), previous.getSessionId())) {
            throw sessionExpired("Sessiya tugatilgan. Qayta kiring");
        }
        User user = refreshAccount(previous, previous.getRecoveryKeyHash());
        if (!rotated.getCreatedAt().plusMinutes(15).isAfter(now)) {
            throw new ForbiddenException("SESSION_RECOVERY_ELAPSED", "Sessiyani tiklash muddati tugagan");
        }
        return new TokenRefreshResponse(tokenProvider.sessionToken(user, false, previous.getSessionId()), rotated.getToken());
    }

    private User refreshAccount(RefreshToken token, String recoveryHash) {
        User user = userRepository.findById(token.getUserId())
                .orElseThrow(() -> recoveryHash == null
                        ? new ResourceNotFoundException("Foydalanuvchi topilmadi")
                        : sessionExpired("Foydalanuvchi topilmadi"));
        if (!user.canAuthenticate() || token.getAuthEpoch() != user.getAuthEpoch()) {
            throw refreshExpired(recoveryHash, "Foydalanuvchi hisobi faol emas");
        }
        requireVerifiedChannelOrTrial(user);
        return user;
    }

    private static boolean matchesRecovery(RefreshToken token, String recoveryHash) {
        return recoveryHash != null && token.getRecoveryKeyHash() != null && java.security.MessageDigest.isEqual(
                recoveryHash.getBytes(java.nio.charset.StandardCharsets.US_ASCII),
                token.getRecoveryKeyHash().getBytes(java.nio.charset.StandardCharsets.US_ASCII));
    }

    private static ForbiddenException refreshExpired(String recoveryHash, String message) {
        return recoveryHash == null ? new ForbiddenException(message) : sessionExpired(message);
    }

    private static ForbiddenException sessionExpired(String message) {
        return new ForbiddenException("SESSION_EXPIRED", message);
    }

    @Transactional
    public void logoutAndroid(String refreshToken, String recoveryKey) {
        String recoveryHash = InvitationTokenUtil.hashToken(recoveryKey);
        refreshTokenRepository.findByToken(refreshToken).ifPresent(token -> {
            if (token.getSessionId() == null) return;
            if (Boolean.TRUE.equals(token.getRevoked()) && !matchesRecovery(token, recoveryHash)) return;
            sessions.endIfActive(token.getUserId(), token.getSessionId());
            token.setRevoked(true);
            refreshTokenRepository.save(token);
        });
    }

    @Transactional
    public void logout(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }
        refreshTokenRepository.findByToken(refreshToken.trim())
                .ifPresent(token -> {
                    if (token.getSessionId() != null && !Boolean.TRUE.equals(token.getRevoked())) {
                        sessions.endIfActive(token.getUserId(), token.getSessionId());
                    }
                    token.setRevoked(true);
                    refreshTokenRepository.save(token);
                });
    }

    @Transactional
    public void logoutAll(String userId) {
        if (userId != null && !userId.isBlank()) {
            sessions.revokeAll(userId);
            refreshTokenRepository.deleteByUserId(userId);
        }
    }

    // Only tokens issued before the Gmail cutover can reach this adapter.
    @Transactional
    @CacheEvict(value = "users", allEntries = true)
    public void resetPassword(ResetPasswordRequest request) {
        PasswordResetToken resetToken = passwordResetTokenRepository.findByToken(request.getToken().trim())
                .orElseThrow(() -> new BadRequestException("Parolni tiklash tokeni yaroqsiz yoki topilmadi"));

        if (resetToken.isUsed()) {
            throw new BadRequestException("Ushbu token allaqachon ishlatilgan");
        }
        if (resetToken.isExpired()) {
            throw new BadRequestException("Ushbu tokenning amal qilish muddati tugagan. Iltimos, qaytadan so'rov yuboring");
        }

        User user = userRepository.findForSecurityChange(resetToken.getUser().getId())
                .filter(User::canAuthenticate)
                .orElseThrow(() -> new BadRequestException("Akkaunt faol emas"));
        if (passwordResetTokenRepository.claim(resetToken.getId()) != 1) {
            throw new BadRequestException("Ushbu token allaqachon ishlatilgan");
        }
        resetToken.setUsed(true);
        replacePassword(user, request.getNewPassword());
    }

    void replacePassword(User user, String password) {
        NewPasswordPolicy.validate(password);
        user.setPassword(passwordEncoder.encode(password));
        user.setAuthCredentialsConfigured(true);
        invalidateCredentials(user);
    }

    // Caller holds the account lock. Invalidate pending logins and device trust too.
    void invalidateCredentials(User user) {
        passwordResetTokenRepository.invalidateForUser(user.getId());
        refreshTokenRepository.deleteByUserId(user.getId());
        sessions.revokeAllAndForgetDevices(user);
    }

    @Transactional
    public String bindBrowser(String access, String refresh) {
        if (!tokenProvider.validateToken(access)) throw new ForbiddenException("Sessiya yaroqsiz");
        var stored = refreshTokenRepository.findByToken(refresh)
                .orElseThrow(() -> new ForbiddenException("Sessiya yaroqsiz"));
        if (Boolean.TRUE.equals(stored.getRevoked()) || !stored.getExpiryDate().isAfter(AppTime.nowUtc())
                || stored.getSessionId() == null || !stored.getSessionId().equals(tokenProvider.sessionId(access))
                || !stored.getUserId().equals(tokenProvider.getUserIdFromJWT(access))
                || !sessions.isLive(stored.getUserId(), stored.getSessionId())) {
            throw new ForbiddenException("Sessiya yaroqsiz");
        }
        return tokenProvider.browserAccess(access);
    }
}
