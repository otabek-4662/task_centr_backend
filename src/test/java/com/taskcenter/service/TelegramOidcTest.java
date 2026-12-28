package com.taskcenter.service;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import org.junit.jupiter.api.Test;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class TelegramOidcTest {
    @Test
    void browserStatePkceAndTelegramSignatureAreRequired() throws Exception {
        var http = new RestTemplate();
        var builder = mock(RestTemplateBuilder.class);
        when(builder.setConnectTimeout(any())).thenReturn(builder);
        when(builder.setReadTimeout(any())).thenReturn(builder);
        when(builder.build()).thenReturn(http);
        var server = MockRestServiceServer.bindTo(http).build();
        var db = new org.springframework.jdbc.core.JdbcTemplate(
                new org.springframework.jdbc.datasource.DriverManagerDataSource("jdbc:h2:mem:pkce;DB_CLOSE_DELAY=-1"));
        db.execute("CREATE TABLE telegram_auth_flows(id varchar(64) primary key, payload text, expires_at timestamp)");
        var flows = new TelegramFlowStore(db, new com.fasterxml.jackson.databind.ObjectMapper());
        var oidc = new TelegramOidc(builder, "1234", "test-secret",
                "https://app.example.test/api/v2/auth/telegram/callback", flows, null);

        var auth = oidc.begin(null);
        assertTrue(auth.url().getQuery().contains("code_challenge_method=S256"));
        assertThrows(ResponseStatusException.class, () -> oidc.exchange("test-code", auth.state(), "other"));

        // Simulate a deployment between /authorize and /callback.
        var resumed = new TelegramOidc(builder, "1234", "test-secret",
                "https://app.example.test/api/v2/auth/telegram/callback",
                new TelegramFlowStore(db, new com.fasterxml.jackson.databind.ObjectMapper()), null);
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        var pair = generator.generateKeyPair();
        var key = (RSAPublicKey) pair.getPublic();
        var encoder = Base64.getUrlEncoder().withoutPadding();
        var jwt = Jwts.builder().setHeaderParam("kid", "test-key").setIssuer("https://oauth.telegram.org")
                .setAudience("1234").setSubject("web-subject")
                .setIssuedAt(Date.from(Instant.now())).setExpiration(Date.from(Instant.now().plusSeconds(60)))
                .claim("id", 54321L).claim("name", "Telegram User")
                .signWith(pair.getPrivate(), SignatureAlgorithm.RS256).compact();

        server.expect(requestTo("https://oauth.telegram.org/token"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("code_verifier=")))
                .andRespond(withSuccess("{\"id_token\":\"" + jwt + "\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://oauth.telegram.org/.well-known/jwks.json"))
                .andRespond(withSuccess("""
                        {"keys":[{"kid":"test-key","kty":"RSA","alg":"RS256","n":"%s","e":"%s"}]}
                        """.formatted(encoder.encodeToString(key.getModulus().toByteArray()),
                        encoder.encodeToString(key.getPublicExponent().toByteArray())), MediaType.APPLICATION_JSON));
        var callback = resumed.exchange("test-code", auth.state(), auth.state());
        assertEquals(54321, callback.profile().id());
        assertNull(callback.androidCode());
        assertThrows(ResponseStatusException.class, () -> oidc.exchange("test-code", auth.state(), auth.state()));
        server.verify();
    }
}
