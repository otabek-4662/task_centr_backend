package com.taskcenter.integration;

import com.taskcenter.model.User;
import com.taskcenter.model.BoardColumn;
import com.taskcenter.model.Direction;
import com.taskcenter.model.Label;
import com.taskcenter.model.Sprint;
import com.taskcenter.repository.ColumnRepository;
import com.taskcenter.repository.DirectionRepository;
import com.taskcenter.repository.LabelRepository;
import com.taskcenter.repository.SprintRepository;
import com.taskcenter.service.ChatPresenceService;
import com.taskcenter.security.JwtTokenProvider;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.dao.DataAccessException;
import com.taskcenter.model.Workspace;
import com.taskcenter.model.RefreshToken;
import com.taskcenter.repository.UserRepository;
import com.taskcenter.repository.WorkspaceRepository;
import com.taskcenter.repository.RefreshTokenRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDateTime;
import java.util.UUID;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@org.springframework.test.annotation.DirtiesContext
@ActiveProfiles("test")
@EnabledIf("isDockerAvailable")
class PostgresTestcontainersIntegrationTest {

    static boolean isDockerAvailable() {
        boolean isCi = "true".equalsIgnoreCase(System.getenv("CI")) || "true".equalsIgnoreCase(System.getProperty("CI"));
        try {
            boolean available = DockerClientFactory.instance().isDockerAvailable();
            if (!available && isCi) {
                org.junit.jupiter.api.Assertions.fail("CI muhitida (CI=true) Docker mavjud bo'lishi shart, lekin Testcontainers Docker'ni topa olmadi");
            }
            return available;
        } catch (org.opentest4j.AssertionFailedError afe) {
            throw afe;
        } catch (Throwable t) {
            if (isCi) {
                org.junit.jupiter.api.Assertions.fail("CI muhitida (CI=true) Docker mavjud bo'lishi shart, lekin xatolik yuz berdi: " + t.getMessage());
            }
            return false;
        }
    }

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine")
            .withDatabaseName("testdb")
            .withUsername("testuser")
            .withPassword("testpass");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.jpa.properties.hibernate.dialect", () -> "org.hibernate.dialect.PostgreSQLDialect");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.flyway.locations", () -> "classpath:db/migration");
        registry.add("spring.flyway.baseline-on-migrate", () -> "false");
        registry.add("spring.autoconfigure.exclude", () -> "");
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private ChatPresenceService presenceService;

    @Autowired
    private org.flywaydb.core.Flyway flyway;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private MeterRegistry meterRegistry;

    @Autowired
    private com.zaxxer.hikari.HikariDataSource dataSource;

    @Test
    void readinessReturns503WithinRenderDeadlineWhenPoolIsExhausted() throws Exception {
        var checkedOut = new java.util.ArrayList<java.sql.Connection>();
        try {
            for (int i = 0; i < dataSource.getMaximumPoolSize(); i++) {
                checkedOut.add(dataSource.getConnection());
            }
            long start = System.nanoTime();
            mvc.perform(get("/actuator/health/readiness")).andExpect(status().isServiceUnavailable());
            assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) < 5000);
            mvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk());
        } finally {
            for (var connection : checkedOut) {
                connection.close();
            }
        }
        mvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk());
    }

    @Test
    void workspaceListContractsAndWarmDatabaseTimings(
            @Autowired DirectionRepository directions, @Autowired ColumnRepository columns,
            @Autowired SprintRepository sprints, @Autowired LabelRepository labels) throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        User owner = userRepository.save(User.builder().name("api_owner_" + suffix)
                .password("synthetic").fullName("API Owner").role(User.Role.USER).build());
        User outsider = userRepository.save(User.builder().name("api_outsider_" + suffix)
                .password("synthetic").fullName("API Outsider").role(User.Role.USER).build());
        Workspace workspace = workspaceRepository.save(Workspace.builder().title("API Profile " + suffix)
                .ownerId(owner.getId()).build());
        directions.save(Direction.builder().workspaceId(workspace.getId()).name("Direction").build());
        columns.save(BoardColumn.builder().workspaceId(workspace.getId()).title("Column").order(1).build());
        sprints.save(Sprint.builder().workspaceId(workspace.getId()).name("Sprint").build());
        labels.save(Label.builder().workspaceId(workspace.getId()).name("Label").color("#3B82F6").build());
        for (User user : List.of(owner, outsider)) {
            assertEquals(1, jdbcTemplate.queryForObject(
                    "SELECT link_verified_auth_identity(?, 'GMAIL', ?, LOCALTIMESTAMP)",
                    Integer.class, user.getId(), user.getName().replace("_", "") + "@gmail.com"));
        }
        String ownerAuth = "Bearer " + jwtTokenProvider.generateTokenFromUser(owner);
        String outsiderAuth = "Bearer " + jwtTokenProvider.generateTokenFromUser(outsider);

        var statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        boolean previouslyEnabled = statistics.isStatisticsEnabled();
        statistics.setStatisticsEnabled(true);
        try {
            for (String endpoint : List.of("directions", "columns", "sprints", "labels", "members")) {
                String path = "/api/workspaces/" + workspace.getId() + "/" + endpoint;
                mvc.perform(get(path).header("Authorization", outsiderAuth)).andExpect(status().isForbidden());
                for (int i = 0; i < 5; i++) {
                    assertWorkspaceList(path, ownerAuth);
                }

                Timer acquisition = meterRegistry.find("hikaricp.connections.acquire").timer();
                assertNotNull(acquisition, "Hikari acquisition timing must be registered");
                long acquisitionsBefore = acquisition.count();
                double poolMsBefore = acquisition.totalTime(TimeUnit.MILLISECONDS);
                long statementsBefore = statistics.getPrepareStatementCount();
                long[] elapsedNanos = new long[25];
                for (int i = 0; i < elapsedNanos.length; i++) {
                    long start = System.nanoTime();
                    assertWorkspaceList(path, ownerAuth);
                    elapsedNanos[i] = System.nanoTime() - start;
                }
                Arrays.sort(elapsedNanos);
                long acquisitions = acquisition.count() - acquisitionsBefore;
                double meanAcquireMs = acquisitions == 0 ? 0
                        : (acquisition.totalTime(TimeUnit.MILLISECONDS) - poolMsBefore) / acquisitions;
                System.out.printf(java.util.Locale.ROOT,
                        "workspace-list %s: statements/request=%.2f pool-acquisitions=%d pool-acquire-mean-ms=%.3f warm-p95-ms=%.2f%n",
                        endpoint, (statistics.getPrepareStatementCount() - statementsBefore) / (double) elapsedNanos.length,
                        acquisitions, meanAcquireMs,
                        elapsedNanos[(int) Math.ceil(0.95 * elapsedNanos.length) - 1] / 1_000_000.0);
            }
        } finally {
            statistics.setStatisticsEnabled(previouslyEnabled);
        }
    }

    private void assertWorkspaceList(String path, String authorization) throws Exception {
        mvc.perform(get(path).header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    @Test
    void syntheticApiRolesAreDeniedWhileSpringJdbcCanReadAndWrite() {
        jdbcTemplate.execute("CREATE SCHEMA access_fixture");
        jdbcTemplate.execute("CREATE TABLE access_fixture.example (id integer PRIMARY KEY)");
        jdbcTemplate.execute("CREATE ROLE fixture_anon LOGIN PASSWORD 'synthetic'");
        jdbcTemplate.execute("CREATE ROLE fixture_authenticated LOGIN PASSWORD 'synthetic'");
        jdbcTemplate.execute("CREATE ROLE fixture_spring LOGIN PASSWORD 'synthetic'");
        jdbcTemplate.execute("GRANT USAGE ON SCHEMA access_fixture TO fixture_anon, fixture_authenticated, fixture_spring");
        jdbcTemplate.execute("GRANT SELECT, INSERT ON access_fixture.example TO fixture_spring");

        JdbcTemplate spring = fixtureJdbc("fixture_spring");
        assertEquals(1, spring.update("INSERT INTO access_fixture.example VALUES (1)"));
        assertEquals(1, spring.queryForObject("SELECT id FROM access_fixture.example", Integer.class));

        for (String role : List.of("fixture_anon", "fixture_authenticated")) {
            JdbcTemplate unauthorized = fixtureJdbc(role);
            var read = assertThrows(DataAccessException.class,
                    () -> unauthorized.queryForObject("SELECT id FROM access_fixture.example", Integer.class));
            var write = assertThrows(DataAccessException.class,
                    () -> unauthorized.update("INSERT INTO access_fixture.example VALUES (2)"));
            assertEquals("42501", assertInstanceOf(java.sql.SQLException.class, read.getMostSpecificCause()).getSQLState());
            assertEquals("42501", assertInstanceOf(java.sql.SQLException.class, write.getMostSpecificCause()).getSQLState());
        }
    }

    private JdbcTemplate fixtureJdbc(String username) {
        return new JdbcTemplate(new DriverManagerDataSource(postgres.getJdbcUrl(), username, "synthetic"));
    }

    @Test
    void appliedV64ChecksumMismatchPreventsMigration() {
        flyway.validate();
        assertEquals(0, flyway.migrate().migrationsExecuted);
        int checksum = jdbcTemplate.queryForObject(
                "SELECT checksum FROM flyway_schema_history WHERE version = '64'", Integer.class);
        int mismatched = checksum ^ 1;
        jdbcTemplate.update("UPDATE flyway_schema_history SET checksum = ? WHERE version = '64'", mismatched);
        try {
            assertThrows(org.flywaydb.core.api.exception.FlywayValidateException.class, flyway::migrate);
            assertTrue(flyway.validateWithResult().invalidMigrations.stream().anyMatch(migration ->
                    "64".equals(migration.version) && migration.errorDetails.errorCode ==
                            org.flywaydb.core.api.CoreErrorCode.CHECKSUM_MISMATCH));
            assertEquals(mismatched, jdbcTemplate.queryForObject(
                    "SELECT checksum FROM flyway_schema_history WHERE version = '64'", Integer.class));
        } finally {
            jdbcTemplate.update("UPDATE flyway_schema_history SET checksum = ? WHERE version = '64'", checksum);
        }
        flyway.validate();
    }

    @Test
    void presenceInsertsWithDerivedIdAndTracksSessions() {
        String username = "presence_" + UUID.randomUUID().toString().substring(0, 8);
        User user = userRepository.save(User.builder().name(username).fullName("Presence Test")
                .password("synthetic").role(User.Role.USER).build());

        jdbcTemplate.execute("ALTER TABLE user_presence ADD CONSTRAINT fixture_reject_online CHECK (NOT is_online) NOT VALID");
        try {
            assertThrows(RuntimeException.class, () -> presenceService.userConnected(user.getId(), "failed-tab"));
            assertEquals(0, jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM user_presence WHERE user_id = ?", Integer.class, user.getId()));
        } finally {
            jdbcTemplate.execute("ALTER TABLE user_presence DROP CONSTRAINT fixture_reject_online");
        }
        assertFalse(presenceService.userDisconnected(user.getId(), "failed-tab"));
        assertTrue(presenceService.userConnected(user.getId(), "tab-a"));
        assertEquals(Boolean.TRUE, jdbcTemplate.queryForObject(
                "SELECT is_online FROM user_presence WHERE user_id = ?", Boolean.class, user.getId()));
        assertFalse(presenceService.userConnected(user.getId(), "tab-b"));
        assertFalse(presenceService.userDisconnected(user.getId(), "tab-a"));
        assertFalse(presenceService.userDisconnected(user.getId(), "tab-a"));
        assertTrue(presenceService.isOnline(username));
        assertTrue(presenceService.userDisconnected(user.getId(), "tab-b"));
        assertFalse(presenceService.isOnline(username));

        assertTrue(presenceService.userConnected(user.getId(), "tab-c"));
        assertTrue(presenceService.userDisconnected(user.getId(), "tab-c"));
        assertFalse(presenceService.isOnline(username));
    }

    @Autowired
    private org.springframework.transaction.PlatformTransactionManager transactionManager;

    @Autowired
    private com.taskcenter.repository.UserPresenceRepository presenceRepository;

    @Autowired
    private jakarta.persistence.EntityManager sharedEntityManager;

    @Autowired
    private org.springframework.beans.factory.ObjectProvider<com.taskcenter.service.ChatService> chatService;

    @Test
    void rollingReplacementAndLateDisconnectKeepTheOtherInstancesSessionOnline() {
        User user = createPresenceUser();
        String username = user.getUsername();
        ChatPresenceService oldInstance = newPresenceInstance();
        ChatPresenceService replacement = newPresenceInstance();

        assertTrue(oldInstance.userConnected(user.getId(), "old"));
        replacement.maintainSessions();
        assertTrue(replacement.isOnline(username));
        assertFalse(replacement.userConnected(user.getId(), "new"));
        assertFalse(oldInstance.userDisconnected(user.getId(), "old"));
        assertTrue(replacement.isOnline(username));
        assertFalse(oldInstance.userDisconnected(user.getId(), "old"));
        assertTrue(replacement.userDisconnected(user.getId(), "new"));
        assertFalse(oldInstance.isOnline(username));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void failedLastDisconnectIsRetriedWithoutOverwritingReconnect(boolean reconnect) {
        User user = createPresenceUser();
        String username = user.getUsername();
        ChatPresenceService oldInstance = newPresenceInstance();
        ChatPresenceService replacement = newPresenceInstance();
        assertTrue(oldInstance.userConnected(user.getId(), "old"));
        jdbcTemplate.execute("ALTER TABLE user_presence ADD CONSTRAINT fixture_reject_offline CHECK (is_online) NOT VALID");
        try {
            assertFalse(oldInstance.userDisconnected(user.getId(), "old"));
            assertTrue(replacement.isOnline(username));
            assertEquals(1, sessionCount(user));
        } finally {
            jdbcTemplate.execute("ALTER TABLE user_presence DROP CONSTRAINT fixture_reject_offline");
        }

        if (reconnect) {
            assertFalse(replacement.userConnected(user.getId(), "new"));
        }
        oldInstance.maintainSessions();
        assertEquals(reconnect ? 1 : 0, sessionCount(user));
        assertEquals(reconnect, replacement.isOnline(username));
        if (reconnect) {
            assertTrue(replacement.userDisconnected(user.getId(), "new"));
            assertFalse(oldInstance.isOnline(username));
        }
    }

    @Test
    void abandonedSessionExpiresWithoutOverwritingAnotherInstancesSession() {
        User user = createPresenceUser();
        String username = user.getUsername();
        ChatPresenceService oldInstance = newPresenceInstance();
        ChatPresenceService replacement = newPresenceInstance();
        assertTrue(oldInstance.userConnected(user.getId(), "old"));
        String oldLease = jdbcTemplate.queryForObject(
                "SELECT id FROM user_presence_sessions WHERE user_id = ?", String.class, user.getId());
        assertFalse(replacement.userConnected(user.getId(), "new"));
        jdbcTemplate.update("UPDATE user_presence_sessions SET expires_at = CURRENT_TIMESTAMP - INTERVAL '1 minute' WHERE id = ?",
                oldLease);

        replacement.maintainSessions();
        assertTrue(replacement.isOnline(username));
        jdbcTemplate.update("UPDATE user_presence_sessions SET expires_at = CURRENT_TIMESTAMP - INTERVAL '1 minute' WHERE user_id = ?",
                user.getId());

        newPresenceInstance().maintainSessions();
        assertFalse(replacement.isOnline(username));
        assertEquals(0, sessionCount(user));
    }

    private User createPresenceUser() {
        return userRepository.save(User.builder().name("presence_" + UUID.randomUUID().toString().substring(0, 8))
                .fullName("Presence Test").password("synthetic").role(User.Role.USER).build());
    }

    private ChatPresenceService newPresenceInstance() {
        return new ChatPresenceService(presenceRepository, userRepository, sharedEntityManager, transactionManager, chatService);
    }

    private int sessionCount(User user) {
        return jdbcTemplate.queryForObject(
                "SELECT count(*) FROM user_presence_sessions WHERE user_id = ?", Integer.class, user.getId());
    }

    @Test
    @DisplayName("PostgreSQL Testcontainers: Flyway migratsiyalari va asosiy jadvallar mavjudligini tekshirish")
    void testFlywayMigrationsAppliedToRealPostgres() {
        assertTrue(postgres.isRunning(), "PostgreSQL konteyneri ishlab turishi kerak");

        // Flyway migratsiyalari natijasida jadvallar yaratilganini tekshiramiz
        Integer userTableCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_name = 'users'", Integer.class);
        assertEquals(1, userTableCount);

        Integer shedlockTableCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_name = 'shedlock'", Integer.class);
        assertEquals(1, shedlockTableCount, "ShedLock jadvali real PostgreSQL da mavjud bo'lishi kerak");

        // V49 migratsiyasi: refresh_tokens jadvalidagi yangi ustunlar
        Integer revokedColCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns WHERE table_name = 'refresh_tokens' AND column_name = 'revoked'", Integer.class);
        assertEquals(1, revokedColCount, "refresh_tokens.revoked ustuni PostgreSQL da mavjud bo'lishi kerak");

        assertEquals(5, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM platform_settings", Integer.class));
        assertEquals(Boolean.FALSE, jdbcTemplate.queryForObject(
                "SELECT enabled FROM platform_settings WHERE name = 'MAINTENANCE'", Boolean.class));
    }

    @Test
    @DisplayName("PostgreSQL Testcontainers: Haqiqiy bazada User, Workspace va Refresh Token operatsiyalari")
    void testRealDatabaseEntityPersistence() {
        // 1. Yangi foydalanuvchi saqlash
        User user = User.builder()
                .name("pg_user_" + UUID.randomUUID().toString().substring(0, 8))
                .fullName("Postgres Test User")
                .password("hashed_pwd")
                .role(User.Role.USER)
                .build();
        User savedUser = userRepository.save(user);
        assertNotNull(savedUser.getId());

        // 2. Real PostgreSQL da Refresh Token va rotatsiya
        RefreshToken token = RefreshToken.builder()
                .userId(savedUser.getId())
                .token(UUID.randomUUID().toString())
                .expiryDate(LocalDateTime.now().plusDays(30))
                .revoked(false)
                .build();
        RefreshToken savedToken = refreshTokenRepository.save(token);
        assertNotNull(savedToken.getId());
        assertFalse(savedToken.getRevoked());

        // Tokenni bekor qilish (Revoke)
        savedToken.setRevoked(true);
        savedToken.setReplacedByToken("new-rotated-token-123");
        refreshTokenRepository.save(savedToken);

        RefreshToken updatedToken = refreshTokenRepository.findById(savedToken.getId()).orElseThrow();
        assertTrue(updatedToken.getRevoked());
        assertEquals("new-rotated-token-123", updatedToken.getReplacedByToken());
    }

    @Test
    @DisplayName("PostgreSQL Testcontainers: V53/V54 migratsiyalari va workspace_invitations EXPIRED status CHECK cheklovi tekshiruvi")
    void testV53V54MigrationsAndStatusConstraintInPostgres() {
        assertTrue(postgres.isRunning(), "PostgreSQL konteyneri ishlab turishi kerak");

        // 1. V53 migratsiyasi ustunlari mavjudligini tekshirish
        Integer typeCol = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns WHERE table_name = 'workspace_invitations' AND column_name = 'type'", Integer.class);
        assertEquals(1, typeCol, "workspace_invitations.type ustuni mavjud bo'lishi kerak");

        Integer tokenHashCol = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns WHERE table_name = 'workspace_invitations' AND column_name = 'token_hash'", Integer.class);
        assertEquals(1, tokenHashCol, "workspace_invitations.token_hash ustuni mavjud bo'lishi kerak");

        Integer maxUsesCol = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns WHERE table_name = 'workspace_invitations' AND column_name = 'max_uses'", Integer.class);
        assertEquals(1, maxUsesCol, "workspace_invitations.max_uses ustuni mavjud bo'lishi kerak");

        Integer useCountCol = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns WHERE table_name = 'workspace_invitations' AND column_name = 'use_count'", Integer.class);
        assertEquals(1, useCountCol, "workspace_invitations.use_count ustuni mavjud bo'lishi kerak");

        Integer deliveryCol = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns WHERE table_name = 'workspace_invitations' AND column_name = 'email_delivery_status'", Integer.class);
        assertEquals(1, deliveryCol, "workspace_invitations.email_delivery_status ustuni mavjud bo'lishi kerak");

        // 2. V54 migratsiyasi: telegram_pending_chat_invites jadvali
        Integer pendingChatTable = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_name = 'telegram_pending_chat_invites'", Integer.class);
        assertEquals(1, pendingChatTable, "telegram_pending_chat_invites jadvali mavjud bo'lishi kerak");

        // 3. V37 / V54 dagi status ustunida EXPIRED qiymatini qabul qilishini tekshirish
        String userId = UUID.randomUUID().toString();
        String wsId = UUID.randomUUID().toString();
        String invId = UUID.randomUUID().toString();

        jdbcTemplate.update("INSERT INTO users (id, name, full_name, email, password, role) VALUES (?, ?, ?, ?, ?, ?)",
                userId, "u_" + invId.substring(0, 8), "User " + invId.substring(0, 4), "user_" + invId.substring(0, 8) + "@test.com", "hash", "USER");
        jdbcTemplate.update("INSERT INTO workspaces (id, title, owner_id) VALUES (?, ?, ?)",
                wsId, "Integration Workspace", userId);

        // EXPIRED statusi bilan to'g'ridan-to'g'ri INSERT qilish — hech qanday CHECK cheklovi to'sqinlik qilmasligi kerak
        assertDoesNotThrow(() -> {
            jdbcTemplate.update(
                    "INSERT INTO workspace_invitations (id, workspace_id, sender_id, role, status, expires_at, type, token_hash, use_count, email_delivery_status) " +
                    "VALUES (?, ?, ?, ?, 'EXPIRED', NOW() - INTERVAL '1 day', 'LINK', ?, 0, 'NOT_APPLICABLE')",
                    invId, wsId, userId, "MEMBER", "hash_" + invId);
        }, "Real PostgreSQL da EXPIRED statusi to'siqsiz qabul qilinishi kerak");

        // Mavjud PENDING taklifni EXPIRED ga UPDATE qilish (V54 logikasi)
        String invPendingId = UUID.randomUUID().toString();
        jdbcTemplate.update(
                "INSERT INTO workspace_invitations (id, workspace_id, sender_id, role, status, expires_at, type, token_hash, use_count, email_delivery_status) " +
                "VALUES (?, ?, ?, ?, 'PENDING', NOW() - INTERVAL '2 hours', 'LINK', ?, 0, 'NOT_APPLICABLE')",
                invPendingId, wsId, userId, "MEMBER", "hash_" + invPendingId);

        int updated = jdbcTemplate.update(
                "UPDATE workspace_invitations SET status = 'EXPIRED' WHERE id = ? AND expires_at < NOW()", invPendingId);
        assertEquals(1, updated, "Eski taklif statusi EXPIRED ga muvaffaqiyatli o'zgarishi kerak");

        // 4. Atomik use_count oshirish operatsiyasi real PostgreSQL da to'g'ri ishlashi
        String invLinkId = UUID.randomUUID().toString();
        jdbcTemplate.update(
                "INSERT INTO workspace_invitations (id, workspace_id, sender_id, role, status, expires_at, type, token_hash, max_uses, use_count, email_delivery_status) " +
                "VALUES (?, ?, ?, ?, 'PENDING', NOW() + INTERVAL '7 days', 'LINK', ?, 3, 0, 'NOT_APPLICABLE')",
                invLinkId, wsId, userId, "MEMBER", "hash_" + invLinkId);

        int row1 = jdbcTemplate.update(
                "UPDATE workspace_invitations SET use_count = use_count + 1 WHERE id = ? AND use_count < max_uses", invLinkId);
        int row2 = jdbcTemplate.update(
                "UPDATE workspace_invitations SET use_count = use_count + 1 WHERE id = ? AND use_count < max_uses", invLinkId);
        int row3 = jdbcTemplate.update(
                "UPDATE workspace_invitations SET use_count = use_count + 1 WHERE id = ? AND use_count < max_uses", invLinkId);
        int row4 = jdbcTemplate.update(
                "UPDATE workspace_invitations SET use_count = use_count + 1 WHERE id = ? AND use_count < max_uses", invLinkId);

        assertEquals(1, row1);
        assertEquals(1, row2);
        assertEquals(1, row3);
        assertEquals(0, row4, "Limit (3) ga yetganda 4-yangilash 0 qaytarishi kerak");

        Integer finalUseCount = jdbcTemplate.queryForObject(
                "SELECT use_count FROM workspace_invitations WHERE id = ?", Integer.class, invLinkId);
        assertEquals(3, finalUseCount);

        // 5. V55 migratsiyasi: workspace_members da (workspace_id, user_id) unique/primary key cheklovi mavjudligini tekshirish
        Integer memberConstraintCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pg_constraint WHERE conrelid = 'workspace_members'::regclass AND contype IN ('u', 'p')", Integer.class);
        assertTrue(memberConstraintCount != null && memberConstraintCount >= 1, "workspace_members da (workspace_id, user_id) bo'yicha cheklov bo'lishi kerak");
    }
}
