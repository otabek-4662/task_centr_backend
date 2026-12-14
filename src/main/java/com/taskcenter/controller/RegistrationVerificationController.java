package com.taskcenter.controller;

import com.taskcenter.dto.ApiResponse;
import com.taskcenter.dto.AuthResponse;
import com.taskcenter.dto.LoginRequest;
import com.taskcenter.dto.RegisterRequest;
import com.taskcenter.dto.TelegramLinkDto;
import com.taskcenter.dto.UserDto;
import com.taskcenter.service.AuthService;
import com.taskcenter.service.GmailChallengeService;
import com.taskcenter.service.RegistrationVerificationService;
import com.taskcenter.service.UserService;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@Tag(name = "Auth")
@RestController
@RequestMapping("/api/v2/auth")
@RequiredArgsConstructor
public class RegistrationVerificationController {
    private final AuthService auth;
    private final RegistrationVerificationService verification;
    private final UserService users;

    public record GmailRequest(UUID flowId, @NotBlank @Size(max = 255) String gmail,
                               @NotNull GmailChallengeService.Method method) {}
    public record GmailRegistration(@NotNull @Valid RegisterRequest account, @NotBlank @Size(max = 128) String proof) {}
    public record GmailProof(@NotBlank @Size(max = 128) String proof) {}

    @SecurityRequirements
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ApiResponse.success("ok", auth.register(request));
    }

    @SecurityRequirements
    @io.swagger.v3.oas.annotations.Operation(summary = "Parol bilan kirish va zarur tasdiqlash qadamini olish",
            description = "VERIFY_CHANNEL uchun verificationToken, VERIFY_DEVICE uchun flowId va channels qaytadi. "
                    + "Tasdiqlash tugaguncha sessiya berilmaydi. Brauzer cookie fayllarini saqlang.")
    @PostMapping("/login")
    public ApiResponse<AuthService.LoginResult> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.success("ok", auth.loginWithChannelStep(request));
    }

    @SecurityRequirements
    @PostMapping("/register/gmail")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ApiResponse<RegistrationVerificationService.Challenge> startGmailRegistration(
            @Valid @RequestBody GmailRequest request) {
        return ApiResponse.success("ok", verification.requestRegistration(request.flowId(), request.gmail(), request.method()));
    }

    @SecurityRequirements
    @PostMapping("/register/gmail/{flowId}/verify")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AuthResponse> verifyGmailRegistration(@PathVariable UUID flowId,
            @Valid @RequestBody GmailRegistration request) {
        var result = verification.completeRegistration(flowId, request.proof(), request.account());
        requireVerified(result);
        return ApiResponse.success("ok", result.session());
    }

    @PostMapping("/channel/gmail")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ApiResponse<RegistrationVerificationService.Challenge> startGmailLink(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @Valid @RequestBody GmailRequest request) {
        return ApiResponse.success("ok", verification.requestLink(auth.requireChannelLinkAccount(authorization),
                request.flowId(), request.gmail(), request.method()));
    }

    @PostMapping("/channel/gmail/{flowId}/verify")
    public ApiResponse<Void> verifyGmailLink(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable UUID flowId, @Valid @RequestBody GmailProof request) {
        requireVerified(verification.completeLink(auth.requireChannelLinkAccount(authorization), flowId, request.proof()));
        return ApiResponse.success("ok", null);
    }

    @PostMapping("/channel/telegram/bot")
    public ApiResponse<TelegramLinkDto> startTelegramBotLink(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        return ApiResponse.success("ok", users.createTelegramLink(auth.requireChannelLinkAccount(authorization)));
    }

    @PostMapping("/channel/telegram/mini-app")
    public ApiResponse<UserDto> linkTelegramMiniApp(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @Valid @RequestBody UserController.TelegramLinkRequest request) {
        return ApiResponse.success("ok", users.linkTelegramViaInitData(
                auth.requireChannelLinkAccount(authorization), request.initData()));
    }

    private static void requireVerified(RegistrationVerificationService.Verification result) {
        if (result.status() != GmailChallengeService.Status.VERIFIED) {
            throw RegistrationVerificationService.gmailFailure(result.status());
        }
    }
}
