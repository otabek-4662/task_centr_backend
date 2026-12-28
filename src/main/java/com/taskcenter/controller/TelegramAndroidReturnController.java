package com.taskcenter.controller;

import com.taskcenter.service.TelegramAndroidAttempts;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static com.taskcenter.controller.TelegramLoginController.ANDROID_RETURN;
import static com.taskcenter.controller.TelegramLoginController.RETURN_COOKIE;

@Hidden
@RestController
public class TelegramAndroidReturnController {
    private final TelegramAndroidAttempts attempts;
    private final String page;

    public TelegramAndroidReturnController(TelegramAndroidAttempts attempts) throws IOException {
        this.attempts = attempts;
        this.page = new ClassPathResource("templates/telegram-android-return.html")
                .getContentAsString(StandardCharsets.UTF_8);
    }

    @GetMapping(value = {ANDROID_RETURN, ANDROID_RETURN + "/return"}, produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> landing(@CookieValue(name = RETURN_COOKIE, required = false) UUID attempt) {
        boolean verified = attempts.browserVerified(attempt);
        String body = page.replace("{{MARK}}", verified ? "<span class=\"verified\" aria-hidden=\"true\">✓</span>" : "")
                .replace("{{TITLE}}", verified ? "Telegram tasdiqlandi" : "Telegram orqali kirish")
                .replace("{{DETAIL}}", verified ? "Kirishni ilovada yakunlang." : "Tasdiq holatini ilovada tekshiring.")
                .replace("{{APP_LINK}}", "<a href=\"" + ANDROID_RETURN + "\">Ilovaga qaytish</a>");
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(new MediaType("text", "html", StandardCharsets.UTF_8))
                .header("Referrer-Policy", "no-referrer")
                .header("Content-Security-Policy", "default-src 'none'; img-src 'self'; style-src 'unsafe-inline'; base-uri 'none'; frame-ancestors 'none'")
                .body(body);
    }
}
