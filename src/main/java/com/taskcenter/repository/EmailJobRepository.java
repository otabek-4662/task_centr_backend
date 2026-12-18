package com.taskcenter.repository;

import com.taskcenter.model.EmailJob;
import com.taskcenter.model.EmailJobStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

public interface EmailJobRepository extends JpaRepository<EmailJob, String> {

    @Query("SELECT j FROM EmailJob j WHERE j.status = :status AND j.nextAttemptAt <= :now ORDER BY j.createdAt ASC")
    List<EmailJob> findReadyJobs(
            @Param("status") EmailJobStatus status,
            @Param("now") LocalDateTime now,
            Pageable pageable
    );

    long countByStatus(EmailJobStatus status);

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("UPDATE EmailJob j SET j.status = :newStatus, j.attempts = j.attempts + 1, j.updatedAt = :now WHERE j.id = :id AND j.status = :expectedStatus AND j.attempts = :attempts AND j.nextAttemptAt <= :now")
    int claimJobAtomic(
            @Param("id") String id,
            @Param("expectedStatus") EmailJobStatus expectedStatus,
            @Param("attempts") int attempts,
            @Param("newStatus") EmailJobStatus newStatus,
            @Param("now") LocalDateTime now
    );

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("UPDATE EmailJob j SET " +
           "j.attempts = j.attempts + 1, " +
           "j.status = CASE WHEN (j.attempts + 1 >= j.maxAttempts) THEN :failedStatus ELSE :pendingStatus END, " +
           "j.lastError = CASE WHEN (j.attempts + 1 >= j.maxAttempts) THEN 'Max retry attempts reached (stuck in PROCESSING)' ELSE j.lastError END, " +
           "j.updatedAt = :now " +
           "WHERE j.status = :processingStatus AND j.updatedAt <= :threshold")
    int recoverStuckProcessingJobs(
            @Param("processingStatus") EmailJobStatus processingStatus,
            @Param("pendingStatus") EmailJobStatus pendingStatus,
            @Param("failedStatus") EmailJobStatus failedStatus,
            @Param("threshold") LocalDateTime threshold,
            @Param("now") LocalDateTime now
    );

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("UPDATE EmailJob j SET j.status=:status, j.sentAt=:sentAt, j.lastError=:error, " +
            "j.templateData='{}', j.updatedAt=:now WHERE j.id=:id AND j.attempts=:attempts " +
            "AND j.status=com.taskcenter.model.EmailJobStatus.PROCESSING")
    int finishGmailChallenge(@Param("id") String id, @Param("attempts") int attempts,
            @Param("status") EmailJobStatus status, @Param("sentAt") LocalDateTime sentAt,
            @Param("error") String error, @Param("now") LocalDateTime now);

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("UPDATE EmailJob j SET j.templateData='{}' WHERE j.templateName='email/gmail_verification' " +
            "AND j.status IN (com.taskcenter.model.EmailJobStatus.SENT, com.taskcenter.model.EmailJobStatus.FAILED) " +
            "AND j.templateData <> '{}'")
    int clearTerminalGmailPayloads();

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("""
           UPDATE EmailJob j SET j.status=com.taskcenter.model.EmailJobStatus.PENDING,
           j.nextAttemptAt=:next, j.lastError=:error, j.updatedAt=:now
           WHERE j.id=:id AND j.attempts=:attempt AND j.attempts < j.maxAttempts
             AND j.status=com.taskcenter.model.EmailJobStatus.PROCESSING
           """)
    int retryChallenge(@Param("id") String id, @Param("attempt") int attempt,
                       @Param("error") String error, @Param("now") LocalDateTime now,
                       @Param("next") LocalDateTime next);
}
