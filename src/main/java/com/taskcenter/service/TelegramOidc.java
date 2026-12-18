package com.taskcenter.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.taskcenter.security.TelegramProfile;
import com.taskcenter.util.AppTime;
import io.jsonwebtoken.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigInteger;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.RSAPublicKeySpec;
import java.time.Duration;
import java.util.Base64;

@Service
public class TelegramOidc {
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(TelegramOidc.class);
    private static final String ISSUER = "https://oauth.telegram.org";
    private static final SecureRandom RANDOM = new SecureRandom();
    private final TelegramFlowStore flows;
    private final Cache<String, Key> keys = Caffeine.newBuilder().maximumSize(16)
            .expireAfterWrite(Duration.ofMinutes(15)).build();
    private final RestTemplate http;
    private final String clientId;
    private final String secret;
    private final String callback;

    public TelegramOidc(RestTemplateBuilder builder,
                        @Value("${TELEGRAM_OIDC_CLIENT_ID:}") String clientId,
                        @Value("${TELEGRAM_OIDC_CLIENT_SECRET:}") String secret,
                        @Value("${TELEGRAM_OIDC_CALLBACK_URL:}") String callback, TelegramFlowStore flows) {
        this.flows = flows;
        this.http = builder.setConnectTimeout(Duration.ofSeconds(4)).setReadTimeout(Duration.ofSeconds(5)).build();
        this.clientId = clientId;
        this.secret = secret;
        this.callback = callback;
    }

    public record Authorization(URI url, String state) {}

    public Authorization begin() {
        requireConfiguration();
        String state = random();
        String verifier = random();
        flows.save("oidc:" + state, verifier);
        return new Authorization(UriComponentsBuilder.fromHttpUrl(ISSUER + "/auth")
                .queryParam("client_id", clientId).queryParam("redirect_uri", "{callback}")
                .queryParam("response_type", "code").queryParam("scope", "openid profile")
                .queryParam("state", state).queryParam("code_challenge", pkce(verifier))
                .queryParam("code_challenge_method", "S256").encode().buildAndExpand(callback).toUri(), state);
    }

    public TelegramProfile exchange(String code, String state, String browserState) {
        requireConfiguration();
        if (state == null || !state.equals(browserState)) {
            log.warn("Telegram OIDC callback rejected: state mismatch");
            throw invalid();
        }
        String verifier = flows.consumeVerifier(state);
        if (verifier == null || code == null || code.isBlank() || code.length() > 2048) {
            log.warn("Telegram OIDC callback rejected: {}", verifier == null ? "expired or used" : "invalid code");
            throw invalid();
        }
        try {
            var form = new LinkedMultiValueMap<String, String>();
            form.add("grant_type", "authorization_code");
            form.add("client_id", clientId);
            form.add("redirect_uri", callback);
            form.add("code", code);
            form.add("code_verifier", verifier);
            var headers = new HttpHeaders();
            headers.setBasicAuth(clientId, secret);
            headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
            JsonNode token = http.postForObject(ISSUER + "/token", new HttpEntity<>(form, headers), JsonNode.class);
            return verify(token.path("id_token").asText());
        } catch (RuntimeException failure) {
            log.warn("Telegram OIDC exchange failed: {}", failure instanceof org.springframework.web.client.RestClientException
                    ? "provider unavailable or rejected request" : "invalid provider response");
            throw invalid();
        }
    }

    TelegramProfile verify(String token) {
        Claims claims = Jwts.parserBuilder().requireIssuer(ISSUER).requireAudience(clientId)
                .setClock(() -> java.util.Date.from(AppTime.instant()))
                .setAllowedClockSkewSeconds(30)
                .setSigningKeyResolver(new SigningKeyResolverAdapter() {
                    @Override public Key resolveSigningKey(JwsHeader header, Claims ignored) {
                        String id = header.getKeyId();
                        if (!"RS256".equals(header.getAlgorithm()) || id == null || id.length() > 100) throw invalid();
                        return keys.get(id, TelegramOidc.this::readKey);
                    }
                }).build().parseClaimsJws(token).getBody();
        if (claims.getSubject() == null || claims.getExpiration() == null || claims.getIssuedAt() == null
                || claims.getIssuedAt().toInstant().isAfter(AppTime.instant().plusSeconds(30))) throw invalid();
        Object id = claims.get("id");
        if (!(id instanceof Integer || id instanceof Long)) throw invalid();
        return new TelegramProfile(((Number) id).longValue(), claims.get("name", String.class),
                claims.get("preferred_username", String.class), claims.get("picture", String.class));
    }

    private Key readKey(String id) {
        JsonNode jwks = http.getForObject(ISSUER + "/.well-known/jwks.json", JsonNode.class);
        for (JsonNode key : jwks.path("keys")) {
            if (!id.equals(key.path("kid").asText()) || !"RSA".equals(key.path("kty").asText())
                    || !"RS256".equals(key.path("alg").asText())) continue;
            try {
                var decode = Base64.getUrlDecoder();
                var spec = new RSAPublicKeySpec(new BigInteger(1, decode.decode(key.path("n").asText())),
                        new BigInteger(1, decode.decode(key.path("e").asText())));
                return KeyFactory.getInstance("RSA").generatePublic(spec);
            } catch (GeneralSecurityException ex) {
                throw invalid();
            }
        }
        throw invalid();
    }

    private void requireConfiguration() {
        if (!clientId.matches("[0-9]+") || secret.isBlank()
                || !callback.matches("https://[^/?#]+/api/v2/auth/telegram/callback")) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Telegram sayt logini sozlanmagan");
        }
    }

    private static String random() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String pkce(String verifier) {
        try {
            return Base64.getUrlEncoder().withoutPadding().encodeToString(
                    MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Telegram kirishi tasdiqlanmadi");
    }
}
