package com.taskcenter.controller;

import com.jayway.jsonpath.JsonPath;
import com.taskcenter.model.User;
import com.taskcenter.repository.UserRepository;
import com.taskcenter.security.JwtTokenProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "SUPER_ADMIN_USER_ID=platform-admin-test")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PlatformControlIntegrationTest {
    @Autowired private MockMvc mvc;
    @Autowired private com.taskcenter.service.AuthSessionService sessions;
    @Autowired private UserRepository users;
    @Autowired private PasswordEncoder encoder;
    @Autowired private JwtTokenProvider jwt;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbc;

    @Test
    void elevatedPasswordSessionCanUseControlsAndOrdinaryAdminCannot() throws Exception {
        User designated = user("platform-admin-test", "platform_owner", User.Role.USER);
        User ordinary = user("ordinary-admin-test", "ordinary_admin", User.Role.ADMIN);
        String authorized = login(designated.getName());
        String ordinaryToken = login(ordinary.getName());

        mvc.perform(get("/admin")).andExpect(status().isOk()).andExpect(forwardedUrl("/admin/index.html"));
        mvc.perform(get("/admin/panel.js")).andExpect(status().isOk());
        mvc.perform(get("/v3/api-docs/admin")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/admin/control/flags']").exists());
        mvc.perform(get("/api/admin/control/flags")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/dashboard").header("Authorization", ordinaryToken)).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/control/flags").header("Authorization", "Bearer " + jwt.generateTokenFromUser(designated)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/control/health").header("Authorization", authorized)).andExpect(status().isOk());
        designated.setPassword(encoder.encode(com.taskcenter.config.DataSeeder.LEGACY_DEMO_PASSWORD));
        users.saveAndFlush(designated);
        String demoResponse = mvc.perform(post("/api/auth/login").cookie(device(designated)).contentType(MediaType.APPLICATION_JSON)
                        .content(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(java.util.Map.of(
                                "name", designated.getName(), "password", com.taskcenter.config.DataSeeder.LEGACY_DEMO_PASSWORD))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        mvc.perform(get("/api/admin/control/health").header("Authorization", "Bearer " + JsonPath.read(demoResponse, "$.data.token")))
                .andExpect(status().isForbidden());

        mvc.perform(put("/api/admin/control/users/" + ordinary.getId() + "/blocked")
                        .header("Authorization", authorized).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true,\"confirmed\":false}")).andExpect(status().isBadRequest());
        mvc.perform(put("/api/admin/control/users/" + ordinary.getId() + "/blocked")
                        .header("Authorization", authorized).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true,\"confirmed\":true}")).andExpect(status().isOk());
        mvc.perform(get("/api/me").header("Authorization", ordinaryToken)).andExpect(status().isUnauthorized());
        org.junit.jupiter.api.Assertions.assertEquals(Boolean.TRUE,
                jdbc.queryForObject("SELECT blocked FROM users WHERE id = ?", Boolean.class, ordinary.getId()));
        mvc.perform(put("/api/admin/control/users/" + ordinary.getId() + "/blocked")
                        .header("Authorization", authorized).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false,\"confirmed\":true}")).andExpect(status().isOk());
        mvc.perform(get("/api/me").header("Authorization", ordinaryToken)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/me").header("Authorization", login(ordinary.getName()))).andExpect(status().isOk());
        org.junit.jupiter.api.Assertions.assertEquals(1L,
                jdbc.queryForObject("SELECT auth_epoch FROM users WHERE id = ?", Long.class, ordinary.getId()));

        mvc.perform(put("/api/admin/control/flags/REGISTRATION").header("Authorization", authorized)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false,\"confirmed\":true}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"flagged_registration\",\"password\":\"TestPass123\"}"))
                .andExpect(status().isServiceUnavailable());

        mvc.perform(put("/api/admin/control/flags/WORKSPACE_CREATION").header("Authorization", authorized)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false,\"confirmed\":true}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/workspaces").header("Authorization", authorized)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"New workspace\"}"))
                .andExpect(status().isServiceUnavailable());

        mvc.perform(put("/api/admin/control/flags/MAINTENANCE").header("Authorization", authorized)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":true,\"confirmed\":true}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/me").header("Authorization", authorized)).andExpect(status().isServiceUnavailable());
        mvc.perform(get("/api/admin/control/audit").header("Authorization", authorized))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(5));
    }

    private User user(String id, String name, User.Role role) {
        return users.saveAndFlush(User.builder().id(id).name(name).role(role)
                .password(encoder.encode("test-password")).build());
    }

    private jakarta.servlet.http.Cookie device(User user) {
        var response = new org.springframework.mock.web.MockHttpServletResponse();
        var previous = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        try {
            org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                    new org.springframework.web.context.request.ServletRequestAttributes(
                            new org.springframework.mock.web.MockHttpServletRequest(), response));
            sessions.open(user);
            return com.taskcenter.base.SessionFixture.device(response);
        } finally {
            org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(previous);
        }
    }

    private String login(String name) throws Exception {
        var cookie = device(users.findByName(name).orElseThrow());
        String response = mvc.perform(post("/api/auth/login").cookie(cookie).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\",\"password\":\"test-password\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(response, "$.data.token");
    }
}
