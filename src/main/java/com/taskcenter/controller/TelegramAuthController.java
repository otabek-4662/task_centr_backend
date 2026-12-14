package com.taskcenter.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.taskcenter.dto.ApiResponse;
import com.taskcenter.dto.AuthResponse;
import com.taskcenter.security.TelegramProfile;
import com.taskcenter.service.TelegramLoginService;
import com.taskcenter.security.TelegramInitDataValidator;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Telegram Auth", description = "Telegram Mini App orqali tizimga kirish va ishchi maydon taklifini bog'lash")
@RestController
public class TelegramAuthController {

    private final TelegramInitDataValidator validator;
    private final ObjectMapper mapper;
    private final TelegramLoginService login;
    private final com.taskcenter.service.WorkspaceInvitationService workspaceInvitationService;

    public TelegramAuthController(TelegramInitDataValidator validator, ObjectMapper mapper, TelegramLoginService login,
                                  com.taskcenter.service.WorkspaceInvitationService workspaceInvitationService) {
        this.validator = validator;
        this.mapper = mapper;
        this.login = login;
        this.workspaceInvitationService = workspaceInvitationService;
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
                    + "so'rovlarda Authorization: Bearer <JWT> sarlavhasida ishlatiladi. Tasdiqlangan qurilmadagi faol sessiya va o‘chirilgan 2FA bilan "
                    + "Mini App so'rovlarini X-Telegram-Init-Data: <initData> yoki Authorization: tma <initData> "
                    + "sarlavhasi orqali ham autentifikatsiyalash mumkin. Yangi foydalanuvchi hisobini yaratish "
                    + "ro'yxatdan o'tish yoqilganida amalga oshadi.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
            description = "Kirish muvaffaqiyatli", content = @Content(mediaType = "application/json",
                    schema = @Schema(ref = "#/components/schemas/ApiResponseAuthResponse")))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503",
            description = "Telegram funksiyasi o‘chirilgan yoki yangi hisob uchun ro‘yxatdan o‘tish yopilgan",
            content = @Content(mediaType = "application/json", schema = @Schema(ref = "#/components/schemas/ErrorResponse")))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
            description = "Bir nechta akkaunt mavjud. V2 API orqali akkauntni tanlang.")
    @SecurityRequirements
    @PostMapping("/api/auth/telegram")
    public ResponseEntity<ApiResponse<AuthResponse>> telegramLogin(@Valid @RequestBody TelegramAuthRequest req) {
        AuthResponse response = login.legacy(TelegramProfile.miniApp(validator, mapper, req.initData()));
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
        long telegramUserId = TelegramProfile.miniApp(validator, mapper, req.initData()).id();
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
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
            description = "Bir nechta akkaunt mavjud. V2 API orqali akkauntni tanlang.")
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
