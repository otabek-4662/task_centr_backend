package com.taskcenter.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/** Runs the same HTTP/transaction contract with the real Flyway chain in a fresh local database. */
@EnabledIfEnvironmentVariable(named = "CHOY_RC3_PG_JDBC",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/choy_rc3_test")
class TelegramAndroidAttemptPostgresTest extends TelegramAndroidAttemptTest {
    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("CHOY_RC3_PG_JDBC"));
        registry.add("spring.datasource.username", () -> "choy_rc3_test");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.jpa.properties.hibernate.dialect", () -> "org.hibernate.dialect.PostgreSQLDialect");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.flyway.locations", () -> "classpath:db/migration");
        registry.add("spring.flyway.baseline-on-migrate", () -> "false");
        registry.add("spring.autoconfigure.exclude", () -> "");
    }

    @Test
    void flywayAppliedTheAttemptSchema() {
        Boolean applied = db.queryForObject("""
                SELECT success FROM flyway_schema_history WHERE version='83'
                """, Boolean.class);
        assertThat(applied).isTrue();
    }
}
