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
import com.taskcenter.service.GmailAccountService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Auth", description = "Ro'yxatdan o'tish, tizimga kirish, sessiyalar va parolni tiklash")
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final GmailAccountService gmail;

    public AuthController(AuthService authService, GmailAccountService gmail) {
        this.authService = authService;
        this.gmail = gmail;
    }

    @Operation(operationId = "registerUser", summary = "Ro'yxatdan o'tish", description = "Hisob yaratadi hamda access JWT va refresh tokenni qaytaradi. Login nomi band bo'lsa, 409 qaytadi.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201",
            description = "Hisob yaratildi", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503",
            description = "Ro‘yxatdan o‘tish vaqtincha o‘chirilgan",
            content = @Content(mediaType = "application/json", schema = @Schema(ref = "#/components/schemas/ErrorResponse")))
    @SecurityRequirements
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<ApiResponse<AuthResponse>> registerUser(@Valid @RequestBody RegisterRequest request) {
        AuthResponse response = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Muvaffaqiyatli ro'yxatdan o'tdingiz", response));
    }

    @Operation(operationId = "loginUser", summary = "Tizimga kirish", description = "Tanish qurilmada 2FA o‘chiq bo‘lsa access JWT va refresh tokenni qaytaradi. Qo‘shimcha tasdiq zarur bo‘lsa 403 qaytadi. /api/v2/auth/login orqali davom eting.")
    @SecurityRequirements
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> authenticateUser(@Valid @RequestBody LoginRequest request) {
        AuthResponse response = authService.login(request);
        return ResponseEntity.ok(ApiResponse.success("Tizimga muvaffaqiyatli kirdingiz", response));
    }

    @Operation(operationId = "refreshToken", summary = "Kirish tokenini yangilash",
            description = "So'rov tanasida refreshToken yuboring. Muvaffaqiyatli javobda yangi accessToken va keyingi yangilash uchun yangi refreshToken keladi.")
    @SecurityRequirements
    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<TokenRefreshResponse>> refreshUser(@Valid @RequestBody TokenRefreshRequest request) {
        TokenRefreshResponse response = authService.refresh(request);
        return ResponseEntity.ok(ApiResponse.success("Token muvaffaqiyatli yangilandi", response));
    }

    @Operation(operationId = "logoutUser", summary = "Sessiyani yakunlash",
            description = "Refresh token bilan bog‘liq sessiyani tugatadi. Bearer access JWT talab qilinmaydi.")
    @SecurityRequirements
    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(@Valid @RequestBody TokenRefreshRequest request) {
        authService.logout(request.getRefreshToken());
        return ResponseEntity.ok(ApiResponse.success("Muvaffaqiyatli tizimdan chiqildi", null));
    }

    public record AndroidRefreshRequest(
            @NotBlank String refreshToken,
            @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}") String recoveryKey) {
        @Override public String toString() { return "AndroidRefreshRequest[redacted]"; }
    }

    @Operation(operationId = "refreshAndroidSession", summary = "Android sessiyasini tiklash",
            description = "Javob yetib kelmasa, aynan shu sessiya va tiklash kaliti bilan 15 daqiqa ichida takrorlanishi mumkin.")
    @SecurityRequirements
    @PostMapping("/android/refresh")
    public ResponseEntity<ApiResponse<TokenRefreshResponse>> refreshAndroid(@Valid @RequestBody AndroidRefreshRequest request) {
        var response = authService.refreshAndroid(request.refreshToken(), request.recoveryKey());
        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
                .body(ApiResponse.success("Token muvaffaqiyatli yangilandi", response));
    }

    @Operation(operationId = "logoutAndroidSession", summary = "Android sessiyasini va kutilayotgan yangilanishni yopish")
    @SecurityRequirements
    @PostMapping("/android/logout")
    public ResponseEntity<ApiResponse<Void>> logoutAndroid(@Valid @RequestBody AndroidRefreshRequest request) {
        authService.logoutAndroid(request.refreshToken(), request.recoveryKey());
        return ResponseEntity.ok(ApiResponse.success("Muvaffaqiyatli tizimdan chiqildi", null));
    }

    @Operation(operationId = "forgotPassword", summary = "Parolni tiklash havolasini so'rash",
            description = "Gmail tasdiqlash havolasi orqali /api/v2/auth/gmail/reset oqimini boshlaydi. Akkaunt tasdiqdan keyin tanlanadi.")
    @SecurityRequirements
    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<Void>> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        gmail.legacyReset(request.getEmail());
        return ResponseEntity.ok(ApiResponse.success("Agar ushbu email ro'yxatdan o'tgan bo'lsa, quloqqa aytiladigan so'zni tiklash havolasi yuborildi", null));
    }

    @Operation(operationId = "resetPassword", summary = "Yangi parol o'rnatish",
            description = "Faqat avval berilgan, muddati tugamagan eski tokenlar uchun. Yangi so‘rovlar /api/v2/auth/gmail/reset orqali yakunlanadi.")
    @SecurityRequirements
    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request);
        return ResponseEntity.ok(ApiResponse.success("Quloqqa aytiladigan so'z muvaffaqiyatli yangilandi. Endi yangi so'z bilan tizimga kirishingiz mumkin", null));
    }
}
