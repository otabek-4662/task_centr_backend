package com.taskcenter.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class EmailDeliveryReport {
    private final JdbcTemplate db;

    public record DeliveryGroup(String category, String status, String errorCode, long count) {}
    public record DeliverySummary(long total, List<DeliveryGroup> groups) {}

    // Aggregate before leaving the DB. Raw provider bodies, job IDs and payloads are never selected.
    @Transactional(readOnly = true)
    public DeliverySummary summary() {
        List<DeliveryGroup> groups = db.query("""
                SELECT category, delivery_status, error_code, count(*) FROM (
                    SELECT CASE template_name WHEN 'email/gmail_verification' THEN 'GMAIL_VERIFICATION'
                               WHEN 'email/auth_welcome' THEN 'WELCOME'
                               WHEN 'email/invitation' THEN 'INVITATION'
                               WHEN 'email/password_reset' THEN 'PASSWORD_RESET' ELSE 'OTHER' END AS category,
                           CASE WHEN last_error='SKIPPED: Brevo API key not configured' THEN 'SKIPPED'
                               WHEN status IN ('SENT','PENDING','PROCESSING','FAILED') THEN status
                               ELSE 'UNKNOWN' END AS delivery_status,
                           CASE WHEN last_error IS NULL AND status <> 'FAILED' THEN NULL
                               WHEN last_error IN ('GMAIL_DELIVERY_FAILED','GMAIL_CHALLENGE_INACTIVE',
                                    'GMAIL_BREVO_NOT_CONFIGURED','GMAIL_BREVO_UNCONFIRMED',
                                    'GMAIL_BREVO_HTTP_400','GMAIL_BREVO_HTTP_401','GMAIL_BREVO_HTTP_403',
                                    'GMAIL_BREVO_HTTP_429','GMAIL_BREVO_HTTP_500','GMAIL_BREVO_HTTP_503') THEN last_error
                               WHEN last_error='SKIPPED: Brevo API key not configured' THEN 'NOT_CONFIGURED'
                               WHEN last_error='Max retry attempts reached (stuck in PROCESSING)' THEN 'RETRY_EXHAUSTED'
                               WHEN last_error='Yaroqsiz qabul qiluvchi email manzili' THEN 'INVALID_ADDRESS'
                               ELSE 'DELIVERY_FAILED' END AS error_code
                    FROM email_jobs
                ) classified GROUP BY category, delivery_status, error_code ORDER BY category, delivery_status, error_code
                """, (rs,n) -> new DeliveryGroup(rs.getString(1), rs.getString(2), rs.getString(3), rs.getLong(4)));
        return new DeliverySummary(groups.stream().mapToLong(DeliveryGroup::count).sum(), groups);
    }
}
