package com.taskcenter.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.taskcenter.dto.ApiResponse;
import com.taskcenter.dto.AuthResponse;
import com.taskcenter.model.User;
import com.taskcenter.security.TelegramInitDataValidator;
import com.taskcenter.security.TelegramProfile;
import com.taskcenter.service.TelegramAndroidAttempts;
import com.taskcenter.service.TelegramLoginService;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.taskcenter.service.TelegramOidc;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Telegram Auth")
@RequestMapping("/api/v2/auth/telegram")
public class TelegramLoginController {
    private static final String COOKIE = "__Secure-tg_state";
    private static final String CHOICE_COOKIE = "__Secure-tg_choice";
    private static final String ANDROID_STATE_PREFIX = "__Secure-tg_a_";
    static final String RETURN_COOKIE = "__Secure-tg_android_verified";
    static final String ANDROID_RETURN = "/auth/telegram-android";
    private final TelegramInitDataValidator validator;
    private final ObjectMapper mapper;
    private final TelegramLoginService login;
    private final TelegramOidc oidc;
    private final TelegramAndroidAttempts attempts;

    public record MiniAppRequest(@NotBlank @Size(max = 16384) String initData) {}
    public record Selection(@NotNull UUID flowId, @NotBlank @Size(max = 255) String userId) {}
    public record AndroidExchange(
            @NotNull @Pattern(regexp = TelegramOidc.ANDROID_VALUE) String code,
            @NotNull @Pattern(regexp = TelegramOidc.ANDROID_VALUE) String verifier) {}

