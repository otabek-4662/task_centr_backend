package com.taskcenter.controller;

import com.taskcenter.dto.ApiResponse;
import com.taskcenter.dto.TokenRefreshRequest;
import com.taskcenter.security.JwtTokenProvider;
import com.taskcenter.service.AuthService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.Duration;

/** First-party browser bridge. The normal API and STOMP continue to require a bearer. */
@Hidden
@RestController
@RequiredArgsConstructor
@RequestMapping(BrowserSessionController.PATH)
public class BrowserSessionController {
    static final String PATH = "/api/auth/browser";
    private static final String ACCESS = "tc_access";
    private static final String REFRESH = "tc_refresh";
    private final AuthService auth;
    private final JwtTokenProvider jwt;

    public record Credentials(@NotBlank @Size(max=4096) String token, @NotBlank @Size(max=128) String refreshToken) {}
    public record Access(String token) {}

    static void requireOrigin(HttpServletRequest request) {
        String origin = UriComponentsBuilder.fromHttpUrl(request.getRequestURL().toString())
                .replacePath(null).replaceQuery(null).build().toUriString();
        if (!"1".equals(request.getHeader("X-TC-Browser")) || !origin.equals(request.getHeader("Origin"))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }

    private String cookie(String key, String value, Duration ttl) {
        return ResponseCookie.from(key, value).httpOnly(true).secure(true).sameSite("Strict")
                .path(PATH).maxAge(ttl).build().toString();
    }

    private ResponseEntity<ApiResponse<Access>> issue(String access, String refresh) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).header(HttpHeaders.SET_COOKIE,
                cookie(ACCESS, access, Duration.ofMinutes(15)), cookie(REFRESH, refresh, Duration.ofDays(30)))
                .body(ApiResponse.success("ok", new Access(access)));
    }

    @PostMapping("/bind")
    public ResponseEntity<ApiResponse<Access>> bind(HttpServletRequest request, @Valid @RequestBody Credentials body) {
        requireOrigin(request);
        return issue(auth.bindBrowser(body.token(), body.refreshToken()), body.refreshToken());
    }

    @PostMapping("/resume")
    public ResponseEntity<ApiResponse<Access>> resume(HttpServletRequest request,
            @CookieValue(name=ACCESS, required=false) String access,
            @CookieValue(name=REFRESH, required=false) String refresh) {
        requireOrigin(request);
        if (refresh == null || refresh.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        if (access != null && jwt.validateToken(access)) {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .body(ApiResponse.success("ok", new Access(access)));
        }
        var input = new TokenRefreshRequest();
        input.setRefreshToken(refresh);
        var rotated = auth.refresh(input);
        return issue(jwt.browserAccess(rotated.getAccessToken()), rotated.getRefreshToken());
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(HttpServletRequest request,
            @CookieValue(name=REFRESH, required=false) String refresh) {
        requireOrigin(request);
        auth.logout(refresh);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).header(HttpHeaders.SET_COOKIE,
                cookie(ACCESS, "", Duration.ZERO), cookie(REFRESH, "", Duration.ZERO))
                .body(ApiResponse.success("ok", null));
    }
}
