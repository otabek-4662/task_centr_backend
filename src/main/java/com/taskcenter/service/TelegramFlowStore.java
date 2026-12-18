package com.taskcenter.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.taskcenter.util.AppTime;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/** Only the browser or Mini App holds the random capability. Never store it alongside the ciphertext. */
@Service
@RequiredArgsConstructor
public class TelegramFlowStore {
    private final JdbcTemplate db;
    private final ObjectMapper json;

    private static byte[] digest(String input) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private String id(String token) {
        return HexFormat.of().formatHex(digest("lookup:" + token));
    }

    private GmailChallengeCrypto cipher(String token) {
        return new GmailChallengeCrypto(Base64.getEncoder().encodeToString(digest("telegram-flow:" + token)));
    }

    void save(String token, Object state) {
        try {
            String key = id(token);
            String encrypted = cipher(token).encrypt(UUID.nameUUIDFromBytes(digest(key)), json.writeValueAsString(state));
            db.update("INSERT INTO telegram_auth_flows(id,payload,expires_at) VALUES (?,?,?)",
                    key, encrypted, AppTime.nowUtc().plusMinutes(5));
        } catch (JsonProcessingException invalid) {
            throw new IllegalStateException("Telegram holati saqlanmadi");
        }
    }

    <T> T read(String token, Class<T> type) {
        String key = id(token);
        var values = db.queryForList("SELECT payload FROM telegram_auth_flows WHERE id=? AND expires_at>?",
                String.class, key, AppTime.nowUtc());
        if (values.isEmpty()) return null;
        try {
            String payload = cipher(token).decrypt(UUID.nameUUIDFromBytes(digest(key)), values.get(0));
            return json.readValue(payload, type);
        } catch (JsonProcessingException invalid) {
            return null;
        }
    }

    boolean remove(String token) {
        return db.update("DELETE FROM telegram_auth_flows WHERE id=? AND expires_at>?", id(token), AppTime.nowUtc()) == 1;
    }

    @Transactional
    public String consumeVerifier(String state) {
        String token = "oidc:" + state;
        String verifier = read(token, String.class);
        return verifier != null && remove(token) ? verifier : null;
    }

    @Scheduled(cron = "${app.auth.cleanup-cron:0 * * * * *}")
    public void clearExpired() {
        db.update("DELETE FROM telegram_auth_flows WHERE expires_at<=?", AppTime.nowUtc());
    }
}
