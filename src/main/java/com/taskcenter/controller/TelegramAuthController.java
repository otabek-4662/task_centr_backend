package com.taskcenter.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.taskcenter.dto.ApiResponse;
import com.taskcenter.dto.AuthResponse;
import com.taskcenter.model.User;
import com.taskcenter.repository.UserRepository;
import com.taskcenter.security.JwtTokenProvider;
import com.taskcenter.security.TelegramInitDataValidator;
import com.taskcenter.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.taskcenter.service.TelegramMessageEvent;
import com.taskcenter.util.TelegramUtil;
import java.util.UUID;

import java.time.LocalDateTime;
import java.util.Map;

@Tag(name = "Telegram Auth", description = "Telegram Mini App orqali tizimga kirish va ishchi maydon taklifini bog'lash")
@RestController
public class TelegramAuthController {

    private final TelegramInitDataValidator validator;
    private final ObjectMapper mapper;
    private final UserRepository userRepository;
    private final JwtTokenProvider tokenProvider;
    private final AuthService authService;
    private final com.taskcenter.service.WorkspaceInvitationService workspaceInvitationService;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher eventPublisher;
    private final com.taskcenter.service.PlatformControlService controls;

    @org.springframework.beans.factory.annotation.Autowired
    public TelegramAuthController(TelegramInitDataValidator validator, ObjectMapper mapper, UserRepository userRepository,
                                  JwtTokenProvider tokenProvider, AuthService authService,
                                  com.taskcenter.service.WorkspaceInvitationService workspaceInvitationService,
                                  PasswordEncoder passwordEncoder, ApplicationEventPublisher eventPublisher,
                                  com.taskcenter.service.PlatformControlService controls) {
        this.validator = validator;
        this.mapper = mapper;
        this.userRepository = userRepository;
        this.tokenProvider = tokenProvider;
        this.authService = authService;
        this.workspaceInvitationService = workspaceInvitationService;
        this.passwordEncoder = passwordEncoder;
        this.eventPublisher = eventPublisher;
        this.controls = controls;
    }

    public TelegramAuthController(TelegramInitDataValidator validator,
                                  ObjectMapper mapper,
                                  UserRepository userRepository,
                                  JwtTokenProvider tokenProvider,
                                  AuthService authService,
                                  com.taskcenter.service.WorkspaceInvitationService workspaceInvitationService,
                                  PasswordEncoder passwordEncoder,
                                  ApplicationEventPublisher eventPublisher) {
        this(validator, mapper, userRepository, tokenProvider, authService, workspaceInvitationService,
                passwordEncoder, eventPublisher, null);
    }

    public TelegramAuthController(TelegramInitDataValidator validator,
                                  ObjectMapper mapper,
                                  UserRepository userRepository,
                                  JwtTokenProvider tokenProvider,
                                  AuthService authService,
                                  com.taskcenter.service.WorkspaceInvitationService workspaceInvitationService) {
        this(validator, mapper, userRepository, tokenProvider, authService, workspaceInvitationService, null, null);
    }

    public record TelegramAuthRequest(
            @Schema(description = "Telegram Mini App imzolagan window.Telegram.WebApp.initData satri",
                    example = "query_id=AAHd...&user=%7B%22id%22%3A123%7D&auth_date=1620000000&hash=...",
                    requiredMode = Schema.RequiredMode.REQUIRED)
            @NotBlank String initData) {}

    public record TelegramPendingInviteRequest(
            @Schema(description = "Telegram Mini App imzolagan window.Telegram.WebApp.initData satri",
                    example = "query_id=AAHd...&user=%7B%22id%22%3A123%7D&auth_date=1620000000&hash=...",
                    requiredMode = Schema.RequiredMode.REQUIRED)
            @NotBlank String initData,
            @Schema(description = "Taklif havolasidagi token. Asl qiymat yoki inv_ prefiksi bilan yuboriladi.",
                    example = "inv_namuna-taklif-tokeni", requiredMode = Schema.RequiredMode.REQUIRED)
            @NotBlank String inviteToken) {}

