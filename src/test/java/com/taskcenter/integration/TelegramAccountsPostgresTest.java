package com.taskcenter.integration;

import com.taskcenter.service.TelegramLoginService;
import com.taskcenter.security.TelegramProfile;
import com.taskcenter.exception.ConflictException;
import org.springframework.web.server.ResponseStatusException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Testcontainers
@org.springframework.test.annotation.DirtiesContext
@ActiveProfiles("test")
@EnabledIf("isDockerAvailable")
class TelegramAccountsPostgresTest {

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
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine")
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


    @Autowired TelegramLoginService login;
    @Autowired com.taskcenter.service.TelegramAccounts accounts;
    @Autowired JdbcTemplate db;

    @Test
    void unlinkCannotStrandTelegramOnlyAccountButVerifiedGmailProvidesRecovery() {
        var profile = new TelegramProfile(804331, "Fixture", null, null);
        var created = login.start(profile);
        String id = created.user().getId();
        assertThrows(ConflictException.class, () -> accounts.unlink(id, profile.id()));
        assertEquals(profile.id(), db.queryForObject("SELECT telegram_chat_id FROM users WHERE id=?", Long.class, id));
        assertEquals(1L, db.queryForObject("SELECT count(*) FROM account_identity_links WHERE user_id=? AND channel='TELEGRAM'", Long.class, id));
        assertNotNull(db.queryForObject("SELECT link_verified_auth_identity(?, 'GMAIL', ?, ?)",
                Integer.class, id, "fixture-unlink@gmail.com", com.taskcenter.util.AppTime.nowUtc()));
        accounts.unlink(id, null);
        assertNull(db.queryForObject("SELECT telegram_chat_id FROM users WHERE id=?", Long.class, id));
        assertEquals(0L, db.queryForObject("SELECT count(*) FROM account_identity_links WHERE user_id=? AND channel='TELEGRAM'", Long.class, id));
        assertFalse(Boolean.TRUE.equals(db.queryForObject("SELECT auth_channel_required FROM users WHERE id=?", Boolean.class, id)));
    }

    @Test
    void threeAccountsShareIdentityAndOnlyOwnedAccountsCanBeSelected() {
        var profile = new TelegramProfile(804321, "Ism", "username", "https://example.test/photo.png");
        var first = login.start(profile);
        assertNotNull(first.token());
        var second = login.add(profile, first.user().getId());
        var third = login.add(profile, first.user().getId());
        org.junit.jupiter.api.Assertions.assertThrows(ConflictException.class,
                () -> login.add(profile, first.user().getId()));
        var choice = login.start(profile);
        assertNull(choice.token());
        assertEquals(3, choice.accounts().size());
        assertTrue(choice.accounts().stream().allMatch(account -> account.accountNumber() != null));
        var outsider = login.start(new TelegramProfile(804322, "Ism", null, null));
        assertThrows(ResponseStatusException.class,
                () -> login.select(choice.flowId(), outsider.user().getId(), null));
        var pending = login.selectLogin(choice.flowId(), second.getUser().getId(), null);
        assertEquals("VERIFY_DEVICE", pending.nextAction());
        assertNull(pending.session());
        assertEquals(second.getUser().getId(), db.queryForObject(
                "select user_id from auth_login_flows where id=?", String.class, pending.flowId()));
        assertThrows(ResponseStatusException.class,
                () -> login.select(choice.flowId(), third.getUser().getId(), null));
        assertEquals(3L, db.queryForObject("""
                select count(*) from account_identity_links l join auth_identities i on i.id=l.identity_id
                where i.channel='TELEGRAM' and i.identity_key='804321'
                """, Long.class));
        assertEquals("username", db.queryForObject(
                "select telegram_username from auth_identities where channel='TELEGRAM' and identity_key='804321'", String.class));
        var web = login.browser(profile);
        assertThrows(ResponseStatusException.class, () -> login.select(web.flowId(), first.user().getId(), null));
        var selected = login.selectLogin(web.flowId(), first.user().getId(), web.flowId());
        assertEquals("VERIFY_DEVICE", selected.nextAction());
        assertNull(selected.session());
        assertEquals(first.user().getId(), db.queryForObject(
                "select user_id from auth_login_flows where id=?", String.class, selected.flowId()));
    }
}
