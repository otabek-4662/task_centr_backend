package com.taskcenter.dto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
@Schema(description = "Yangi tokenlar javobi")
public class TokenRefreshResponse {
    @Schema(description = "data.accessToken maydonidagi yangi Bearer access JWT. JWT_EXPIRATION sozlamasining standart muddati 7 kun.",
            example = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJuYW11bmEifQ.namuna", requiredMode = Schema.RequiredMode.REQUIRED)
    private String accessToken;

    @Schema(description = "Har muvaffaqiyatli yangilashda beriladigan yangi 30 kunlik refresh token. Keyingi POST /api/auth/refresh so'rov tanasida shu qiymatni refreshToken sifatida yuboring.",
            example = "7e5f3688-88fe-4736-92c6-5901ab779edc", requiredMode = Schema.RequiredMode.REQUIRED)
    private String refreshToken;
}
