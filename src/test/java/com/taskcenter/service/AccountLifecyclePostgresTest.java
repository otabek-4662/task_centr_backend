package com.taskcenter.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.taskcenter.base.AuthPostgresTest;
import com.taskcenter.dto.CommentDto;
import com.taskcenter.exception.ConflictException;
import com.taskcenter.model.User;
import com.taskcenter.repository.CommentRepository;
import com.taskcenter.repository.UserRepository;
import com.taskcenter.security.JwtTokenProvider;
import com.taskcenter.util.AppTime;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"SUPER_ADMIN_USER_ID=stage-eight", "app.auth.cleanup-cron=-"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AccountLifecyclePostgresTest extends AuthPostgresTest {
    static final String ADMIN = "stage-eight";
    static final String USERS = "/api/admin/users/";
    static final String REPORT = "/api/admin/email-delivery";
    static final Instant START = Instant.parse("2026-12-01T00:00:00Z");
    static final Instant DEADLINE = START.plus(7, ChronoUnit.DAYS);
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate db;
    @Autowired TransactionTemplate tx;
    @Autowired UserRepository users;
    @Autowired CommentRepository comments;
    @Autowired JwtTokenProvider jwt;
    @Autowired AccountLifecycleService accounts;
    @Autowired AccountCleanupService cleanup;
    @Autowired ChatService chat;
    @MockBean EmailService mail;
    @MockBean TelegramNotificationService telegram;
    User actor;
    String auth;

    void at(Instant time) { AppTime.setClock(Clock.fixed(time, ZoneOffset.UTC)); }

    @BeforeEach void setup() {
        at(START);
        actor = users.findById(ADMIN).orElseGet(() -> account(ADMIN));
        auth = passwordToken(actor);
    }

    @AfterEach void reset() { AppTime.resetClock(); }

    User account(String id) {
        db.update("""
                INSERT INTO users(id,name,email,password,role,auth_channel_required)
                VALUES (?,?,?,'fixture','ADMIN',false)
                """, id, id, id + "@example.test");
        return users.findById(id).orElseThrow();
    }

    String passwordToken(User user) {
        return "Bearer " + jwt.generateToken(new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
    }

    Integer gmail(String id, String gmail) {
        return db.queryForObject("SELECT link_verified_auth_identity(?, 'GMAIL', ?, ?)",
                Integer.class, id, gmail, AppTime.nowUtc());
    }

    int count(String sql, Object... args) {
        return db.queryForObject("SELECT count(*) FROM " + sql, Integer.class, args);
    }

    String session(User user) {
        UUID device = UUID.randomUUID(), sid = UUID.randomUUID();
        db.update("INSERT INTO auth_devices VALUES (?,?,?,0,?)", device, user.getId(), device.toString(), AppTime.nowUtc().plusDays(30));
        db.update("""
                INSERT INTO auth_sessions VALUES (?,?,?,0,'test','test','test','test',?,?,NULL)
                """, sid, user.getId(), device, AppTime.nowUtc(), AppTime.nowUtc().plusDays(30));
        db.update("INSERT INTO refresh_tokens(id,user_id,token,expiry_date,session_id) VALUES (?,?,?,?,?)",
                sid.toString(), user.getId(), sid.toString(), AppTime.nowUtc().plusDays(30), sid);
        return "Bearer " + jwt.sessionToken(user, true, sid);
    }

    void workspace(String id, String owner) {
        db.update("INSERT INTO workspaces(id,title,owner_id) VALUES (?,?,?)", id, id, owner);
    }

    @Test void onlyPasswordSuperAdminCanManageAccountsAndReadDelivery() throws Exception {
        User ordinary = account("ordinary");
        mvc.perform(get(REPORT)).andExpect(status().isUnauthorized());
        for (String denied : new String[]{passwordToken(ordinary), "Bearer " + jwt.generateTokenFromUser(actor)}) {
            mvc.perform(get(REPORT).header("Authorization", denied)).andExpect(status().isForbidden());
            mvc.perform(delete(USERS+"ordinary").header("Authorization", denied)).andExpect(status().isForbidden());
            mvc.perform(post(USERS+"ordinary/restore").header("Authorization", denied)).andExpect(status().isForbidden());
            mvc.perform(post(USERS+"ordinary/delete-with-transfer").header("Authorization", denied)
                    .contentType(APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
            mvc.perform(put("/api/admin/control/users/ordinary/blocked").header("Authorization", denied)
                    .contentType(APPLICATION_JSON).content("{\"enabled\":true,\"confirmed\":true}")).andExpect(status().isForbidden());
        }
        mvc.perform(delete(USERS+ADMIN).header("Authorization", auth)).andExpect(status().isForbidden());
        mvc.perform(put("/api/admin/control/users/"+ADMIN+"/blocked").header("Authorization", auth)
                .contentType(APPLICATION_JSON).content("{\"enabled\":true,\"confirmed\":true}")).andExpect(status().isForbidden());
        assertThat(users.findById("ordinary").orElseThrow().canAuthenticate()).isTrue();
    }

    @Test void deleteRevokesAllSessionsAndRestorePreservesSlotsAndNumber() throws Exception {
        User target = account("restore");
        db.update("UPDATE users SET telegram_chat_id=55111 WHERE id='restore'");
        gmail("restore", "restore@gmail.com");
        Long number = users.findById("restore").orElseThrow().getAccountNumber();
        UUID flow = UUID.randomUUID();
        db.update("""
                INSERT INTO auth_login_flows(id,user_id,auth_epoch,browser_hash,password_auth,expires_at)
                VALUES (?,'restore',0,'test',true,?)
                """, flow, AppTime.nowUtc().plusMinutes(15));
        db.update("""
                INSERT INTO auth_challenges(id,flow_id,identity_id,channel,user_id,purpose,method,proof_hash,created_at,expires_at)
                SELECT ?,?,identity_id,channel,user_id,'VERIFY_DEVICE','CODE',?,?,? FROM account_identity_links
                WHERE user_id='restore' AND channel='GMAIL'
                """, UUID.randomUUID(), flow, new byte[32], AppTime.nowUtc(), AppTime.nowUtc().plusMinutes(10));
        db.update("""
                INSERT INTO password_reset_tokens(id,user_id,token,expiry_date) VALUES (?,'restore',?,?)
                """, UUID.randomUUID().toString(), UUID.randomUUID().toString(), AppTime.nowUtc().plusMinutes(30));
        String token = session(target);
        session(target);
        String legacy = passwordToken(target);
        mvc.perform(get("/api/me").header("Authorization", token)).andExpect(status().isOk());
        mvc.perform(delete(USERS+"restore").header("Authorization", auth)).andExpect(status().isOk());
        assertThat(count("auth_sessions WHERE user_id='restore' AND revoked_at IS NOT NULL")).isEqualTo(2);
        assertThat(count("refresh_tokens WHERE user_id='restore'")).isZero();
        assertThat(count("password_reset_tokens WHERE user_id='restore'")).isZero();
        assertThat(count("auth_login_flows WHERE user_id='restore'")).isZero();
        assertThat(count("auth_challenges WHERE user_id='restore' AND revoked_at IS NOT NULL")).isOne();
        mvc.perform(get("/api/me").header("Authorization", token)).andExpect(status().isUnauthorized());
        at(DEADLINE.minus(1, ChronoUnit.MICROS));
        assertThat(accounts.finalizeExpired("restore")).isFalse();
        mvc.perform(post(USERS+"restore/restore").header("Authorization", auth)).andExpect(status().isOk());
        assertThat(users.findById("restore").orElseThrow().getAccountNumber()).isEqualTo(number);
        assertThat(count("account_identity_links WHERE user_id='restore'")).isEqualTo(2);
        for (String old : new String[]{token, legacy}) {
            mvc.perform(get("/api/me").header("Authorization", old)).andExpect(status().isUnauthorized());
        }
        at(DEADLINE);
        assertThat(accounts.finalizeExpired("restore")).isFalse();
        assertThat(count("platform_audit_log WHERE action='USER_RESTORED' AND target='restore'")).isOne();
        mvc.perform(post(USERS+"restore/restore").header("Authorization", auth)).andExpect(status().isNotFound());
    }

    @Test void blockUnblockCannotReviveTokensAndRestoreDoesNotUnblock() throws Exception {
        String access = session(account("blocked"));
        for (boolean blocked : new boolean[]{true,true,false,true}) {
            mvc.perform(put("/api/admin/control/users/blocked/blocked").header("Authorization", auth)
                    .contentType(APPLICATION_JSON).content("{\"enabled\":"+blocked+",\"confirmed\":true}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data").value(blocked));
            mvc.perform(get("/api/me").header("Authorization", access)).andExpect(status().isUnauthorized());
            assertThat(count("auth_sessions WHERE user_id='blocked' AND revoked_at IS NULL")).isZero();
            assertThat(count("refresh_tokens WHERE user_id='blocked'")).isZero();
        }
        accounts.delete("blocked", Map.of(), actor);
        accounts.restore("blocked", actor);
        assertThat(users.findById("blocked").orElseThrow().isBlocked()).isTrue();
        assertThat(count("platform_audit_log WHERE target='blocked' AND action='USER_BLOCKED'")).isEqualTo(2);
    }

    @Test void allOrNothingHandoffAndOnlyUnchangedOwnershipReturns() throws Exception {
        account("owner"); account("next"); account("later");
        workspace("ws1","owner"); workspace("ws2","owner");
        mvc.perform(delete(USERS+"owner").header("Authorization", auth)).andExpect(status().isConflict());
        db.update("UPDATE users SET blocked=true WHERE id='later'");
        for (var map : java.util.List.of(Map.of("ws1","next"), Map.of("ws1","next","ws2","later"),
                Map.of("ws1","next","ws2","owner"), Map.of("ws1","next","ws2","absent"),
                Map.of("ws1","next","ws2","next","extra","next"))) {
            assertThatThrownBy(() -> accounts.delete("owner", map, actor)).isInstanceOf(ConflictException.class);
        }
        assertThat(count("workspaces WHERE owner_id='owner'")).isEqualTo(2);
        db.update("UPDATE users SET blocked=false WHERE id='later'");
        mvc.perform(post(USERS+"owner/delete-with-transfer").header("Authorization", auth)
                .contentType(APPLICATION_JSON).content("{\"owners\":{\"ws1\":\"next\",\"ws2\":\"later\"}}"))
                .andExpect(status().isOk());
        assertThat(count("workspaces WHERE id='ws1' AND owner_id='next'")).isOne();
        db.update("UPDATE workspaces SET owner_id='next' WHERE id='ws2'");
        db.update("UPDATE workspaces SET owner_id='later' WHERE id='ws2'");
        accounts.restore("owner", actor);
        assertThat(count("workspaces WHERE id='ws1' AND owner_id='owner'")).isOne();
        assertThat(count("workspaces WHERE id='ws2' AND owner_id='later'")).isOne();
    }

    @Test void scheduledExpiryFreesBothFullChannelsAndPreservesSharedHistory() throws Exception {
        session(account("gone")); account("peer"); account("third"); account("fourth");
        gmail("gone","shared@gmail.com"); gmail("peer","shared@gmail.com");
        db.update("UPDATE users SET telegram_chat_id=55112 WHERE id IN ('gone','peer','third')");
        workspace("history", "gone");
        db.update("INSERT INTO board_columns(id,workspace_id,title) VALUES ('col','history','Test')");
        db.update("INSERT INTO tasks(id,public_id,workspace_id,column_id,title) VALUES ('task','T-1','history','col','Test')");
        db.update("INSERT INTO comments(id,task_id,author_id,content) VALUES ('note','task','gone','Shared')");
        db.update("INSERT INTO attachments(id,task_id,uploader_id,file_name,file_size,storage_path) VALUES ('file','task','gone','a',1,'a')");
        db.update("INSERT INTO chat_messages(id,sender_id,recipient_id,content,type) VALUES ('msg','gone','peer','History','DIRECT')");
        accounts.delete("gone",Map.of("history","peer"),actor);
        at(DEADLINE.minus(1, ChronoUnit.MICROS));
        assertThat(gmail("fourth","shared@gmail.com")).isNull();
        assertThat(users.countTelegramSlots(55112)).isEqualTo(3);
        assertThatThrownBy(() -> db.update("UPDATE users SET telegram_chat_id=55112 WHERE id='fourth'"))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        at(DEADLINE);
        mvc.perform(post(USERS+"gone/restore").header("Authorization", auth)).andExpect(status().isConflict());
        cleanup.cleanUp();
        assertThat(count("""
                users WHERE id='gone' AND finalized_at IS NOT NULL AND password IS NULL AND name<>'gone'
                AND full_name='O‘chirilgan foydalanuvchi' AND telegram_chat_id IS NULL AND account_number IS NULL
                """)).isOne();
        assertThat(count("account_identity_links WHERE user_id='gone'")).isZero();
        assertThat(count("auth_devices WHERE user_id='gone'")).isZero();
        assertThat(count("auth_sessions WHERE user_id='gone'")).isZero();
        assertThat(gmail("fourth","shared@gmail.com")).isOne();
        db.update("UPDATE users SET telegram_chat_id=55112 WHERE id='fourth'");
        assertThat(users.countTelegramSlots(55112)).isEqualTo(3);
        assertThat(count("account_identity_links WHERE user_id='peer'")).isEqualTo(2);
        assertThat(count("workspaces WHERE id='history' AND owner_id='peer' AND restore_owner_id IS NULL")).isOne();
        assertThat(count("attachments WHERE id='file'")).isOne();
        var page = PageRequest.of(0,10);
        assertThat(comments.findByTaskIdOrderByCreatedAtAsc("task", page).map(CommentDto::fromEntity)
                .getContent().get(0).getContent()).isEqualTo("Shared");
        assertThat(chat.getDirectMessages("peer","gone",page).getContent().get(0).getContent()).isEqualTo("History");
        assertThat(chat.getConversations("peer").get(0).getUser().getName()).isEqualTo("O‘chirilgan foydalanuvchi");
        assertThat(accounts.finalizeExpired("gone")).isFalse();
        mvc.perform(post(USERS+"gone/restore").header("Authorization", auth)).andExpect(status().isNotFound());
    }

    @Test void finalizedAccountClearsPrivateProfileAndXpWithoutDeletingOtherPeopleOrAdminRules() {
        account("social-gone"); account("social-peer");
        db.update("INSERT INTO user_profiles(user_id,bio) VALUES ('social-gone','private bio'),('social-peer','peer bio')");
        db.update("INSERT INTO profile_visibility(user_id,field_name,audience) VALUES ('social-gone','bio','SELF')");
        db.update("INSERT INTO profile_follows(id,follower_id,followed_id) VALUES ('cleanup-follow1','social-gone','social-peer'),('cleanup-follow2','social-peer','social-gone')");
        db.update("INSERT INTO profile_friendships(id,low_id,high_id,requester_id,state,updated_at) VALUES ('cleanup-friend','social-gone','social-peer','social-gone','ACCEPTED',?)",AppTime.nowUtc());
        db.update("INSERT INTO xp_achievement_rules(code,name,focus_sessions,actor_id,reason,created_at) VALUES ('cleanup-test','Test award',1,?,'fixture',?)",ADMIN,AppTime.nowUtc());
        db.update("INSERT INTO xp_focus_receipts(timer_id,user_id,reward_day,qualified,rewarded) VALUES ('cleanup-timer','social-gone',?,true,false)",AppTime.today());
        db.update("INSERT INTO xp_ledger_entries(id,user_id,kind,amount,earned_at,reason,actor_id) VALUES ('cleanup-credit','social-gone','ADMIN_BONUS',5,?,'private note',?),('cleanup-peer-credit','social-peer','ADMIN_BONUS',5,?,'peer note',?)",AppTime.nowUtc(),ADMIN,AppTime.nowUtc(),ADMIN);
        db.update("INSERT INTO xp_user_achievements(id,user_id,code,name,earned_at,pinned_position) VALUES ('cleanup-award','social-gone','cleanup-test','Test award',?,1),('cleanup-peer-award','social-peer','cleanup-test','Test award',?,1)",AppTime.nowUtc(),AppTime.nowUtc());
        Long catalogVersion=db.queryForObject("INSERT INTO xp_cosmetic_versions(code,name,type,price_xp,active,actor_id,reason,created_at) VALUES ('cleanup-frame','Cleanup frame','AVATAR_FRAME',1,true,?,'fixture',?) RETURNING id",Long.class,ADMIN,AppTime.nowUtc());
        db.update("INSERT INTO xp_cosmetic_items(code,name,type,price_xp,active,catalog_version) VALUES ('cleanup-frame','Cleanup frame','AVATAR_FRAME',1,true,?)",catalogVersion);
        db.update("INSERT INTO xp_inventory_items(id,user_id,code,name,type,price_paid,catalog_version,acquired_at,equipped) VALUES ('cleanup-item','social-gone','cleanup-frame','Cleanup frame','AVATAR_FRAME',1,?,?,true),('cleanup-peer-item','social-peer','cleanup-frame','Cleanup frame','AVATAR_FRAME',1,?,?,true)",catalogVersion,AppTime.nowUtc(),catalogVersion,AppTime.nowUtc());
        accounts.delete("social-gone",Map.of(),actor);
        // Grace period preserves data for a restore. Irreversible finalization erases it.
        assertThat(count("user_profiles WHERE user_id='social-gone'")).isOne();
        at(DEADLINE);
        assertThat(accounts.finalizeExpired("social-gone")).isTrue();
        for (String table : java.util.List.of("user_profiles","profile_visibility","xp_focus_receipts","xp_ledger_entries","xp_user_achievements","xp_inventory_items")) {
            assertThat(count(table+" WHERE user_id='social-gone'")).as(table).isZero();
        }
        assertThat(count("profile_follows WHERE follower_id='social-gone' OR followed_id='social-gone'")).isZero();
        assertThat(count("profile_friendships WHERE low_id='social-gone' OR high_id='social-gone'")).isZero();
        assertThat(count("user_profiles WHERE user_id='social-peer'")).isOne();
        assertThat(count("xp_ledger_entries WHERE user_id='social-peer'")).isOne();
        assertThat(count("xp_user_achievements WHERE user_id='social-peer'")).isOne();
        assertThat(count("xp_inventory_items WHERE user_id='social-peer'")).isOne();
        assertThat(count("xp_cosmetic_versions WHERE code='cleanup-frame'")).isOne();
        assertThat(count("xp_achievement_rules WHERE code='cleanup-test'")).isOne();
    }

    @Test void historicalDeletionUsesOriginalTimestampAndConfiguredAdmin() {
        account("historical");
        workspace("old", "historical");
        db.update("UPDATE users SET deleted_at=? WHERE id='historical'", AppTime.nowUtc().minusDays(8));
        assertThat(accounts.finalizeExpired("historical")).isTrue();
        assertThat(count("workspaces WHERE id='old' AND owner_id=?", ADMIN)).isOne();
    }

    @Test void missingLegacySuccessorDefersOnlyThatAccountAndRetries() {
        account("waiting"); account("unrelated");
        workspace("needs-owner", "waiting");
        gmail("waiting", "waiting@gmail.com");
        db.update("UPDATE users SET deleted_at=? WHERE id IN ('waiting','unrelated')", AppTime.nowUtc().minusDays(8));
        db.update("UPDATE users SET blocked=true WHERE id=?", ADMIN);
        try {
            cleanup.cleanUp();
            assertThat(count("users WHERE id='waiting' AND finalized_at IS NULL")).isOne();
            assertThat(count("workspaces WHERE id='needs-owner' AND owner_id='waiting'")).isOne();
            assertThat(count("account_identity_links WHERE user_id='waiting'")).isOne();
            assertThat(count("users WHERE id='unrelated' AND finalized_at IS NOT NULL")).isOne();
        } finally {
            db.update("UPDATE users SET blocked=false WHERE id=?", ADMIN);
        }
        cleanup.cleanUp();
        assertThat(count("workspaces WHERE id='needs-owner' AND owner_id=?", ADMIN)).isOne();
        assertThat(count("users WHERE id='waiting' AND finalized_at IS NOT NULL")).isOne();
        assertThat(count("account_identity_links WHERE user_id='waiting'")).isZero();
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void lastLinkRemovesOrphanProfileAndRedactsCompletedVerificationMail() {
        account("last-account");
        gmail("last-account","lastaccount@gmail.com");
        db.update("UPDATE users SET telegram_chat_id=55223 WHERE id='last-account'");
        db.update("""
                INSERT INTO email_jobs(id,to_email,subject,template_name,template_data,status)
                VALUES ('old-job','lastaccount@gmail.com','Test','email/gmail_verification','old-payload','SENT')
                """);
        accounts.delete("last-account",Map.of(),actor);
        at(DEADLINE);
        assertThat(accounts.finalizeExpired("last-account")).isTrue();
        assertThat(count("auth_identities WHERE identity_key IN ('55223','lastaccount@gmail.com')")).isZero();
        assertThat(count("""
                email_jobs WHERE id='old-job' AND status='SENT' AND template_data='{}'
                AND to_email<>'lastaccount@gmail.com'
                """)).isOne();
    }

    @Test void overlappingRestoreAndCleanupSerializeBothWays() throws Exception {
        ExecutorService worker = Executors.newSingleThreadExecutor();
        try {
            account("race1"); gmail("race1","raceone@gmail.com");
            accounts.delete("race1",Map.of(),actor);
            at(DEADLINE.minus(1, ChronoUnit.MICROS));
            var lateCleanup = tx.execute(status -> {
                accounts.restore("race1",actor);
                at(DEADLINE);
                Future<Boolean> future = worker.submit(() -> accounts.finalizeExpired("race1"));
                awaitBlockedTransaction();
                return future;
            });
            assertThat(lateCleanup.get(10,TimeUnit.SECONDS)).isFalse();
            assertThat(count("account_identity_links WHERE user_id='race1'")).isOne();
            assertThat(users.findById("race1")).isPresent();

            at(START);
            account("race2"); gmail("race2","racetwo@gmail.com");
            accounts.delete("race2",Map.of(),actor);
            at(DEADLINE);
            var lateRestore = tx.execute(status -> {
                assertThat(accounts.finalizeExpired("race2")).isTrue();
                Future<?> future = worker.submit(() -> accounts.restore("race2",actor));
                awaitBlockedTransaction();
                return future;
            });
            assertThatThrownBy(() -> lateRestore.get(10,TimeUnit.SECONDS))
                    .hasCauseInstanceOf(com.taskcenter.exception.ResourceNotFoundException.class);
            assertThat(count("account_identity_links WHERE user_id='race2'")).isZero();
            assertThat(count("users WHERE id='race2' AND finalized_at IS NOT NULL")).isOne();
        } finally {
            worker.shutdownNow();
        }
    }

    private void awaitBlockedTransaction() {
        org.awaitility.Awaitility.await().pollInSameThread().atMost(10,TimeUnit.SECONDS).until(() ->
                Boolean.TRUE.equals(db.queryForObject("""
                        SELECT EXISTS(SELECT 1 FROM pg_stat_activity
                            WHERE pg_backend_pid() = ANY(pg_blocking_pids(pid)))
                        """, Boolean.class)));
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void deliveryAggregatesOnlyAllowlistedValues() throws Exception {
        for (String error : new String[]{"GMAIL_BREVO_HTTP_429","GMAIL_BREVO_HTTP_429","GMAIL_BREVO_HTTP_429 secret-proof",
                "provider response secret-proof", "SKIPPED: Brevo API key not configured"}) {
            db.update("""
                    INSERT INTO email_jobs(id,to_email,subject,template_name,template_data,status,last_error)
                    VALUES (?,?,?,?,?,?,?)
                    """, UUID.randomUUID().toString(), "private@example.test", "secret-subject", "email/gmail_verification",
                    "secret-payload", error.startsWith("SKIPPED") ? "SENT":"FAILED", error);
        }
        db.update("""
                INSERT INTO email_jobs(id,to_email,subject,template_name,template_data,status)
                VALUES ('ok-job','private@example.test','secret-subject','email/invitation','secret-payload','SENT'),
                       ('new-job','private@example.test','secret-subject','secret-template','secret-payload','PENDING')
                """);
        var result = mvc.perform(get(REPORT).header("Authorization", auth)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(7)).andReturn().getResponse().getContentAsString();
        assertThat(result).contains("GMAIL_BREVO_HTTP_429", "DELIVERY_FAILED","SKIPPED","SENT","PENDING","INVITATION","OTHER")
                .doesNotContain("private@", "secret-", "provider response","templateData","lastError");
        assertThat(mapper.readTree(result).at("/data/groups").size()).isEqualTo(5);
    }
}
