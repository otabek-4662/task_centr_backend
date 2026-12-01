package com.taskcenter.controller;

import com.taskcenter.service.TelegramBotService;
import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.telegram.telegrambots.meta.api.objects.Update;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Slf4j
@Hidden
@Tag(name = "Telegram Webhook", description = "Telegram Bot webhook so'rovlarini qabul qilish")
@RestController
@RequestMapping("/api/webhooks/telegram")
@ConditionalOnBean(TelegramBotService.class)
public class TelegramWebhookController {

    private final TelegramBotService telegramBotService;
    private final byte[] expectedSecret;
    private final org.springframework.core.task.TaskExecutor taskExecutor;

    public TelegramWebhookController(
            TelegramBotService telegramBotService,
            @Value("${telegram.bot.webhook-secret:}") String expectedSecret) {
        this(telegramBotService, expectedSecret, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public TelegramWebhookController(
            TelegramBotService telegramBotService,
            @Value("${telegram.bot.webhook-secret:}") String expectedSecret,
            org.springframework.core.task.TaskExecutor taskExecutor) {
        this.telegramBotService = telegramBotService;
        String normalizedSecret = expectedSecret == null ? "" : expectedSecret.trim();
        this.expectedSecret = normalizedSecret.isBlank() ? null : normalizedSecret.getBytes(StandardCharsets.UTF_8);
        this.taskExecutor = taskExecutor;
    }

    @Operation(
            operationId = "handleTelegramWebhookUpdate",
            summary = "Telegram Update qabul qilish",
            description = "Telegram Bot API dan kelgan webhook updates ni qayta ishlash"
    )
    @PostMapping
    public ResponseEntity<Void> handleTelegramUpdate(
            @RequestHeader(value = "X-Telegram-Bot-Api-Secret-Token", required = false) String secretToken,
            @RequestBody Update update) {

        if (expectedSecret == null || secretToken == null
                || !MessageDigest.isEqual(expectedSecret, secretToken.getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        if (update != null) {
            if (taskExecutor != null) {
                taskExecutor.execute(() -> {
                    try {
                        telegramBotService.onUpdateReceived(update);
                    } catch (Exception e) {
                        log.error("Telegram Webhook async update qayta ishlashda xatolik: {}", e.getMessage(), e);
                    }
                });
            } else {
                try {
                    telegramBotService.onUpdateReceived(update);
                } catch (Exception e) {
                    log.error("Telegram Webhook update qayta ishlashda xatolik: {}", e.getMessage(), e);
                }
            }
        }

        return ResponseEntity.ok().build();
    }
}
