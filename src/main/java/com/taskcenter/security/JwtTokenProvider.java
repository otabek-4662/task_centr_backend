package com.taskcenter.security;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import com.taskcenter.model.User;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

@Component
public class JwtTokenProvider {

    private static final String DEFAULT_SECRET =
            "super-secret-key-that-needs-to-be-at-least-256-bits-long-for-hs256-algorithm-to-work-properly";

    @Value("${jwt.secret}")
    private String jwtSecret;

    @Value("${jwt.expiration}")
    private int jwtExpirationMs;

    @PostConstruct
    public void validateConfig() {
        if (jwtSecret == null || jwtSecret.isBlank()) {
            throw new IllegalStateException("jwt.secret must not be empty");
        }
        if (DEFAULT_SECRET.equals(jwtSecret)) {
            throw new IllegalStateException(
                    "jwt.secret must be overridden via JWT_SECRET env var. Using the default secret is insecure.");
        }
        if (jwtSecret.length() < 32) {
            throw new IllegalStateException(
                    "jwt.secret must be at least 256 bits (32+ chars) for HS256.");
        }
    }

    private SecretKey getSigningKey() {
        return Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
    }

    private static final String CHANNEL_LINK_SCOPE = "channel_link";

    public String generateToken(Authentication authentication) {
        User userPrincipal = (User) authentication.getPrincipal();
        return issueToken(userPrincipal, authentication.isAuthenticated());
    }

    public String generateTokenFromUser(User user) {
        return issueToken(user, false);
    }

    public String generateChannelLinkToken(User user) {
        return issueToken(user, false, CHANNEL_LINK_SCOPE, 15 * 60 * 1000, null);
    }

    public boolean isChannelLinkToken(String token) {
        return CHANNEL_LINK_SCOPE.equals(readClaims(token).get("scope"));
    }

    public java.time.Instant legacyAccessExpiresAt(String token) {
        Claims claims = readClaims(token);
        return claims.get("scope") == null ? claims.getExpiration().toInstant() : null;
    }

    public boolean isPasswordAuthenticated(String token) {
        return Boolean.TRUE.equals(readClaims(token).get("admin_eligible_password_auth"));
    }

    public boolean matchesAuthEpoch(String token, User user) {
        if (user.getAuthEpoch() == 0) return true;
        return Long.valueOf(user.getAuthEpoch()).equals(readClaims(token).get("auth_epoch", Long.class));
    }

    private String issueToken(User user, boolean passwordAuthenticated) {
        return issueToken(user, passwordAuthenticated, "access", jwtExpirationMs, null);
    }

    public String sessionToken(User user, boolean passwordAuthenticated, java.util.UUID sessionId) {
        return issueToken(user, passwordAuthenticated, "access", jwtExpirationMs, java.util.Objects.requireNonNull(sessionId));
    }

    public java.util.UUID sessionId(String token) {
        String id = readClaims(token).get("sid", String.class);
        return id == null ? null : java.util.UUID.fromString(id);
    }

    private String issueToken(User user, boolean passwordAuthenticated, String scope, long ttlMs, java.util.UUID sessionId) {
        String userId = user.getId();
        if (userId == null || userId.isBlank()) {
            throw new IllegalArgumentException("A persisted user ID is required");
        }
        return Jwts.builder()
                .setSubject(userId)
                .claim("id", userId)
                .claim("role", user.getRole().name())
                .claim("scope", scope)
                .claim("sid", sessionId == null ? null : sessionId.toString())
                .claim("admin_eligible_password_auth", passwordAuthenticated)
                .claim("auth_epoch", user.getAuthEpoch())
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + ttlMs))
                .signWith(getSigningKey(), SignatureAlgorithm.HS256)
                .compact();
    }

    public String getUserIdFromJWT(String token) {
        Claims claims = readClaims(token);
        // Existing tokens use a mutable name as their subject. Only the signed ID binds the account.
        if (!(claims.get("id") instanceof String userId) || userId.isBlank() || claims.getExpiration() == null) {
            throw new MalformedJwtException("JWT must contain a user ID and expiration");
        }
        return userId;
    }

    private Claims readClaims(String token) {
        return Jwts.parserBuilder().setSigningKey(getSigningKey()).build().parseClaimsJws(token).getBody();
    }

    public boolean validateToken(String authToken) {
        try {
            getUserIdFromJWT(authToken);
            return true;
        } catch (JwtException | IllegalArgumentException ex) {
            // Invalid, malformed or empty token
            return false;
        }
    }


    /** Shorten an existing signed access token, preserving the original privilege and expiry ceiling. */
    public String browserAccess(String access) {
        var claims = readClaims(access);
        if (!"access".equals(claims.get("scope")) || claims.get("sid") == null) {
            throw new MalformedJwtException("Session token required");
        }
        long expiry = Math.min(System.currentTimeMillis() + 900_000L, claims.getExpiration().getTime());
        return Jwts.builder().setClaims(claims).setExpiration(new Date(expiry))
                .signWith(getSigningKey(), SignatureAlgorithm.HS256).compact();
    }
}
