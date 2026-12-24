package com.taskcenter.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.taskcenter.base.AuthPostgresTest;
import com.taskcenter.base.SessionFixture;
import com.taskcenter.repository.UserRepository;
import com.taskcenter.security.JwtTokenProvider;
import com.taskcenter.security.TelegramProfile;
import com.taskcenter.util.AppTime;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "app.auth.gmail.secret=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GmailAccountPostgresTest extends AuthPostgresTest {
    private static final String API = "/api/v2/auth";
    private static final String LOGIN = "/gmail/login";
    private static final String RESET = "/gmail/reset";
    private static final String CHANGE = "/gmail/change";
    private static final String SETUP = "/password/setup";
    private static final String PASSWORD = "FixturePass1";
    private static final String NEW = "AnotherPass2";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate db;
    @Autowired GmailChallengeCrypto crypto;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired TelegramAccounts telegram;
    @Autowired JwtTokenProvider jwt;
    @MockBean EmailService mail;
    @MockBean TelegramNotificationService bot;

    private final Instant start = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
    private void at(int seconds) { AppTime.setClock(Clock.fixed(start.plusSeconds(seconds), ZoneOffset.UTC)); }
    @BeforeEach void setTime() { at(0); }
    @AfterEach void resetTime() { AppTime.resetClock(); }

    private record Account(String id, String access, String refresh, Cookie device) {}
    private record Flow(String path, String id, Cookie cookie) {
        String route(String action) { return API + path + "/" + id + "/" + action; }
    }

    private ResultActions send(String path, Object body, String access, Cookie... cookies) throws Exception {
        var request = post(path).contentType(APPLICATION_JSON).content(mapper.writeValueAsBytes(body));
        if (access != null) request.header("Authorization", "Bearer " + access);
        if (cookies.length != 0) request.cookie(cookies);
        return mvc.perform(request);
    }

    private JsonNode data(ResultActions result) throws Exception {
        return mapper.readTree(result.andReturn().getResponse().getContentAsByteArray()).path("data");
    }

    private Account account(String name, String gmail) throws Exception {
        var result = send(API + "/register", Map.of("name", name, "password", PASSWORD), null)
                .andExpect(status().isCreated());
        JsonNode session = data(result);
        String id = session.at("/user/id").asText();
        assertThat(db.queryForObject("SELECT link_verified_auth_identity(?, 'GMAIL', ?, ?)",
                Integer.class, id, gmail, AppTime.nowUtc())).isNotNull();
        return new Account(id, session.get("token").asText(), session.get("refreshToken").asText(),
                SessionFixture.device(result.andReturn().getResponse()));
    }

    private Flow begin(String path, Object body, String access) throws Exception {
        var result = send(API + path, body, access).andExpect(status().isAccepted());
        JsonNode response = data(result);
        assertThat(response.size()).isEqualTo(2);
        assertThat(response.hasNonNull("expiresAt")).isTrue();
        String id = response.get("flowId").asText();
        Cookie cookie = result.andReturn().getResponse().getCookie("__Host-gmail-" + id);
        assertThat(cookie).isNotNull();
        assertThat(cookie.getSecure() && cookie.isHttpOnly()).isTrue();
        return new Flow(path, id, cookie);
    }

    private Flow start(String path, String email) throws Exception {
        return begin(path, Map.of("gmail", email, "method", "CODE"), null);
    }

    private String proof(Flow flow) {
        String[] payload = db.queryForObject("""
                SELECT j.template_data FROM email_jobs j JOIN auth_challenges c
                ON split_part(j.template_data, ':', 1)=c.id::text
                WHERE c.flow_id=? AND c.revoked_at IS NULL
                """, String.class, UUID.fromString(flow.id())).split(":", 2);
        return crypto.decrypt(UUID.fromString(payload[0]), payload[1]);
    }

    private ResultActions verifyFlow(Flow flow, String proof, String access) throws Exception {
        return send(flow.route("verify"), Map.of("proof", proof), access, flow.cookie());
    }

    private JsonNode choices(Flow flow) throws Exception {
        var result = verifyFlow(flow, proof(flow), null).andExpect(status().isOk());
        assertThat(data(result).get("flowId").asText()).isEqualTo(flow.id());
        return data(result).get("accounts");
    }

    private Map<String,String> selection(JsonNode option) {
        return Map.of("userId", option.get("userId").asText(), "selectionToken", option.get("selectionToken").asText());
    }

    private Map<String,String> reset(JsonNode option) {
        return Map.of("userId", option.get("userId").asText(), "selectionToken", option.get("selectionToken").asText(),
                "newPassword", NEW);
    }

    private ResultActions me(Account account) throws Exception {
        return mvc.perform(get("/api/me").header("Authorization", "Bearer " + account.access()));
    }

    private String hash(Account account) { return users.findById(account.id()).orElseThrow().getPassword(); }

    private String address(Account account) {
        return db.queryForObject("""
                SELECT i.identity_key FROM account_identity_links l JOIN auth_identities i ON i.id=l.identity_id
                WHERE l.user_id=? AND l.channel='GMAIL'
                """, String.class, account.id());
    }

    @Test void linkLandingDoesNotConsumeProofAndExpiryIsDistinctFromAnInvalidLink() throws Exception {
        var flow = begin(LOGIN, Map.of("gmail", "landingfixture@gmail.com", "method", "LINK"), null);
        String link = proof(flow);
        mvc.perform(get("/auth/verify")).andExpect(status().isOk()).andExpect(forwardedUrl("/app/verify.html"));
        for (var asset : List.of("verify.html", "auth-flow.js", "auth-flow.css")) {
            mvc.perform(get("/app/" + asset)).andExpect(status().isOk());
        }
        verifyFlow(flow, "wrong", null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.accounts").doesNotExist());
        at(600);
        verifyFlow(flow, link, null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("AUTH_PROOF_EXPIRED"));
    }

    @Test void resetRevealsOnlyVerifiedOptionsAndChangesOnlyTheSelectedAccount() throws Exception {
        var a = account("shared-first", "shared@gmail.com");
        var b = account("shared-second", "S.hared+alias@GMAIL.com");
        var outsider = account("separate", "separate@gmail.com");
        String original = hash(a);
        var flow = begin(RESET, Map.of("gmail", "sh.ared+two@gmail.com", "method", "LINK"), null);
        String link = proof(flow);
        assertThat(link).hasSize(43);
        send(flow.route("verify"), Map.of("proof", link), null).andExpect(status().isBadRequest());
        verifyFlow(flow, "wrong", null).andExpect(status().isBadRequest()).andExpect(jsonPath("$.data.accounts").doesNotExist());
        send(flow.route("complete"), Map.of("userId", b.id(), "selectionToken", link, "newPassword", NEW),
                null, flow.cookie()).andExpect(status().isBadRequest());
        JsonNode options = choices(flow);
        assertThat(options.size()).isEqualTo(2);
        assertThat(options.at("/0/userId").asText()).isEqualTo(a.id());
        assertThat(options.at("/1/userId").asText()).isEqualTo(b.id());
        options.forEach(option -> {
            assertThat(option.size()).isEqualTo(4);
            assertThat(option.hasNonNull("name") && option.hasNonNull("accountNumber")).isTrue();
        });
        verifyFlow(flow, link, null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("AUTH_PROOF_USED"));
        String path = flow.route("complete");
        String ticket = options.at("/1/selectionToken").asText();
        for (var wrong : List.of(a, outsider)) {
            send(path, Map.of("userId", wrong.id(), "selectionToken", ticket, "newPassword", NEW),
                    null, flow.cookie()).andExpect(status().isBadRequest());
        }
        send(path, reset(options.get(1)), null).andExpect(status().isBadRequest());
        send(path, Map.of("userId", b.id(), "selectionToken", ticket, "newPassword", "lowercase1"),
                null, flow.cookie()).andExpect(status().isBadRequest());
        send(path, reset(options.get(1)), null, flow.cookie()).andExpect(status().isOk());
        send(path, reset(options.get(0)), null, flow.cookie()).andExpect(status().isBadRequest());
        assertThat(hash(a)).isEqualTo(original);
        assertThat(encoder.matches(NEW, hash(b))).isTrue();
        me(a).andExpect(status().isOk());
        me(b).andExpect(status().isUnauthorized());
        send("/api/v1/auth/refresh", Map.of("refreshToken", b.refresh()), null).andExpect(status().is4xxClientError());
        send("/api/v1/auth/refresh", Map.of("refreshToken", a.refresh()), null).andExpect(status().isOk());
        send(API + "/login", Map.of("name", "shared-second", "password", NEW), null, b.device())
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.nextAction").value("VERIFY_DEVICE"));
    }

    @Test void loginSharesDeviceAndTwoFactorPolicyAndNeverGrantsPasswordAdminRights() throws Exception {
        var a = account("choose-first", "choose@gmail.com");
        var b = account("choose-second", "choose@gmail.com");
        var flow = start(LOGIN, "c.hoose+login@gmail.com");
        var options = choices(flow);
        var known = send(flow.route("complete"), selection(options.get(1)), null, flow.cookie(), b.device())
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.session.user.id").value(b.id()));
        assertThat(jwt.isPasswordAuthenticated(data(known).at("/session/token").asText())).isFalse();
        at(180);
        flow = start(LOGIN, "choose@gmail.com");
        options = choices(flow);
        var next = send(flow.route("complete"), selection(options.get(0)), null, flow.cookie(), b.device())
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.nextAction").value("VERIFY_DEVICE"))
                .andExpect(jsonPath("$.data.session").doesNotExist());
        String loginId = data(next).get("flowId").asText();
        Cookie cookie = next.andReturn().getResponse().getCookie("__Host-login-" + loginId);
        var device = new Flow("/login", loginId, cookie);
        send(device.route("send"), Map.of("channel", "GMAIL", "method", "CODE"), null, cookie)
                .andExpect(status().isTooManyRequests());
        at(3610);
        mvc.perform(put(API + "/2fa").contentType(APPLICATION_JSON).header("Authorization", "Bearer " + a.access())
                .content("{\"enabled\":true}")).andExpect(status().isOk());
        flow = start(LOGIN, "choose@gmail.com");
        var option = choices(flow).get(0);
        var pending = send(flow.route("complete"), selection(option), null, flow.cookie(), a.device())
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.nextAction").value("VERIFY_DEVICE"))
                .andExpect(jsonPath("$.data.session").doesNotExist());
        loginId = data(pending).get("flowId").asText();
        device = new Flow("/login", loginId, pending.andReturn().getResponse().getCookie("__Host-login-" + loginId));
        at(3790);
        send(device.route("send"), Map.of("channel", "GMAIL", "method", "LINK"), null, device.cookie())
                .andExpect(status().isAccepted());
        verifyFlow(device, proof(device), null).andExpect(status().isOk()).andExpect(jsonPath("$.data.user.id").value(a.id()));
    }

    @Test void purposeBrowserRequestAndExpiryAreIndependentOfTheMailbox() throws Exception {
        var a = account("request-binding", "binding@gmail.com");
        var login = start(LOGIN, "binding@gmail.com");
        var wrongPurpose = new Flow(RESET, login.id(), login.cookie());
        verifyFlow(wrongPurpose, proof(login), null).andExpect(status().isBadRequest());
        var option = choices(login).get(0);
        send(wrongPurpose.route("complete"), reset(option), null, login.cookie()).andExpect(status().isBadRequest());
        at(180);
        var next = start(LOGIN, "bin.ding+retry@gmail.com");
        var nextOption = choices(next).get(0);
        send(next.route("complete"), selection(option), null, next.cookie()).andExpect(status().isBadRequest());
        send(next.route("complete"), selection(nextOption), null, login.cookie()).andExpect(status().isBadRequest());
        at(300);
        send(login.route("complete"), selection(option), null, login.cookie()).andExpect(status().isBadRequest());
        db.update("UPDATE users SET blocked=true WHERE id=?", a.id());
        send(next.route("complete"), selection(nextOption), null, next.cookie()).andExpect(status().isBadRequest());
    }

    @Test void sameRequestCanOnlyResetOneOfTwoAccountsEvenInParallel() throws Exception {
        var a = account("race-first", "race@gmail.com");
        var b = account("race-second", "race@gmail.com");
        var flow = start(RESET, "race@gmail.com");
        var options = choices(flow);
        var workers = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> first = () -> send(flow.route("complete"), reset(options.get(0)), null, flow.cookie())
                    .andReturn().getResponse().getStatus();
            Callable<Integer> second = () -> send(flow.route("complete"), reset(options.get(1)), null, flow.cookie())
                    .andReturn().getResponse().getStatus();
            var results = workers.invokeAll(List.of(first, second));
            assertThat(List.of(results.get(0).get(), results.get(1).get())).containsExactlyInAnyOrder(200, 400);
            assertThat(encoder.matches(NEW, hash(a))).isNotEqualTo(encoder.matches(NEW, hash(b)));
        } finally {
            workers.shutdownNow();
        }
    }

    @Test void pendingSelectionsLoseAccessAfterASeparateResetAndInactiveUsersAreOmitted() throws Exception {
        var a = account("pending-access", "pendingaccess@gmail.com");
        var b = account("hidden-account", "pendingaccess@gmail.com");
        db.update("UPDATE users SET blocked=true WHERE id=?", b.id());
        var login = start(LOGIN, "pendingaccess@gmail.com");
        var offered = choices(login);
        assertThat(offered.size()).isEqualTo(1);
        assertThat(offered.at("/0/userId").asText()).isEqualTo(a.id());
        db.update("UPDATE users SET blocked=false,deleted_at=? WHERE id=?", AppTime.nowUtc(), b.id());
        at(180);
        var reset = start(RESET, "pendingaccess@gmail.com");
        var active = choices(reset);
        assertThat(active.size()).isEqualTo(1);
        send(reset.route("complete"), reset(active.get(0)), null, reset.cookie()).andExpect(status().isOk());
        send(login.route("complete"), selection(offered.get(0)), null, login.cookie(), a.device())
                .andExpect(status().isBadRequest());
    }

    @Test void resendRequiresOriginalCookieAndSameCanonicalGmailAndRevokesTheOldLink() throws Exception {
        var flow = begin(RESET, Map.of("gmail", "absent@gmail.com", "method", "LINK"), null);
        var old = proof(flow);
        var resend = Map.of("gmail", "ab.sent+tag@gmail.com", "flowId", flow.id(), "method", "CODE");
        send(API + RESET, resend, null, flow.cookie()).andExpect(status().isTooManyRequests());
        at(180);
        send(API + RESET, resend, null).andExpect(status().isBadRequest());
        send(API + RESET, Map.of("gmail", "another@gmail.com", "flowId", flow.id(), "method", "CODE"),
                null, flow.cookie()).andExpect(status().isBadRequest());
        var result = send(API + RESET, resend, null, flow.cookie()).andExpect(status().isAccepted());
        var next = new Flow(RESET, flow.id(), result.andReturn().getResponse().getCookie(flow.cookie().getName()));
        verifyFlow(next, old, null).andExpect(status().isBadRequest());
        verifyFlow(flow, proof(next), null).andExpect(status().isBadRequest());
        assertThat(choices(next).isEmpty()).isTrue();
    }

    private Map<String,String> change(String address, String password) {
        return Map.of("gmail", address, "method", "CODE", "currentPassword", password);
    }

    @Test void changeNeedsCurrentPasswordAndNewProofAndInvalidatesOldSelection() throws Exception {
        var a = account("change-first", "before@gmail.com");
        var b = account("change-second", "before@gmail.com");
        var reset = start(RESET, "before@gmail.com");
        var options = choices(reset);
        var body = change("After+box@gmail.com", PASSWORD);
        send(API + CHANGE, body, null).andExpect(status().isUnauthorized());
        send(API + CHANGE, change("after@gmail.com", "wrong"), a.access()).andExpect(status().isBadRequest());
        send(API + CHANGE, change("be.fore+x@gmail.com", PASSWORD), a.access()).andExpect(status().isConflict());
        var flow = begin(CHANGE, body, a.access());
        String code = proof(flow);
        verifyFlow(flow, code, b.access()).andExpect(status().isBadRequest());
        verifyFlow(flow, "wrong", a.access()).andExpect(status().isBadRequest());
        assertThat(address(a)).isEqualTo("before@gmail.com");
        verifyFlow(flow, code, a.access()).andExpect(status().isOk());
        assertThat(address(a)).isEqualTo("after@gmail.com");
        assertThat(address(b)).isEqualTo("before@gmail.com");
        me(a).andExpect(status().isUnauthorized());
        me(b).andExpect(status().isOk());
        send(reset.route("complete"), reset(options.get(0)), null, reset.cookie()).andExpect(status().isBadRequest());
        assertThat(encoder.matches(PASSWORD, hash(a))).isTrue();
        at(180);
        var newChoices = choices(start(LOGIN, "af.ter@gmail.com"));
        assertThat(newChoices.size()).isEqualTo(1);
        assertThat(newChoices.at("/0/userId").asText()).isEqualTo(a.id());
    }

    @Test void twoSlotsIncludeAliasesAndFailedChangeKeepsOldLinkAndSession() throws Exception {
        account("full-first", "full@gmail.com");
        account("full-second", "f.ull+alias@gmail.com");
        var a = account("full-third", "kept@gmail.com");
        var flow = begin(CHANGE, change("F.u.ll+another@GMAIL.com", PASSWORD), a.access());
        verifyFlow(flow, proof(flow), a.access()).andExpect(status().isConflict());
        assertThat(address(a)).isEqualTo("kept@gmail.com");
        me(a).andExpect(status().isOk());
    }

    @Test void concurrentChangesCannotTakeTheSameLastSlot() throws Exception {
        account("already-linked", "lastslot@gmail.com");
        var a = account("change-race-a", "sourcea@gmail.com");
        var b = account("change-race-b", "sourceb@gmail.com");
        var first = begin(CHANGE, change("last.slot+a@gmail.com", PASSWORD), a.access());
        at(180);
        var second = begin(CHANGE, change("lastslot+b@gmail.com", PASSWORD), b.access());
        var workers = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> one = () -> verifyFlow(first, proof(first), a.access()).andReturn().getResponse().getStatus();
            Callable<Integer> two = () -> verifyFlow(second, proof(second), b.access()).andReturn().getResponse().getStatus();
            var results = workers.invokeAll(List.of(one, two));
            assertThat(List.of(results.get(0).get(), results.get(1).get())).containsExactlyInAnyOrder(200, 409);
            boolean firstWon = results.get(0).get() == 200;
            assertThat(address(a)).isEqualTo(firstWon ? "lastslot@gmail.com" : "sourcea@gmail.com");
            assertThat(address(b)).isEqualTo(firstWon ? "sourceb@gmail.com" : "lastslot@gmail.com");
        } finally {
            workers.shutdownNow();
        }
    }

    @Test void passwordlessAccountMustVerifyItsOwnChannelBeforeChangingGmail() throws Exception {
        var a = account("setup-password", "existing@gmail.com");
        long chat = 7080001;
        telegram.link(a.id(), new TelegramProfile(chat, "Profile", null, null));
        db.update("UPDATE users SET auth_credentials_configured=false,password=NULL WHERE id=?", a.id());
        var change = change("changed@gmail.com", NEW);
        send("/api/users/me/change-password", Map.of("oldPassword", PASSWORD, "newPassword", NEW), a.access())
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("AUTH_PASSWORD_REQUIRED"));
        send(API + CHANGE, change, a.access()).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("AUTH_PASSWORD_REQUIRED"));
        var setup = begin(SETUP, Map.of("channel", "TELEGRAM", "method", "CODE"), a.access());
        var message = ArgumentCaptor.forClass(String.class);
        verify(bot).sendMessage(eq(chat), message.capture());
        String code = message.getValue().split("<code>")[1].substring(0, 6);
        send(setup.route("verify"), Map.of("proof", "wrong", "newPassword", NEW), a.access(), setup.cookie())
                .andExpect(status().isBadRequest());
        assertThat(hash(a)).isNull();
        send(setup.route("verify"), Map.of("proof", code, "newPassword", NEW), a.access(), setup.cookie())
                .andExpect(status().isOk());
        assertThat(encoder.matches(NEW, hash(a))).isTrue();
        send(API + SETUP, Map.of("channel", "GMAIL", "method", "LINK"), a.access()).andExpect(status().isConflict());
        var flow = begin(CHANGE, change, a.access());
        verifyFlow(flow, proof(flow), a.access()).andExpect(status().isOk());
        assertThat(address(a)).isEqualTo("changed@gmail.com");
    }

    @Test void setupUsesOnlyTheLinkedGmailAndChangingPasswordInvalidatesPendingChange() throws Exception {
        var a = account("setup-gmail", "own@gmail.com");
        db.update("UPDATE users SET auth_credentials_configured=false,password=NULL WHERE id=?", a.id());
        send(API + SETUP, Map.of("channel", "TELEGRAM", "method", "CODE"), a.access())
                .andExpect(status().isBadRequest());
        var setup = begin(SETUP, Map.of("channel", "GMAIL", "method", "LINK"), a.access());
        assertThat(db.queryForObject("SELECT count(*) FROM email_jobs WHERE to_email='own@gmail.com'", Integer.class))
                .isEqualTo(1);
        send(setup.route("verify"), Map.of("proof", proof(setup), "newPassword", NEW), a.access(), setup.cookie())
                .andExpect(status().isOk());
        var flow = begin(CHANGE, change("pending@gmail.com", NEW), a.access());
        String pendingProof = proof(flow);
        send("/api/users/me/change-password", Map.of("oldPassword", NEW, "newPassword", PASSWORD), a.access())
                .andExpect(status().isOk());
        // Profile password changes now revoke the current session and refresh token.
        me(a).andExpect(status().isUnauthorized());
        verifyFlow(flow, pendingProof, a.access()).andExpect(status().isUnauthorized());
        send("/api/v1/auth/refresh", Map.of("refreshToken", a.refresh()), null)
                .andExpect(status().is4xxClientError());

        // Reauthenticate with the new password. Even a fresh valid session must not
        // be able to consume a proof bound to the earlier password/account epoch.
        at(181); // Gmail cooldown has elapsed, but the original proof has not expired.
        var login = send(API + "/login", Map.of("name", "setup-gmail", "password", PASSWORD), null, a.device())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nextAction").value("VERIFY_DEVICE"));
        String loginId = data(login).get("flowId").asText();
        var device = new Flow("/login", loginId, login.andReturn().getResponse().getCookie("__Host-login-" + loginId));
        send(device.route("send"), Map.of("channel", "GMAIL", "method", "LINK"), null, device.cookie())
                .andExpect(status().isAccepted());
        var verified = verifyFlow(device, proof(device), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.id").value(a.id()));
        String newAccess = data(verified).get("token").asText();
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + newAccess))
                .andExpect(status().isOk());
        verifyFlow(flow, pendingProof, newAccess).andExpect(status().isBadRequest());
        assertThat(address(a)).isEqualTo("own@gmail.com");
    }

    @Test void legacyForgotNeverIssuesSingleAccountTokensAndEarlierTokensAreOneTime() throws Exception {
        var a = account("legacy-reset", "historical@gmail.com");
        var b = account("legacy-sibling", "historical@gmail.com");
        db.update("UPDATE users SET email='historical@gmail.com' WHERE id=?", a.id());
        var result = send("/api/v1/auth/forgot-password", Map.of("email", "historical@gmail.com"), null)
                .andExpect(status().isOk());
        var unknown = send("/api/auth/forgot-password", Map.of("email", "unregistered@gmail.com"), null)
                .andExpect(status().isOk());
        ObjectNode existingBody = mapper.readValue(result.andReturn().getResponse().getContentAsByteArray(), ObjectNode.class);
        ObjectNode unknownBody = mapper.readValue(unknown.andReturn().getResponse().getContentAsByteArray(), ObjectNode.class);
        existingBody.remove("timestamp");
        unknownBody.remove("timestamp");
        assertThat(existingBody).isEqualTo(unknownBody);
        send("/api/auth/forgot-password", Map.of("email", "other@example.invalid"), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").doesNotExist());
        assertThat(db.queryForObject("SELECT count(*) FROM password_reset_tokens WHERE user_id=?", Integer.class, a.id()))
                .isZero();
        var cookie = result.andReturn().getResponse().getCookies()[0];
        var flow = new Flow(RESET, cookie.getName().substring("__Host-gmail-".length()), cookie);
        assertThat(choices(flow).size()).isEqualTo(2);
        String token = UUID.randomUUID().toString();
        db.update("""
                INSERT INTO password_reset_tokens(id,user_id,token,expiry_date)
                VALUES (?,?,?,?)
                """, UUID.randomUUID().toString(), a.id(), token, java.time.LocalDateTime.now().plusMinutes(30));
        var request = Map.of("token", token, "newPassword", NEW);
        send("/api/v1/auth/reset-password", request, null).andExpect(status().isOk());
        send("/api/auth/reset-password", request, null).andExpect(status().isBadRequest());
        me(a).andExpect(status().isUnauthorized());
        me(b).andExpect(status().isOk());
        assertThat(encoder.matches(NEW, hash(a))).isTrue();
        assertThat(encoder.matches(PASSWORD, hash(b))).isTrue();
    }
}
