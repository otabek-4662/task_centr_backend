package com.taskcenter.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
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
@JsonInclude(JsonInclude.Include.NON_NULL)
public class TelegramLinkDto {
    @Schema(description = "Botga yuboriladigan 15 daqiqalik bir martalik ulash tokeni",
            example = "E4X92NPL", requiredMode = Schema.RequiredMode.REQUIRED)
    private String token;

    @Schema(description = "Telegram bot havolasi. Bot nomi sozlangan bo'lsa qaytadi.",
            example = "https://t.me/task_center_bot?start=E4X92NPL", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private String link;

    @Schema(description = "Ulash tokenining amal qilish muddati. ISO-8601 sana-vaqti siljishsiz yuboriladi, masalan, 2026-10-05T15:25:00.",
            example = "2026-10-05T15:25:00", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime expiresAt;
}
