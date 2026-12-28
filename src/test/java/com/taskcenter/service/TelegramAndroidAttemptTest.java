package com.taskcenter.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.taskcenter.model.User;
import com.taskcenter.security.TelegramProfile;
import com.taskcenter.util.AppTime;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "TELEGRAM_OIDC_CLIENT_ID=1234", "TELEGRAM_OIDC_CLIENT_SECRET=test-only",
        "TELEGRAM_OIDC_CALLBACK_URL=https://example.test/api/v2/auth/telegram/callback",
        "AUTH_GMAIL_SECRET=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
        "telegram.bot.enabled=false", "app.seed.enabled=false"
})
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
@ActiveProfiles("test")
class TelegramAndroidAttemptTest {
    static final String ROOT = "/api/v2/auth/telegram/";
    static final String VERIFIER = "A".repeat(43);
    static final String WRONG = "B".repeat(42) + "A";
    static final TelegramProfile PROFILE = new TelegramProfile(9876L, "Synthetic user", null, null);

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;
    @SpyBean TelegramOidc oidc;
    @MockBean TelegramAccounts accounts;
    @MockBean AuthService auth;

    @BeforeEach
    void setup() {
        boolean h2 = "H2".equalsIgnoreCase(db.execute((org.springframework.jdbc.core.ConnectionCallback<String>)
                connection -> connection.getMetaData().getDatabaseProductName()));
        if (h2) {
            db.execute("CREATE TABLE IF NOT EXISTS telegram_auth_flows(id varchar(64) primary key, payload text, expires_at timestamp)");
        }
        db.update("DELETE FROM telegram_auth_flows");
        if (h2 && db.queryForObject("SELECT count(*) FROM INFORMATION_SCHEMA.TABLES WHERE lower(TABLE_NAME)='telegram_android_attempts'", Integer.class) == 0
                && new ClassPathResource("db/migration/V83__telegram_android_attempts.sql").exists()) {
            new ResourceDatabasePopulator(new ClassPathResource("db/migration/V83__telegram_android_attempts.sql"))
                    .execute(db.getDataSource());
        }
    }

