package com.taskcenter.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import com.taskcenter.security.NewPasswordPolicy;
import lombok.Data;

@Data
@Schema(
        description = "Yangi parol o'rnatish so'rovi"
)
public class ResetPasswordRequest {

    @Schema(description = "Emailga yuborilgan tiklash tokeni", requiredMode = Schema.RequiredMode.REQUIRED,
            accessMode = Schema.AccessMode.WRITE_ONLY, format = "password")
    @NotBlank(message = "Token kiritilishi shart")
    private String token;

    @Schema(description = NewPasswordPolicy.MESSAGE, requiredMode = Schema.RequiredMode.REQUIRED,
            accessMode = Schema.AccessMode.WRITE_ONLY, format = "password")
    @NotBlank(message = "Yangi quloqqa aytiladigan so'z kiritilishi shart")
    @Size(min = 8, max = 100, message = NewPasswordPolicy.MESSAGE)
    private String newPassword;
}
