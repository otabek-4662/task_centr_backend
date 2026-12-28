package com.taskcenter.service;

import com.taskcenter.controller.TelegramLoginController;
import com.taskcenter.security.TelegramProfile;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.response.DefaultResponseCreator;
import org.springframework.web.client.RestTemplate;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;
import java.util.zip.GZIPOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

@ExtendWith(OutputCaptureExtension.class)
class TelegramOidcDiagnosticsTest {
    private static final String ISSUER = "https://oauth.telegram.org";
    private static final String STATE = "private-browser-state";
    private static KeyPair pair;
    private static String jwks;
    private MockRestServiceServer server;
    private TelegramLoginController controller;
    private TelegramLoginService login;

    @BeforeAll
    static void createTestKeys() throws Exception {
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        pair = generator.generateKeyPair();
        var key = (RSAPublicKey) pair.getPublic();
        var encoder = Base64.getUrlEncoder().withoutPadding();
        jwks = """
                {"keys":[{"kid":"private-key-id","kty":"RSA","alg":"RS256","n":"%s","e":"%s"}]}
                """.formatted(encoder.encodeToString(key.getModulus().toByteArray()),
                encoder.encodeToString(key.getPublicExponent().toByteArray()));
    }

    @BeforeEach
    void setUp() {
        var http = new RestTemplate();
        server = MockRestServiceServer.bindTo(http).build();
        var flows = mock(TelegramFlowStore.class);
        when(flows.consume("oidc:" + STATE, TelegramOidc.Pending.class))
                .thenReturn(new TelegramOidc.Pending("private-verifier"));
        var builder = mock(RestTemplateBuilder.class, RETURNS_SELF);
        when(builder.build()).thenReturn(http);
        var oidc = new TelegramOidc(builder, "1234", "private-secret",
                "https://example.test/api/v2/auth/telegram/callback", flows, null);
        login = mock(TelegramLoginService.class);
        controller = new TelegramLoginController(null, null, login, oidc, null);
    }