    private String create(String verifier) throws Exception {
        String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(
                MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        var response = mvc.perform(post(ROOT + "android/attempts").contentType(APPLICATION_JSON)
                        .content("{\"challenge\":\"" + challenge + "\"}"))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store")).andReturn().getResponse();
        return json.readTree(response.getContentAsByteArray()).at("/data/attempt").asText();
    }

    private String authorize(String id) throws Exception {
        var response = mvc.perform(get(ROOT + "authorize").param("android_attempt", id)
                        .param("redirect_uri", "https://untrusted.example"))
                .andExpect(status().isSeeOther()).andReturn().getResponse();
        assertThat(response.getRedirectedUrl()).startsWith("https://oauth.telegram.org/auth?")
                .doesNotContain(id, "untrusted.example", VERIFIER);
        String state = UriComponentsBuilder.fromUriString(response.getRedirectedUrl()).build().getQueryParams().getFirst("state");
        assertThat(response.getHeader("Set-Cookie")).contains("__Secure-tg_a_" + state + "=" + state, "HttpOnly", "Secure");
        return state;
    }

    private org.springframework.test.web.servlet.ResultActions callback(String state) throws Exception {
        return mvc.perform(get(ROOT + "callback").param("state", state).param("code", "synthetic-code")
                .cookie(new Cookie("__Secure-tg_a_" + state, state), new Cookie("__Secure-tg_state", "unrelated-web-state")));
    }

    private void provider() {
        var http = (RestTemplate) ReflectionTestUtils.getField(oidc, "http");
        var mock = MockRestServiceServer.bindTo(http).build();
        mock.expect(requestTo("https://oauth.telegram.org/token"))
                .andRespond(withSuccess("{\"id_token\":\"synthetic-token\"}", APPLICATION_JSON));
        doReturn(PROFILE).when(oidc).verify("synthetic-token");
    }

    private org.springframework.test.web.servlet.ResultActions proof(String action, String id, String verifier) throws Exception {
        return mvc.perform(post(ROOT + "android/" + action).contentType(APPLICATION_JSON)
                .content("{\"attempt\":\"" + id + "\",\"verifier\":\"" + verifier + "\"}"));
    }

    @Test
    void directReturnWithoutCookieDoesNotReportSuccess() throws Exception {
        mvc.perform(get("/auth/telegram-android/return")).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Telegram tasdiqlandi"))));
    }

    @Test
    void verifiedAttemptHasOneRedemptionAndNoSecretsInReturn() throws Exception {
        String id = create(VERIFIER);
        String other = create(WRONG);
        proof("redeem", id, VERIFIER).andExpect(jsonPath("$.data.status").value("PENDING"));
        String state = authorize(id);
        provider();
        var redirect = callback(state).andExpect(status().isSeeOther())
                .andExpect(redirectedUrl("/auth/telegram-android/return")).andReturn().getResponse();
        assertThat(redirect.getRedirectedUrl()).doesNotContain(id, VERIFIER);
        var cookies = redirect.getHeaders("Set-Cookie");
        assertThat(cookies).anySatisfy(value -> assertThat(value).contains("__Secure-tg_android_verified=" + id, "HttpOnly"));
        mvc.perform(get("/auth/telegram-android/return").cookie(new Cookie("__Secure-tg_android_verified", id)))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Telegram tasdiqlandi")));
        mvc.perform(get(ROOT + "callback").param("state", state).param("code", "synthetic-code")
                        .cookie(new Cookie("__Secure-tg_a_" + state, "returned")))
                .andExpect(redirectedUrl("/auth/telegram-android/return"));
        assertThat(db.queryForObject("SELECT payload FROM telegram_android_attempts WHERE id=?", String.class,
                java.util.UUID.fromString(id))).doesNotContain(PROFILE.name(), "9876", VERIFIER);
        proof("redeem", id, WRONG).andExpect(jsonPath("$.data.status").value("INVALID"));
        proof("redeem", other, VERIFIER).andExpect(jsonPath("$.data.status").value("INVALID"));
        verifyNoInteractions(accounts, auth);
        User user = User.builder().id("a").name("Test").accountNumber(42L).build();
        when(accounts.start(PROFILE)).thenReturn(new TelegramAccounts.Login(List.of(user), false));

        var barrier = new CyclicBarrier(2);
        Callable<String> redeem = () -> {
            barrier.await(5, TimeUnit.SECONDS);
            var response = proof("redeem", id, VERIFIER).andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", "no-store")).andReturn().getResponse();
            return json.readTree(response.getContentAsByteArray()).at("/data/status").asText();
        };
        var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(redeem);
            var second = pool.submit(redeem);
            assertThat(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder("VERIFIED", "CONSUMED");
        } finally {
            pool.shutdownNow();
        }
        verify(accounts, times(1)).start(PROFILE);
        verifyNoInteractions(auth);
        proof("redeem", id, VERIFIER).andExpect(jsonPath("$.data.status").value("CONSUMED"))
                .andExpect(jsonPath("$.data.choice").doesNotExist());
    }

    @Test
    void cancellationAndExpiryPreventLateCallback() throws Exception {
        String id = create(VERIFIER);
        String state = authorize(id);
        proof("cancel", id, WRONG).andExpect(jsonPath("$.data.status").value("INVALID"));
        proof("cancel", id, VERIFIER).andExpect(jsonPath("$.data.status").value("CANCELED"));
        provider();
        callback(state).andExpect(redirectedUrl("/auth/telegram-android/return"))
                .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("__Secure-tg_android_verified"))));
        proof("redeem", id, VERIFIER).andExpect(jsonPath("$.data.status").value("CANCELED"));
        String stale = create(VERIFIER);
        db.update("UPDATE telegram_android_attempts SET expires_at=? WHERE id=?",
                AppTime.nowUtc().minusSeconds(1), java.util.UUID.fromString(stale));
        proof("redeem", stale, VERIFIER).andExpect(jsonPath("$.data.status").value("EXPIRED"));
        verifyNoInteractions(accounts, auth);
    }

    @Test
    void failedChoiceTransactionRollsBackAndVerifiedAccountUsesTheExistingDeviceCheck() throws Exception {
        String id = create(VERIFIER);
        String state = authorize(id);
        provider();
        callback(state).andExpect(redirectedUrl("/auth/telegram-android/return"));
        User user = User.builder().id("account-42").name("Test").accountNumber(42L).build();
        when(accounts.start(PROFILE)).thenThrow(new IllegalStateException("Synthetic transaction failure"))
                .thenReturn(new TelegramAccounts.Login(List.of(user), false));
        proof("redeem", id, VERIFIER).andExpect(status().isInternalServerError());
        var response = proof("redeem", id, VERIFIER).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.choice.accounts[0].id").value(user.getId()))
                .andExpect(jsonPath("$.data.choice.token").doesNotExist()).andReturn().getResponse();
        String flow = json.readTree(response.getContentAsByteArray()).at("/data/choice/flowId").asText();
        assertThat(response.getHeader("Set-Cookie")).contains("__Secure-tg_choice=" + flow, "Secure", "HttpOnly");
        String selection = json.writeValueAsString(java.util.Map.of("flowId", flow, "userId", user.getId()));
        mvc.perform(post(ROOT + "select-login").contentType(APPLICATION_JSON).content(selection))
                .andExpect(status().isUnauthorized());
        when(accounts.owned(PROFILE.id(), user.getId())).thenReturn(user);
        when(auth.telegramLogin(user, false, false)).thenReturn(
                new AuthService.LoginResult(null, null, "VERIFY_DEVICE", null, null, null));
        var choose = post(ROOT + "select-login").contentType(APPLICATION_JSON).content(selection)
                .cookie(new Cookie("__Secure-tg_choice", flow));
        mvc.perform(choose).andExpect(status().isOk()).andExpect(jsonPath("$.data.nextAction").value("VERIFY_DEVICE"));
        mvc.perform(choose).andExpect(status().isUnauthorized());
        verify(auth, times(1)).telegramLogin(user, false, false);
    }

    @Test
    void malformedProofIsNotWrittenToLogs(CapturedOutput output) throws Exception {
        String secret = "synthetic-sensitive-value";
        mvc.perform(post(ROOT + "android/redeem").contentType(APPLICATION_JSON)
                        .content("{\"attempt\":\"" + secret + "\",\"verifier\":\"" + secret + "\"}"))
                .andExpect(status().isBadRequest());
        assertThat(output.getAll()).doesNotContain(secret);
    }
}
