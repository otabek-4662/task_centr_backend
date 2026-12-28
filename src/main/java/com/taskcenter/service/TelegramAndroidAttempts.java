package com.taskcenter.service;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.taskcenter.security.TelegramProfile;
import com.taskcenter.util.AppTime;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.springframework.http.HttpStatus.UNAUTHORIZED;

@Service
@RequiredArgsConstructor
public class TelegramAndroidAttempts {
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final GmailChallengeCrypto crypto;
    private final TelegramLoginService login;

    public enum Status { PENDING, VERIFIED, EXPIRED, CANCELED, CONSUMED, INVALID, FAILED }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Redemption(Status status, TelegramLoginService.TelegramLoginResult choice) {}

    private record Attempt(String challenge, Status status, String payload, LocalDateTime expiresAt) {}

    public UUID create(String challenge) {
        UUID attempt = UUID.randomUUID();
        db.update("INSERT INTO telegram_android_attempts (id, challenge, status, expires_at) VALUES (?, ?, 'PENDING', ?)",
                attempt, challenge, AppTime.nowUtc().plusMinutes(5));
        return attempt;
    }

    void bind(UUID attempt, String state) {
        if (db.update("""
                UPDATE telegram_android_attempts SET state_proof=?
                WHERE id=? AND state_proof IS NULL AND status='PENDING' AND expires_at>?
                """, TelegramOidc.pkce(state), attempt, AppTime.nowUtc()) != 1) {
            throw new ResponseStatusException(UNAUTHORIZED, "Android tasdiqlash havolasi yaroqsiz");
        }
    }

    boolean verify(UUID attempt, String state, TelegramProfile profile) {
        String payload;
        try {
            payload = crypto.encryptTelegramAttempt(attempt, json.writeValueAsString(profile));
        } catch (JsonProcessingException invalid) {
            throw new IllegalStateException("Telegram tasdig‘i saqlanmadi");
        }
        return db.update("""
                UPDATE telegram_android_attempts SET status='VERIFIED', payload=?, state_proof=NULL
                WHERE id=? AND state_proof=? AND status='PENDING' AND expires_at>?
                """, payload, attempt, TelegramOidc.pkce(state), AppTime.nowUtc()) == 1;
    }

    void fail(UUID attempt, String state) {
        db.update("""
                UPDATE telegram_android_attempts SET status='FAILED', state_proof=NULL
                WHERE id=? AND state_proof=? AND status='PENDING' AND expires_at>?
                """, attempt, TelegramOidc.pkce(state), AppTime.nowUtc());
    }

    public boolean browserVerified(UUID id) {
        return id != null && Boolean.TRUE.equals(db.queryForObject("""
                SELECT COUNT(*) > 0 FROM telegram_android_attempts
                WHERE id=? AND status IN ('VERIFIED', 'CONSUMED') AND expires_at>?
                """, Boolean.class, id, AppTime.nowUtc()));
    }

    @Transactional
    public Redemption redeem(UUID id, String verifier) {
        Attempt row = lockWithProof(id, verifier);
        Status status = status(row);
        if (status != Status.VERIFIED) return new Redemption(status, null);
        TelegramProfile profile;
        try {
            profile = json.readValue(crypto.decryptTelegramAttempt(id, row.payload()), TelegramProfile.class);
        } catch (JsonProcessingException invalid) {
            throw new IllegalStateException("Telegram tasdig‘i o‘qilmadi");
        }
        // Creation of the account-choice flow and consumption commit together.
        // A retry after success observes CONSUMED and can start fresh without minting another choice.
        transition(id, Status.CONSUMED);
        return new Redemption(Status.VERIFIED, login.browser(profile));
    }

    @Transactional
    public Status cancel(UUID id, String verifier) {
        Status status = status(lockWithProof(id, verifier));
        if (status != Status.PENDING && status != Status.VERIFIED) return status;
        transition(id, Status.CANCELED);
        return Status.CANCELED;
    }

    private void transition(UUID id, Status status) {
        db.update("UPDATE telegram_android_attempts SET status=?, payload=NULL, state_proof=NULL WHERE id=?",
                status.name(), id);
    }

    private Attempt lockWithProof(UUID id, String verifier) {
        String proof = TelegramOidc.pkce(verifier);
        var rows = db.query("""
                SELECT challenge, status, payload, expires_at FROM telegram_android_attempts
                WHERE id=? AND challenge=? FOR UPDATE
                """, (rs, row) -> new Attempt(rs.getString("challenge"), Status.valueOf(rs.getString("status")),
                rs.getString("payload"), rs.getObject("expires_at", LocalDateTime.class)), id, proof);
        if (rows.isEmpty()) return null;
        Attempt attempt = rows.get(0);
        return MessageDigest.isEqual(proof.getBytes(StandardCharsets.US_ASCII),
                attempt.challenge().getBytes(StandardCharsets.US_ASCII)) ? attempt : null;
    }

    private static Status status(Attempt row) {
        if (row == null) return Status.INVALID;
        return row.expiresAt().isAfter(AppTime.nowUtc()) ? row.status() : Status.EXPIRED;
    }

    @Scheduled(cron = "${app.auth.cleanup-cron:0 * * * * *}")
    public void clearExpired() {
        // Drop the profile at expiry, retaining a short status-only tombstone for resumed clients.
        db.update("""
                UPDATE telegram_android_attempts SET status='FAILED', payload=NULL, state_proof=NULL
                WHERE payload IS NOT NULL AND expires_at<=?
                """, AppTime.nowUtc());
        db.update("DELETE FROM telegram_android_attempts WHERE expires_at<=?", AppTime.nowUtc().minusMinutes(5));
    }
}
