package com.taskcenter.service;

import com.taskcenter.exception.BadRequestException;
import com.taskcenter.exception.ConflictException;
import com.taskcenter.exception.ForbiddenException;
import com.taskcenter.exception.RateLimitException;
import com.taskcenter.model.PlatformSetting.Key;
import com.taskcenter.model.User;
import com.taskcenter.repository.UserRepository;
import com.taskcenter.security.NewPasswordPolicy;
import com.taskcenter.security.RateLimitingService;
import com.taskcenter.util.AppTime;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static com.taskcenter.service.GmailChallengeService.*;
import static com.taskcenter.service.GmailChallengeService.Purpose.*;
import static com.taskcenter.service.LoginVerificationService.Channel;
import static com.taskcenter.service.RegistrationVerificationService.Challenge;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;

@Service
@RequiredArgsConstructor
@Transactional
public class GmailAccountService {
    public record GmailOption(String userId, String name, long accountNumber, String selectionToken) {}
    public record GmailChoices(UUID flowId, LocalDateTime expiresAt, List<GmailOption> accounts) {}
    public record Verification(Status status, GmailChoices choices) {}
    private record Link(long id, String key, LocalDateTime verifiedAt) {}
    private record Flow(UUID challenge, long identity, Channel channel, byte[] context, LocalDateTime consumed) {}

    private static final Duration SELECTION_TIME = Duration.ofMinutes(5);
    private final JdbcTemplate db;
    private final UserRepository users;
    private final EntityManager em;
    private final GmailChallengeService challenges;
    private final GmailChallengeCrypto crypto;
    private final AuthService auth;
    private final PasswordEncoder passwords;
    private final RateLimitingService limits;
    private final PlatformControlService controls;

    // Legacy clients get the same generic 200. The link carries the V2 flow ID.
    public void legacyReset(String address) {
        if (!controls.enabled(Key.EMAIL) || address.length() > 255 || canonical(address) == null) return;
        UUID id = UUID.randomUUID();
        Result result = challenges.issue(id, address, RESET_PASSWORD, null, Method.LINK);
        if (result.status() == Status.QUEUED) bind(id, result, null);
    }

    public Challenge start(UUID flowId, String address, Method method, Purpose purpose) {
        requireAccessPurpose(purpose);
        requireEnabled(Channel.GMAIL);
        UUID id = begin(flowId, purpose, null);
        // Account lookup is deliberately deferred until proof succeeds, including for unknown mailboxes.
        return bind(id, challenges.issue(id, address, purpose, null, method), null);
    }

    // Return failed attempts to the controller so the transaction commits the shared attempt counters.
    public Verification verify(UUID id, Purpose purpose, String proof) {
        requireAccessPurpose(purpose);
        requireEnabled(Channel.GMAIL);
        challenges.checkLink(id, purpose, proof);
        Flow flow = pending(id, purpose, null);
        Status status = challenges.verify(id, purpose, null, proof).status();
        if (status != Status.VERIFIED) return new Verification(status, null);

        List<GmailOption> options = db.query("""
                SELECT u.id,u.name,u.account_number,u.auth_epoch,l.verified_at
                FROM account_identity_links l JOIN users u ON u.id=l.user_id
                WHERE l.channel='GMAIL' AND l.identity_id=? AND NOT u.blocked AND u.deleted_at IS NULL
                ORDER BY l.slot
                """, (rs,n) -> new GmailOption(rs.getString(1), rs.getString(2), rs.getLong(3),
                selectionToken(flow, rs.getString(1), rs.getLong(4), rs.getObject(5, LocalDateTime.class))),
                flow.identity());
        LocalDateTime verified = db.queryForObject("SELECT consumed_at FROM auth_challenges WHERE id=?",
                LocalDateTime.class, flow.challenge());
        return new Verification(status, new GmailChoices(id, verified.plus(SELECTION_TIME), options));
    }

    public AuthService.LoginResult login(UUID id, String userId, String token) {
        return auth.gmailLogin(select(id, LOGIN, userId, token));
    }

    @CacheEvict(value = "users", allEntries = true)
    public void reset(UUID id, String userId, String token, String password) {
        NewPasswordPolicy.validate(password);
        auth.replacePassword(select(id, RESET_PASSWORD, userId, token), password);
    }

