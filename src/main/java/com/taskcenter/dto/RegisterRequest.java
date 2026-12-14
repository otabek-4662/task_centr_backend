package com.taskcenter.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import com.taskcenter.security.NewPasswordPolicy;
import lombok.Data;

@Data
@Schema(
        description = "Ro'yxatdan o'tish so'rovi"
)
public class RegisterRequest {
    @Schema(description = "Foydalanuvchi logini (username)", example = "xusanboy", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "name bo'sh bo'lishi mumkin emas")
    private String name;

    @Schema(description = NewPasswordPolicy.MESSAGE, requiredMode = Schema.RequiredMode.REQUIRED,
            accessMode = Schema.AccessMode.WRITE_ONLY, format = "password")
    @NotBlank(message = "Quloqqa aytiladigan so'z bo'sh bo'lishi mumkin emas")
    @Size(min = 8, message = NewPasswordPolicy.MESSAGE)
    private String password;

    @Schema(description = "Taklif havolasi orqali ro'yxatdan o'tganda yuboriladigan taklif tokeni",
            example = "namuna-taklif-tokeni", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private String inviteToken;
}