    public record TelegramPendingInviteResponse(
            @Schema(description = "Taklifni davom ettirish uchun Telegram bot havolasi",
                    example = "https://t.me/task_center_bot?start=inv_namuna-taklif-tokeni",
                    requiredMode = Schema.RequiredMode.REQUIRED)
            String botLink) {}

    @Operation(operationId = "loginWithTelegram", summary = "Telegram Mini App orqali tizimga kirish",
            description = "Imzolangan initData satrini so'rov tanasida yuboring. Javobdagi data.token himoyalangan "
                    + "so'rovlarda Authorization: Bearer <JWT> sarlavhasida ishlatiladi. Ulangan faol hisob bilan "
                    + "Mini App so'rovlarini X-Telegram-Init-Data: <initData> yoki Authorization: tma <initData> "
                    + "sarlavhasi orqali ham autentifikatsiyalash mumkin. Yangi foydalanuvchi hisobini yaratish "
                    + "ro'yxatdan o'tish yoqilganida amalga oshadi.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
            description = "Kirish muvaffaqiyatli", content = @Content(mediaType = "application/json",
                    schema = @Schema(ref = "#/components/schemas/ApiResponseAuthResponse")))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503",
            description = "Telegram funksiyasi o‘chirilgan yoki yangi hisob uchun ro‘yxatdan o‘tish yopilgan",
            content = @Content(mediaType = "application/json", schema = @Schema(ref = "#/components/schemas/ErrorResponse")))
    @SecurityRequirements
    @PostMapping("/api/auth/telegram")
    public ResponseEntity<ApiResponse<AuthResponse>> telegramLogin(@Valid @RequestBody TelegramAuthRequest req) throws Exception {
        Map<String, String> params = validator.validate(req.initData())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid or expired initData"));

        JsonNode user = mapper.readTree(params.get("user"));
        long telegramId = user.get("id").asLong();

        User u = userRepository.findByTelegramChatId(telegramId).orElse(null);
        if (u == null) {
            if (userRepository.existsDeletedTelegramAccount(telegramId)) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Foydalanuvchi hisobi faol emas");
            }
            if (controls != null && !controls.enabled(com.taskcenter.model.PlatformSetting.Key.REGISTRATION)) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Registratsiya vaqtincha o‘chirilgan");
            }
            String username = user.has("username") && !user.get("username").isNull()
                    ? user.get("username").asText().trim() : null;
            String firstName = user.has("first_name") && !user.get("first_name").isNull()
                    ? user.get("first_name").asText().trim() : "";
            String lastName = user.has("last_name") && !user.get("last_name").isNull()
                    ? user.get("last_name").asText().trim() : "";

            String candidateName = (username != null && !username.isBlank())
                    ? username.toLowerCase()
                    : "tg_" + telegramId;

            if (userRepository.existsByName(candidateName)) {
                candidateName = candidateName + "_" + (telegramId % 10000);
            }

            String fullName = (firstName + " " + lastName).trim();
            if (fullName.isBlank()) {
                fullName = (username != null ? username : candidateName);
            }

            String rawPass = UUID.randomUUID().toString();
            String encodedPass = passwordEncoder != null ? passwordEncoder.encode(rawPass) : rawPass;

            User newUser = User.builder()
                    .name(candidateName)
                    .fullName(fullName)
                    .email("tg_" + telegramId + "@taskcenter.local")
                    .password(encodedPass)
                    .telegramChatId(telegramId)
                    .role(User.Role.USER)
                    .lastSeenAt(LocalDateTime.now())
                    .build();
            User savedUser = userRepository.save(newUser);
            u = (savedUser != null) ? savedUser : newUser;

            if (workspaceInvitationService != null) {
                String pendingToken = workspaceInvitationService.getPendingChatInvite(telegramId);
                if (pendingToken != null) {
                    try {
                        workspaceInvitationService.acceptInvitation(pendingToken, u);
                        workspaceInvitationService.removePendingChatInvite(telegramId);
                    } catch (Exception ignored) {}
                }
            }

            if (eventPublisher != null) {
                String welcomeMsg = "🎉 Davraga xush kelibsiz, <b>" + TelegramUtil.escapeHtml(fullName) + "</b>!\n\n"
                        + "Telegram Mini App orqali hisobingiz muvaffaqiyatli yaratildi va botga ulandi ☕️\n"
                        + "Endi barcha vazifalaringizni shu yerdan va Mini App orqali qulay boshqara olasiz!";
                eventPublisher.publishEvent(new TelegramMessageEvent(telegramId, welcomeMsg));
            }
        }

        if (!u.canAuthenticate()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Foydalanuvchi hisobi faol emas");
        }

        u.setLastSeenAt(LocalDateTime.now());
        userRepository.save(u);

        String token = tokenProvider.generateTokenFromUser(u);
        String refreshToken = authService.createRefreshToken(u.getId());
        AuthResponse response = new AuthResponse(token, refreshToken, AuthResponse.UserDto.fromEntity(u));

        return ResponseEntity.ok(ApiResponse.success("Tizimga muvaffaqiyatli kirdingiz", response));
    }

    @Operation(operationId = "createPendingTelegramInvite_1", summary = "Telegram uchun taklifni vaqtincha saqlash",
            description = "So'rov tanasidagi imzolangan initData va taklif tokenini tekshiradi. Amaldagi taklifni "
                    + "Telegram foydalanuvchisi uchun 24 soatga saqlaydi va bot havolasini qaytaradi.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
            description = "Taklif saqlandi", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503",
            description = "Telegram funksiyasi vaqtincha o‘chirilgan",
            content = @Content(mediaType = "application/json", schema = @Schema(ref = "#/components/schemas/ErrorResponse")))
    @SecurityRequirements
    @PostMapping("/api/auth/telegram/pending-invite")
    public ResponseEntity<ApiResponse<TelegramPendingInviteResponse>> createPendingInvite(
            @Valid @RequestBody TelegramPendingInviteRequest req) throws Exception {
        Map<String, String> params = validator.validate(req.initData())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid or expired initData"));

        JsonNode userNode = mapper.readTree(params.get("user"));
        if (userNode == null || !userNode.has("id")) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid initData user");
        }
        long telegramUserId = userNode.get("id").asLong();

        String botLink = workspaceInvitationService.registerPendingTelegramChatInvite(telegramUserId, req.inviteToken());
        return ResponseEntity.ok(ApiResponse.success("ok", new TelegramPendingInviteResponse(botLink)));
    }

    @Deprecated
    @Operation(operationId = "loginWithTelegram_1", summary = "Eski yo'l orqali Telegram Mini App tizimiga kirish",
            description = "Bu yo'l o'rniga POST /api/auth/telegram ni ishlating.", deprecated = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
            description = "Kirish muvaffaqiyatli", content = @Content(mediaType = "application/json",
                    schema = @Schema(ref = "#/components/schemas/ApiResponseAuthResponse")))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503",
            description = "Telegram funksiyasi o‘chirilgan yoki yangi hisob uchun ro‘yxatdan o‘tish yopilgan",
            content = @Content(mediaType = "application/json", schema = @Schema(ref = "#/components/schemas/ErrorResponse")))
    @SecurityRequirements
    @PostMapping("/api/v1/auth/telegram")
    public ResponseEntity<ApiResponse<AuthResponse>> telegramLoginLegacy(
            @Valid @RequestBody TelegramAuthRequest req) throws Exception {
        return telegramLogin(req);
    }

    @Deprecated
    @Operation(operationId = "createPendingTelegramInvite", summary = "Eski yo'l orqali Telegram taklifini saqlash",
            description = "Bu yo'l o'rniga POST /api/auth/telegram/pending-invite ni ishlating.", deprecated = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
            description = "Taklif saqlandi", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503",
            description = "Telegram funksiyasi vaqtincha o‘chirilgan",
            content = @Content(mediaType = "application/json", schema = @Schema(ref = "#/components/schemas/ErrorResponse")))
    @SecurityRequirements
    @PostMapping("/api/v1/auth/telegram/pending-invite")
    public ResponseEntity<ApiResponse<TelegramPendingInviteResponse>> createPendingInviteLegacy(
            @Valid @RequestBody TelegramPendingInviteRequest req) throws Exception {
        return createPendingInvite(req);
    }
}
