package com.taskcenter.controller;

import com.taskcenter.controller.RegistrationVerificationController.GmailProof;
import com.taskcenter.controller.RegistrationVerificationController.GmailRequest;
import com.taskcenter.dto.ApiResponse;
import com.taskcenter.model.User;
import com.taskcenter.security.NewPasswordPolicy;
import com.taskcenter.service.AuthService;
import com.taskcenter.service.GmailAccountService;
import com.taskcenter.service.GmailAccountService.GmailChoices;
import com.taskcenter.service.GmailChallengeService.*;
import com.taskcenter.service.LoginVerificationService;
import com.taskcenter.service.RegistrationVerificationService.Challenge;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@Tag(name = "Auth")
@RestController
@RequestMapping("/api/v2/auth")
@RequiredArgsConstructor
public class GmailAccountController {
    private final GmailAccountService gmail;

    public record GmailSelection(@NotBlank @Size(max = 255) String userId,
                                 @NotBlank @Size(min = 43, max = 43) String selectionToken) {}
    public record GmailReset(@NotBlank @Size(max = 255) String userId,
                             @NotBlank @Size(min = 43, max = 43) String selectionToken,
                             @Schema(format = "password", description = NewPasswordPolicy.MESSAGE)
                             @NotBlank @Size(min = 8, max = 100) String newPassword) {}
    public record GmailChange(UUID flowId, @NotBlank @Size(max = 255) String gmail, @NotNull Method method,
                              @Schema(format = "password") @NotBlank @Size(max = 255) String currentPassword) {}
    public record PasswordSetup(UUID flowId, @NotNull LoginVerificationService.Channel channel, @NotNull Method method) {}
    public record PasswordSetupProof(@NotBlank @Size(max = 128) String proof,
                                    @Schema(format = "password", description = NewPasswordPolicy.MESSAGE)
                                    @NotBlank @Size(min = 8, max = 100) String newPassword) {}

    private static final String START = "CODE yoki LINK tanlang. Brauzer cookie fayllarini saqlang. "
            + "Qayta yuborish uchun avvalgi flowId kerak.";
    private static final String SELECT = "Shu brauzerda 5 daqiqa ichida bitta akkauntning userId va selectionToken "
            + "qiymatlarini /complete ga yuboring.";

    @SecurityRequirements
    @Operation(summary = "Gmail bilan kirishni boshlash", description = START)
    @PostMapping("/gmail/login")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ApiResponse<Challenge> startGmailLogin(@Valid @RequestBody GmailRequest request) {
        return ApiResponse.success("ok", gmail.start(request.flowId(), request.gmail(), request.method(), Purpose.LOGIN));
    }

    @SecurityRequirements
    @Operation(summary = "Kirish uchun Gmailni tasdiqlash va akkauntlarni olish", description = SELECT)
    @PostMapping("/gmail/login/{flowId}/verify")
    public ApiResponse<GmailChoices> verifyGmailLogin(@PathVariable UUID flowId, @Valid @RequestBody GmailProof request) {
        return choices(gmail.verify(flowId, Purpose.LOGIN, request.proof()));
    }

    @SecurityRequirements
    @Operation(summary = "Akkauntni tanlash va sessiya yoki VERIFY_DEVICE qadamini olish")
    @PostMapping("/gmail/login/{flowId}/complete")
    public ApiResponse<AuthService.LoginResult> completeGmailLogin(@PathVariable UUID flowId,
            @Valid @RequestBody GmailSelection request) {
        return ApiResponse.success("ok", gmail.login(flowId, request.userId(), request.selectionToken()));
    }

    @SecurityRequirements
    @Operation(summary = "Gmail orqali parolni tiklashni boshlash", description = START)
    @PostMapping("/gmail/reset")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ApiResponse<Challenge> startGmailReset(@Valid @RequestBody GmailRequest request) {
        return ApiResponse.success("ok", gmail.start(request.flowId(), request.gmail(), request.method(), Purpose.RESET_PASSWORD));
    }

    @SecurityRequirements
    @Operation(summary = "Parolni tiklash uchun Gmailni tasdiqlash va akkauntlarni olish", description = SELECT)
    @PostMapping("/gmail/reset/{flowId}/verify")
    public ApiResponse<GmailChoices> verifyGmailReset(@PathVariable UUID flowId, @Valid @RequestBody GmailProof request) {
        return choices(gmail.verify(flowId, Purpose.RESET_PASSWORD, request.proof()));
    }

    @SecurityRequirements
    @Operation(summary = "Faqat tanlangan akkaunt parolini tiklash va uning sessiyalarini tugatish")
    @PostMapping("/gmail/reset/{flowId}/complete")
    public ApiResponse<Void> completeGmailReset(@PathVariable UUID flowId, @Valid @RequestBody GmailReset request) {
        gmail.reset(flowId, request.userId(), request.selectionToken(), request.newPassword());
        return ApiResponse.success("ok", null);
    }

    @Operation(summary = "Joriy parolni tekshirish va yangi Gmailga tasdiq yuborish", description = START)
    @PostMapping("/gmail/change")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ApiResponse<Challenge> startGmailChange(@AuthenticationPrincipal User user,
            @Valid @RequestBody GmailChange request) {
        return ApiResponse.success("ok", gmail.startChange(user, request.flowId(), request.currentPassword(),
                request.gmail(), request.method()));
    }

    @Operation(summary = "Yangi Gmailni tasdiqlash va akkaunt sessiyalarini tugatish")
    @PostMapping("/gmail/change/{flowId}/verify")
    public ApiResponse<Void> verifyGmailChange(@AuthenticationPrincipal User user, @PathVariable UUID flowId,
            @Valid @RequestBody GmailProof request) {
        requireVerified(gmail.change(user, flowId, request.proof()));
        return ApiResponse.success("ok", null);
    }

    @Operation(summary = "Parolsiz akkauntning bog‘langan Gmail yoki Telegram kanaliga tasdiq yuborish",
            description = "Telegram uchun faqat CODE. " + START)
    @PostMapping("/password/setup")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ApiResponse<Challenge> startPasswordSetup(@AuthenticationPrincipal User user,
            @Valid @RequestBody PasswordSetup request) {
        return ApiResponse.success("ok", gmail.startSetup(user, request.flowId(), request.channel(), request.method()));
    }

    @Operation(summary = "Bog‘langan kanalni tasdiqlab dastlabki parolni o‘rnatish")
    @PostMapping("/password/setup/{flowId}/verify")
    public ApiResponse<Void> verifyPasswordSetup(@AuthenticationPrincipal User user, @PathVariable UUID flowId,
            @Valid @RequestBody PasswordSetupProof request) {
        requireVerified(gmail.setup(user, flowId, request.proof(), request.newPassword()));
        return ApiResponse.success("ok", null);
    }

    private static ApiResponse<GmailChoices> choices(GmailAccountService.Verification result) {
        requireVerified(result.status());
        return ApiResponse.success("ok", result.choices());
    }

    private static void requireVerified(Status status) {
        if (status != Status.VERIFIED) throw LoginVerificationService.failure(status);
    }
}
