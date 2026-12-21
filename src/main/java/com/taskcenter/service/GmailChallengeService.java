package com.taskcenter.service;

import com.taskcenter.exception.BadRequestException;
import com.taskcenter.model.EmailJob;
import com.taskcenter.model.EmailJobStatus;
import com.taskcenter.repository.EmailJobRepository;
import com.taskcenter.util.AppTime;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

/** Internal building block. Only trusted server-side auth flows may call this service. */
@Service
public class GmailChallengeService {
    static final String TEMPLATE = "email/gmail_verification";
    public enum Method { CODE, LINK }
    public enum Purpose { REGISTER, LINK, LOGIN, RESET_PASSWORD, CHANGE_GMAIL, SET_PASSWORD, VERIFY_DEVICE }
    public enum Status { QUEUED, VERIFIED, INVALID, EXPIRED, REVOKED, USED, COOLDOWN, HOURLY_LIMIT, BLOCKED, CONTEXT_MISMATCH }
    public record Result(Status status, LocalDateTime expiresAt) {}
    private record Challenge(UUID id, String channel, long identityId, String userId, String purpose, String method,
                             byte[] hash, LocalDateTime expires, LocalDateTime consumed, LocalDateTime revoked) {}
    private record State(int failures, LocalDateTime blockedUntil) {}

    private final JdbcTemplate db;
    private final EmailJobRepository jobs;
    private final GmailChallengeCrypto crypto;
    private final TelegramNotificationService notifications;

    public GmailChallengeService(JdbcTemplate db, EmailJobRepository jobs, GmailChallengeCrypto crypto,
                                 TelegramNotificationService notifications) {
        this.notifications = notifications;
        this.db = db;
        this.jobs = jobs;
        this.crypto = crypto;
    }

    @Transactional
    public Result issue(UUID flowId, String gmail, Purpose purpose, String userId, Method method) {
        Objects.requireNonNull(flowId);
        Objects.requireNonNull(purpose);
        Objects.requireNonNull(method);
        if (gmail == null || gmail.length() > 255) throw new IllegalArgumentException("Invalid Gmail");
        String key = db.queryForObject("SELECT auth_identity_key('GMAIL', ?)", String.class, gmail);
        if (key == null) throw new IllegalArgumentException("Invalid Gmail");
        return issue(flowId, key, purpose, userId, method, false);
    }

    @Transactional
    public Result issueTelegram(UUID flowId, long chat, String userId) {
        return issueTelegram(flowId, chat, userId, Purpose.VERIFY_DEVICE);
    }

    Result issueTelegram(UUID flowId, long chat, String userId, Purpose purpose) {
        if (chat <= 0) throw new IllegalArgumentException("Invalid Telegram ID");
        return issue(flowId, Long.toString(chat), purpose, userId, Method.CODE, true);
    }

    private Result issue(UUID flowId, String key, Purpose purpose, String userId, Method method,
                         boolean telegram) {
        String channel = telegram ? "TELEGRAM" : "GMAIL";
        lockFlow(flowId);
        Challenge old = latest(flowId);
        if (old != null && (!Objects.equals(old.userId(), userId) || !old.purpose().equals(purpose.name()))) {
            return result(Status.CONTEXT_MISMATCH);
        }
        if (old != null && channel.equals(old.channel()) && !Objects.equals(key, db.queryForObject(
                "SELECT identity_key FROM auth_identities WHERE id = ?", String.class, old.identityId()))) {
            return result(Status.CONTEXT_MISMATCH);
        }
        if (!telegram) db.update("INSERT INTO auth_identities(channel, identity_key) VALUES ('GMAIL', ?) ON CONFLICT DO NOTHING", key);
        long identity = db.queryForObject("SELECT id FROM auth_identities WHERE channel=? AND identity_key=? FOR UPDATE", Long.class, channel, key);
        LocalDateTime now = AppTime.nowUtc();
        State state = state(identity, now);
        if (blocked(state, now)) return result(Status.BLOCKED);
        if (old != null && old.consumed() != null) return result(Status.USED);
        LocalDateTime last = db.queryForObject("SELECT max(sent_at) FROM auth_challenges WHERE identity_id=?", LocalDateTime.class, identity);
        if (last != null && now.isBefore(last.plusMinutes(telegram ? 1 : 3))) return result(Status.COOLDOWN);
        long sent = db.queryForObject("SELECT count(*) FROM auth_challenges WHERE identity_id=? AND sent_at>?", Long.class, identity, now.minusHours(1));
        if (sent >= (telegram ? 5 : 2)) return result(Status.HOURLY_LIMIT);
        UUID id = UUID.randomUUID();
        String proof = crypto.newProof(method);
        LocalDateTime expires = now.plusMinutes(telegram ? 5 : 10);
        // Reserve quota at enqueue, including failed deliveries, to prevent retry amplification.
        db.update("UPDATE auth_challenges SET revoked_at=? WHERE flow_id=? AND consumed_at IS NULL AND revoked_at IS NULL", now, flowId);
        db.update("""
                INSERT INTO auth_challenges(id,flow_id,identity_id,channel,user_id,purpose,method,proof_hash,created_at,expires_at,sent_at)
                VALUES (?,?,?,?,?,?,?,?,?,?,?)
                """, id, flowId, identity, channel, userId, purpose.name(), method.name(), crypto.hash(id, proof), now, expires, now);
        if (telegram) {
            notifications.sendMessage(Long.parseLong(key),
                    "Choylashamiz · " + (purpose == Purpose.SET_PASSWORD ? "Parol o‘rnatish" : "Kirish")
                    + " kodi: <code>" + proof + "</code>\n5 daqiqa amal qiladi. Kodni hech kimga bermang.");
        } else {
            jobs.save(EmailJob.builder().toEmail(key).subject(AuthMail.subject(method))
                    .templateName(TEMPLATE).templateData(id + ":" + crypto.encrypt(id, proof))
                    .status(EmailJobStatus.PENDING).maxAttempts(3).build());
        }
        return new Result(Status.QUEUED, expires);
    }

