package com.taskcenter.robustness;

import com.jayway.jsonpath.JsonPath;
import com.taskcenter.model.User;
import com.taskcenter.repository.UserRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class JwtRobustnessTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UserRepository userRepository;

    @Value("${jwt.secret}")
    private String secret;

    private String signedWith(String key, Date expiry, String subject) {
        return signedWith(key, expiry, subject, null);
    }

    private String signedWith(String key, Date expiry, String subject, String userId) {
        return Jwts.builder()
                .setSubject(subject)
                .claim("id", userId)
                .setIssuedAt(new Date(System.currentTimeMillis() - 10_000))
                .setExpiration(expiry)
                .signWith(Keys.hmacShaKeyFor(key.getBytes(StandardCharsets.UTF_8)),
                        SignatureAlgorithm.HS256)
                .compact();
    }

    private String register(String username) throws Exception {
        return mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + username + "\",\"password\":\"password123\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void expiredToken_isRejected() throws Exception {
        String expired = signedWith(secret, new Date(System.currentTimeMillis() - 5_000), "elshod");
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenWithWrongKey_isRejected() throws Exception {
        String foreign = signedWith("completely-different-secret-that-is-also-256-bits-long-xyz",
                new Date(System.currentTimeMillis() + 600_000), "elshod");
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + foreign))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenForDeletedUser_isRejected() throws Exception {
        String jwt = JsonPath.read(register("tobe_deleted"), "$.data.token");
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk());
        
        // Delete the user from DB directly
        User user = userRepository.findByName("tobe_deleted").get();
        assertThat(userRepository.existsByIdAndDeletedAtIsNull(user.getId())).isTrue();
        userRepository.delete(user);
        assertThat(userRepository.existsByIdAndDeletedAtIsNull(user.getId())).isFalse();

        // Try to access a protected endpoint
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + jwt))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void renamedAccountKeepsItsIdentityWhenOldNameIsReassigned() throws Exception {
        String registered = register("former_login");
        String jwt = JsonPath.read(registered, "$.data.token");
        String refreshToken = JsonPath.read(registered, "$.data.refreshToken");
        User original = userRepository.findByName("former_login").orElseThrow();
        String legacyJwt = signedWith(secret, new Date(System.currentTimeMillis() + 60_000),
                "former_login", original.getId());
        original.setName("current_login");
        userRepository.saveAndFlush(original);
        register("former_login");
        User admin = userRepository.findByName("former_login").orElseThrow();
        admin.setRole(User.Role.ADMIN);
        userRepository.saveAndFlush(admin);

        String refreshResponse = mvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String refreshedJwt = JsonPath.read(refreshResponse, "$.data.accessToken");

        for (String token : new String[]{jwt, legacyJwt, refreshedJwt}) {
            mvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.id").value(original.getId()));
            mvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
        }
    }
}
