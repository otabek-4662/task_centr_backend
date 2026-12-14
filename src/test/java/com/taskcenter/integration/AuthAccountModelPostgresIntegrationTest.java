package com.taskcenter.integration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers
@EnabledIf("isDockerAvailable")
class AuthAccountModelPostgresIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");
    private static JdbcTemplate db;

    static boolean isDockerAvailable() {
        boolean available = DockerClientFactory.instance().isDockerAvailable();
        if ("true".equalsIgnoreCase(System.getenv("CI"))) {
            assertThat(available).as("Docker is required for PostgreSQL integration tests in CI").isTrue();
        }
        return available;
    }

    @BeforeAll
    static void migrateLegacyData() {
        var source = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        db = new JdbcTemplate(source);
        Flyway.configure().dataSource(source).target("66").load().migrate();

        db.update("""
                INSERT INTO users(id, name, email, password, role, created_at, telegram_chat_id, blocked, auth_epoch, deleted_at)
                VALUES
                    ('legacy-b', 'legacy-login', 'Legacy.User@gmail.com', 'legacy-hash', 'ADMIN', '2024-01-01',
                     NULL, TRUE, 17, NULL),
                    ('legacy-a', 'telegram-login', 'tg_50001@taskcenter.local', 'telegram-hash', 'USER', '2024-01-01',
                     50001, FALSE, 2, NULL),
                    ('legacy-c', 'deleted-login', 'deleted@example.com', 'deleted-hash', 'USER', '2024-02-01',
                     50002, FALSE, 3, timezone('UTC', now()) - INTERVAL '1 day'),
                    ('legacy-d', 'group-login', 'group@example.com', 'group-hash', 'USER', '2024-02-02',
                     -50003, FALSE, 0, NULL)
                """);
        db.update("INSERT INTO workspaces(id, title, owner_id) VALUES ('legacy-ws', 'Legacy workspace', 'legacy-b')");
        db.update("INSERT INTO workspace_members(workspace_id, user_id, role) VALUES ('legacy-ws', 'legacy-a', 'MEMBER')");
        db.update("""
                INSERT INTO workspace_invitations(id, workspace_id, sender_id, receiver_id, receiver_email, role,
                    status, expires_at, type, token_hash)
                VALUES ('legacy-invite', 'legacy-ws', 'legacy-b', 'legacy-a', 'tg_50001@taskcenter.local', 'MEMBER',
                    'ACCEPTED', '2025-01-01', 'EMAIL', 'legacy-invite-hash')
                """);
        Flyway.configure().dataSource(source).load().migrate();
    }

    @Test
    void migratesHistoricalRecordsWithoutInferringVerifiedGmailOrTelegramCredentials() {
        assertThat(db.queryForList("SELECT id FROM users WHERE id LIKE 'legacy-%' ORDER BY account_number", String.class))
                .containsExactly("legacy-a", "legacy-b", "legacy-c", "legacy-d");
        assertThat(db.queryForList("SELECT account_number FROM users WHERE id LIKE 'legacy-%' ORDER BY account_number", Long.class))
                .containsExactly(1L, 2L, 3L, 4L);
        assertThat(db.queryForMap("SELECT * FROM users WHERE id = 'legacy-b'"))
                .containsEntry("name", "legacy-login")
                .containsEntry("email", "Legacy.User@gmail.com")
                .containsEntry("role", "ADMIN")
                .containsEntry("password", "legacy-hash")
                .containsEntry("blocked", true)
                .containsEntry("auth_epoch", 17L)
                .containsEntry("auth_channel_required", true)
                .containsEntry("auth_credentials_configured", true)
                .containsEntry("auth_trial_expires_at", null);
        assertThat(db.queryForMap("SELECT * FROM users WHERE id = 'legacy-a'"))
                .containsEntry("telegram_chat_id", 50001L)
                .containsEntry("password", "telegram-hash")
                .containsEntry("auth_channel_required", false)
                .containsEntry("auth_credentials_configured", null);
        assertThat(db.queryForMap("SELECT * FROM users WHERE id = 'legacy-c'"))
                .containsEntry("telegram_chat_id", 50002L)
                .hasEntrySatisfying("deleted_at", value -> assertThat(value).isNotNull());
        assertThat(db.queryForMap("SELECT * FROM users WHERE id = 'legacy-d'"))
                .containsEntry("telegram_chat_id", -50003L)
                .containsEntry("auth_channel_required", true);
        assertThat(db.queryForList("""
                SELECT l.user_id, i.identity_key, l.slot, l.verified_at
                FROM account_identity_links l JOIN auth_identities i ON i.id = l.identity_id
                WHERE l.user_id LIKE 'legacy-%' ORDER BY l.user_id
                """)).satisfiesExactly(
                first -> assertThat(first).containsEntry("user_id", "legacy-a").containsEntry("identity_key", "50001")
                        .containsEntry("slot", 1).containsEntry("verified_at", null),
                second -> assertThat(second).containsEntry("user_id", "legacy-c").containsEntry("identity_key", "50002")
                        .containsEntry("slot", 1).containsEntry("verified_at", null));
        assertThat(db.queryForObject("SELECT owner_id FROM workspaces WHERE id = 'legacy-ws'", String.class))
                .isEqualTo("legacy-b");
        assertThat(db.queryForObject("SELECT user_id FROM workspace_members WHERE workspace_id = 'legacy-ws'", String.class))
                .isEqualTo("legacy-a");
        assertThat(db.queryForMap("SELECT * FROM workspace_invitations WHERE id = 'legacy-invite'"))
                .containsEntry("receiver_id", "legacy-a").containsEntry("status", "ACCEPTED")
                .containsEntry("token_hash", "legacy-invite-hash");
    }

    @ParameterizedTest
    @CsvSource({"GMAIL, 2, raceuser@gmail.com", "TELEGRAM, 3, 60001"})
    void simultaneousVerifiedLinksCanFillButCannotExceedTheLimit(String channel, int limit, String key) throws Exception {
        int requests = 8;
        for (int i = 0; i < requests; i++) {
            addAccount(channel + i);
        }

        var barrier = new CyclicBarrier(requests);
        var executor = Executors.newFixedThreadPool(requests);
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (int i = 0; i < requests; i++) {
                String userId = channel + i;
                String identifier = channel.equals("GMAIL") ? "Race.User+" + i + "@GMAIL.COM" : key;
                results.add(executor.submit(() -> {
                    barrier.await(20, TimeUnit.SECONDS);
                    return link(userId, channel, identifier);
                }));
            }

            List<Integer> acceptedSlots = new ArrayList<>();
            for (var result : results) {
                Integer slot = result.get(30, TimeUnit.SECONDS);
                if (slot != null) {
                    acceptedSlots.add(slot);
                }
            }
            assertThat(acceptedSlots).hasSize(limit).doesNotHaveDuplicates();

            assertThat(db.queryForList("""
                    SELECT l.slot FROM account_identity_links l JOIN auth_identities i ON i.id = l.identity_id
                    WHERE i.channel = ? AND i.identity_key = ? ORDER BY l.slot
                    """, Integer.class, channel, key)).containsExactlyElementsOf(acceptedSlots.stream().sorted().toList());
            assertThat(db.queryForObject("""
                    SELECT count(*) FROM auth_identities WHERE channel = ? AND identity_key = ?
                    """, Long.class, channel, key)).isEqualTo(1L);
            assertThat(db.queryForList("SELECT account_number FROM users WHERE id LIKE ? AND NOT auth_channel_required",
                    Long.class, channel + "%"))
                    .hasSize(limit).doesNotHaveDuplicates().allSatisfy(number -> assertThat(number).isGreaterThan(4L));
            assertThat(db.queryForObject("""
                    SELECT count(*) FROM users WHERE id LIKE ? AND auth_channel_required AND account_number IS NULL
                    """, Long.class, channel + "%")).isEqualTo(requests - limit);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void directWritesCannotBypassIdentityAndSlotConstraints() {
        addAccount("constraint-a");
        addAccount("constraint-b");
        assertThat(link("constraint-a", "GMAIL", "Constraints@gmail.com")).isEqualTo(1);
        Long identity = db.queryForObject("""
                SELECT id FROM auth_identities WHERE channel = 'GMAIL' AND identity_key = 'constraints@gmail.com'
                """, Long.class);
        assertThatThrownBy(() -> insertLink("constraint-b", identity, "GMAIL", 3))
                .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("ck_account_identity_slot");
        assertThatThrownBy(() -> insertLink("constraint-b", identity, "GMAIL", 1))
                .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("account_identity_links_identity_id_slot_key");
        assertThatThrownBy(() -> insertLink("constraint-b", identity, "TELEGRAM", 2))
                .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("fk_account_identity_channel");
        assertThatThrownBy(() -> db.update("""
                INSERT INTO auth_identities(channel, identity_key) VALUES ('GMAIL', 'Con.straints+alias@gmail.com')
                """)).isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("ck_auth_identity_canonical");
        assertThatThrownBy(() -> link("constraint-a", "GMAIL", "another@gmail.com"))
                .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("account_identity_links_pkey");
        assertThat(link("constraint-a", "GMAIL", "Con.straints+alias@gmail.com")).isEqualTo(1);
    }

    @Test
    void deletedTelegramAccountStillReservesItsSlot() {
        addAccount("reserved-a");
        addAccount("reserved-b");
        addAccount("reserved-c");

        assertThat(link("reserved-a", "TELEGRAM", "50002")).isEqualTo(2);
        assertThat(link("reserved-b", "TELEGRAM", "50002")).isEqualTo(3);
        assertThat(link("reserved-c", "TELEGRAM", "50002")).isNull();
    }

    @Test
    void successfulVerificationAssignsOneNumberAcrossChannels() {
        addAccount("two-channels");
        assertThat(db.queryForObject("SELECT account_number FROM users WHERE id = 'two-channels'", Long.class)).isNull();

        assertThat(link("two-channels", "GMAIL", "twochannels@gmail.com")).isEqualTo(1);
        Long number = db.queryForObject("SELECT account_number FROM users WHERE id = 'two-channels'", Long.class);
        assertThat(number).isGreaterThan(4L);

        assertThat(link("two-channels", "TELEGRAM", "60002")).isEqualTo(1);
        assertThat(db.queryForObject("SELECT account_number FROM users WHERE id = 'two-channels'", Long.class))
                .isEqualTo(number);
    }

    @Test
    void challengeStoresOnlyAProofHashAndAllowsOneOutstandingProofPerFlow() {
        addAccount("challenge-user");
        link("challenge-user", "GMAIL", "challenge@gmail.com");
        String insert = """
                INSERT INTO auth_challenges(id, flow_id, identity_id, channel, user_id, purpose, method, proof_hash,
                    created_at, expires_at)
                SELECT gen_random_uuid(), '7876dca3-b6db-47db-a880-1a9883fd5a26', id, channel, 'challenge-user',
                    'RESET_PASSWORD', 'CODE', decode(?, 'hex'), '2024-01-01', '2024-01-01 00:10'
                FROM auth_identities WHERE identity_key = 'challenge@gmail.com'
                """;
        assertThatThrownBy(() -> db.update(insert, "1234")).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(db.update(insert, "ab".repeat(32))).isEqualTo(1);
        assertThatThrownBy(() -> db.update(insert, "cd".repeat(32)))
                .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("uk_auth_challenges_open_flow");
        db.update("UPDATE auth_challenges SET revoked_at = created_at WHERE user_id = 'challenge-user'");
        assertThat(db.update(insert, "cd".repeat(32))).isEqualTo(1);
    }

    private static void addAccount(String id) {
        db.update("INSERT INTO users(id, name, email) VALUES (?, ?, ?)", id, id, id + "@taskcenter.local");
    }

    private static Integer link(String user, String channel, String identity) {
        return db.queryForObject("SELECT link_verified_auth_identity(?, ?, ?, ?)", Integer.class,
                user, channel, identity, LocalDateTime.of(2026, 1, 1, 0, 0));
    }

    private static void insertLink(String user, long identity, String channel, int slot) {
        db.update("""
                INSERT INTO account_identity_links(user_id, identity_id, channel, slot, verified_at)
                VALUES (?, ?, ?, ?, TIMESTAMP '2026-01-01')
                """, user, identity, channel, slot);
    }
}
