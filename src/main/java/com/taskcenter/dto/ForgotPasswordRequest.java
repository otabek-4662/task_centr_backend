package com.taskcenter.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(
        description = "Parolni tiklash so'rovi",
        example = "{\"email\": \"elshod@example.com\"}"
)
public class ForgotPasswordRequest {

    @Schema(description = "Ro'yxatdan o'tgan email manzil", example = "elshod@example.com", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "Email kiritilishi shart")
    @Email(message = "Email manzili noto'g'ri formatda")
    private String email;
}
