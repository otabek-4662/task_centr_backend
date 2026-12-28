package com.taskcenter.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;

@Component
public class GmailChallengeCrypto {
    private final SecureRandom random = new SecureRandom();
    private final String configuredKey;

    public GmailChallengeCrypto(@Value("${app.auth.gmail.secret:${AUTH_GMAIL_SECRET:}}") String configuredKey) {
        this.configuredKey = configuredKey;
    }

    private byte[] key(String domain) throws GeneralSecurityException {
        byte[] root = Base64.getDecoder().decode(configuredKey);
        if (root.length != 32) throw new IllegalStateException("Gmail challenge key must be 32 bytes");
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(root, "HmacSHA256"));
        return mac.doFinal(domain.getBytes(StandardCharsets.UTF_8));
    }

    String newProof(GmailChallengeService.Method method) {
        if (method == GmailChallengeService.Method.CODE) {
            return String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
        }
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    byte[] hash(UUID id, String proof) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key("gmail-proof-v1"), "HmacSHA256"));
            return mac.doFinal((id + ":" + proof).getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("Gmail challenge cryptography unavailable");
        }
    }

    String encrypt(UUID id, String proof) {
        return encrypt(id, proof, "gmail-mail-v1");
    }

    String encryptTelegramAttempt(UUID id, String profile) {
        return encrypt(id, profile, "telegram-android-attempt-v1");
    }

    private String encrypt(UUID id, String proof, String domain) {
        try {
            byte[] nonce = new byte[12];
            random.nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key(domain), "AES"), new GCMParameterSpec(128, nonce));
            cipher.updateAAD(id.toString().getBytes(StandardCharsets.UTF_8));
            byte[] encrypted = cipher.doFinal(proof.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(nonce) + "." + Base64.getEncoder().encodeToString(encrypted);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("Gmail challenge encryption unavailable");
        }
    }

    String decrypt(UUID id, String payload) {
        return decrypt(id, payload, "gmail-mail-v1");
    }

    String decryptTelegramAttempt(UUID id, String payload) {
        return decrypt(id, payload, "telegram-android-attempt-v1");
    }

    private String decrypt(UUID id, String payload, String domain) {
        try {
            String[] parts = payload.split("\\.", -1);
            if (parts.length != 2) throw new IllegalArgumentException();
            byte[] nonce = Base64.getDecoder().decode(parts[0]);
            if (nonce.length != 12) throw new IllegalArgumentException();
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key(domain), "AES"), new GCMParameterSpec(128, nonce));
            cipher.updateAAD(id.toString().getBytes(StandardCharsets.UTF_8));
            return new String(cipher.doFinal(Base64.getDecoder().decode(parts[1])), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("Gmail challenge decryption unavailable");
        }
    }

    @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationStartedEvent.class)
    public void checkConfiguration(org.springframework.boot.context.event.ApplicationStartedEvent event) {
        var env = event.getApplicationContext().getEnvironment();
        if (!configuredKey.isBlank() || env.matchesProfiles("prod", "production")
                || env.getProperty("RENDER", Boolean.class, false)) {
            hash(UUID.randomUUID(), "startup");
        }
    }
}
