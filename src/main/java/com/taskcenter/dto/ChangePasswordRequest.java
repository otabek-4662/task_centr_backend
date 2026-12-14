package com.taskcenter.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import com.taskcenter.security.NewPasswordPolicy;
import lombok.Data;

@Data
@Schema(
        description = "Parolni o'zgartirish so'rovi"
)
public class ChangePasswordRequest {

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, accessMode = Schema.AccessMode.WRITE_ONLY, format = "password")
    @NotBlank(message = "Eski quloqqa aytiladigan so'z kiritilishi shart")
    private String oldPassword;

    @Schema(description = NewPasswordPolicy.MESSAGE, requiredMode = Schema.RequiredMode.REQUIRED,
            accessMode = Schema.AccessMode.WRITE_ONLY, format = "password")
    @NotBlank(message = "Yangi quloqqa aytiladigan so'z kiritilishi shart")
    @Size(min = 8, max = 100, message = NewPasswordPolicy.MESSAGE)
    private String newPassword;
}
