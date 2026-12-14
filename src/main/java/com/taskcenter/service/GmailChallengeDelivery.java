package com.taskcenter.service;

import com.taskcenter.model.EmailJob;
import com.taskcenter.util.AppTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.security.MessageDigest;
import java.util.UUID;

@Component
public class GmailChallengeDelivery {
    record Message(String subject, String html) {}
    private final JdbcTemplate db;
    private final GmailChallengeCrypto crypto;
    private final String frontendUrl;

    public GmailChallengeDelivery(JdbcTemplate db, GmailChallengeCrypto crypto,
            @Value("${app.auth.verify-origin:${RENDER_EXTERNAL_URL:${app.frontend.url:https://task-centr-backend.onrender.com}}}") String frontendUrl) {
        this.db = db;
        this.crypto = crypto;
        this.frontendUrl = frontendUrl;
    }

    /** Never call Brevo when a queued challenge is expired, consumed, revoked or blocked. */
    Message prepare(EmailJob job) {
        if (AuthMail.WELCOME.equals(job.getTemplateName())) {
            return db.query("""
                    SELECT coalesce(nullif(u.full_name,''),u.name),u.account_number
                    FROM users u JOIN account_identity_links l ON l.user_id=u.id
                    JOIN auth_identities i ON i.id=l.identity_id
                    WHERE u.id=? AND u.deleted_at IS NULL AND NOT u.blocked AND u.account_number IS NOT NULL
                      AND l.channel='GMAIL' AND i.identity_key=?
                    """, (rs,n) -> AuthMail.welcome(job.getSubject(), rs.getString(1), rs.getLong(2)),
                    job.getTemplateData(), job.getToEmail()).stream().findFirst().orElse(null);
        }
        String[] parts = job.getTemplateData().split(":", 2);
        UUID id = UUID.fromString(parts[0]);
        var rows = db.query("""
                SELECT c.flow_id,c.method,c.proof_hash,c.purpose FROM auth_challenges c
                JOIN auth_identities i ON i.id=c.identity_id
                LEFT JOIN auth_delivery_state s ON s.identity_id=i.id
                WHERE c.id=? AND c.channel='GMAIL' AND i.identity_key=?
                  AND c.consumed_at IS NULL AND c.revoked_at IS NULL AND c.expires_at>?
                  AND (s.blocked_until IS NULL OR s.blocked_until<=?)
                """, (rs,n) -> new Object[]{rs.getObject(1, UUID.class),rs.getString(2),rs.getBytes(3),rs.getString(4)},
                id,job.getToEmail(),AppTime.nowUtc(),AppTime.nowUtc());
        if (rows.isEmpty()) return null;
        Object[] row = rows.get(0);
        String proof = crypto.decrypt(id, parts[1]);
        if (!MessageDigest.isEqual((byte[]) row[2], crypto.hash(id, proof))) {
            throw new IllegalStateException("Gmail challenge payload mismatch");
        }
        if ("CODE".equals(row[1])) return AuthMail.challenge(job.getSubject(), true, proof);
        URI base = URI.create(frontendUrl);
        if (!"https".equalsIgnoreCase(base.getScheme()) || base.getHost() == null
                || base.getUserInfo() != null || base.getQuery() != null || base.getFragment() != null) {
            throw new IllegalStateException("Invalid Gmail verification URL");
        }
        String link = base.resolve("/auth/verify") + "#flow=" + row[0] + "&proof=" + proof
                + "&purpose=" + GmailChallengeService.Purpose.valueOf((String) row[3]);
        return AuthMail.challenge(job.getSubject(), false, link);
    }
}