    @SecurityRequirements
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "303",
            description = "Kirish oqimining navbatdagi sahifasiga yo'naltiriladi")
    @GetMapping("/authorize")
    public ResponseEntity<Void> authorize(
            @RequestParam(name = "android_challenge", required = false) String androidChallenge,
            @RequestParam(name = "android_attempt", required = false) UUID androidAttempt) {
        var auth = oidc.begin(androidChallenge, androidAttempt);
        if (androidAttempt == null) return redirect(auth.url(), cookie(auth.state(), Duration.ofMinutes(5)));
        return redirect(auth.url(), androidStateCookie(auth.state(), auth.state()), returnCookie("", Duration.ZERO));
    }

    @SecurityRequirements
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "303",
            description = "Kirish oqimining navbatdagi sahifasiga yo'naltiriladi")
    @GetMapping("/callback")
    public ResponseEntity<Void> callback(@RequestParam(required = false) String code,
                                         @RequestParam(required = false) String state,
                                         @CookieValue(name = COOKIE, required = false) String browserState,
                                         HttpServletRequest request) {
        String androidState = androidState(request.getCookies(), state);
        if ("returned".equals(androidState)) return redirect(URI.create(ANDROID_RETURN + "/return"));
        TelegramLoginService.TelegramLoginResult flow;
        try {
            var result = oidc.exchange(code, state, androidState == null ? browserState : androidState);
            if (result.androidAttempt() != null) {
                log.info("Telegram Android independent confirmation verified");
                return redirect(URI.create(ANDROID_RETURN + "/return"), androidStateCookie(state, "returned"),
                        returnCookie(result.androidAttempt().toString(), Duration.ofMinutes(5)));
            }
            if (result.androidCode() != null) {
                // A browser can refuse an automatic custom-scheme redirect. A same-origin
                // landing page gives the user an explicit app-launch gesture; the code is
                // kept in the fragment, not sent to the static resource or request logs.
                log.info("Telegram Android return issued");
                return redirect(URI.create("/app/telegram-return.html#code=" + result.androidCode()),
                        cookie("", Duration.ZERO));
            }
            flow = login.browser(result.profile());
        } catch (org.springframework.web.server.ResponseStatusException failure) {
            if (failure.getStatusCode().value() != 401) throw failure;
            if (androidState != null) {
                return redirect(URI.create(ANDROID_RETURN + "/return"), androidStateCookie(state, "returned"));
            }
            return ResponseEntity.status(HttpStatus.SEE_OTHER).location(URI.create("/app/#telegramRetry"))
                    .cacheControl(CacheControl.noStore()).header("Referrer-Policy", "no-referrer")
                    .header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO).toString()).build();
        }
        return ResponseEntity.status(HttpStatus.SEE_OTHER).location(URI.create("/app/#telegramLogin"))
                .cacheControl(CacheControl.noStore()).header("Referrer-Policy", "no-referrer")
                .header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO).toString(),
                        scopedCookie(CHOICE_COOKIE, flow.flowId().toString(), Duration.ofMinutes(5)).toString()).build();
    }

    @SecurityRequirements
    @io.swagger.v3.oas.annotations.Operation(summary = "Android bir martalik kodini Telegram akkaunt tanloviga almashtirish")
    @PostMapping("/android/exchange")
    public ResponseEntity<ApiResponse<BrowserChoice>> androidExchange(@Valid @RequestBody AndroidExchange request) {
        var flow = login.browser(oidc.redeemAndroid(request.code(), request.verifier()));
        var choice = new BrowserChoice(flow.flowId(), flow.accounts());
        log.info("Telegram Android exchange completed");
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE,
                        scopedCookie(CHOICE_COOKIE, flow.flowId().toString(), Duration.ofMinutes(5)).toString())
                .body(ApiResponse.success("ok", choice));
    }

    public record AndroidAttemptStart(@NotNull @Pattern(regexp = TelegramOidc.ANDROID_VALUE) String challenge) {}
    public record AndroidAttemptCreated(UUID attempt) {}
    public record AndroidAttemptProof(@NotNull UUID attempt,
            @NotNull @Pattern(regexp = TelegramOidc.ANDROID_VALUE) String verifier) {}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AndroidAttemptResult(TelegramAndroidAttempts.Status status, BrowserChoice choice) {}

    @SecurityRequirements
    @PostMapping("/android/attempts")
    public ResponseEntity<ApiResponse<AndroidAttemptCreated>> androidAttempt(@Valid @RequestBody AndroidAttemptStart request) {
        return noStore(new AndroidAttemptCreated(attempts.create(request.challenge())));
    }

    @SecurityRequirements
    @PostMapping("/android/redeem")
    public ResponseEntity<ApiResponse<AndroidAttemptResult>> androidRedeem(@Valid @RequestBody AndroidAttemptProof proof) {
        var result = attempts.redeem(proof.attempt(), proof.verifier());
        if (result.choice() == null) return noStore(new AndroidAttemptResult(result.status(), null));
        var choice = new BrowserChoice(result.choice().flowId(), result.choice().accounts());
        log.info("Telegram Android independent redemption completed");
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE,
                        scopedCookie(CHOICE_COOKIE, choice.flowId().toString(), Duration.ofMinutes(5)).toString())
                .body(ApiResponse.success("ok", new AndroidAttemptResult(result.status(), choice)));
    }

    @SecurityRequirements
    @PostMapping("/android/cancel")
    public ResponseEntity<ApiResponse<AndroidAttemptResult>> androidCancel(@Valid @RequestBody AndroidAttemptProof proof) {
        return noStore(new AndroidAttemptResult(attempts.cancel(proof.attempt(), proof.verifier()), null));
    }

    @SecurityRequirements
    @PostMapping("/mini-app")
    public ResponseEntity<ApiResponse<TelegramLoginService.TelegramLoginResult>> miniApp(@Valid @RequestBody MiniAppRequest request) {
        return noStore(login.start(profile(request)));
    }

    @SecurityRequirements
    @GetMapping("/options")
    public ResponseEntity<ApiResponse<BrowserChoice>> options(
            @CookieValue(name = CHOICE_COOKIE, required = false) UUID flowId) {
        return noStore(new BrowserChoice(flowId, login.options(flowId)));
    }

    public record BrowserChoice(UUID flowId, List<TelegramLoginService.Account> accounts) {}

    @SecurityRequirements
    @PostMapping("/select")
    public ResponseEntity<ApiResponse<AuthResponse>> select(@Valid @RequestBody Selection request,
            @CookieValue(name = CHOICE_COOKIE, required = false) UUID browserFlow) {
        return noStore(login.select(request.flowId(), request.userId(), browserFlow));
    }

    @SecurityRequirements
    @io.swagger.v3.oas.annotations.Operation(summary = "Telegram akkauntini tanlash va kerak bo‘lsa qurilmani tasdiqlash")
    @PostMapping("/select-login")
    public ResponseEntity<ApiResponse<com.taskcenter.service.AuthService.LoginResult>> selectLogin(
            @Valid @RequestBody Selection request, @CookieValue(name = CHOICE_COOKIE, required = false) UUID browserFlow) {
        return noStore(login.selectLogin(request.flowId(), request.userId(), browserFlow));
    }

    @PostMapping("/accounts")
    public ResponseEntity<ApiResponse<AuthResponse>> add(@AuthenticationPrincipal User user, @Valid @RequestBody MiniAppRequest request) {
        return noStore(login.add(profile(request), user.getId()));
    }

    private TelegramProfile profile(MiniAppRequest request) {
        return TelegramProfile.miniApp(validator, mapper, request.initData());
    }

    private static ResponseCookie cookie(String value, Duration age) {
        return scopedCookie(COOKIE, value, age);
    }

    private static ResponseCookie scopedCookie(String name, String value, Duration age) {
        return ResponseCookie.from(name, value).secure(true).httpOnly(true).sameSite("Lax")
                .path("/api/v2/auth/telegram/").maxAge(age).build();
    }

    private static String androidState(Cookie[] cookies, String state) {
        if (cookies == null || state == null || !state.matches(TelegramOidc.ANDROID_VALUE)) return null;
        for (Cookie cookie : cookies) {
            if ((ANDROID_STATE_PREFIX + state).equals(cookie.getName())) return cookie.getValue();
        }
        return null;
    }

    private static ResponseCookie androidStateCookie(String state, String value) {
        return scopedCookie(ANDROID_STATE_PREFIX + state, value, Duration.ofMinutes(5));
    }

    private static ResponseCookie returnCookie(String value, Duration age) {
        return ResponseCookie.from(RETURN_COOKIE, value).secure(true).httpOnly(true).sameSite("Lax")
                .path(ANDROID_RETURN).maxAge(age).build();
    }

    private static ResponseEntity<Void> redirect(URI location, ResponseCookie... cookies) {
        return ResponseEntity.status(HttpStatus.SEE_OTHER).location(location).cacheControl(CacheControl.noStore())
                .header("Referrer-Policy", "no-referrer")
                .header(HttpHeaders.SET_COOKIE, java.util.Arrays.stream(cookies).map(ResponseCookie::toString)
                        .toArray(String[]::new)).build();
    }

    private static <T> ResponseEntity<ApiResponse<T>> noStore(T data) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.success("ok", data));
    }
}
