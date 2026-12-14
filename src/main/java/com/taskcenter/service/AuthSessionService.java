package com.taskcenter.service;

import com.taskcenter.exception.ForbiddenException;
import com.taskcenter.exception.ResourceNotFoundException;
import com.taskcenter.model.AuthDevice;
import com.taskcenter.model.AuthSession;
import com.taskcenter.model.User;
import com.taskcenter.util.AppTime;
import com.taskcenter.util.InvitationTokenUtil;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthSessionService {
    public static final String CURRENT = AuthSessionService.class.getName() + ".current";
    private final JdbcTemplate db;
    private final EntityManager em;

    // Only enable when the reverse proxy overwrites the configured country header.
    @Value("${app.auth.trusted-country-header:}")
    private String countryHeader;

    public record SessionView(UUID id, String deviceName, String os, String browser,
                              String location, LocalDateTime lastActiveAt, boolean current) {}

    private static String cookie(User user) {
        return "__Host-device-" + InvitationTokenUtil.hashToken(user.getId()).substring(0, 16);
    }

    private UUID knownDevice(User user) {
        String hash = DeviceCookies.hash(cookie(user));
        if (hash == null) return null;
        return db.query("""
                SELECT id FROM auth_devices WHERE user_id=? AND secret_hash=? AND auth_epoch=? AND expires_at>?
                """, (rs,n) -> rs.getObject(1, UUID.class), user.getId(), hash, user.getAuthEpoch(), AppTime.nowUtc())
                .stream().findFirst().orElse(null);
    }

    public boolean requiresProof(User user) {
        return user.isAuthTwoFactorEnabled() || knownDevice(user) == null;
    }

    public UUID telegramSession(User user) {
        if (user.isAuthTwoFactorEnabled()) return null;
        UUID device = knownDevice(user);
        if (device == null) return null;
        return db.query("""
                SELECT id FROM auth_sessions WHERE user_id=? AND device_id=? AND auth_epoch=?
                AND revoked_at IS NULL AND expires_at>? ORDER BY last_active_at DESC LIMIT 1
                """, (rs,n) -> rs.getObject(1, UUID.class), user.getId(), device, user.getAuthEpoch(), AppTime.nowUtc())
                .stream().findFirst().orElse(null);
    }

    @Transactional
    public UUID open(User user) {
        LocalDateTime now = AppTime.nowUtc();
        UUID device = knownDevice(user);
        if (device == null) {
            device = UUID.randomUUID();
            em.persist(AuthDevice.builder().id(device).userId(user.getId()).authEpoch(user.getAuthEpoch())
                    .secretHash(DeviceCookies.issue(cookie(user), Duration.ofDays(90))).expiresAt(now.plusDays(90)).build());
        }
        String ua = DeviceCookies.header("User-Agent");
        String os = ua.contains("Android") ? "Android" : ua.contains("iPhone") || ua.contains("iPad") ? "iOS"
                : ua.contains("Windows") ? "Windows" : ua.contains("Macintosh") ? "macOS"
                : ua.contains("Linux") ? "Linux" : "Noma’lum";
        String browser = ua.contains("Edg/") ? "Edge" : ua.contains("Firefox/") ? "Firefox"
                : ua.contains("Chrome/") || ua.contains("CriOS/") ? "Chrome"
                : ua.contains("Safari/") ? "Safari" : "Noma’lum";
        String name = ua.contains("iPad") ? "iPad" : ua.contains("iPhone") ? "iPhone"
                : ua.contains("Mobile") ? "Telefon" : "Qurilma";
        String country = countryHeader.isBlank() ? "" : DeviceCookies.header(countryHeader);
        UUID id = UUID.randomUUID();
        em.persist(AuthSession.builder().id(id).deviceId(device).userId(user.getId()).authEpoch(user.getAuthEpoch())
                .deviceName(name + " · " + os).os(os).browser(browser)
                .location(country.matches("[A-Z]{2}") ? country : "Noma’lum")
                .lastActiveAt(now).expiresAt(now.plusDays(30)).build());
        em.flush();
        return id;
    }

    public boolean active(User user, UUID id, boolean touch) {
        if (id == null) return !user.isAuthLegacyRevoked() && !user.isAuthTwoFactorEnabled();
        LocalDateTime now = AppTime.nowUtc();
        var activity = db.query("""
                SELECT last_active_at FROM auth_sessions WHERE user_id=? AND id=? AND auth_epoch=?
                AND revoked_at IS NULL AND expires_at>?
                """, (rs,n) -> rs.getObject(1, LocalDateTime.class), user.getId(), id, user.getAuthEpoch(), now);
        if (activity.isEmpty()) return false;
        if (touch && activity.get(0).isBefore(now.minusMinutes(1))) {
            db.update("UPDATE auth_sessions SET last_active_at=? WHERE id=? AND revoked_at IS NULL AND last_active_at<?",
                    now, id, now.minusMinutes(1));
        }
        return true;
    }

    public void extend(User user, UUID id, LocalDateTime expiry) {
        LocalDateTime now = AppTime.nowUtc();
        if (id == null || db.update("""
                UPDATE auth_sessions SET expires_at=?, last_active_at=? WHERE user_id=? AND id=? AND auth_epoch=?
                AND revoked_at IS NULL AND expires_at>?
                """, expiry, now, user.getId(), id, user.getAuthEpoch(), now) != 1) {
            throw new ForbiddenException("Sessiya tugatilgan. Qayta kiring");
        }
    }

    public List<SessionView> list(User user, UUID current, int page, int size) {
        return db.query("""
                SELECT id,device_name,os,browser,location,last_active_at FROM auth_sessions
                WHERE user_id=? AND auth_epoch=? AND revoked_at IS NULL AND expires_at>?
                ORDER BY last_active_at DESC,id LIMIT ? OFFSET ?
                """, (rs,n) -> new SessionView(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3),
                rs.getString(4), rs.getString(5), rs.getObject(6, LocalDateTime.class), current.equals(rs.getObject(1))),
                user.getId(), user.getAuthEpoch(), AppTime.nowUtc(), size, (long) page * size);
    }

    public boolean isLive(String userId, UUID id) {
        return Boolean.TRUE.equals(db.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM auth_sessions WHERE user_id=? AND id=? AND revoked_at IS NULL AND expires_at>?)
                """, Boolean.class, userId, id, AppTime.nowUtc()));
    }

    int endIfActive(String userId, UUID id) {
        return db.update("UPDATE auth_sessions SET revoked_at=? WHERE user_id=? AND id=? AND revoked_at IS NULL",
                AppTime.nowUtc(), userId, id);
    }

    @Transactional
    public void revoke(String userId, UUID id) {
        if (endIfActive(userId, id) == 0) {
            throw new ResourceNotFoundException("Sessiya topilmadi");
        }
    }

    @Transactional
    public void revokeOthers(String userId, UUID keep) {
        db.update("UPDATE users SET auth_legacy_revoked=true WHERE id=?", userId);
        db.update("UPDATE auth_sessions SET revoked_at=? WHERE user_id=? AND id<>? AND revoked_at IS NULL",
                AppTime.nowUtc(), userId, keep);
    }

    @Transactional
    public void revokeAllAndForgetDevices(User user) {
        if (db.update("""
                UPDATE users SET auth_epoch=auth_epoch+1,auth_legacy_revoked=true
                WHERE id=? AND auth_epoch=? AND NOT blocked AND deleted_at IS NULL
                """, user.getId(), user.getAuthEpoch()) != 1) {
            throw new ForbiddenException("Akkaunt holati o‘zgargan. Qayta kiring");
        }
        endAll(user.getId());
    }

    @Transactional
    public void revokeAll(String userId) {
        db.update("UPDATE users SET auth_legacy_revoked=true WHERE id=?", userId);
        endAll(userId);
    }

    private void endAll(String userId) {
        db.update("UPDATE auth_sessions SET revoked_at=? WHERE user_id=? AND revoked_at IS NULL", AppTime.nowUtc(), userId);
    }
}
