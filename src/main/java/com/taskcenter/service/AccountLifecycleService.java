package com.taskcenter.service;

import com.taskcenter.exception.ConflictException;
import com.taskcenter.exception.ForbiddenException;
import com.taskcenter.exception.ResourceNotFoundException;
import com.taskcenter.model.PlatformAuditEntry;
import com.taskcenter.model.User;
import com.taskcenter.repository.PlatformAuditRepository;
import com.taskcenter.util.AppTime;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AccountLifecycleService {
    static final int GRACE_DAYS = 7;
    private final JdbcTemplate db;
    private final PlatformControlService controls;
    private final PlatformAuditRepository audit;
    private final CacheInvalidationService caches;

    @Value("${SUPER_ADMIN_USER_ID:}")
    private String superAdminId;

    private record Account(String id, boolean blocked) {}

    @Transactional
    public void delete(String id, Map<String, String> owners, User actor) {
        if (actor.getId().equals(id)) throw new ForbiddenException("O‘z hisobingizni o‘chira olmaysiz");
        var ids = new HashSet<>(owners.values());
        ids.add(id);
        var locked = new NamedParameterJdbcTemplate(db).query("""
                SELECT id, blocked FROM users WHERE id IN (:ids) AND deleted_at IS NULL ORDER BY id FOR UPDATE
                """, Map.of("ids", ids), (rs,n) -> new Account(rs.getString(1), rs.getBoolean(2)));
        if (locked.stream().noneMatch(u -> id.equals(u.id()))) throw missing();
        if (owners.containsValue(id) || locked.size() != ids.size()
                || locked.stream().anyMatch(u -> u.blocked() && !id.equals(u.id()))) {
            throw new ConflictException("OWNER_UNAVAILABLE", "Har bir yangi ega boshqa faol akkaunt bo‘lishi kerak");
        }
        if(ownsChatGroup(id)) throw new ConflictException("CHAT_GROUP_OWNER_REQUIRED","Guruh egaligini avval boshqa faol a’zoga o‘tkazing");
        var workspaces = lockWorkspaces(id);
        if (!owners.keySet().equals(new HashSet<>(workspaces))) {
            throw new ConflictException("WORKSPACE_OWNERS_REQUIRED", "Har bir faol ish maydoni uchun yangi egani ko‘rsating");
        }
        for (String workspace : workspaces) {
            db.update("UPDATE workspaces SET owner_id=?, restore_owner_id=?, version=version+1 WHERE id=?",
                    owners.get(workspace), id, workspace);
            controls.record(actor, "WORKSPACE_OWNER_TRANSFERRED", workspace);
        }
        db.update("UPDATE users SET deleted_at=?, auth_epoch=auth_epoch+1 WHERE id=?", now(), id);
        controls.invalidateAccess(id);
        controls.record(actor, "USER_DELETED", id);
        caches.evictAccountAccessAfterCommit();
    }

    private boolean ownsChatGroup(String id) {
        return Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS (SELECT 1 FROM chat_groups WHERE owner_id=?)",Boolean.class,id));
    }

    private List<String> lockWorkspaces(String id) {
        return db.queryForList("""
                SELECT id FROM workspaces WHERE owner_id=? AND deleted_at IS NULL ORDER BY id FOR UPDATE
                """, String.class, id);
    }

    private static LocalDateTime now() {
        return AppTime.nowUtc().truncatedTo(ChronoUnit.MICROS);
    }

    private static ResourceNotFoundException missing() {
        return new ResourceNotFoundException("Akkaunt topilmadi");
    }

    // Check the clock only after acquiring the same lock for restore and finalization.
    private LocalDateTime lockDeleted(String id) {
        return db.query("""
                SELECT deleted_at FROM users WHERE id=? AND deleted_at IS NOT NULL AND finalized_at IS NULL FOR UPDATE
                """, (rs,n) -> rs.getObject(1, LocalDateTime.class), id).stream().findFirst().orElse(null);
    }

    @Transactional
    public void restore(String id, User actor) {
        LocalDateTime deleted = lockDeleted(id);
        if (deleted == null) throw missing();
        if (!now().isBefore(deleted.plusDays(GRACE_DAYS))) {
            throw new ConflictException("RESTORE_EXPIRED", "Akkauntni tiklash muddati tugagan");
        }
        // Historical soft deletes may still have credentials from before V72.
        db.update("UPDATE users SET deleted_at=NULL, auth_epoch=auth_epoch+1 WHERE id=?", id);
        controls.invalidateAccess(id);
        db.update("""
                UPDATE workspaces SET owner_id=?, restore_owner_id=NULL, version=version+1
                WHERE restore_owner_id=? AND deleted_at IS NULL
                """, id, id);
        db.update("UPDATE workspaces SET restore_owner_id=NULL WHERE restore_owner_id=?", id);
        controls.record(actor, "USER_RESTORED", id);
        caches.evictAccountAccessAfterCommit();
    }

    @Transactional
    public boolean finalizeExpired(String id) {
        LocalDateTime deleted = lockDeleted(id);
        LocalDateTime timestamp = now();
        if (deleted == null || timestamp.isBefore(deleted.plusDays(GRACE_DAYS))) return false;
        if(ownsChatGroup(id)) throw new ConflictException("CHAT_GROUP_OWNER_REQUIRED","Guruh egaligini tiklash yoki faol a’zoga o‘tkazish kerak");
        var legacy = lockWorkspaces(id);
        if (!legacy.isEmpty()) {
            if (superAdminId.isBlank() || db.queryForList("""
                    SELECT id FROM users WHERE id=? AND NOT blocked AND deleted_at IS NULL FOR UPDATE
                    """, String.class, superAdminId).isEmpty()) {
                throw new ConflictException("SUPER_ADMIN_REQUIRED", "Faol SUPER_ADMIN kerak");
            }
            for (String workspace : legacy) {
                db.update("UPDATE workspaces SET owner_id=?, version=version+1 WHERE id=?", superAdminId, workspace);
                audit.save(new PlatformAuditEntry("SYSTEM", "LEGACY_OWNER_TRANSFERRED", workspace));
            }
        }
        db.update("UPDATE workspaces SET restore_owner_id=NULL WHERE restore_owner_id=?", id);
        clearPrivateData(id);
        releaseIdentities(id, timestamp);
        // Preserve the FK target for comments, files, chat, worklogs and audit history.
        String alias = "deleted_" + UUID.randomUUID();
        db.update("""
                UPDATE users SET finalized_at=?, blocked=true, auth_legacy_revoked=true, auth_epoch=auth_epoch+1,
                    name=?, full_name='O‘chirilgan foydalanuvchi', email=?, password=NULL, role='USER',
                    account_number=NULL, auth_trial_expires_at=NULL, auth_channel_required=true,
                    auth_credentials_configured=false, auth_two_factor_enabled=false,
                    telegram_chat_id=NULL, telegram_link_token=NULL, telegram_link_token_expires_at=NULL,
                    telegram_quiet_start=NULL, telegram_quiet_end=NULL, telegram_daily_digest=false,
                    telegram_notify_assigned=false, telegram_notify_comments=false, telegram_notify_deadlines=false,
                    telegram_notify_moves=false, telegram_notify_invites=false, calendar_token=NULL,
                    last_seen_at=NULL, created_by=NULL, updated_by=NULL
                WHERE id=?
                """, timestamp, alias, alias + "@taskcenter.local", id);
        audit.save(new PlatformAuditEntry("SYSTEM", "USER_FINALIZED", id));
        caches.evictAccountAccessAfterCommit();
        return true;
    }

    private void clearPrivateData(String id) {
        // V70 cascades from devices to sessions. Do not cascade from users to shared content.
        for (String table : List.of("refresh_tokens", "password_reset_tokens", "auth_login_flows", "auth_devices",
                "auth_challenges", "user_presence_sessions", "user_presence", "notifications", "telegram_reminder_log",
                "focus_timers", "workspace_members", "task_watchers", "task_assignees")) {
            db.update("DELETE FROM " + table + " WHERE user_id=?", id);
        }
        db.update("DELETE FROM user_contacts WHERE user_id=? OR contact_user_id=?", id, id);
        // Social profile is private. Restore grace period retains these rows; finalization
        // removes them, and profile_visibility cascades from user_profiles.
        db.update("DELETE FROM profile_visibility WHERE user_id=?", id);
        db.update("DELETE FROM user_profiles WHERE user_id=?", id);
        db.update("DELETE FROM profile_follows WHERE follower_id=? OR followed_id=?", id, id);
        db.update("DELETE FROM profile_friendships WHERE low_id=? OR high_id=?", id, id);
        // Operational XP credits are append-only. Account finalization erases owner
        // private records; immutable admin rules/audit attribution remains as alias.
        db.update("DELETE FROM xp_user_achievements WHERE user_id=?", id);
        db.update("DELETE FROM xp_focus_receipts WHERE user_id=?", id);
        db.update("DELETE FROM xp_inventory_items WHERE user_id=?", id);
        db.update("DELETE FROM xp_ledger_entries WHERE user_id=?", id);
        db.update("DELETE FROM chat_group_members WHERE user_id=?",id);
        db.update("DELETE FROM chat_room_states WHERE user_id=?",id);
        db.update("DELETE FROM chat_hidden_messages WHERE user_id=?",id);
        db.update("DELETE FROM chat_blocks WHERE blocker_id=? OR blocked_id=?",id,id);
        db.update("UPDATE workspace_invitations SET receiver_email=NULL, email_delivery_error=NULL WHERE receiver_id=?", id);
        db.update("""
                UPDATE workspace_invitations SET status='CANCELLED'
                WHERE (sender_id=? OR receiver_id=?) AND status='PENDING'
                """, id, id);
    }

    private void releaseIdentities(String id, LocalDateTime timestamp) {
        var identities = db.queryForList("""
                SELECT i.id FROM auth_identities i JOIN account_identity_links l ON i.id=l.identity_id
                WHERE l.user_id=? ORDER BY i.id FOR UPDATE OF i
                """, Long.class, id);
        db.update("DELETE FROM account_identity_links WHERE user_id=?", id);
        for (Long identity : identities) {
            if (Boolean.TRUE.equals(db.queryForObject(
                    "SELECT EXISTS(SELECT 1 FROM account_identity_links WHERE identity_id=?)", Boolean.class, identity))) continue;
            db.update("""
                    UPDATE auth_identities SET telegram_display_name=NULL, telegram_username=NULL, telegram_photo_url=NULL
                    WHERE id=?
                    """, identity);
            // Keep delivery counters, not the address or contents of completed verification mail.
            db.update("""
                    UPDATE email_jobs SET to_email='deleted@taskcenter.local', template_data='{}'
                    WHERE template_name='email/gmail_verification' AND status IN ('SENT','FAILED')
                      AND to_email=(SELECT identity_key FROM auth_identities WHERE id=? AND channel='GMAIL')
                    """, identity);
            // Preserve recent mailbox quotas and unrelated registrations.
            db.update("DELETE FROM auth_challenges WHERE identity_id=? AND created_at<?", identity, timestamp.minusHours(1));
            db.update("""
                    DELETE FROM auth_identities WHERE id=?
                    AND NOT EXISTS (SELECT 1 FROM auth_challenges WHERE identity_id=?)
                    AND NOT EXISTS (SELECT 1 FROM auth_login_flows WHERE selected_identity=?)
                    """, identity, identity, identity);
        }
    }
}
