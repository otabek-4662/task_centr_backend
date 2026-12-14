package com.taskcenter.service;

import com.taskcenter.exception.ForbiddenException;
import com.taskcenter.exception.ResourceNotFoundException;
import com.taskcenter.model.PlatformAuditEntry;
import com.taskcenter.model.PlatformSetting;
import com.taskcenter.model.PlatformSetting.Key;
import com.taskcenter.model.User;
import com.taskcenter.repository.PlatformAuditRepository;
import com.taskcenter.repository.PlatformSettingRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import com.taskcenter.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class PlatformControlService {
    private final PlatformSettingRepository settings;
    private final PlatformAuditRepository audit;
    private final UserRepository users;
    private final AuthSessionService sessions;
    private final JdbcTemplate db;
    private final CacheInvalidationService caches;

    public record AuditEvent(Long id, String actorId, String action, String target, Instant createdAt) {}

    public boolean enabled(Key key) {
        return settings.findById(key).map(PlatformSetting::isEnabled).orElse(key != Key.MAINTENANCE);
    }

    public Map<Key, Boolean> settings() {
        Map<Key, Boolean> values = new EnumMap<>(Key.class);
        for (Key key : Key.values()) {
            values.put(key, key != Key.MAINTENANCE);
        }
        for (PlatformSetting setting : settings.findAll()) {
            values.put(setting.getName(), setting.isEnabled());
        }
        return values;
    }

    @Transactional
    public boolean setFlag(Key key, boolean enabled, User actor) {
        settings.save(new PlatformSetting(key, enabled));
        record(actor, enabled ? "FLAG_ENABLED" : "FLAG_DISABLED", key.name());
        return enabled;
    }

    @Transactional
    public boolean setBlocked(String id, boolean blocked, User actor) {
        if (blocked && id.equals(actor.getId())) {
            throw new ForbiddenException("O‘z hisobingizni bloklay olmaysiz");
        }
        User target = users.findForSecurityChange(id).orElseThrow(() -> new ResourceNotFoundException("Foydalanuvchi topilmadi"));
        if (target.isBlocked() != blocked) {
            long nextEpoch = target.getAuthEpoch() + (blocked ? 1 : 0);
            users.updateSecurityState(id, blocked, nextEpoch);
            target.setBlocked(blocked);
            target.setAuthEpoch(nextEpoch);
            if (blocked) {
                invalidateAccess(id);
            }
            caches.evictAccountAccessAfterCommit();
            record(actor, blocked ? "USER_BLOCKED" : "USER_ACTIVATED", id);
        }
        return blocked;
    }

    // The caller locks the account and advances auth_epoch in the same transaction.
    void invalidateAccess(String id) {
        db.update("DELETE FROM refresh_tokens WHERE user_id=?", id);
        db.update("DELETE FROM password_reset_tokens WHERE user_id=?", id);
        db.update("UPDATE users SET telegram_link_token=NULL, telegram_link_token_expires_at=NULL, calendar_token=NULL WHERE id=?", id);
        sessions.revokeAll(id);
    }

    @Transactional
    public void record(User actor, String action, String target) {
        audit.save(new PlatformAuditEntry(actor.getId(), action, target));
    }

    @Transactional(readOnly = true)
    public Page<AuditEvent> audit(Pageable pageable) {
        return audit.findAll(pageable).map(entry -> new AuditEvent(entry.getId(), entry.getActorId(),
                entry.getAction(), entry.getTarget(), entry.getCreatedAt()));
    }
}
