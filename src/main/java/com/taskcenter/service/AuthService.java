package com.taskcenter.service;

import com.taskcenter.dto.AuthResponse;
import com.taskcenter.dto.ForgotPasswordRequest;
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
import com.taskcenter.security.RateLimitingService;
import com.taskcenter.util.InvitationTokenUtil;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider tokenProvider;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final WorkspaceInvitationRepository invitationRepository;
    private final WorkspaceMemberRepository memberRepository;
    private final EmailService emailService;
    private final RateLimitingService rateLimitingService;

    public AuthService(AuthenticationManager authenticationManager,
                       UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtTokenProvider tokenProvider,
                       RefreshTokenRepository refreshTokenRepository,
                       PasswordResetTokenRepository passwordResetTokenRepository,
                       WorkspaceInvitationRepository invitationRepository,
                       WorkspaceMemberRepository memberRepository,
                       EmailService emailService,
                       RateLimitingService rateLimitingService) {
        this.authenticationManager = authenticationManager;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenProvider = tokenProvider;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.invitationRepository = invitationRepository;
        this.memberRepository = memberRepository;
        this.emailService = emailService;
        this.rateLimitingService = rateLimitingService;
    }

    public String createRefreshToken(String userId) {
        User user = userRepository.findById(userId).filter(User::canAuthenticate)
                .orElseThrow(() -> new ForbiddenException("Foydalanuvchi hisobi faol emas"));
        return createRefreshToken(user);
    }

    private String createRefreshToken(User user) {
        RefreshToken refreshToken = RefreshToken.builder()
                .userId(user.getId())
                .authEpoch(user.getAuthEpoch())
                .token(UUID.randomUUID().toString())
                .expiryDate(LocalDateTime.now().plusDays(30))
                .build();
        refreshTokenRepository.save(refreshToken);
        return refreshToken.getToken();
    }

    @Transactional
    @CacheEvict(value = "users", key = "#request.name")
    public AuthResponse register(RegisterRequest request) {
        if (userRepository.existsByName(request.getName())) {
            throw new ConflictException("Bu nom allaqachon ishlatilmoqda: " + request.getName());
        }

        User user = User.builder()
                .name(request.getName())
                .fullName(request.getName())
                .password(passwordEncoder.encode(request.getPassword()))
                .role(User.Role.USER)
                .build();

        User savedUser = userRepository.save(user);

        List<WorkspaceInvitation> pendingInvites = invitationRepository.findByReceiverEmailAndStatus(
                request.getName(), InvitationStatus.PENDING);

        for (WorkspaceInvitation inv : pendingInvites) {
            if (!memberRepository.existsByWorkspaceIdAndUserId(inv.getWorkspaceId(), savedUser.getId())) {
                WorkspaceMember member = WorkspaceMember.builder()
                        .workspaceId(inv.getWorkspaceId())
                        .userId(savedUser.getId())
                        .role(inv.getRole())
                        .build();
                memberRepository.save(member);
            }
            inv.setReceiverId(savedUser.getId());
            inv.setStatus(InvitationStatus.ACCEPTED);
            invitationRepository.save(inv);
        }

        if (request.getInviteToken() != null && !request.getInviteToken().isBlank()) {
            String cleanToken = request.getInviteToken().trim();
            Optional<WorkspaceInvitation> invOpt;
            try {
                String hash = InvitationTokenUtil.hashToken(cleanToken);
                invOpt = invitationRepository.findByTokenHash(hash);
            } catch (Exception e) {
                invOpt = Optional.empty();
            }
            if (invOpt.isEmpty()) {
                invOpt = invitationRepository.findById(cleanToken);
            }
            if (invOpt.isPresent()) {
                WorkspaceInvitation inv = invOpt.get();
                if (inv.getStatus() == InvitationStatus.PENDING &&
                        (inv.getExpiresAt() == null || !inv.getExpiresAt().isBefore(LocalDateTime.now(ZoneOffset.UTC)))) {
                    if (!memberRepository.existsByWorkspaceIdAndUserId(inv.getWorkspaceId(), savedUser.getId())) {
                        WorkspaceMember member = WorkspaceMember.builder()
                                .workspaceId(inv.getWorkspaceId())
                                .userId(savedUser.getId())
                                .role(inv.getRole())
                                .build();
                        memberRepository.save(member);
                    }
                    inv.setUseCount((inv.getUseCount() != null ? inv.getUseCount() : 0) + 1);
                    inv.setReceiverId(savedUser.getId());
                    if (inv.getType() == InvitationType.EMAIL
                            || (inv.getMaxUses() != null && inv.getUseCount() >= inv.getMaxUses())) {
                        inv.setStatus(InvitationStatus.ACCEPTED);
                    }
                    invitationRepository.save(inv);
                }
            }
        }

        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.getName(), request.getPassword()));
        SecurityContextHolder.getContext().setAuthentication(authentication);

        String jwt = com.taskcenter.config.DataSeeder.LEGACY_DEMO_PASSWORD.equals(request.getPassword())
                ? tokenProvider.generateTokenFromUser(savedUser) : tokenProvider.generateToken(authentication);
        String refreshToken = createRefreshToken(savedUser);

        return new AuthResponse(jwt, refreshToken, AuthResponse.UserDto.fromEntity(savedUser));
    }

    public AuthResponse login(LoginRequest request) {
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
        SecurityContextHolder.getContext().setAuthentication(authentication);


        User user = getUserByNameOrEmail(request.getName());
        String jwt = com.taskcenter.config.DataSeeder.LEGACY_DEMO_PASSWORD.equals(request.getPassword())
                ? tokenProvider.generateTokenFromUser((User) authentication.getPrincipal()) : tokenProvider.generateToken(authentication);
        String refreshToken = createRefreshToken(user);

        return new AuthResponse(jwt, refreshToken, AuthResponse.UserDto.fromEntity(user));
    }

    @Cacheable(value = "users", key = "#nameOrEmail")
    public User getUserByNameOrEmail(String nameOrEmail) {
        return userRepository.findByNameOrEmail(nameOrEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Foydalanuvchi topilmadi: " + nameOrEmail));
    }

    @Transactional
    public TokenRefreshResponse refresh(TokenRefreshRequest request) {
        String requestRefreshToken = request.getRefreshToken();

        RefreshToken token = refreshTokenRepository.findByToken(requestRefreshToken)
                .orElseThrow(() -> new ResourceNotFoundException("Refresh token bazada topilmadi"));

        if (Boolean.TRUE.equals(token.getRevoked())) {
            refreshTokenRepository.deleteByUserId(token.getUserId());
            throw new ForbiddenException(
                    "Xavfsizlik ogohlantirishi: Ushbu refresh token allaqachon ishlatilgan! " +
                    "Sessiya o'g'irlanishining oldini olish maqsadida barcha sessiyalar bekor qilindi. Qaytadan kiring.");
        }

        if (token.getExpiryDate().isBefore(LocalDateTime.now())) {
            refreshTokenRepository.delete(token);
            throw new ForbiddenException("Refresh token muddati tugagan. Iltimos, qaytadan tizimga kiring");
        }

        User user = userRepository.findById(token.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("Foydalanuvchi topilmadi"));
        if (!user.canAuthenticate() || token.getAuthEpoch() != user.getAuthEpoch()) {
            throw new ForbiddenException("Foydalanuvchi hisobi faol emas");
        }

        String newRefreshTokenStr = UUID.randomUUID().toString();
        token.setRevoked(true);
        token.setReplacedByToken(newRefreshTokenStr);
        refreshTokenRepository.save(token);

        RefreshToken newRefreshToken = RefreshToken.builder()
                .userId(user.getId())
                .authEpoch(user.getAuthEpoch())
                .token(newRefreshTokenStr)
                .expiryDate(LocalDateTime.now().plusDays(30))
                .revoked(false)
                .createdAt(LocalDateTime.now())
                .build();
        refreshTokenRepository.save(newRefreshToken);

        String newAccessToken = tokenProvider.generateTokenFromUser(user);
        return new TokenRefreshResponse(newAccessToken, newRefreshTokenStr);
    }

    @Transactional
    public void logout(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }
        refreshTokenRepository.findByToken(refreshToken.trim())
                .ifPresent(token -> {
                    token.setRevoked(true);
                    refreshTokenRepository.save(token);
                });
    }

    @Transactional
    public void logoutAll(String userId) {
        if (userId != null && !userId.isBlank()) {
            refreshTokenRepository.deleteByUserId(userId);
        }
    }

    @Transactional
    public void forgotPassword(ForgotPasswordRequest request) {
        String email = request.getEmail().trim().toLowerCase();
        Optional<User> userOpt = userRepository.findByEmail(email);
        if (userOpt.isEmpty()) {
            return;
        }
        User user = userOpt.get();
        String token = UUID.randomUUID().toString();
        PasswordResetToken resetToken = PasswordResetToken.builder()
                .user(user)
                .token(token)
                .expiryDate(LocalDateTime.now().plusMinutes(30))
                .used(false)
                .build();
        passwordResetTokenRepository.save(resetToken);
        emailService.sendPasswordResetEmail(user.getEmail(), token);
    }

    @Transactional
    @CacheEvict(value = "users", key = "#result != null ? #result.name : ''", allEntries = true)
    public void resetPassword(ResetPasswordRequest request) {
        PasswordResetToken resetToken = passwordResetTokenRepository.findByToken(request.getToken().trim())
                .orElseThrow(() -> new BadRequestException("Parolni tiklash tokeni yaroqsiz yoki topilmadi"));

        if (resetToken.isUsed()) {
            throw new BadRequestException("Ushbu token allaqachon ishlatilgan");
        }
        if (resetToken.isExpired()) {
            throw new BadRequestException("Ushbu tokenning amal qilish muddati tugagan. Iltimos, qaytadan so'rov yuboring");
        }

        User user = resetToken.getUser();
        user.setPassword(passwordEncoder.encode(request.getNewPassword().trim()));
        userRepository.save(user);

        resetToken.setUsed(true);
        passwordResetTokenRepository.save(resetToken);
    }
}
