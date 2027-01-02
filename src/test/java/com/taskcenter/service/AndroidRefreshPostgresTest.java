package com.taskcenter.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.taskcenter.repository.UserRepository;
import com.taskcenter.security.JwtTokenProvider;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.util.ArrayList;
import com.taskcenter.util.AppTime;
import com.taskcenter.util.InvitationTokenUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"app.seed.enabled=false", "telegram.bot.enabled=false"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "CHOY_RC3_PG_JDBC",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/choy_rc3_test")
class AndroidRefreshPostgresTest {
    private static final String REFRESH = "/api/auth/android/refresh";
    private static final String LOGOUT = "/api/auth/android/logout";

    @Autowired JdbcTemplate db;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired HikariDataSource dataSource;
    @Autowired UserRepository users;
    @Autowired JwtTokenProvider jwt;

    @Test
    void poolExhaustionReturns503WithoutInvalidatingValidBearer() throws Exception {
        var device = device(UUID.randomUUID().toString());
        var user = users.findById(device.user()).orElseThrow();
        var bearer = "Bearer " + jwt.sessionToken(user, true, device.session());
        var reserved = new ArrayList<Connection>();
        try {
            for (int i = 0; i < dataSource.getMaximumPoolSize(); i++) {
                reserved.add(dataSource.getConnection());
            }
            mvc.perform(get("/api/timers/active").header("Authorization", bearer))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(header().string("Retry-After", "2"))
                    .andExpect(jsonPath("$.errorCode").value("DB_TEMPORARILY_UNAVAILABLE"));
        } finally {
            for (Connection connection : reserved) connection.close();
        }
        mvc.perform(get("/api/timers/active").header("Authorization", bearer))
                .andExpect(status().isOk());
        mvc.perform(get("/api/timers/active")).andExpect(status().isUnauthorized());
    }

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        TelegramAndroidAttemptPostgresTest.postgresProperties(registry);
    }

    private record Device(String user, UUID session, String credential) {}

    private Device device(String user) {
        db.update("""
                INSERT INTO users(id,name,email,password,role,auth_channel_required)
                VALUES (?,?,?,'fixture','USER',false) ON CONFLICT (id) DO NOTHING
                """, user, user, user + "@example.test");
        UUID device = UUID.randomUUID(), session = UUID.randomUUID();
        String credential = UUID.randomUUID().toString();
        var expires = AppTime.nowUtc().plusDays(1);
        db.update("INSERT INTO auth_devices VALUES (?,?,?,0,?)", device, user, device.toString(), expires);
        db.update("""
                INSERT INTO auth_sessions VALUES (?,?,?,0,'test','test','test','test',?,?,NULL)
                """, session, user, device, AppTime.nowUtc(), expires);
        db.update("INSERT INTO refresh_tokens(id,user_id,token,expiry_date,session_id) VALUES (?,?,?,?,?)",
                UUID.randomUUID().toString(), user, credential, expires, session);
        return new Device(user, session, credential);
    }

    private String body(Device device, String key) throws Exception {
        return json.writeValueAsString(Map.of("refreshToken", device.credential(), "recoveryKey", key));
    }

    private String rotate(String body) throws Exception {
        byte[] response = mvc.perform(post(REFRESH).contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andReturn().getResponse().getContentAsByteArray();
        return json.readTree(response).at("/data/refreshToken").asText();
    }

    @Test
    void parallelDuplicateAndLostResponseRecoverTheSameSuccessor() throws Exception {
        Device device = device(UUID.randomUUID().toString());
        String key = InvitationTokenUtil.generateToken();
        String input = body(device, key);
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> { start.await(); return rotate(input); });
            var second = pool.submit(() -> { start.await(); return rotate(input); });
            start.countDown();
            String successor = first.get(20, TimeUnit.SECONDS);
            assertThat(second.get(20, TimeUnit.SECONDS)).isEqualTo(successor);
            assertThat(rotate(input)).isEqualTo(successor).isNotEqualTo(device.credential());
            assertThat(db.queryForObject("SELECT count(*) FROM refresh_tokens WHERE session_id=?", Integer.class,
                    device.session())).isEqualTo(2);
            assertThat(db.queryForObject("SELECT recovery_key_hash FROM refresh_tokens WHERE token=?", String.class,
                    device.credential())).isEqualTo(InvitationTokenUtil.hashToken(key));
        } finally {
            pool.shutdownNow();
        }
        mvc.perform(get("/api/v1/config/public")).andExpect(status().isOk())
                .andExpect(header().string("X-Choy-Refresh-Recovery", "1"));
    }

    @Test
    void logoutWhileTheResponseWasLostRevokesOnlyThatDevice() throws Exception {
        Device device = device(UUID.randomUUID().toString());
        Device another = device(device.user());
        String input = body(device, InvitationTokenUtil.generateToken());
        rotate(input);
        mvc.perform(post(LOGOUT).contentType(APPLICATION_JSON)
                .content(body(device, InvitationTokenUtil.generateToken()))).andExpect(status().isOk());
        assertThat(db.queryForObject("SELECT revoked_at IS NULL FROM auth_sessions WHERE id=?", Boolean.class,
                device.session())).isTrue();
        mvc.perform(post(LOGOUT).contentType(APPLICATION_JSON).content(input)).andExpect(status().isOk());
        mvc.perform(post(REFRESH).contentType(APPLICATION_JSON).content(input))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("SESSION_EXPIRED"));
        assertThat(db.queryForObject("SELECT revoked_at IS NULL FROM auth_sessions WHERE id=?", Boolean.class,
                another.session())).isTrue();
    }

    @Test
    void recoveryWindowAndUnprovedReplayRemainBounded() throws Exception {
        Device device = device(UUID.randomUUID().toString());
        Device another = device(device.user());
        String input = body(device, InvitationTokenUtil.generateToken());
        String successor = rotate(input);
        db.update("UPDATE refresh_tokens SET created_at=? WHERE token=?", AppTime.nowUtc().minusMinutes(16), successor);
        mvc.perform(post(REFRESH).contentType(APPLICATION_JSON).content(input))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("SESSION_RECOVERY_ELAPSED"));
        assertThat(db.queryForObject("SELECT revoked_at IS NULL FROM auth_sessions WHERE id=?", Boolean.class,
                device.session())).isTrue();
        mvc.perform(post("/api/auth/refresh").contentType(APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("refreshToken", device.credential()))))
                .andExpect(status().isForbidden());
        assertThat(db.queryForObject("SELECT revoked_at IS NULL FROM auth_sessions WHERE id=?", Boolean.class,
                another.session())).isFalse();
    }
}
