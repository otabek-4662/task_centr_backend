package com.taskcenter.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
class TelegramJobClaimTest {

    @Autowired
    private TelegramReminderLogRepository reminders;

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void globalJobClaimIgnoresDuplicateKey() {
        String key = "test-claim-" + UUID.randomUUID();
        try {
            assertThat(reminders.claimLogKey(key, "GLOBAL_JOB_LOCK")).isEqualTo(1);
            assertThat(reminders.claimLogKey(key, "GLOBAL_JOB_LOCK")).isZero();
        } finally {
            reminders.deleteByLogKey(key);
        }
    }
}