    private User select(UUID id, Purpose purpose, String userId, String token) {
        requireEnabled(Channel.GMAIL);
        Flow flow = lock(id, purpose, null);
        if (flow.consumed() == null) throw invalid();
        User user = active(userId);
        Link link = linked(userId, Channel.GMAIL);
        LocalDateTime now = AppTime.nowUtc();
        if (link.id() != flow.identity() || !now.isBefore(flow.consumed().plus(SELECTION_TIME))
                || !MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8),
                selectionToken(flow, userId, user.getAuthEpoch(), link.verifiedAt()).getBytes(StandardCharsets.UTF_8))) {
            throw invalid();
        }
        if (db.update("""
                UPDATE auth_challenges SET completed_at=? WHERE id=? AND consumed_at IS NOT NULL AND completed_at IS NULL
                """, now, flow.challenge()) != 1) throw invalid();
        return user;
    }

    // Bind each offered option to the exact proof, link and account state, without storing raw tokens.
    private String selectionToken(Flow flow, String userId, long epoch, LocalDateTime linkedAt) {
        byte[] mac = crypto.hash(flow.challenge(), "selection:" + flow.identity() + ":" + epoch + ":" + linkedAt + ":" + userId);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(mac);
    }

    public Challenge startChange(User principal, UUID flowId, String password, String address, Method method) {
        requireEnabled(Channel.GMAIL);
        User user = current(principal);
        if (user.getPassword() == null || Boolean.FALSE.equals(user.getAuthCredentialsConfigured())) {
            throw new ForbiddenException("AUTH_PASSWORD_REQUIRED", "Avval bog‘langan kanal orqali parol o‘rnating");
        }
        long wait = limits.checkUsernameFailedLimit(user.getName());
        if (wait > 0) throw new RateLimitException(wait);
        if (!passwords.matches(password, user.getPassword())) {
            limits.recordFailedLogin(user.getName());
            throw new BadRequestException("Joriy parol noto‘g‘ri");
        }
        limits.resetFailedLogin(user.getName());
        Link old = linked(user.getId(), Channel.GMAIL);
        if (old.key().equals(canonical(address))) throw new ConflictException("Bu Gmail allaqachon bog‘langan");
        UUID id = begin(flowId, CHANGE_GMAIL, user.getId());
        return bind(id, challenges.issue(id, address, CHANGE_GMAIL, user.getId(), method), context(id, user, old));
    }

    @CacheEvict(value = "users", allEntries = true)
    public Status change(User principal, UUID id, String proof) {
        challenges.checkLink(id, CHANGE_GMAIL, proof);
        requireEnabled(Channel.GMAIL);
        User user = current(principal);
        Link old = linked(user.getId(), Channel.GMAIL);
        Flow flow = pending(id, CHANGE_GMAIL, user.getId());
        if (old.id() == flow.identity() || !MessageDigest.isEqual(context(id, user, old), flow.context())) throw invalid();

        // Lock both identities in the same order even for concurrent A -> B and B -> A changes.
        String target = db.query("""
                SELECT id,identity_key FROM auth_identities WHERE channel='GMAIL' AND id IN (?,?) ORDER BY id FOR UPDATE
                """, (rs,n) -> new Link(rs.getLong(1), rs.getString(2), null), old.id(), flow.identity())
                .stream().filter(i -> i.id() == flow.identity()).findFirst().orElseThrow(GmailAccountService::invalid).key();
        Status status = challenges.verify(id, CHANGE_GMAIL, user.getId(), proof).status();
        if (status != Status.VERIFIED) return status;
        if (db.update("DELETE FROM account_identity_links WHERE user_id=? AND channel='GMAIL' AND identity_id=?",
                user.getId(), old.id()) != 1) throw invalid();
        Integer slot = db.queryForObject("SELECT link_verified_auth_identity(?, 'GMAIL', ?, ?)",
                Integer.class, user.getId(), target, AppTime.nowUtc());
        // A full target rolls the deletion and proof consumption back together.
        if (slot == null) throw new ConflictException("Gmail uchun 2 ta akkaunt chegarasi");
        auth.invalidateCredentials(user);
        return status;
    }

    public Challenge startSetup(User principal, UUID flowId, Channel channel, Method method) {
        requireEnabled(channel);
        User user = unconfigured(principal);
        Link source = linked(user.getId(), channel);
        UUID id = begin(flowId, SET_PASSWORD, user.getId());
        if (channel == Channel.TELEGRAM && method != Method.CODE) {
            throw new BadRequestException("Telegram uchun kodni tanlang");
        }
        Result result = channel == Channel.TELEGRAM
                ? challenges.issueTelegram(id, Long.parseLong(source.key()), user.getId(), SET_PASSWORD)
                : challenges.issue(id, source.key(), SET_PASSWORD, user.getId(), method);
        return bind(id, result, context(id, user, source));
    }

    @CacheEvict(value = "users", allEntries = true)
    public Status setup(User principal, UUID id, String proof, String password) {
        challenges.checkLink(id, SET_PASSWORD, proof);
        NewPasswordPolicy.validate(password);
        User user = unconfigured(principal);
        Flow flow = pending(id, SET_PASSWORD, user.getId());
        requireEnabled(flow.channel());
        Link source = linked(user.getId(), flow.channel());
        if (source.id() != flow.identity() || !MessageDigest.isEqual(context(id, user, source), flow.context())) throw invalid();
        Status status = challenges.verify(id, SET_PASSWORD, user.getId(), proof).status();
        if (status == Status.VERIFIED) {
            user.setPassword(passwords.encode(password));
            user.setAuthCredentialsConfigured(true);
        }
        return status;
    }

    private User unconfigured(User principal) {
        User user = current(principal);
        if (Boolean.TRUE.equals(user.getAuthCredentialsConfigured())) {
            throw new ConflictException("Parol allaqachon o‘rnatilgan");
        }
        return user;
    }

    private User current(User principal) {
        long epoch = principal.getAuthEpoch();
        User user = active(principal.getId());
        if (user.getAuthEpoch() != epoch) throw invalid();
        return user;
    }

    private User active(String id) {
        User user = users.findForSecurityChange(id).orElseThrow(GmailAccountService::invalid);
        em.refresh(user);
        if (!user.canAuthenticate()) throw invalid();
        return user;
    }

    private Link linked(String userId, Channel channel) {
        return db.query("""
                SELECT i.id,i.identity_key,l.verified_at FROM account_identity_links l
                JOIN auth_identities i ON i.id=l.identity_id WHERE l.user_id=? AND l.channel=?
                """, (rs,n) -> new Link(rs.getLong(1), rs.getString(2), rs.getObject(3, LocalDateTime.class)),
                userId, channel.name()).stream().findFirst().orElseThrow(GmailAccountService::invalid);
    }

    private byte[] context(UUID id, User user, Link source) {
        return crypto.hash(id, "account:" + user.getAuthEpoch() + ":" + source.id() + ":" + source.verifiedAt()
                + ":" + user.getPassword());
    }

    private UUID begin(UUID flowId, Purpose purpose, String userId) {
        if (flowId == null) return UUID.randomUUID();
        pending(flowId, purpose, userId);
        return flowId;
    }

    private Challenge bind(UUID id, Result result, byte[] context) {
        if (result.status() != Status.QUEUED) throw LoginVerificationService.failure(result.status());
        String hash = DeviceCookies.issue(cookie(id), Duration.ofMinutes(15));
        db.update("""
                UPDATE auth_challenges SET browser_hash=?,account_context=?
                WHERE flow_id=? AND revoked_at IS NULL AND consumed_at IS NULL
                """, hash, context, id);
        return new Challenge(id, result.expiresAt());
    }

    private Flow pending(UUID id, Purpose purpose, String userId) {
        Flow flow = lock(id, purpose, userId);
        if (flow.consumed() != null) throw invalid();
        return flow;
    }

    private Flow lock(UUID id, Purpose purpose, String userId) {
        challenges.lockFlow(id);
        return db.query("""
                SELECT id,identity_id,channel,account_context,consumed_at FROM auth_challenges
                WHERE flow_id=? AND purpose=? AND user_id IS NOT DISTINCT FROM ? AND browser_hash=?
                  AND revoked_at IS NULL AND completed_at IS NULL
                """, (rs,n) -> new Flow(rs.getObject(1, UUID.class), rs.getLong(2), Channel.valueOf(rs.getString(3)),
                rs.getBytes(4), rs.getObject(5, LocalDateTime.class)), id, purpose.name(), userId, DeviceCookies.hash(cookie(id)))
                .stream().findFirst().orElseThrow(GmailAccountService::invalid);
    }

    private String canonical(String address) {
        return db.queryForObject("SELECT auth_identity_key('GMAIL', ?)", String.class, address);
    }

    private void requireEnabled(Channel channel) {
        if (!controls.enabled(channel == Channel.GMAIL ? Key.EMAIL : Key.TELEGRAM)) {
            throw new ResponseStatusException(SERVICE_UNAVAILABLE, "Tasdiqlash kanali vaqtincha o‘chirilgan");
        }
    }

    private static void requireAccessPurpose(Purpose purpose) {
        if (purpose != LOGIN && purpose != RESET_PASSWORD) throw invalid();
    }

    private static String cookie(UUID id) { return "__Host-gmail-" + id; }
    private static RuntimeException invalid() { return LoginVerificationService.failure(Status.INVALID); }
}
