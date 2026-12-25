package com.taskcenter.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.taskcenter.model.User;
import com.taskcenter.security.TelegramProfile;
import com.taskcenter.util.AppTime;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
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
        "telegram.bot.enabled=false", "app.seed.enabled=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TelegramAndroidHandoffTest {
    private static final String ROOT = "/api/v2/auth/telegram/";
    private static final String VERIFIER = "A".repeat(43);
    private static final TelegramProfile PROFILE = new TelegramProfile(9876L, "Test User", null, null);
    private static final User USER = User.builder().id("account-1").name("first").accountNumber(42L).build();

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;
    @SpyBean TelegramOidc oidc;
    @MockBean TelegramAccounts accounts;
    @MockBean AuthService auth;

    @BeforeEach
    void setup() {
        db.execute("CREATE TABLE IF NOT EXISTS telegram_auth_flows(id varchar(64) primary key, payload text, expires_at timestamp)");
        db.update("DELETE FROM telegram_auth_flows");
        when(accounts.start(PROFILE)).thenReturn(new TelegramAccounts.Login(List.of(USER), false));
    }

    @AfterEach
    void resetClock() {
        AppTime.resetClock();
    }

    private String authorize() throws Exception {
        String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(
                MessageDigest.getInstance("SHA-256").digest(VERIFIER.getBytes(StandardCharsets.US_ASCII)));
        var start = mvc.perform(get(ROOT + "authorize").param("android_challenge", challenge))
                .andExpect(status().isSeeOther()).andReturn().getResponse();
        var url = start.getRedirectedUrl();
        assertThat(url).startsWith("https://oauth.telegram.org/auth?").doesNotContain(challenge, VERIFIER);
        String state = UriComponentsBuilder.fromUriString(url).build().getQueryParams().getFirst("state");
        assertThat(start.getHeader("Set-Cookie")).contains("__Secure-tg_state=" + state, "HttpOnly", "Secure");
        assertThat(db.queryForObject("SELECT payload FROM telegram_auth_flows", String.class))
                .doesNotContain(challenge, state);

        // Only Telegram's external response is simulated. TelegramOidcTest covers signed JWT validation.
        var server = MockRestServiceServer.bindTo((RestTemplate) ReflectionTestUtils.getField(oidc, "http")).build();
        server.expect(requestTo("https://oauth.telegram.org/token"))
                .andRespond(withSuccess("{\"id_token\":\"test-id-token\"}", APPLICATION_JSON));
        doReturn(PROFILE).when(oidc).verify("test-id-token");
        var redirect = mvc.perform(get(ROOT + "callback").param("code", "provider-code")
                        .param("state", state).cookie(new Cookie("__Secure-tg_state", state)))
                .andExpect(status().isSeeOther()).andExpect(header().string("Cache-Control", "no-store"))
                .andReturn().getResponse();
        server.verify();
        assertThat(redirect.getHeaders("Set-Cookie")).singleElement().asString()
                .contains("__Secure-tg_state=", "Max-Age=0").doesNotContain("__Secure-tg_choice");
        assertThat(redirect.getRedirectedUrl()).matches("/app/telegram-return.html#code=" + TelegramOidc.ANDROID_VALUE);
        verifyNoInteractions(accounts, auth);
        return redirect.getRedirectedUrl().split("=", 2)[1];
    }

    private MockHttpServletRequestBuilder exchange(String code, String verifier) {
        return post(ROOT + "android/exchange").contentType(APPLICATION_JSON)
                .content("{\"code\":\"" + code + "\",\"verifier\":\"" + verifier + "\"}");
    }

    @Test
    void onlyTheOriginalClientCanChooseAnAccountAndOnlyOnce() throws Exception {
        String code = authorize();
        mvc.perform(exchange(code, "B".repeat(42) + "A")).andExpect(status().isUnauthorized());
        verifyNoInteractions(accounts, auth);
        var response = mvc.perform(exchange(code, VERIFIER)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.accounts[0].id").value("account-1"))
                .andExpect(jsonPath("$.data.accounts[0].accountNumber").value(42))
                .andExpect(jsonPath("$.data.token").doesNotExist()).andReturn().getResponse();
        var data = json.readTree(response.getContentAsByteArray()).path("data");
        assertThat(data.size()).isEqualTo(2);
        String flow = data.path("flowId").asText();
        assertThat(response.getHeader("Set-Cookie")).contains("__Secure-tg_choice=" + flow,
                "Secure", "HttpOnly", "Path=" + ROOT, "SameSite=Lax", "Max-Age=300");
        mvc.perform(exchange(code, VERIFIER)).andExpect(status().isUnauthorized());

        String selection = "{\"flowId\":\"" + flow + "\",\"userId\":\"account-1\"}";
        mvc.perform(post(ROOT + "select-login").contentType(APPLICATION_JSON).content(selection))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(auth);
        // A matching cookie is not enough to select an account outside the verified options.
        mvc.perform(post(ROOT + "select-login").contentType(APPLICATION_JSON)
                        .content("{\"flowId\":\"" + flow + "\",\"userId\":\"unrelated-account\"}")
                        .cookie(new Cookie("__Secure-tg_choice", flow)))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(auth);
        when(accounts.owned(PROFILE.id(), USER.getId())).thenReturn(USER);
        when(auth.telegramLogin(USER, false, false)).thenReturn(
                new AuthService.LoginResult(null, null, "VERIFY_DEVICE", null, null, null));
        mvc.perform(post(ROOT + "select-login").contentType(APPLICATION_JSON).content(selection)
                        .cookie(new Cookie("__Secure-tg_choice", flow)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.nextAction").value("VERIFY_DEVICE"));
        verify(auth).telegramLogin(USER, false, false);
    }

    @Test
    void callbackWithMissingOrMismatchedBrowserCookieCannotMintCode() throws Exception {
        String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(
                MessageDigest.getInstance("SHA-256").digest(VERIFIER.getBytes(StandardCharsets.US_ASCII)));
        var start = mvc.perform(get(ROOT + "authorize").param("android_challenge", challenge)
                        .param("redirect_uri", "https://untrusted.example/path"))
                .andExpect(status().isSeeOther()).andReturn().getResponse();
        String url = start.getRedirectedUrl();
        assertThat(url).startsWith("https://oauth.telegram.org/auth?")
                .doesNotContain("untrusted.example");
        String state = UriComponentsBuilder.fromUriString(url).build().getQueryParams().getFirst("state");
        mvc.perform(get(ROOT + "callback").param("state", state).param("code", "provider-code"))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl("/app/#telegramRetry"));
        mvc.perform(get(ROOT + "callback").param("state", state).param("code", "provider-code")
                        .cookie(new Cookie("__Secure-tg_state", "wrong-state")))
                .andExpect(status().isSeeOther()).andExpect(redirectedUrl("/app/#telegramRetry"));
        assertThat(db.queryForObject("SELECT count(*) FROM telegram_auth_flows", Integer.class)).isOne();
        verifyNoInteractions(accounts, auth);
    }

    @Test
    void expiresAtSixtySeconds() throws Exception {
        Instant start = Instant.parse("2026-01-01T00:00:00Z");
        AppTime.setClock(Clock.fixed(start, ZoneOffset.UTC));
        String code = authorize();
        assertThat(db.queryForObject("SELECT expires_at FROM telegram_auth_flows", java.time.LocalDateTime.class))
                .isEqualTo(AppTime.nowUtc().plusSeconds(60));
        AppTime.setClock(Clock.fixed(start.plusSeconds(60), ZoneOffset.UTC));
        mvc.perform(exchange(code, VERIFIER)).andExpect(status().isUnauthorized());
        verifyNoInteractions(accounts, auth);
    }

    @Test
    void concurrentExchangesCreateOneChoice() throws Exception {
        String code = authorize();
        var barrier = new CyclicBarrier(2);
        Callable<Integer> attempt = () -> {
            barrier.await(5, TimeUnit.SECONDS);
            return mvc.perform(exchange(code, VERIFIER)).andReturn().getResponse().getStatus();
        };
        var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(attempt);
            var second = pool.submit(attempt);
            assertThat(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(200, 401);
        } finally {
            pool.shutdownNow();
        }
        verify(accounts, times(1)).start(PROFILE);
        assertThat(db.queryForObject("SELECT count(*) FROM telegram_auth_flows", Integer.class)).isOne();
    }

    @Test
    void rejectsMalformedInputAndKeepsOtherMethodsPrivate() throws Exception {
        for (String malformed : List.of("", "B".repeat(43), VERIFIER + "=", VERIFIER.substring(1), "/".repeat(43))) {
            mvc.perform(get(ROOT + "authorize").param("android_challenge", malformed)).andExpect(status().isBadRequest());
            mvc.perform(exchange(VERIFIER, malformed)).andExpect(status().isBadRequest());
            mvc.perform(exchange(malformed, VERIFIER)).andExpect(status().isBadRequest());
        }
        mvc.perform(get(ROOT + "android/exchange")).andExpect(status().isUnauthorized());
        mvc.perform(post(ROOT + "accounts").contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        assertThat(db.queryForObject("SELECT count(*) FROM telegram_auth_flows", Integer.class)).isZero();
        verifyNoInteractions(accounts, auth);
    }
}
