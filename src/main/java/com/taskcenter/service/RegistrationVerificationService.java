package com.taskcenter.service;

import com.taskcenter.dto.AuthResponse;
import com.taskcenter.dto.RegisterRequest;
import com.taskcenter.exception.ConflictException;
import com.taskcenter.model.PlatformSetting.Key;
import com.taskcenter.model.User;
import com.taskcenter.repository.EmailJobRepository;
import com.taskcenter.util.AppTime;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.UUID;

import static com.taskcenter.service.GmailChallengeService.Purpose.LINK;
import static com.taskcenter.service.GmailChallengeService.Purpose.REGISTER;
import static com.taskcenter.service.GmailChallengeService.Status.VERIFIED;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
import static org.springframework.http.HttpStatus.TOO_MANY_REQUESTS;

@Service
@RequiredArgsConstructor
public class RegistrationVerificationService {
    public record Challenge(UUID flowId, LocalDateTime expiresAt) {}
    public record Verification(GmailChallengeService.Status status, AuthResponse session) {}

    private final GmailChallengeService gmail;
    private final EmailJobRepository jobs;
    private final AuthService auth;
    private final PlatformControlService controls;
    private final JdbcTemplate db;
    private final EntityManager em;

    public Challenge requestRegistration(UUID flowId, String address, GmailChallengeService.Method method) {
        requireEnabled(Key.REGISTRATION);
        requireEnabled(Key.EMAIL);
        return request(flowId, address, method, REGISTER, null);
    }

    public Challenge requestLink(User user, UUID flowId, String address, GmailChallengeService.Method method) {
        requireEnabled(Key.EMAIL);
        return request(flowId, address, method, LINK, user.getId());
    }

    private Challenge request(UUID flowId, String address, GmailChallengeService.Method method,
                              GmailChallengeService.Purpose purpose, String userId) {
        UUID id = flowId == null ? UUID.randomUUID() : flowId;
        var result = gmail.issue(id, address, purpose, userId, method);
        if (result.status() != GmailChallengeService.Status.QUEUED) {
            throw gmailFailure(result.status());
        }
        return new Challenge(id, result.expiresAt());
    }

    @Transactional
    public Verification completeRegistration(UUID flowId, String proof, RegisterRequest request) {
        requireEnabled(Key.REGISTRATION);
        var result = gmail.verify(flowId, REGISTER, null, proof);
        if (result.status() != VERIFIED) return new Verification(result.status(), null);

        String accountId = auth.createRegistrationAccount(request, false).getId();
        em.flush();
        // Accepting a one-time email invitation can clear the JPA persistence context.
        User account = em.find(User.class, accountId);
        bindGmail(account, flowId);
        return new Verification(VERIFIED, auth.passwordSession(account, request.getPassword()));
    }

    @Transactional
    public Verification completeLink(User user, UUID flowId, String proof) {
        // Use the same account-before-identity lock order as Gmail changes.
        long epoch = user.getAuthEpoch();
        User account = em.find(User.class, user.getId(), LockModeType.PESSIMISTIC_WRITE);
        if (account != null) em.refresh(account);
        if (account == null || !account.canAuthenticate() || account.getAuthEpoch() != epoch) {
            throw new ResponseStatusException(FORBIDDEN, "Foydalanuvchi hisobi faol emas");
        }
        var result = gmail.verify(flowId, LINK, user.getId(), proof);
        if (result.status() != VERIFIED) return new Verification(result.status(), null);
        bindGmail(account, flowId);
        return new Verification(VERIFIED, null);
    }

    private void bindGmail(User account, UUID flowId) {
        record Binding(String key, boolean hasOtherGmail) {}
        Binding binding = db.queryForObject("""
                SELECT i.identity_key, EXISTS (
                    SELECT 1 FROM account_identity_links l
                    JOIN auth_identities other ON other.id=l.identity_id
                    WHERE l.user_id=? AND l.channel='GMAIL' AND other.identity_key<>i.identity_key
                )
                FROM auth_challenges c
                JOIN auth_identities i ON i.id=c.identity_id
                WHERE c.flow_id=? AND c.channel='GMAIL' AND c.consumed_at IS NOT NULL
                """, (rs, n) -> new Binding(rs.getString(1), rs.getBoolean(2)), account.getId(), flowId);
        if (binding.hasOtherGmail()) throw new ConflictException("Akkauntga Gmail biriktirilgan");
        String key = binding.key();

        boolean firstVerification = account.getAccountNumber() == null;
        Integer slot = db.queryForObject("SELECT link_verified_auth_identity(?, 'GMAIL', ?, ?)",
                Integer.class, account.getId(), key, AppTime.nowUtc());
        if (slot == null) throw new ConflictException("Gmail uchun 2 ta akkaunt chegarasi");
        em.refresh(account);
        if (firstVerification && account.getAccountNumber() != null) {
            jobs.save(AuthMail.welcomeJob(key, account.getId()));
        }
    }

    private void requireEnabled(Key key) {
        if (!controls.enabled(key)) {
            throw new ResponseStatusException(SERVICE_UNAVAILABLE, "Funksiya vaqtincha o‘chirilgan");
        }
    }

    public static RuntimeException gmailFailure(GmailChallengeService.Status status) {
        return switch (status) {
            case USED, EXPIRED -> GmailChallengeService.proofFailure(status);
            case BLOCKED, COOLDOWN, HOURLY_LIMIT -> new ResponseStatusException(TOO_MANY_REQUESTS,
                    "Gmail tasdiqlash limitiga yetildi. Keyinroq qayta urinib ko‘ring");
            default -> new ResponseStatusException(BAD_REQUEST,
                    "Gmail tasdiqlash so‘rovi yaroqsiz yoki muddati tugagan");
        };
    }
}
