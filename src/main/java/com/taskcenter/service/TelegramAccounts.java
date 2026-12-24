package com.taskcenter.service;

import com.taskcenter.exception.ConflictException;
import com.taskcenter.model.PlatformSetting.Key;
import com.taskcenter.model.User;
import com.taskcenter.repository.UserRepository;
import com.taskcenter.security.TelegramProfile;
import com.taskcenter.util.AppTime;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.hibernate.Session;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

import static org.springframework.http.HttpStatus.*;

@Service
@Transactional
@RequiredArgsConstructor
public class TelegramAccounts {
    private final UserRepository users;
    private final JdbcTemplate db;
    private final EntityManager em;
    private final PlatformControlService controls;

    // Serialize first login, link and add on the same V67 identity. H2 has no Flyway functions.
    private void lockProfile(TelegramProfile p) {
        if (!controls.enabled(Key.TELEGRAM)) throw new ResponseStatusException(SERVICE_UNAVAILABLE, "Telegram o'chirilgan");
        if (em.unwrap(Session.class).doReturningWork(c -> "H2".equals(c.getMetaData().getDatabaseProductName()))) return;
        db.update("""
                INSERT INTO auth_identities(channel, identity_key, telegram_display_name, telegram_username, telegram_photo_url)
                VALUES ('TELEGRAM', ?, ?, ?, ?)
                ON CONFLICT (channel, identity_key) DO UPDATE SET
                    telegram_display_name = coalesce(excluded.telegram_display_name, auth_identities.telegram_display_name),
                    telegram_username = coalesce(excluded.telegram_username, auth_identities.telegram_username),
                    telegram_photo_url = coalesce(excluded.telegram_photo_url, auth_identities.telegram_photo_url)
                """, Long.toString(p.id()), p.name(), p.username(), p.photo());
    }

    public record Login(List<User> users, boolean created) {}

    public Login start(TelegramProfile profile) {
        lockProfile(profile);
        List<User> active = users.findAllByTelegramChatIdOrderById(profile.id()).stream()
                .filter(User::canAuthenticate).toList();
        if (!active.isEmpty()) return new Login(active, false);
        if (users.countTelegramSlots(profile.id()) != 0) throw unavailable();
        return new Login(List.of(create(profile)), true);
    }

    private User create(TelegramProfile profile) {
        if (!controls.enabled(Key.REGISTRATION)) {
            throw new ResponseStatusException(SERVICE_UNAVAILABLE, "Registratsiya vaqtincha o'chirilgan");
        }
        checkCapacity(profile.id());
        String name = "tg_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        User account = users.saveAndFlush(User.builder().name(name)
                .fullName(profile.name() != null ? profile.name() : profile.username())
                .telegramChatId(profile.id()).authCredentialsConfigured(false)
                .lastSeenAt(AppTime.nowUtc()).role(User.Role.USER).build());
        em.refresh(account); // V69 invokes link_verified_auth_identity, including account_number assignment.
        return account;
    }

    public User owned(long telegramId, String id) {
        User user = locked(id);
        if (!Long.valueOf(telegramId).equals(user.getTelegramChatId())) throw unavailable();
        return user;
    }

    public User add(TelegramProfile profile, String currentUserId) {
        owned(profile.id(), currentUserId);
        lockProfile(profile);
        return create(profile);
    }

    @CacheEvict(value = "users", allEntries = true)
    public User link(String userId, TelegramProfile profile) {
        return bind(locked(userId), profile);
    }

    @CacheEvict(value = "users", allEntries = true)
    public User redeem(String token, TelegramProfile profile) {
        User account = users.lockTelegramToken(token).filter(User::canAuthenticate)
                .orElseThrow(TelegramAccounts::unavailable);
        if (account.getTelegramLinkTokenExpiresAt() == null
                || !account.getTelegramLinkTokenExpiresAt().isAfter(AppTime.nowUtc())) {
            throw new ResponseStatusException(UNAUTHORIZED, "Token muddati eskirgan");
        }
        return bind(account, profile);
    }

    private User bind(User account, TelegramProfile profile) {
        lockProfile(profile);
        if (account.getTelegramChatId() == null) {
            checkCapacity(profile.id());
            account.setTelegramChatId(profile.id());
        } else if (!account.getTelegramChatId().equals(profile.id())) {
            throw new ConflictException("Avval oldingi Telegram bog'lanishini uzing");
        }
        account.setTelegramLinkToken(null);
        account.setTelegramLinkTokenExpiresAt(null);
        users.flush();
        em.refresh(account);
        return account;
    }

    @CacheEvict(value = "users", allEntries = true)
    public void unlink(String id, Long expectedChat) {
        User account = locked(id);
        if (expectedChat != null && !expectedChat.equals(account.getTelegramChatId())) throw unavailable();
        // Keep DELETE idempotent for accounts that are already unlinked. For linked accounts,
        // a usable password (without mandatory 2FA) can recover via the v2 VERIFY_CHANNEL step.
        // Otherwise a verified, currently available Gmail identity must remain. Never use the
        // legacy email projection as proof of a verified channel.
        if (account.getTelegramChatId() != null) {
            boolean hasVerifiedGmail = Boolean.TRUE.equals(db.queryForObject(
                    "SELECT EXISTS(SELECT 1 FROM account_identity_links WHERE user_id=? AND channel='GMAIL' AND verified_at IS NOT NULL)",
                    Boolean.class, id));
            boolean emailEnabled = controls.enabled(Key.EMAIL);
            // A verified but disabled Gmail channel cannot satisfy device proof and also
            // prevents the no-channel VERIFY_CHANNEL branch from being offered on login.
            boolean canRecoverByPassword = !hasVerifiedGmail && !account.isAuthTwoFactorEnabled()
                    && account.getPassword() != null && !account.getPassword().isBlank()
                    && Boolean.TRUE.equals(account.getAuthCredentialsConfigured())
                    && (emailEnabled || controls.enabled(Key.TELEGRAM));
            if (!(hasVerifiedGmail && emailEnabled) && !canRecoverByPassword) {
                throw new ConflictException("AUTH_CHANNEL_REQUIRED",
                        "Telegramni uzishdan oldin Gmail biriktiring yoki parol o‘rnating. "
                                + "Ikki bosqichli tasdiqlash yoqilgan bo‘lsa, Gmail talab qilinadi.");
            }
        }
        account.setTelegramChatId(null);
        account.setTelegramLinkToken(null);
        account.setTelegramLinkTokenExpiresAt(null);
        users.flush();
        em.refresh(account);
    }

    private User locked(String id) {
        User user = users.findForSecurityChange(id).orElseThrow(TelegramAccounts::unavailable);
        em.refresh(user, LockModeType.PESSIMISTIC_WRITE);
        if (!user.canAuthenticate()) throw unavailable();
        return user;
    }

    private void checkCapacity(long id) {
        if (users.countTelegramSlots(id) >= 3) throw new ConflictException("Telegram uchun 3 ta akkaunt chegarasi");
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(UNAUTHORIZED, "Foydalanuvchi hisobi faol emas");
    }
}
