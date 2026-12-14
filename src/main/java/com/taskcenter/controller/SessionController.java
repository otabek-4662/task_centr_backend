package com.taskcenter.controller;

import com.taskcenter.dto.ApiResponse;
import com.taskcenter.dto.AuthResponse;
import com.taskcenter.exception.BadRequestException;
import com.taskcenter.exception.ForbiddenException;
import com.taskcenter.model.User;
import com.taskcenter.service.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@Tag(name = "Auth")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v2/auth")
public class SessionController {
    private final AuthService auth;
    private final LoginVerificationService verification;
    private final AuthSessionService sessions;

    public record Delivery(@NotNull LoginVerificationService.Channel channel,
                           @NotNull GmailChallengeService.Method method) {}
    public record LoginProof(@NotBlank @Size(max = 128) String proof) {}
    public record TwoFactorRequest(@NotNull Boolean enabled) {}

    @SecurityRequirements
    @Operation(summary = "Kirishni tasdiqlash uchun Gmail kodi, havola yoki Telegram kodini yuborish",
            description = "Login boshlangan brauzer cookie fayllarini saqlang. Qayta yuborishda shu flowId ishlatiladi.")
    @PostMapping("/login/{flowId}/send")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ApiResponse<RegistrationVerificationService.Challenge> send(@PathVariable UUID flowId,
            @Valid @RequestBody Delivery request) {
        return ApiResponse.success("ok", verification.send(flowId, request.channel(), request.method()));
    }

    @SecurityRequirements
    @Operation(summary = "Kirish boshlangan qurilmada kod yoki havolani bir marta tasdiqlash")
    @PostMapping("/login/{flowId}/verify")
    public ApiResponse<AuthResponse> verify(@PathVariable UUID flowId, @Valid @RequestBody LoginProof request) {
        var result = auth.verifyLogin(flowId, request.proof());
        if (result.session() == null) throw LoginVerificationService.failure(result.status());
        return ApiResponse.success("ok", result.session());
    }

    @Operation(summary = "Ikki bosqichli tasdiqlash holati va bog‘langan kanallar")
    @GetMapping("/2fa")
    public ApiResponse<LoginVerificationService.Settings> twoFactor(@AuthenticationPrincipal User user) {
        return ApiResponse.success("ok", verification.settings(user));
    }

    @Operation(summary = "Ikki bosqichli tasdiqlashni yoqish yoki o‘chirish")
    @PutMapping("/2fa")
    public ApiResponse<LoginVerificationService.Settings> configureTwoFactor(@AuthenticationPrincipal User user,
            HttpServletRequest http, @Valid @RequestBody TwoFactorRequest request) {
        current(http);
        return ApiResponse.success("ok", verification.configure(user, request.enabled()));
    }

    @Operation(summary = "Faol sessiyalar, joriy qurilma va oxirgi faollik (UTC)")
    @GetMapping("/sessions")
    public ApiResponse<List<AuthSessionService.SessionView>> sessions(@AuthenticationPrincipal User user,
            HttpServletRequest http, @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
        if (page < 0 || size < 1 || size > 100) throw new BadRequestException("Sahifa o‘lchami yaroqsiz");
        return ApiResponse.success("ok", sessions.list(user, current(http), page, size));
    }

    @Operation(summary = "Tanlangan sessiyani tugatish")
    @DeleteMapping("/sessions/{id}")
    public ApiResponse<Void> endSession(@AuthenticationPrincipal User user, HttpServletRequest http, @PathVariable UUID id) {
        current(http);
        sessions.revoke(user.getId(), id);
        return ApiResponse.success("ok", null);
    }

    @Operation(summary = "Joriy sessiyadan boshqa barcha sessiyalarni tugatish")
    @DeleteMapping("/sessions/others")
    public ApiResponse<Void> endOtherSessions(@AuthenticationPrincipal User user, HttpServletRequest http) {
        sessions.revokeOthers(user.getId(), current(http));
        return ApiResponse.success("ok", null);
    }

    private static UUID current(HttpServletRequest http) {
        if (http.getAttribute(AuthSessionService.CURRENT) instanceof UUID id) return id;
        throw new ForbiddenException("Qurilmalarni boshqarish uchun qayta kiring");
    }
}
