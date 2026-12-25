package com.taskcenter.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.taskcenter.base.AuthPostgresTest;
import com.taskcenter.config.WebSocketAuthInterceptor;
import com.taskcenter.config.WebSocketDeliveryGuard;
import com.taskcenter.model.*;
import com.taskcenter.repository.UserRepository;
import com.taskcenter.repository.WorkspaceInvitationRepository;
import com.taskcenter.repository.WorkspaceRepository;
import com.taskcenter.security.TelegramProfile;
import com.taskcenter.util.AppTime;
import com.taskcenter.util.InvitationTokenUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.socket.messaging.SessionConnectedEvent;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import jakarta.servlet.http.Cookie;
import java.util.Date;
import java.util.List;
import java.util.concurrent.Executors;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.mockito.Mockito.*;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "app.auth.gmail.secret=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
        "telegram.bot.username=fixture_bot",
        "app.auth.trusted-country-header=X-Test-Country"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RegistrationVerificationPostgresTest extends AuthPostgresTest {
    private static final String V1 = "/api/v1/auth";
    private static final String V2 = "/api/v2/auth";
    private static final String PASSWORD = "FixturePass1";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate db;
    @Autowired GmailChallengeCrypto crypto;
    @Autowired TelegramAccounts telegram;
    @Autowired UserRepository users;
    @Autowired WorkspaceRepository workspaces;
    @Autowired WorkspaceInvitationRepository invites;
    @Autowired PasswordEncoder encoder;
    @Autowired WebSocketAuthInterceptor inbound;
    @Autowired WebSocketDeliveryGuard outbound;
    @MockBean EmailService mail;
    @MockBean TelegramNotificationService telegramMessages;
    private jakarta.servlet.http.Cookie device;
    @Value("${jwt.secret}") String jwtSecret;

    final Instant start = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);

    @BeforeEach void setClock() { at(start); }
    @AfterEach void resetClock() { AppTime.resetClock(); }

    @Test
    void v1TrialAndInvitationWorkUntilExactBoundaryIncludingExistingStompSubscription() throws Exception {
        String invite = invitation(InvitationType.LINK);
        JsonNode session = data(submit(V1 + "/register", Map.of("name", "trial-user", "password", PASSWORD,
                "inviteToken", invite), null).andExpect(status().isCreated()));
        String token = session.get("token").asText();
        String refresh = session.get("refreshToken").asText();
        String id = session.at("/user/id").asText();
        User account = users.findById(id).orElseThrow();
        assertThat(account.getAuthTrialExpiresAt()).isEqualTo(account.getCreatedAt().plusHours(24));
        assertThat(account.getAccountNumber()).isNull();
        assertThat(account.isAuthChannelRequired()).isTrue();
        assertMembership(id, invite);

        StompHeaderAccessor connect = StompHeaderAccessor.create(StompCommand.CONNECT);
        connect.setNativeHeader("Authorization", "Bearer " + token);
        connect.setLeaveMutable(true);
        inbound.preSend(frame(connect), null);
        Principal principal = connect.getUser();
        assertThat(principal).isNotNull();
        var delivery = outboundMessage(SimpMessageType.MESSAGE);
        outbound.onConnected(new SessionConnectedEvent(this, outboundMessage(SimpMessageType.CONNECT_ACK), principal));

        at(start.plusSeconds(86400).minusNanos(1000));
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
        submit(V1 + "/login", credentials("trial-user", PASSWORD), null).andExpect(status().isOk());
        assertThat(outbound.beforeHandle(delivery, null, null)).isSameAs(delivery);
        var subscribe = authenticatedFrame(StompCommand.SUBSCRIBE, "/topic/public-chat", principal);
        var send = authenticatedFrame(StompCommand.SEND, "/app/chat.public", principal);
        assertThat(inbound.preSend(subscribe, null)).isNotNull();
        assertThat(inbound.preSend(send, null)).isNotNull();
        JsonNode refreshed = data(submit(V1 + "/refresh", Map.of("refreshToken", refresh), null)
                .andExpect(status().isOk()));

        at(start.plusSeconds(86400));
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value(AuthService.CHANNEL_REQUIRED));
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + refreshed.get("accessToken").asText()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value(AuthService.CHANNEL_REQUIRED));
        submit(V1 + "/refresh", Map.of("refreshToken", refreshed.get("refreshToken").asText()), null)
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value(AuthService.CHANNEL_REQUIRED));
        assertThat(outbound.beforeHandle(delivery, null, null)).isNull();
        assertThatThrownBy(() -> inbound.preSend(subscribe, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> inbound.preSend(send, null)).isInstanceOf(IllegalArgumentException.class);

        String restricted = verificationToken("trial-user", PASSWORD);
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + restricted)).andExpect(status().isForbidden());
        var restrictedConnect = StompHeaderAccessor.create(StompCommand.CONNECT);
        restrictedConnect.setNativeHeader("Authorization", "Bearer " + restricted);
        assertThatThrownBy(() -> inbound.preSend(frame(restrictedConnect), null)).isInstanceOf(IllegalArgumentException.class);

        String link = data(submit(V2 + "/channel/telegram/bot", null, restricted)
                .andExpect(status().isOk())).get("token").asText();
        assertThat(telegram.redeem(link, new TelegramProfile(5060002, "Trial fixture", null, null)).getId())
                .isEqualTo(id);
        submit(V1 + "/login", credentials("trial-user", PASSWORD), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.id").value(id));
    }

    @Test
    void gmailRegistrationCreatesSessionOnlyAfterCodeAndConsumesEmailInvitationAtomically() throws Exception {
        String invite = invitation(InvitationType.EMAIL);
        String gmail = "stage5.register+fixture@gmail.com";
        JsonNode challenge = data(submit(V2 + "/register/gmail", Map.of("gmail", gmail, "method", "CODE"), null)
                .andExpect(status().isAccepted()).andExpect(jsonPath("$.data.token").doesNotExist()));
        String path = V2 + "/register/gmail/" + challenge.get("flowId").asText() + "/verify";
        var account = Map.of("name", "gmail-user", "password", PASSWORD, "inviteToken", invite);
        assertThat(users.existsByName("gmail-user")).isFalse();
        submit(path, Map.of("proof", "invalid-code", "account", account), null).andExpect(status().isBadRequest());
        assertThat(users.existsByName("gmail-user")).isFalse();

        String code = proofFor("stage5register@gmail.com");
        JsonNode session = data(submit(path, Map.of("proof", code, "account", account), null)
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.refreshToken").isNotEmpty()));
        User user = users.findById(session.at("/user/id").asText()).orElseThrow();
        assertThat(user.getAuthTrialExpiresAt()).isNull();
        assertThat(user.isAuthChannelRequired()).isFalse();
        assertThat(user.getAccountNumber()).isNotNull();
        assertMembership(user.getId(), invite);
        assertThat(db.queryForObject("SELECT count(*) FROM email_jobs WHERE template_name='email/auth_welcome' AND template_data=?",
                Integer.class, user.getId())).isEqualTo(1);
        submit(path, Map.of("proof", code, "account", account), null).andExpect(status().isBadRequest());
        at(start.plusSeconds(86400));
        submit(V1 + "/login", credentials("gmail-user", PASSWORD), null).andExpect(status().isOk());
    }

    @Test
    void legacyPasswordStillWorksForScopedGmailLinkAndOldSessionOnlyKeepsItsOriginalExpiry() throws Exception {
        User user = historicalAccount("legacy-gmail");
        String oldJwt = Jwts.builder().claim("id", user.getId()).setSubject(user.getName())
                .setExpiration(Date.from(start.plusSeconds(300)))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8))).compact();
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + oldJwt)).andExpect(status().isOk());
        submit(V1 + "/login", credentials(user.getName(), "weak"), null)
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value(AuthService.CHANNEL_REQUIRED));
        at(start.plusSeconds(300));
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + oldJwt)).andExpect(status().isForbidden());
        String restricted = verificationToken(user.getName(), "weak");
        String other = verificationToken(historicalAccount("legacy-other").getName(), "weak");

        String address = "stage5linkfixture@gmail.com";
        JsonNode challenge = data(submit(V2 + "/channel/gmail", Map.of("gmail", address, "method", "LINK"), restricted)
                .andExpect(status().isAccepted()));
        String path = V2 + "/channel/gmail/" + challenge.get("flowId").asText() + "/verify";
        String proof = proofFor(address);
        submit(path, Map.of("proof", proof), other).andExpect(status().isBadRequest());
        submit(path, Map.of("proof", proof), restricted).andExpect(status().isOk());
        assertThat(users.findById(user.getId()).orElseThrow().getAuthTrialExpiresAt()).isNull();
        submit(V1 + "/login", credentials(user.getName(), "weak"), null).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("AUTH_DEVICE_REQUIRED"));
    }

    @Test
    void existingTelegramBotTokenVerifiesSameLegacyAccountButNewDeviceStillRequiresProof() throws Exception {
        User user = historicalAccount("legacy-telegram");
        String scoped = verificationToken(user.getName(), "weak");
        String token = data(submit(V2 + "/channel/telegram/bot", null, scoped)
                .andExpect(status().isOk())).get("token").asText();
        assertThat(telegram.redeem(token, new TelegramProfile(5060001, "Fixture", null, null)).getId())
                .isEqualTo(user.getId());
        assertThat(users.findById(user.getId()).orElseThrow().isAuthChannelRequired()).isFalse();
        submit(V1 + "/login", credentials(user.getName(), "weak"), null)
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("AUTH_DEVICE_REQUIRED"));
    }

    private record Flow(String path, Cookie cookie, JsonNode data) {}

    private JsonNode register(String name) throws Exception {
        device = null;
        return data(submit(V2 + "/register", credentials(name, PASSWORD), null).andExpect(status().isCreated()));
    }

    private Flow login(String name) throws Exception {
        var actions = submit(V2 + "/login", credentials(name, PASSWORD), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.nextAction").value("VERIFY_DEVICE"))
                .andExpect(jsonPath("$.data.session").doesNotExist())
                .andExpect(jsonPath("$.data.verificationToken").doesNotExist());
        JsonNode pending = data(actions);
        String id = pending.get("flowId").asText();
        var cookie = actions.andReturn().getResponse().getCookie("__Host-login-" + id);
        assertThat(cookie).isNotNull();
        assertThat(cookie.isHttpOnly() && cookie.getSecure()).isTrue();
        return new Flow(V2 + "/login/" + id, cookie, pending);
    }

    private ResultActions step(Flow flow, String action, Object body) throws Exception {
        var request = post(flow.path() + action).cookie(flow.cookie()).contentType(APPLICATION_JSON)
                .content(mapper.writeValueAsBytes(body));
        if (device != null) request.cookie(device);
        return mvc.perform(request);
    }

    private ResultActions send(Flow flow, String channel, String method) throws Exception {
        return step(flow, "/send", Map.of("channel", channel, "method", method));
    }

    private ResultActions verifyStep(Flow flow, String proof) throws Exception {
        return step(flow, "/verify", Map.of("proof", proof));
    }

    private String code(long chat, int count) {
        var messages = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(telegramMessages, times(count)).sendMessage(eq(chat), messages.capture());
        String code = messages.getValue().split("<code>")[1].substring(0, 6);
        assertThat(code).matches("[0-9]{6}");
        return code;
    }

    private ResultActions configure(String token, boolean enabled) throws Exception {
        return mvc.perform(put(V2 + "/2fa").header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON).content(mapper.writeValueAsBytes(Map.of("enabled", enabled))));
    }

    @Test
    void trialIsBoundToFirstDeviceAndSecondDeviceCanOnlyLink() throws Exception {
        var first = register("trial-new");
        var original = device;
        String token = first.get("token").asText();
        configure(token, true).andExpect(status().isForbidden());
        device = null;
        String restricted = verificationToken("trial-new", PASSWORD);
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + restricted)).andExpect(status().isForbidden());
        submit(V1 + "/login", credentials("trial-new", PASSWORD), null).andExpect(status().isForbidden());
        device = original;
        submit(V1 + "/login", credentials("trial-new", PASSWORD), null).andExpect(status().isOk());
        device = null;
        String link = data(submit(V2 + "/channel/telegram/bot", null, restricted)
                .andExpect(status().isOk())).get("token").asText();
        telegram.redeem(link, new TelegramProfile(6070001, "Trial", null, null));
        var flow = login("trial-new");
        assertThat(flow.data().get("channels").size()).isOne();
        send(flow, "GMAIL", "CODE").andExpect(status().isBadRequest());
        send(flow, "TELEGRAM", "LINK").andExpect(status().isBadRequest());
        send(flow, "TELEGRAM", "CODE").andExpect(status().isAccepted());
        String proof = code(6070001, 1);
        submit(flow.path() + "/verify", Map.of("proof", proof), null).andExpect(status().isBadRequest());
        verifyStep(flow, proof).andExpect(status().isOk()).andExpect(jsonPath("$.data.refreshToken").isNotEmpty());
        verifyStep(flow, proof).andExpect(status().isBadRequest());
    }

    @Test
    void twoFactorOnTrustedDeviceCanSelectEitherChannelAndSwitchInvalidatesPreviousProof() throws Exception {
        String name = "two-factor";
        var first = register(name);
        String token = first.get("token").asText();
        String id = first.at("/user/id").asText();
        telegram.link(id, new TelegramProfile(6070002, "Profile", null, null));
        String gmail = "loginproof@gmail.com";
        db.queryForObject("SELECT link_verified_auth_identity(?, 'GMAIL', ?, ?)", Integer.class, id, gmail, AppTime.nowUtc());
        configure(token, true).andExpect(status().isOk()).andExpect(jsonPath("$.data.enabled").value(true));
        mvc.perform(get(V2 + "/2fa").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.channels.length()").value(2));
        submit(V1 + "/login", credentials(name, PASSWORD), null).andExpect(status().isForbidden());
        var flow = login(name);
        assertThat(flow.data().get("channels").size()).isEqualTo(2);
        send(flow, "TELEGRAM", "CODE").andExpect(status().isAccepted());
        String oldCode = code(6070002, 1);
        send(flow, "GMAIL", "LINK").andExpect(status().isAccepted());
        verifyStep(flow, oldCode).andExpect(status().isBadRequest());
        String link = proofFor(gmail);
        String firstMail = db.queryForObject("SELECT template_data FROM email_jobs WHERE to_email=?", String.class, gmail);
        var result = data(verifyStep(flow, link).andExpect(status().isOk()));
        assertThat(result.at("/user/id").asText()).isEqualTo(id);
        verifyStep(flow, link).andExpect(status().isBadRequest());
        configure(result.get("token").asText(), false).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(false));
        submit(V1 + "/login", credentials(name, PASSWORD), null).andExpect(status().isOk());
        device = null;
        Flow next = login(name);
        send(next, "GMAIL", "CODE").andExpect(status().isTooManyRequests());
        at(start.plusSeconds(180));
        send(next, "GMAIL", "CODE").andExpect(status().isAccepted());
        String stored = db.queryForObject("SELECT template_data FROM email_jobs WHERE to_email=? AND template_data<>?",
                String.class, gmail, firstMail);
        String[] payload = stored.split(":", 2);
        verifyStep(next, crypto.decrypt(UUID.fromString(payload[0]), payload[1])).andExpect(status().isOk());
    }

    @Test
    void telegramCooldownHourlyQuotaAndBlockAreSharedAcrossFlows() throws Exception {
        String name = "telegram-limits";
        var first = register(name);
        telegram.link(first.at("/user/id").asText(), new TelegramProfile(6070003, "Limits", null, null));
        device = null;
        var flow = login(name);
        send(flow, "TELEGRAM", "CODE").andExpect(status().isAccepted());
        String original = code(6070003, 1);
        var another = login(name);
        at(start.plusSeconds(59));
        send(another, "TELEGRAM", "CODE").andExpect(status().isTooManyRequests());
        at(start.plusSeconds(60));
        send(flow, "TELEGRAM", "CODE").andExpect(status().isAccepted());
        String current = code(6070003, 2);
        verifyStep(flow, current.equals(original) ? "wrong" : original).andExpect(status().isBadRequest());
        verifyStep(flow, "wrong").andExpect(status().isBadRequest());
        verifyStep(flow, "wrong").andExpect(status().isTooManyRequests());
        at(start.plusSeconds(959));
        var later = login(name);
        send(later, "TELEGRAM", "CODE").andExpect(status().isTooManyRequests());
        at(start.plusSeconds(960));
        send(later, "TELEGRAM", "CODE").andExpect(status().isAccepted());
        String expiring = code(6070003, 3);
        at(start.plusSeconds(1260));
        verifyStep(later, expiring).andExpect(status().isBadRequest());
        send(later, "TELEGRAM", "CODE").andExpect(status().isAccepted());
        at(start.plusSeconds(1320));
        send(later, "TELEGRAM", "CODE").andExpect(status().isAccepted());
        at(start.plusSeconds(1380));
        send(later, "TELEGRAM", "CODE").andExpect(status().isTooManyRequests());
        at(start.plusSeconds(3600));
        send(login(name), "TELEGRAM", "CODE").andExpect(status().isAccepted());
        code(6070003, 6);
    }

    @Test
    void revocationCoversRotatedFamilyRestChannelAndLiveStompWithoutAffectingOtherSessions() throws Exception {
        var first = register("session-owner");
        String access = first.get("token").asText();
        String auth = "Bearer " + access;
        var second = data(submit(V1 + "/login", credentials("session-owner", PASSWORD), null).andExpect(status().isOk()));
        String old = second.get("token").asText();
        var refresh = data(submit(V1 + "/refresh", Map.of("refreshToken", second.get("refreshToken").asText()), null)
                .andExpect(status().isOk()));
        String rotated = refresh.get("accessToken").asText();
        var connect = StompHeaderAccessor.create(StompCommand.CONNECT);
        connect.setNativeHeader("Authorization", "Bearer " + old);
        connect.setLeaveMutable(true);
        inbound.preSend(frame(connect), null);
        var principal = connect.getUser();
        var send = authenticatedFrame(StompCommand.SEND, "/app/chat.public", principal);
        var subscribe = authenticatedFrame(StompCommand.SUBSCRIBE, "/topic/public-chat", principal);
        outbound.onConnected(new SessionConnectedEvent(this, outboundMessage(SimpMessageType.CONNECT_ACK), principal));
        var delivery = outboundMessage(SimpMessageType.MESSAGE);
        assertThat(inbound.preSend(send, null)).isNotNull();
        assertThat(inbound.preSend(subscribe, null)).isNotNull();
        assertThat(outbound.beforeHandle(delivery, null, null)).isNotNull();

        String path = V2 + "/sessions";
        JsonNode list = data(mvc.perform(get(path).header("Authorization", auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[?(@.current == true)].id", org.hamcrest.Matchers.hasSize(1)))
                .andExpect(jsonPath("$.data[0].deviceName").isNotEmpty())
                .andExpect(jsonPath("$.data[0].browser").isNotEmpty())
                .andExpect(jsonPath("$.data[0].os").isNotEmpty())
                .andExpect(jsonPath("$.data[0].location").isNotEmpty())
                .andExpect(jsonPath("$.data[0].lastActiveAt").isNotEmpty()));
        int current = list.get(0).get("current").asBoolean() ? 0 : 1;
        String victim = list.get(1-current).get("id").asText();
        var originalDevice = device;
        String foreign = register("session-outsider").get("token").asText();
        mvc.perform(delete(path + "/" + victim).header("Authorization", "Bearer " + foreign))
                .andExpect(status().isNotFound());
        mvc.perform(delete(path + "/" + victim).header("Authorization", auth)).andExpect(status().isOk());
        for (String invalid : List.of(old, rotated)) {
            mvc.perform(get("/api/me").header("Authorization", "Bearer " + invalid)).andExpect(status().isUnauthorized());
            submit(V2 + "/channel/telegram/bot", null, invalid).andExpect(status().isForbidden());
        }
        submit(V1 + "/refresh", Map.of("refreshToken", refresh.get("refreshToken").asText()), null)
                .andExpect(status().isForbidden());
        assertThatThrownBy(() -> inbound.preSend(send, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> inbound.preSend(subscribe, null)).isInstanceOf(IllegalArgumentException.class);
        assertThat(outbound.beforeHandle(delivery, null, null)).isNull();
        var denied = StompHeaderAccessor.create(StompCommand.CONNECT);
        denied.setNativeHeader("Authorization", "Bearer " + old);
        assertThatThrownBy(() -> inbound.preSend(frame(denied), null)).isInstanceOf(IllegalArgumentException.class);
        device = originalDevice;
        var third = data(submit(V1 + "/login", credentials("session-owner", PASSWORD), null).andExpect(status().isOk()));
        mvc.perform(delete(path + "/others").header("Authorization", auth)).andExpect(status().isOk());
        mvc.perform(get(path).header("Authorization", auth)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1)).andExpect(jsonPath("$.data[0].current").value(true));
        submit(V1 + "/refresh", Map.of("refreshToken", third.get("refreshToken").asText()), null)
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + foreign)).andExpect(status().isOk());
        mvc.perform(delete(path + "/" + list.get(current).get("id").asText()).header("Authorization", auth))
                .andExpect(status().isOk());
        mvc.perform(get("/api/me").header("Authorization", auth)).andExpect(status().isUnauthorized());
    }

    @Test
    void concurrentTelegramVerificationCanOpenOnlyOneSession() throws Exception {
        String name = "login-race";
        var first = register(name);
        String id = first.at("/user/id").asText();
        telegram.link(id, new TelegramProfile(6070004, "Concurrent", null, null));
        device = null;
        var flow = login(name);
        send(flow, "TELEGRAM", "CODE").andExpect(status().isAccepted());
        String proof = code(6070004, 1);
        var workers = Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.Callable<Integer> attempt = () ->
                    verifyStep(flow, proof).andReturn().getResponse().getStatus();
            var results = workers.invokeAll(List.of(attempt, attempt));
            assertThat(List.of(results.get(0).get(), results.get(1).get())).containsExactlyInAnyOrder(200, 400);
            assertThat(db.queryForObject("SELECT COUNT(*) FROM auth_sessions WHERE user_id=?", Integer.class, id)).isEqualTo(2);
        } finally {
            workers.shutdownNow();
        }
    }

    @Test
    void profileMetadataActivityLogoutAndLastTwoFactorChannelAreProtected() throws Exception {
        var result = mvc.perform(post(V2 + "/register").header("User-Agent", "Android Mobile Chrome/121")
                        .header("X-Test-Country", "UZ").contentType(APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(credentials("activity-test", PASSWORD))))
                .andExpect(status().isCreated());
        JsonNode first = data(result);
        String id = first.at("/user/id").asText();
        String token = first.get("token").asText();
        String auth = "Bearer " + token;
        at(start.plusSeconds(65));
        var items = data(mvc.perform(get(V2 + "/sessions").header("Authorization", auth)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].location").value("UZ"))
                .andExpect(jsonPath("$.data[0].os").value("Android"))
                .andExpect(jsonPath("$.data[0].browser").value("Chrome")));
        assertThat(java.time.LocalDateTime.parse(items.get(0).get("lastActiveAt").asText())).isEqualTo(AppTime.nowUtc());
        telegram.link(id, new TelegramProfile(6070005, "Activity", null, null));
        configure(token, true).andExpect(status().isOk());
        mvc.perform(delete("/api/users/me/telegram").header("Authorization", auth)).andExpect(status().isConflict());
        var logout = Map.of("refreshToken", first.get("refreshToken").asText());
        submit(V1 + "/logout", logout, null).andExpect(status().isOk());
        mvc.perform(get("/api/me").header("Authorization", auth)).andExpect(status().isUnauthorized());
        submit(V1 + "/refresh", logout, null).andExpect(status().isForbidden());
    }

    @Test
    void pendingProofCannotAuthorizeAnUnlinkedOrExpiredLogin() throws Exception {
        String name = "link-change";
        var first = register(name);
        String id = first.at("/user/id").asText();
        telegram.link(id, new TelegramProfile(6070006, "First", null, null));
        device = null;
        var flow = login(name);
        send(flow, "TELEGRAM", "CODE").andExpect(status().isAccepted());
        telegram.unlink(id, 6070006L);
        telegram.link(id, new TelegramProfile(6070007, "Second", null, null));
        verifyStep(flow, code(6070006, 1)).andExpect(status().isBadRequest());
        var current = login(name);
        at(start.plusSeconds(899));
        send(current, "TELEGRAM", "CODE").andExpect(status().isAccepted());
        at(start.plusSeconds(900));
        verifyStep(current, code(6070007, 1)).andExpect(status().isBadRequest());
        assertThat(db.queryForObject("SELECT COUNT(*) FROM auth_sessions WHERE user_id=?", Integer.class, id)).isOne();
    }

    private void at(Instant instant) { AppTime.setClock(Clock.fixed(instant, ZoneOffset.UTC)); }

    private User historicalAccount(String name) {
        return users.saveAndFlush(User.builder().name(name).password(encoder.encode("weak"))
                .email(name + "@example.invalid").build());
    }

    private String invitation(InvitationType type) {
        User owner = historicalAccount("owner-" + type);
        Workspace workspace = workspaces.saveAndFlush(Workspace.builder().title("Fixture").ownerId(owner.getId()).build());
        String invite = UUID.randomUUID().toString();
        invites.saveAndFlush(WorkspaceInvitation.builder().workspaceId(workspace.getId()).senderId(owner.getId())
                .tokenHash(InvitationTokenUtil.hashToken(invite)).type(type).receiverEmail("invite@example.invalid")
                .role(WorkspaceRole.MEMBER).maxUses(1).expiresAt(AppTime.nowUtc().plusHours(2)).build());
        return invite;
    }

    private void assertMembership(String id, String invite) {
        assertThat(db.queryForObject("""
                SELECT count(*) FROM workspace_members m JOIN workspace_invitations i ON i.workspace_id=m.workspace_id
                WHERE m.user_id=? AND i.token_hash=?
                """, Integer.class, id, InvitationTokenUtil.hashToken(invite))).isEqualTo(1);
    }

    private String proofFor(String gmail) {
        String[] payload = db.queryForObject("SELECT template_data FROM email_jobs WHERE to_email=?",
                String.class, gmail).split(":", 2);
        return crypto.decrypt(UUID.fromString(payload[0]), payload[1]);
    }

    private String verificationToken(String name, String password) throws Exception {
        return data(submit(V2 + "/login", credentials(name, password), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nextAction").value("VERIFY_CHANNEL"))
                .andExpect(jsonPath("$.data.session").doesNotExist())).get("verificationToken").asText();
    }

    private Map<String, String> credentials(String name, String password) {
        return Map.of("name", name, "password", password);
    }

    private ResultActions submit(String route, Object body, String token) throws Exception {
        var request = post(route);
        if (body != null) request.contentType(APPLICATION_JSON).content(mapper.writeValueAsBytes(body));
        if (token != null) request.header("Authorization", "Bearer " + token);
        if (device != null) request.cookie(device);
        var result = mvc.perform(request);
        for (var cookie : result.andReturn().getResponse().getCookies()) {
            if (cookie.getName().startsWith("__Host-device-")) device = cookie;
        }
        return result;
    }

    private JsonNode data(ResultActions actions) throws Exception {
        return mapper.readTree(actions.andReturn().getResponse().getContentAsByteArray()).get("data");
    }

    private Message<byte[]> authenticatedFrame(StompCommand command, String destination, Principal principal) {
        var headers = StompHeaderAccessor.create(command);
        headers.setUser(principal);
        headers.setDestination(destination);
        return frame(headers);
    }

    private Message<byte[]> outboundMessage(SimpMessageType type) {
        var headers = SimpMessageHeaderAccessor.create(type);
        if (type == SimpMessageType.MESSAGE) headers.setDestination("/topic/public-chat");
        headers.setSessionId("stage5-session");
        return frame(headers);
    }

    private Message<byte[]> frame(SimpMessageHeaderAccessor headers) {
        return MessageBuilder.createMessage(new byte[0], headers.getMessageHeaders());
    }

    @Autowired ChatFiles chatFiles;
    @Autowired ChatService chat;

    @Autowired ChatBlockService blocks;
    @Autowired org.springframework.transaction.PlatformTransactionManager pairTransactions;

    @Test
    void blockAndDirectSendAreSerializedOnActualPostgres() throws Exception {
        String a=data(submit(V1+"/register",credentials("pair-race-owner",PASSWORD),null)
                .andExpect(status().isCreated())).at("/user/id").asText();
        String b=data(submit(V1+"/register",credentials("pair-race-peer",PASSWORD),null)
                .andExpect(status().isCreated())).at("/user/id").asText();
        ChatBlockRaceTest.assertBlockWins(blocks,chat,pairTransactions,a,b);
    }

    @Test
    void attachmentIsClaimedOnceAndOnlyReadableInsideTheConversation() throws Exception {
        var first = data(submit(V1 + "/register", credentials("file-owner", PASSWORD), null)
                .andExpect(status().isCreated()));
        String sender = first.at("/user/id").asText();
        String receiver = data(submit(V1 + "/register", credentials("file-reader", PASSWORD), null)
                .andExpect(status().isCreated())).at("/user/id").asText();
        String url = "/api/files/chat-attachments/test.pdf";
        db.update("INSERT INTO chat_uploads(file_url,owner_id,file_type,file_size) VALUES (?,?,?,?)",
                url, sender, "application/pdf", 10);
        var file = com.taskcenter.dto.FileUploadResponse.builder().fileUrl(url).fileType("text/html").build();
        var input = new com.taskcenter.dto.SendDirectMessageRequest(receiver, "file", java.util.List.of(file), null);
        org.junit.jupiter.api.Assertions.assertThrows(com.taskcenter.exception.ResourceNotFoundException.class,
                () -> chatFiles.requireRead("test.pdf", receiver));
        chat.sendDirectMessage(sender, input);
        chatFiles.requireRead("test.pdf", receiver);
        chatFiles.requireRead("test.pdf", sender);
        assertThat(db.queryForObject("SELECT file_type FROM message_attachments WHERE file_url=?", String.class, url))
                .isEqualTo("application/pdf");
        org.junit.jupiter.api.Assertions.assertThrows(com.taskcenter.exception.ResourceNotFoundException.class,
                () -> chatFiles.requireRead("test.pdf", "unrelated"));
        org.junit.jupiter.api.Assertions.assertThrows(com.taskcenter.exception.BadRequestException.class,
                () -> chat.sendDirectMessage(sender, input));
    }

    @Test
    void browserSessionCannotBeResumedAfterLogout() throws Exception {
        var session = data(submit(V1 + "/register", credentials("cookie-user", PASSWORD), null)
                .andExpect(status().isCreated()));
        var bind = mvc.perform(post("https://localhost/api/auth/browser/bind").secure(true)
                .with(r -> { r.setServerPort(443); return r; }).header("Origin", "https://localhost")
                .header("X-TC-Browser", "1").contentType(APPLICATION_JSON)
                .content(mapper.writeValueAsBytes(Map.of("token",session.get("token").asText(),
                        "refreshToken",session.get("refreshToken").asText()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.refreshToken").doesNotExist());
        var cookie = bind.andReturn().getResponse().getCookie("tc_refresh");
        assertThat(cookie).isNotNull();
        String bearer = "Bearer " + data(bind).get("token").asText();
        mvc.perform(get("/api/me").header("Authorization", bearer)).andExpect(status().isOk());
        mvc.perform(post("https://localhost/api/auth/browser/logout").secure(true)
                .with(r -> { r.setServerPort(443); return r; }).header("Origin", "https://localhost")
                .header("X-TC-Browser", "1").cookie(cookie)).andExpect(status().isOk());
        mvc.perform(get("/api/me").header("Authorization", bearer)).andExpect(status().isUnauthorized());
    }
}
