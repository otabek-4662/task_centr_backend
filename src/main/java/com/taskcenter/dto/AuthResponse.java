package com.taskcenter.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.taskcenter.model.User;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class AuthResponse {
    @Schema(description = "data.token maydonidagi Bearer access JWT. JWT_EXPIRATION sozlamasining standart muddati 7 kun.",
            example = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJuYW11bmEifQ.namuna", requiredMode = Schema.RequiredMode.REQUIRED)
    private String token;

    @Schema(description = "30 kunlik refresh token. POST /api/auth/refresh so'rov tanasida refreshToken sifatida yuboring. Har muvaffaqiyatli yangilashda yangi qiymat qaytadi.",
            example = "d9b2c8a1-4e7f-4f21-b321-123456789abc", requiredMode = Schema.RequiredMode.REQUIRED)
    private String refreshToken;

    @Schema(description = "Tizimga kirgan foydalanuvchining qisqa profili",
            example = "{\"id\":\"a1b2c3d4-e5f6-7890-abcd-ef1234567890\",\"name\":\"elshod\",\"fullName\":\"Elshod Karimov\",\"telegramLinked\":true}", requiredMode = Schema.RequiredMode.REQUIRED)
    private UserDto user;

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class UserDto {
        @Schema(description = "Foydalanuvchi identifikatori",
                example = "a1b2c3d4-e5f6-7890-abcd-ef1234567890", requiredMode = Schema.RequiredMode.REQUIRED)
        private String id;

        @Schema(description = "Foydalanuvchi login nomi", example = "elshod", requiredMode = Schema.RequiredMode.REQUIRED)
        private String name;

        @Schema(description = "Foydalanuvchining to'liq ismi. Ism belgilanmagan bo'lsa, login nomi qaytadi.",
                example = "Elshod Karimov", requiredMode = Schema.RequiredMode.REQUIRED)
        private String fullName;

        @Schema(description = "Telegram hisobi ulangan bo'lsa true", example = "true", requiredMode = Schema.RequiredMode.REQUIRED)
        private Boolean telegramLinked;

        public static UserDto fromEntity(User user) {
            return UserDto.builder()
                    .id(user.getId())
                    .name(user.getName())
                    .fullName(user.getFullName() != null ? user.getFullName() : user.getName())
                    .telegramLinked(user.getTelegramChatId() != null)
                    .build();
        }
    }
}
