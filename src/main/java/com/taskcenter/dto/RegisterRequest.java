package com.taskcenter.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(
        description = "Ro'yxatdan o'tish so'rovi"
)
public class RegisterRequest {
    @Schema(description = "Foydalanuvchi logini (username)", example = "xusanboy", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "name bo'sh bo'lishi mumkin emas")
    private String name;

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, accessMode = Schema.AccessMode.WRITE_ONLY, format = "password")
    @NotBlank(message = "Quloqqa aytiladigan so'z bo'sh bo'lishi mumkin emas")
    @Size(min = 6, message = "Quloqqa aytiladigan so'z kamida 6 ta belgidan iborat bo'lishi kerak")
    private String password;

    @Schema(description = "Taklif havolasi orqali ro'yxatdan o'tganda yuboriladigan taklif tokeni",
            example = "namuna-taklif-tokeni", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private String inviteToken;
}
