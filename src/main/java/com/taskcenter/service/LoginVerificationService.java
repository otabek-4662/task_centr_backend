package com.taskcenter.service;

import com.taskcenter.exception.BadRequestException;
import com.taskcenter.exception.ForbiddenException;
import com.taskcenter.model.PlatformSetting.Key;
import com.taskcenter.model.User;
import com.taskcenter.repository.UserRepository;
import com.taskcenter.util.AppTime;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static com.taskcenter.service.GmailChallengeService.*;
import static org.springframework.http.HttpStatus.*;

@Service
@RequiredArgsConstructor
public class LoginVerificationService {
    public enum Channel { GMAIL, TELEGRAM }
    public record Settings(boolean enabled, List<Channel> channels) {}
    record Proof(Status status, User user, boolean passwordAuth) {}
    private record Flow(String userId, long epoch, boolean passwordAuth, Long telegramSource,
                        Long selected, LocalDateTime expiresAt) {}
    private record Identity(long id, Channel channel, String key) {}

    private final JdbcTemplate db;
    private final UserRepository users;
    private final EntityManager em;
    private final GmailChallengeService challenges;
    private final PlatformControlService controls;

    private List<Identity> linked(String id) {
        return db.query("""
                SELECT i.id,i.channel,i.identity_key FROM account_identity_links l
                JOIN auth_identities i ON i.id=l.identity_id WHERE l.user_id=? ORDER BY i.channel
                """, (rs,n) -> new Identity(rs.getLong(1), Channel.valueOf(rs.getString(2)), rs.getString(3)), id);
    }

    public Settings settings(User user) {
        return new Settings(user.isAuthTwoFactorEnabled(), linked(user.getId()).stream().map(Identity::channel).toList());
    }

    @Transactional
    @CacheEvict(value = "users", allEntries = true)
    public Settings configure(User principal, boolean enabled) {
        User user = users.findForSecurityChange(principal.getId()).orElseThrow(LoginVerificationService::invalid);
        em.refresh(user);
        if (!user.canAuthenticate() || user.getAuthEpoch() != principal.getAuthEpoch()) throw invalid();
        if (enabled && linked(user.getId()).isEmpty()) {
            throw new ForbiddenException(AuthService.CHANNEL_REQUIRED, AuthService.CHANNEL_REQUIRED_MESSAGE);
        }
        user.setAuthTwoFactorEnabled(enabled);
        if (enabled) db.update("UPDATE users SET auth_legacy_revoked=true WHERE id=?", user.getId());
        return settings(user);
    }

    @Transactional
    public AuthService.LoginResult begin(User user, boolean passwordAuth, Long telegramSource) {
        List<Channel> channels = settings(user).channels();
        if (channels.isEmpty()) throw new ForbiddenException(AuthService.CHANNEL_REQUIRED, AuthService.CHANNEL_REQUIRED_MESSAGE);
        UUID id = UUID.randomUUID();
        LocalDateTime now = AppTime.nowUtc();
        LocalDateTime expires = now.plusMinutes(15);
        db.update("""
                DELETE FROM auth_login_flows WHERE id IN (
                    SELECT id FROM auth_login_flows WHERE expires_at<=? ORDER BY expires_at LIMIT 100 FOR UPDATE SKIP LOCKED
                )
                """, now);
        db.update("""
                INSERT INTO auth_login_flows(id,user_id,auth_epoch,browser_hash,password_auth,telegram_source,expires_at)
                VALUES (?,?,?,?,?,?,?)
                """, id, user.getId(), user.getAuthEpoch(), DeviceCookies.issue(cookie(id), Duration.ofMinutes(15)),
                passwordAuth, telegramSource, expires);
        return new AuthService.LoginResult(null, null, "VERIFY_DEVICE", id, expires, channels);
    }

    @Transactional
    public RegistrationVerificationService.Challenge send(UUID id, Channel channel, Method method) {
        Flow flow = lock(id);
        User user = account(flow);
        Identity identity = linked(user.getId()).stream().filter(i -> i.channel() == channel)
                .findFirst().orElseThrow(LoginVerificationService::invalid);
        boolean telegram = channel == Channel.TELEGRAM;
        if (!controls.enabled(telegram ? Key.TELEGRAM : Key.EMAIL)) {
            throw new ResponseStatusException(SERVICE_UNAVAILABLE, "Tasdiqlash kanali vaqtincha o‘chirilgan");
        }
        if (telegram && method != Method.CODE) throw new BadRequestException("Telegram uchun kodni tanlang");
        var result = telegram
                ? challenges.issueTelegram(id, Long.parseLong(identity.key()), user.getId())
                : challenges.issue(id, identity.key(), Purpose.VERIFY_DEVICE, user.getId(), method);
        if (result.status() != Status.QUEUED) throw failure(result.status());
        db.update("UPDATE auth_login_flows SET selected_identity=? WHERE id=?", identity.id(), id);
        return new RegistrationVerificationService.Challenge(id,
                flow.expiresAt().isBefore(result.expiresAt()) ? flow.expiresAt() : result.expiresAt());
    }

    // Commit failed attempts too. The controller translates the result only after the transaction ends.
    @Transactional
    public Proof verify(UUID id, String proof) {
        challenges.checkLink(id, Purpose.VERIFY_DEVICE, proof);
        Flow flow = lock(id);
        User user = account(flow);
        if (flow.selected() == null || linked(user.getId()).stream().noneMatch(i -> i.id() == flow.selected())) {
            throw invalid();
        }
        Status status = challenges.verify(id, Purpose.VERIFY_DEVICE, user.getId(), proof).status();
        if (status != Status.VERIFIED) return new Proof(status, null, false);
        db.update("DELETE FROM auth_login_flows WHERE id=?", id);
        return new Proof(status, user, flow.passwordAuth());
    }

    private Flow lock(UUID id) {
        return db.query("""
                SELECT user_id,auth_epoch,password_auth,telegram_source,selected_identity,expires_at
                FROM auth_login_flows WHERE id=? AND browser_hash=? FOR UPDATE
                """, (rs,n) -> new Flow(rs.getString(1), rs.getLong(2), rs.getBoolean(3), rs.getObject(4, Long.class),
                rs.getObject(5, Long.class), rs.getObject(6, LocalDateTime.class)), id, DeviceCookies.hash(cookie(id)))
                .stream().findFirst().orElseThrow(LoginVerificationService::invalid);
    }

    private User account(Flow flow) {
        User user = users.findForSecurityChange(flow.userId()).orElseThrow(LoginVerificationService::invalid);
        em.refresh(user);
        if (!user.canAuthenticate() || user.needsVerifiedChannel() || user.getAuthEpoch() != flow.epoch()
                || !flow.expiresAt().isAfter(AppTime.nowUtc())
                || (flow.telegramSource() != null && (!flow.telegramSource().equals(user.getTelegramChatId())
                    || !controls.enabled(Key.TELEGRAM)))) throw invalid();
        return user;
    }

    private static String cookie(UUID id) { return "__Host-login-" + id; }

    private static RuntimeException invalid() { return failure(Status.INVALID); }

    public static RuntimeException failure(Status status) {
        return switch (status) {
            case USED, EXPIRED -> GmailChallengeService.proofFailure(status);
            case BLOCKED, COOLDOWN, HOURLY_LIMIT -> new ResponseStatusException(TOO_MANY_REQUESTS,
                    "Tasdiqlash limitiga yetildi. Keyinroq qayta urinib ko‘ring");
            default -> new ResponseStatusException(BAD_REQUEST, "Tasdiqlash yaroqsiz yoki muddati tugagan");
        };
    }
}
