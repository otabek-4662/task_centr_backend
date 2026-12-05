package com.taskcenter.dto;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(
        description = "Token yangilash so'rovi",
        example = "{\"refreshToken\": \"d9b2c8a1-4e7f-4f21-b321-123456789abc\"}"
)
public class TokenRefreshRequest {
    @Schema(description = "Oxirgi muvaffaqiyatli kirish yoki yangilash javobidagi data.refreshToken qiymati", example = "d9b2c8a1-4e7f-4f21-b321-123456789abc", requiredMode = Schema.RequiredMode.REQUIRED)
    private String refreshToken;
}
