package com.taskcenter.service;

import com.taskcenter.exception.ConflictException;
import com.taskcenter.util.AppTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@Slf4j
@RequiredArgsConstructor
public class AccountCleanupService {
    private final JdbcTemplate db;
    private final AccountLifecycleService accounts;

    @Scheduled(cron = "${app.auth.cleanup-cron:0 * * * * *}", zone = "Asia/Tashkent")
    @SchedulerLock(name = "account_cleanup", lockAtMostFor = "5m")
    public void cleanUp() {
        LocalDateTime cutoff = AppTime.nowUtc().minusDays(AccountLifecycleService.GRACE_DAYS);
        LocalDateTime cursor = LocalDateTime.of(1, 1, 1, 0, 0);
        String last = "";
        while (true) {
            var batch = db.query("""
                    SELECT id,deleted_at FROM users WHERE finalized_at IS NULL AND deleted_at <= ?
                    AND (deleted_at,id) > (?,?) ORDER BY deleted_at,id LIMIT 50
                    """, (rs,n) -> new Candidate(rs.getString(1), rs.getObject(2, LocalDateTime.class)), cutoff, cursor, last);
            if (batch.isEmpty()) return;
            for (Candidate row : batch) {
                cursor = row.deleted();
                last = row.id();
                try {
                    accounts.finalizeExpired(last);
                } catch (ConflictException ex) {
                    log.error("Akkauntni yakuniy o‘chirish kechiktirildi. id={}, sabab={}", last, ex.getErrorCode());
                } catch (RuntimeException ex) {
                    // Each account has its own transaction. Retry failures on the next pass.
                    log.error("Akkauntni yakuniy o‘chirish kechiktirildi. id={}, sabab={}", last, ex.getClass().getSimpleName());
                }
            }
        }
    }

    private record Candidate(String id, LocalDateTime deleted) {}
}