    /** Caller must bind purpose and user to its authenticated flow; no session is issued here. */
    @Transactional
    public Result verify(UUID flowId, Purpose purpose, String userId, String proof) {
        Objects.requireNonNull(flowId);
        Objects.requireNonNull(purpose);
        lockFlow(flowId);
        Challenge c = latest(flowId);
        if (c == null || !c.purpose().equals(purpose.name()) || !Objects.equals(c.userId(), userId)) {
            return result(Status.INVALID);
        }
        db.queryForObject("SELECT id FROM auth_identities WHERE id=? FOR UPDATE", Long.class, c.identityId());
        // Another flow may have revoked this challenge while waiting for the identity lock.
        c = latest(flowId);
        LocalDateTime now = AppTime.nowUtc();
        State state = state(c.identityId(), now);
        if (blocked(state, now)) return result(Status.BLOCKED);
        if (c.consumed() != null) return result(Status.USED);
        if (c.revoked() != null) return result(Status.REVOKED);
        if (!now.isBefore(c.expires())) return result(Status.EXPIRED);
        if (proof != null && proof.length() <= 128 && MessageDigest.isEqual(c.hash(), crypto.hash(c.id(), proof))) {
            db.update("UPDATE auth_challenges SET consumed_at=? WHERE id=?", now, c.id());
            if (state.failures() != 0) {
                db.update("UPDATE auth_delivery_state SET failed_attempts=0, blocked_until=NULL WHERE identity_id=?", c.identityId());
            }
            return result(Status.VERIFIED);
        }
        db.update("UPDATE auth_challenges SET failed_attempts=LEAST(3,failed_attempts+1) WHERE id=?", c.id());
        int failures = state.failures() + 1;
        if (failures >= 3) {
            db.update("UPDATE auth_delivery_state SET failed_attempts=3, blocked_until=? WHERE identity_id=?", now.plusMinutes(15), c.identityId());
            db.update("UPDATE auth_challenges SET revoked_at=? WHERE identity_id=? AND consumed_at IS NULL AND revoked_at IS NULL", now, c.identityId());
            return result(Status.BLOCKED);
        }
        db.update("UPDATE auth_delivery_state SET failed_attempts=? WHERE identity_id=?", failures, c.identityId());
        return result(Status.INVALID);
    }

    void lockFlow(UUID flowId) {
        db.query("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", rs -> { }, flowId.toString());
    }

    // A completed flow may have lost its browser cookie or login row. Never expose its
    // status for a guessed ID, a short code or an unrelated proof.
    void checkLink(UUID flowId, Purpose purpose, String proof) {
        if (proof == null || proof.length() != 43) return;
        Challenge c = latest(flowId);
        if (c == null || !"LINK".equals(c.method()) || !purpose.name().equals(c.purpose())
                || !MessageDigest.isEqual(c.hash(), crypto.hash(c.id(), proof))) return;
        if (c.consumed() != null) throw proofFailure(Status.USED);
        if (c.revoked() == null && !AppTime.nowUtc().isBefore(c.expires())) {
            throw proofFailure(Status.EXPIRED);
        }
    }

    static BadRequestException proofFailure(Status status) {
        return switch (status) {
            case USED -> new BadRequestException("AUTH_PROOF_USED", "Tasdiq allaqachon ishlatilgan");
            case EXPIRED -> new BadRequestException("AUTH_PROOF_EXPIRED", "Tasdiqlash muddati tugagan");
            default -> throw new IllegalArgumentException("Not a terminal proof status");
        };
    }

    private Challenge latest(UUID flowId) {
        return db.query("""
                SELECT id,identity_id,user_id,purpose,method,proof_hash,expires_at,consumed_at,revoked_at,channel
                FROM auth_challenges WHERE flow_id=?
                ORDER BY (revoked_at IS NULL) DESC,created_at DESC,id DESC LIMIT 1
                """, (rs, n) -> new Challenge(rs.getObject(1, UUID.class), rs.getString(10), rs.getLong(2), rs.getString(3),
                rs.getString(4), rs.getString(5), rs.getBytes(6), rs.getObject(7, LocalDateTime.class),
                rs.getObject(8, LocalDateTime.class), rs.getObject(9, LocalDateTime.class)), flowId)
                .stream().findFirst().orElse(null);
    }

    private State state(long identity, LocalDateTime now) {
        // Both callers already hold the identity row FOR UPDATE. Only the first use needs an insert.
        var rows = db.query("SELECT failed_attempts,blocked_until FROM auth_delivery_state WHERE identity_id=?",
                (rs, n) -> new State(rs.getInt(1), rs.getObject(2, LocalDateTime.class)), identity);
        if (rows.isEmpty()) {
            db.update("INSERT INTO auth_delivery_state(identity_id) VALUES (?)", identity);
            return new State(0, null);
        }
        State state = rows.get(0);
        if (state.blockedUntil() != null && !now.isBefore(state.blockedUntil())) {
            db.update("UPDATE auth_delivery_state SET failed_attempts=0,blocked_until=NULL WHERE identity_id=?", identity);
            return new State(0, null);
        }
        return state;
    }

    private static boolean blocked(State state, LocalDateTime now) {
        return state.blockedUntil() != null && now.isBefore(state.blockedUntil());
    }

    private static Result result(Status status) { return new Result(status, null); }
}
