package com.taskcenter.base;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.taskcenter.model.User;
import com.taskcenter.repository.UserRepository;
import com.taskcenter.service.AuthSessionService;
import jakarta.servlet.http.Cookie;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Arrays;
import java.util.Map;
import java.util.UUID;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public final class SessionFixture {
    private SessionFixture() {}

    public static AuthSessionService activeSessions() {
        var sessions = mock(AuthSessionService.class);
        lenient().when(sessions.active(any(), any(), anyBoolean())).thenReturn(true);
        lenient().when(sessions.telegramSession(any())).thenReturn(UUID.randomUUID());
        return sessions;
    }

    public static Cookie device(MockHttpServletResponse response) {
        return Arrays.stream(response.getCookies()).filter(c -> c.getName().startsWith("__Host-device-"))
                .findFirst().orElseThrow();
    }

    public static Cookie trustedDevice(AuthSessionService sessions, User user) {
        var response = new MockHttpServletResponse();
        var previous = RequestContextHolder.getRequestAttributes();
        try {
            RequestContextHolder.setRequestAttributes(
                    new ServletRequestAttributes(new MockHttpServletRequest(), response));
            sessions.open(user);
            return device(response);
        } finally {
            RequestContextHolder.setRequestAttributes(previous);
        }
    }

    public static class TrialLogin {
        private final UserRepository users;
        private final AuthSessionService sessions;
        private final ObjectMapper json;

        public TrialLogin(UserRepository users, AuthSessionService sessions, ObjectMapper json) {
            this.users = users;
            this.sessions = sessions;
            this.json = json;
        }

        public MockHttpServletResponse login(MockMvc mvc, String name, String password) throws Exception {
            User user = users.findByName(name).orElseThrow();
            // These fixtures model newly registered users on their original device.
            user.setAuthTrialExpiresAt(user.getCreatedAt().plusHours(24));
            users.saveAndFlush(user);
            return mvc.perform(post("/api/auth/login")
                            .cookie(trustedDevice(sessions, user))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of("name", name, "password", password))))
                    .andExpect(status().isOk())
                    .andReturn().getResponse();
        }
    }
}
