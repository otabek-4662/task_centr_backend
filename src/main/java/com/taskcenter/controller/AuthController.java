package com.taskcenter.controller;

import com.taskcenter.dto.ApiResponse;
import com.taskcenter.dto.AuthResponse;
import com.taskcenter.dto.ForgotPasswordRequest;
import com.taskcenter.dto.LoginRequest;
import com.taskcenter.dto.RegisterRequest;
import com.taskcenter.dto.ResetPasswordRequest;
import com.taskcenter.dto.TokenRefreshRequest;
import com.taskcenter.dto.TokenRefreshResponse;
import com.taskcenter.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Auth", description = "Token olish — authsiz, tokensiz faqat shu 2 ta ishlaydi")
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @Operation(operationId = "registerUser", summary = "Ro‘yxatdan o‘tish", description = "name va password orqali hisob yaratadi. Olingan access token keyingi himoyalangan so‘rovlarda ishlatiladi.")
    @SecurityRequirements
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<ApiResponse<AuthResponse>> registerUser(@Valid @RequestBody RegisterRequest request) {
        AuthResponse response = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Muvaffaqiyatli ro'yxatdan o'tdingiz", response));
    }

    @Operation(operationId = "loginUser", summary = "Tizimga kirish", description = "name va password tasdiqlanganda access va refresh tokenlarini qaytaradi.")
    @SecurityRequirements
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> authenticateUser(@Valid @RequestBody LoginRequest request) {
        AuthResponse response = authService.login(request);
        return ResponseEntity.ok(ApiResponse.success("Tizimga muvaffaqiyatli kirdingiz", response));
    }

    @Operation(operationId = "refreshToken", summary = "Refresh - yangi token beradi", description = "Muddati tugagan token o'rniga yangisini olish. Body: {refreshToken}")
    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<TokenRefreshResponse>> refreshUser(@Valid @RequestBody TokenRefreshRequest request) {
        TokenRefreshResponse response = authService.refresh(request);
        return ResponseEntity.ok(ApiResponse.success("Token muvaffaqiyatli yangilandi", response));
    }

    @Operation(operationId = "logoutUser", summary = "Logout - sessiyani yakunlash", description = "Refresh tokenni bekor qilish va sessiyani yopish. Body: {refreshToken}")
    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(@Valid @RequestBody TokenRefreshRequest request) {
        authService.logout(request.getRefreshToken());
        return ResponseEntity.ok(ApiResponse.success("Muvaffaqiyatli tizimdan chiqildi", null));
    }

    @Operation(operationId = "forgotPassword", summary = "Parolni tiklash so'rovi (Email orqali havola yuborish)", description = "Body: {email}. Brevo orqali emailingizga tiklash havolasi yuboriladi.")
    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<Void>> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        authService.forgotPassword(request);
        return ResponseEntity.ok(ApiResponse.success("Agar ushbu email ro'yxatdan o'tgan bo'lsa, quloqqa aytiladigan so'zni tiklash havolasi yuborildi", null));
    }

    @Operation(operationId = "resetPassword", summary = "Yangi parol o'rnatish", description = "Body: {token, newPassword}. Emailga kelgan token orqali yangi parol o'rnatiladi.")
    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request);
        return ResponseEntity.ok(ApiResponse.success("Quloqqa aytiladigan so'z muvaffaqiyatli yangilandi. Endi yangi so'z bilan tizimga kirishingiz mumkin", null));
    }
}
