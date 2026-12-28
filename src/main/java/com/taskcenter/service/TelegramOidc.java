package com.taskcenter.service;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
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
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.RSAPublicKeySpec;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;

import org.springframework.transaction.annotation.Transactional;
import java.util.zip.GZIPInputStream;

@Service
public class TelegramOidc {
    // Canonical unpadded base64url of 32 bytes. The final two bits must be zero.
    public static final String ANDROID_VALUE = "[A-Za-z0-9_-]{42}[AEIMQUYcgkosw048]";
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(TelegramOidc.class);
    private static final String ISSUER = "https://oauth.telegram.org";
    private static final int MAX_RESPONSE_BYTES = 64 * 1024;
    private static final ObjectReader RESPONSE_JSON = new ObjectMapper().readerFor(JsonNode.class)
            .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS, DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY);
    private static final SecureRandom RANDOM = new SecureRandom();
    private final TelegramFlowStore flows;
    private final TelegramAndroidAttempts attempts;
    private final Cache<String, Key> keys = Caffeine.newBuilder().maximumSize(16)
            .expireAfterWrite(Duration.ofMinutes(15)).build();
    private final RestTemplate http;
    private final String clientId;
    private final String secret;
    private final String callback;

    public TelegramOidc(RestTemplateBuilder builder,
                        @Value("${TELEGRAM_OIDC_CLIENT_ID:}") String clientId,
                        @Value("${TELEGRAM_OIDC_CLIENT_SECRET:}") String secret,
                        @Value("${TELEGRAM_OIDC_CALLBACK_URL:}") String callback, TelegramFlowStore flows,
                        TelegramAndroidAttempts attempts) {
        this.flows = flows;
        this.attempts = attempts;
        this.http = builder.setConnectTimeout(Duration.ofSeconds(4)).setReadTimeout(Duration.ofSeconds(5)).build();
        this.clientId = clientId;
        this.secret = secret;
        this.callback = callback;
    }

    public record Authorization(URI url, String state) {}
    public record Callback(TelegramProfile profile, String androidCode, UUID androidAttempt) {}
    record Pending(@JsonProperty("verifier") String verifier,
                   @JsonProperty("androidChallenge") String androidChallenge,
                   @JsonProperty("androidAttempt") UUID androidAttempt) {
        @JsonCreator(mode = JsonCreator.Mode.PROPERTIES)
        Pending {}

        // Existing browser sessions store the Telegram PKCE verifier as a JSON string.
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        Pending(String verifier) { this(verifier, null, null); }
    }

    public Authorization begin(String androidChallenge) {
        return begin(androidChallenge, null);
    }

    @Transactional
    public Authorization begin(String androidChallenge, UUID androidAttempt) {
        if (androidChallenge != null && (androidAttempt != null || !androidChallenge.matches(ANDROID_VALUE))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Android kirish parametri yaroqsiz");
        }
        requireConfiguration();
        String state = random();
        String verifier = random();
        if (androidAttempt != null) attempts.bind(androidAttempt, state);
        flows.save("oidc:" + state, androidChallenge == null && androidAttempt == null
                ? verifier : new Pending(verifier, androidChallenge, androidAttempt));
        return new Authorization(UriComponentsBuilder.fromHttpUrl(ISSUER + "/auth")
                .queryParam("client_id", clientId).queryParam("redirect_uri", "{callback}")
                .queryParam("response_type", "code").queryParam("scope", "openid profile")
                .queryParam("state", state).queryParam("code_challenge", pkce(verifier))
                .queryParam("code_challenge_method", "S256").encode().buildAndExpand(callback).toUri(), state);
    }

    public Callback exchange(String code, String state, String browserState) {
        requireConfiguration();
        if (state == null) throw rejected("STATE_MISSING");
        if (browserState == null) throw rejected("STATE_COOKIE_MISSING");
        if (!state.equals(browserState)) throw rejected("STATE_MISMATCH");
        Pending pending = flows.consume("oidc:" + state, Pending.class);
        if (pending == null) throw rejected("STATE_EXPIRED_OR_USED");
        boolean verifiedAttempt = false;
        try {
            if (code == null || code.isBlank()) throw rejected("CODE_MISSING");
            if (code.length() > 2048) throw rejected("CODE_TOO_LONG");
            var form = new LinkedMultiValueMap<String, String>();
            form.add("grant_type", "authorization_code");
            form.add("client_id", clientId);
            form.add("redirect_uri", callback);
            form.add("code", code);
            form.add("code_verifier", pending.verifier());
            var headers = new HttpHeaders();
            headers.setBasicAuth(clientId, secret);
            headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
            JsonNode token = fetch("TOKEN", "/token", HttpMethod.POST, new HttpEntity<>(form, headers));
            String idToken = token.path("id_token").textValue();
            if (idToken == null || idToken.isBlank()) throw rejected("TOKEN_MISSING_ID_TOKEN");
            TelegramProfile profile = verify(idToken);
            if (pending.androidAttempt() != null) {
                if (!attempts.verify(pending.androidAttempt(), state, profile)) throw rejected("ANDROID_ATTEMPT_INACTIVE");
                verifiedAttempt = true;
                return new Callback(null, null, pending.androidAttempt());
            }
            if (pending.androidChallenge() == null) return new Callback(profile, null, null);
            String androidCode = random();
            flows.save(androidKey(androidCode, pending.androidChallenge()), profile, Duration.ofSeconds(60));
            return new Callback(null, androidCode, null);
        } catch (ResponseStatusException rejected) {
            throw rejected;
        } catch (ExpiredJwtException expired) {
            throw rejected("JWT_EXPIRED");
        } catch (PrematureJwtException premature) {
            throw rejected("JWT_NOT_YET_VALID");
        } catch (InvalidClaimException claim) {
            if (Claims.ISSUER.equals(claim.getClaimName())) throw rejected("JWT_ISSUER");
            if (Claims.AUDIENCE.equals(claim.getClaimName())) {
                Object audience = claim.getClaims().get(Claims.AUDIENCE);
                if (audience instanceof Number) throw rejected("JWT_AUDIENCE_NUMBER");
                if (audience instanceof java.util.List<?>) throw rejected("JWT_AUDIENCE_LIST");
                throw rejected(audience == null ? "JWT_AUDIENCE_MISSING" : "JWT_AUDIENCE");
            }
            throw rejected("JWT_CLAIM");
        } catch (io.jsonwebtoken.security.SignatureException signature) {
            throw rejected("JWT_SIGNATURE");
        } catch (MalformedJwtException malformed) {
            throw rejected("JWT_MALFORMED");
        } catch (UnsupportedJwtException unsupported) {
            throw rejected("JWT_UNSUPPORTED");
        } catch (RuntimeException failure) {
            // Only a local exception type. Parser messages may contain the entire JWT.
            throw rejected("UNEXPECTED_" + failure.getClass().getSimpleName());
        } finally {
            if (pending.androidAttempt() != null && !verifiedAttempt) attempts.fail(pending.androidAttempt(), state);
        }
    }

    public TelegramProfile redeemAndroid(String code, String verifier) {
        TelegramProfile profile = flows.consume(androidKey(code, pkce(verifier)), TelegramProfile.class);
        if (profile == null) throw rejected("ANDROID_EXCHANGE_INVALID");
        return profile;
    }

    // The challenge participates in both lookup and encryption. A wrong verifier cannot consume the code.
    private static String androidKey(String code, String challenge) {
        return "android:" + code + ":" + challenge;
    }

    private JsonNode fetch(String endpoint, String path, HttpMethod method, HttpEntity<?> request) {
        try {
            JsonNode response = http.execute(ISSUER + path, method, http.httpEntityCallback(request, JsonNode.class),
                    reply -> decodeResponse(endpoint, reply.getHeaders().getFirst(HttpHeaders.CONTENT_ENCODING),
                            reply.getBody()));
            if (response == null || !response.isObject()) throw rejected(endpoint + "_INVALID_BODY");
            return response;
        } catch (RestClientResponseException error) {
            throw rejected(endpoint + "_HTTP_" + error.getStatusCode().value());
        } catch (ResourceAccessException unavailable) {
            throw rejected(endpoint + "_CONNECTION");
        } catch (RestClientException unreadable) {
            throw rejected(endpoint + "_UNREADABLE");
        }
    }

    // Telegram can send gzip even without Accept-Encoding. Keep decoding local
    // to these two endpoints and limit both the wire and the expanded response.
    private static JsonNode decodeResponse(String endpoint, String encoding, InputStream body) throws IOException {
        byte[] bytes = readBounded(endpoint, body);
        if ("gzip".equalsIgnoreCase(encoding)) {
            try (var gzip = new GZIPInputStream(new ByteArrayInputStream(bytes))) {
                bytes = readBounded(endpoint, gzip);
            } catch (IOException malformed) {
                throw rejected(endpoint + "_INVALID_GZIP");
            }
        } else if (encoding != null && !"identity".equalsIgnoreCase(encoding)) {
            throw rejected(endpoint + "_UNSUPPORTED_ENCODING");
        }
        try {
            return RESPONSE_JSON.readValue(bytes);
        } catch (IOException malformed) {
            throw rejected(endpoint + "_INVALID_JSON");
        }
    }

    private static byte[] readBounded(String endpoint, InputStream input) throws IOException {
        byte[] bytes = input.readNBytes(MAX_RESPONSE_BYTES + 1);
        if (bytes.length > MAX_RESPONSE_BYTES) throw rejected(endpoint + "_TOO_LARGE");
        return bytes;
    }

    TelegramProfile verify(String token) {
        Claims claims = Jwts.parserBuilder().requireIssuer(ISSUER).requireAudience(clientId)
                .setClock(() -> java.util.Date.from(AppTime.instant()))
                .setAllowedClockSkewSeconds(30)
                .setSigningKeyResolver(new SigningKeyResolverAdapter() {
                    @Override public Key resolveSigningKey(JwsHeader header, Claims ignored) {
                        String id = header.getKeyId();
                        if (!"RS256".equals(header.getAlgorithm())) throw rejected("JWT_ALGORITHM");
                        if (id == null || id.length() > 100) throw rejected("JWT_KEY_ID");
                        return keys.get(id, TelegramOidc.this::readKey);
                    }
                }).build().parseClaimsJws(token).getBody();
        if (claims.getSubject() == null) throw rejected("JWT_SUBJECT_MISSING");
        if (claims.getExpiration() == null) throw rejected("JWT_EXPIRATION_MISSING");
        if (claims.getIssuedAt() == null) throw rejected("JWT_ISSUED_AT_MISSING");
        if (claims.getIssuedAt().toInstant().isAfter(AppTime.instant().plusSeconds(30))) {
            throw rejected("JWT_ISSUED_IN_FUTURE");
        }
        // Telegram's signed profile id may arrive as a JSON integer or a decimal string.
        // Never use the OIDC subject in place of the Telegram profile id.
        long id = telegramProfileId(claims.get("id"));
        try {
            return new TelegramProfile(id, claims.get("name", String.class),
                    claims.get("preferred_username", String.class), claims.get("picture", String.class));
        } catch (RequiredTypeException invalidType) {
            throw rejected("PROFILE_FIELD_TYPE");
        }
    }

    private static long telegramProfileId(Object value) {
        if (value == null) throw rejected("PROFILE_ID_MISSING");
        long id;
        if (value instanceof String text) {
            // Canonical positive ASCII decimal, without sign, whitespace, or leading zero.
            if (!text.matches("[1-9][0-9]{0,18}")) throw rejected("PROFILE_ID_TEXT");
            try {
                id = Long.parseLong(text);
            } catch (NumberFormatException invalid) {
                throw rejected("PROFILE_ID_RANGE");
            }
        } else if (value instanceof Integer || value instanceof Long) {
            id = ((Number) value).longValue();
        } else {
            throw rejected("PROFILE_ID_TYPE");
        }
        if (id <= 0) throw rejected("PROFILE_ID_RANGE");
        return id;
    }

    private Key readKey(String id) {
        JsonNode jwks = fetch("JWKS", "/.well-known/jwks.json", HttpMethod.GET, HttpEntity.EMPTY);
        if (!jwks.path("keys").isArray()) throw rejected("JWKS_MISSING_KEYS");
        for (JsonNode key : jwks.path("keys")) {
            if (!id.equals(key.path("kid").asText()) || !"RSA".equals(key.path("kty").asText())
                    || !"RS256".equals(key.path("alg").asText())) continue;
            try {
                var decode = Base64.getUrlDecoder();
                var spec = new RSAPublicKeySpec(new BigInteger(1, decode.decode(key.path("n").asText())),
                        new BigInteger(1, decode.decode(key.path("e").asText())));
                return KeyFactory.getInstance("RSA").generatePublic(spec);
            } catch (GeneralSecurityException | IllegalArgumentException ex) {
                throw rejected("JWKS_KEY_FORMAT");
            }
        }
        throw rejected("JWKS_KEY_NOT_FOUND");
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

    static String pkce(String verifier) {
        try {
            return Base64.getUrlEncoder().withoutPadding().encodeToString(
                    MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    // Never include request parameters, claims, provider bodies or exception messages.
    private static ResponseStatusException rejected(String reason) {
        log.warn("Telegram OIDC rejected: {}", reason);
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Telegram kirishi tasdiqlanmadi");
    }
}