    private void rejected(CapturedOutput output, String reason) {
        var response = controller.callback("private-code", STATE, STATE,
                new org.springframework.mock.web.MockHttpServletRequest());
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SEE_OTHER);
        assertThat(response.getHeaders().getLocation()).hasToString("/app/#telegramRetry");
        assertThat(response.getHeaders().getFirst("Set-Cookie")).contains("Max-Age=0", "HttpOnly", "Secure");
        verifyNoInteractions(login);
        server.verify();
        assertThat(output.getAll()).contains("Telegram OIDC rejected: " + reason)
                .doesNotContain("private-", "eyJ", "8987654321", "Bearer ");
    }

    @Test
    void providerFailureHidesErrorBody(CapturedOutput output) {
        server.expect(requestTo(ISSUER + "/token")).andRespond(withStatus(HttpStatus.BAD_REQUEST)
                .body("{\"error_description\":\"private-detail\"}").contentType(MediaType.APPLICATION_JSON));
        rejected(output, "TOKEN_HTTP_400");
    }

    @Test
    void missingIdTokenIsIdentified(CapturedOutput output) {
        server.expect(requestTo(ISSUER + "/token"))
                .andRespond(withSuccess("{\"access_token\":\"private-token\"}", MediaType.APPLICATION_JSON));
        rejected(output, "TOKEN_MISSING_ID_TOKEN");
    }

    private static DefaultResponseCreator telegramJson(String json, boolean gzip) {
        if (!gzip) return withSuccess(json, MediaType.APPLICATION_JSON);
        var bytes = new ByteArrayOutputStream();
        try (var out = new GZIPOutputStream(bytes)) {
            out.write(json.getBytes(StandardCharsets.UTF_8));
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
        return withSuccess(bytes.toByteArray(), MediaType.APPLICATION_JSON).header(HttpHeaders.CONTENT_ENCODING, "gzip");
    }

    private void returnToken(String aud, Object id, int lifetime) {
        returnToken(aud, id, lifetime, false);
    }

    private void returnToken(String aud, Object id, int lifetime, boolean gzip) {
        Instant now = Instant.now();
        var jwt = Jwts.builder().setHeaderParam("kid", "private-key-id").setIssuer(ISSUER)
                .setAudience(aud).setSubject("private-subject").setIssuedAt(Date.from(now.minusSeconds(180)))
                .setExpiration(Date.from(now.plusSeconds(lifetime))).claim("id", id).claim("name", "private-name")
                .signWith(pair.getPrivate(), SignatureAlgorithm.RS256).compact();
        server.expect(requestTo(ISSUER + "/token"))
                .andRespond(telegramJson("{\"id_token\":\"" + jwt + "\"}", gzip));
    }

    @Test
    void signingKeyRequestIsDistinctFromTokenRequest(CapturedOutput output) {
        returnToken("1234", 8987654321L, 60);
        server.expect(requestTo(ISSUER + "/.well-known/jwks.json"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE).body("private-server-error"));
        rejected(output, "JWKS_HTTP_503");
    }

    @Test
    void missingProfileIdNeverFallsBackToSubject(CapturedOutput output) {
        returnToken("1234", null, 60);
        server.expect(requestTo(ISSUER + "/.well-known/jwks.json"))
                .andRespond(withSuccess(jwks, MediaType.APPLICATION_JSON));
        rejected(output, "PROFILE_ID_MISSING");
    }

    @Test
    void brokenCompressedKeysDoNotStartAccountChoice(CapturedOutput output) {
        returnToken("1234", 8987654321L, 60);
        server.expect(requestTo(ISSUER + "/.well-known/jwks.json"))
                .andRespond(withSuccess(new byte[]{0x1f, (byte) 0x8b, 8}, MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.CONTENT_ENCODING, "gzip"));
        rejected(output, "JWKS_INVALID_GZIP");
    }

    @ParameterizedTest
    @CsvSource({"identity,JWKS_INVALID_JSON", "br,JWKS_UNSUPPORTED_ENCODING"})
    void unreadableKeysStayPrivate(String encoding, String reason, CapturedOutput output) {
        returnToken("1234", 8987654321L, 60);
        server.expect(requestTo(ISSUER + "/.well-known/jwks.json"))
                .andRespond(withSuccess("private-body", MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.CONTENT_ENCODING, encoding));
        rejected(output, reason);
    }

    @Test
    void expandedKeyResponseIsBounded(CapturedOutput output) {
        returnToken("1234", 8987654321L, 60);
        server.expect(requestTo(ISSUER + "/.well-known/jwks.json"))
                .andRespond(telegramJson(jwks + " ".repeat(65536), true));
        rejected(output, "JWKS_TOO_LARGE");
    }

    @Test
    void compressedResponseStillRequiresCorrectAudience(CapturedOutput output) {
        returnToken("private-other-client", 8987654321L, 60, true);
        server.expect(requestTo(ISSUER + "/.well-known/jwks.json"))
                .andRespond(telegramJson(jwks, true));
        rejected(output, "JWT_AUDIENCE");
    }

    @ParameterizedTest
    @CsvSource({"false,false,false", "false,true,false", "true,false,false", "true,true,false",
            "false,false,true", "true,true,true"})
    void validLargeTelegramIdStillReachesAccountChoice(boolean tokenGzip, boolean keysGzip,
                                                        boolean textualId, CapturedOutput output) {
        Object profileId = textualId ? "8987654321" : 8987654321L;
        returnToken("1234", profileId, 60, tokenGzip);
        server.expect(requestTo(ISSUER + "/.well-known/jwks.json"))
                .andRespond(telegramJson(jwks, keysGzip));
        UUID choice = UUID.randomUUID();
        var profile = new TelegramProfile(8987654321L, "private-name", null, null);
        when(login.browser(profile)).thenReturn(new TelegramLoginService.TelegramLoginResult(
                null, null, null, choice, Instant.now().plusSeconds(300), "SELECT_ACCOUNT", null, null));

        var response = controller.callback("private-code", STATE, STATE,
                new org.springframework.mock.web.MockHttpServletRequest());
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SEE_OTHER);
        assertThat(response.getHeaders().getLocation()).hasToString("/app/#telegramLogin");
        assertThat(response.getHeaders().get("Set-Cookie")).anySatisfy(cookie ->
                assertThat(cookie).contains("__Secure-tg_choice=" + choice, "HttpOnly", "SameSite=Lax", "Secure"));
        verify(login).browser(profile);
        server.verify();
        assertThat(output.getAll()).doesNotContain("Telegram OIDC rejected", "private-", "8987654321", choice.toString());
    }

    @ParameterizedTest
    @CsvSource({"private-other-client,60,JWT_AUDIENCE", "1234,-90,JWT_EXPIRED"})
    void signedClaimFailuresAreDistinct(String audience, int lifetime, String reason, CapturedOutput output) {
        returnToken(audience, "8987654321", lifetime);
        server.expect(requestTo(ISSUER + "/.well-known/jwks.json"))
                .andRespond(withSuccess(jwks, MediaType.APPLICATION_JSON));
        rejected(output, reason);
    }
    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {
            "", "0", "00", "01", "-1", "+1", " 1", "1 ", "1.0", "1e3", "١", "１２", "private-text-id",
            "12345678901234567890"
    })
    void rejectsNonCanonicalTextualProfileIds(String id, CapturedOutput output) {
        returnToken("1234", id, 60);
        server.expect(requestTo(ISSUER + "/.well-known/jwks.json"))
                .andRespond(withSuccess(jwks, MediaType.APPLICATION_JSON));
        rejected(output, "PROFILE_ID_TEXT");
    }

    @Test
    void rejectsTextualProfileIdOverflow(CapturedOutput output) {
        returnToken("1234", "9223372036854775808", 60);
        server.expect(requestTo(ISSUER + "/.well-known/jwks.json"))
                .andRespond(withSuccess(jwks, MediaType.APPLICATION_JSON));
        rejected(output, "PROFILE_ID_RANGE");
    }

    @Test
    void textualProfileIdStillRequiresTelegramSignature(CapturedOutput output) throws Exception {
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        var untrusted = generator.generateKeyPair();
        Instant now = Instant.now();
        var jwt = Jwts.builder().setHeaderParam("kid", "private-key-id").setIssuer(ISSUER)
                .setAudience("1234").setSubject("private-subject").setIssuedAt(Date.from(now.minusSeconds(180)))
                .setExpiration(Date.from(now.plusSeconds(60))).claim("id", "8987654321")
                .signWith(untrusted.getPrivate(), SignatureAlgorithm.RS256).compact();
        server.expect(requestTo(ISSUER + "/token"))
                .andRespond(withSuccess("{\"id_token\":\"" + jwt + "\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(ISSUER + "/.well-known/jwks.json"))
                .andRespond(withSuccess(jwks, MediaType.APPLICATION_JSON));
        rejected(output, "JWT_SIGNATURE");
    }

}
