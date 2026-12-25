package com.taskcenter.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatUserDto {

    @Schema(description = "Kontaktning foydalanuvchi identifikatori",
            example = "a1b2c3d4-e5f6-7890-abcd-ef1234567890", requiredMode = Schema.RequiredMode.REQUIRED)
    private String id;

    @Schema(description = "Foydalanuvchi login nomi", example = "elshod", requiredMode = Schema.RequiredMode.REQUIRED)
    private String name;

    @Schema(description = "Foydalanuvchining to'liq ismi. Ism belgilanmagan bo'lsa, login nomi qaytadi.",
            example = "Elshod Karimov", requiredMode = Schema.RequiredMode.REQUIRED)
    private String fullName;

    @Schema(description = "Eski moslik maydoni; boshqa foydalanuvchilarning emaili chatda qaytarilmaydi (null).", deprecated = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private String email;

    @Schema(description = "Foydalanuvchi hozir onlayn bo'lsa true", example = "true", requiredMode = Schema.RequiredMode.REQUIRED)
    @Builder.Default
    private boolean online = false;

    @Schema(description = "Oxirgi faollik vaqti. ISO-8601 sana-vaqti siljishsiz yuboriladi, masalan, 2026-10-05T15:25:00.",
            example = "2026-10-05T15:25:00", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private LocalDateTime lastSeenAt;
}
