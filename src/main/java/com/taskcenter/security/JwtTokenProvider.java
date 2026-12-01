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

    public String generateToken(Authentication authentication) {
        User userPrincipal = (User) authentication.getPrincipal();
        return issueToken(userPrincipal, authentication.isAuthenticated());
    }

    public String generateTokenFromUser(User user) {
        return issueToken(user, false);
    }

    public boolean isPasswordAuthenticated(String token) {
        return Boolean.TRUE.equals(readClaims(token).get("admin_eligible_password_auth"));
    }

    public boolean matchesAuthEpoch(String token, User user) {
        if (user.getAuthEpoch() == 0) return true;
        return Long.valueOf(user.getAuthEpoch()).equals(readClaims(token).get("auth_epoch", Long.class));
    }

    private String issueToken(User user, boolean passwordAuthenticated) {
        String userId = user.getId();
        if (userId == null || userId.isBlank()) {
            throw new IllegalArgumentException("A persisted user ID is required");
        }
        return Jwts.builder()
                .setSubject(userId)
                .claim("id", userId)
                .claim("role", user.getRole().name())
                .claim("admin_eligible_password_auth", passwordAuthenticated)
                .claim("auth_epoch", user.getAuthEpoch())
                .setIssuedAt(new Date())
                .setExpiration(new Date((new Date()).getTime() + jwtExpirationMs))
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

}
