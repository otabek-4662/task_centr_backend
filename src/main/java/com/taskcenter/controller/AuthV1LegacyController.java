package com.taskcenter.controller;

import com.taskcenter.dto.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Deprecated
@Tag(name = "Auth")
@RestController
@RequestMapping("/api/v1/auth")
public class AuthV1LegacyController {

    private final AuthController authController;

    public AuthV1LegacyController(AuthController authController) {
        this.authController = authController;
    }

    @Deprecated
    @Operation(operationId = "v1RegisterUser", summary = "Eski yo'l orqali ro'yxatdan o'tish",
            description = "Bu yo'l o'rniga POST /api/auth/register ni ishlating.", deprecated = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201",
            description = "Hisob yaratildi", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503",
            description = "Ro‘yxatdan o‘tish vaqtincha o‘chirilgan",
            content = @Content(mediaType = "application/json", schema = @Schema(ref = "#/components/schemas/ErrorResponse")))
    @SecurityRequirements
    @PostMapping("/register")
    public ResponseEntity<ApiResponse<AuthResponse>> registerUser(@Valid @RequestBody RegisterRequest request) {
        return authController.registerUser(request);
    }

    @Deprecated
    @Operation(operationId = "v1LoginUser", summary = "Eski yo'l orqali tizimga kirish",
            description = "Bu yo'l o'rniga POST /api/auth/login ni ishlating.", deprecated = true)
    @SecurityRequirements
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> authenticateUser(@Valid @RequestBody LoginRequest request) {
        return authController.authenticateUser(request);
    }

    @Deprecated
    @Operation(operationId = "v1RefreshToken", summary = "Eski yo'l orqali kirish tokenini yangilash",
            description = "Bu yo'l o'rniga POST /api/auth/refresh ni ishlating.", deprecated = true)
    @SecurityRequirements
    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<TokenRefreshResponse>> refreshUser(@Valid @RequestBody TokenRefreshRequest request) {
        return authController.refreshUser(request);
    }

    @Deprecated
    @Operation(operationId = "v1LogoutUser", summary = "Eski yo'l orqali sessiyani yakunlash",
            description = "Bu yo'l o'rniga POST /api/auth/logout ni ishlating.", deprecated = true)
    @SecurityRequirements
    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(@Valid @RequestBody TokenRefreshRequest request) {
        return authController.logout(request);
    }

    @Deprecated
    @Operation(operationId = "v1ForgotPassword", summary = "Eski yo'l orqali parolni tiklash havolasini so'rash",
            description = "Bu yo'l o'rniga POST /api/auth/forgot-password ni ishlating.", deprecated = true)
    @SecurityRequirements
    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<Void>> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        return authController.forgotPassword(request);
    }

    @Deprecated
    @Operation(operationId = "v1ResetPassword", summary = "Eski yo'l orqali yangi parol o'rnatish",
            description = "Bu yo'l o'rniga POST /api/auth/reset-password ni ishlating.", deprecated = true)
    @SecurityRequirements
    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        return authController.resetPassword(request);
    }
}
