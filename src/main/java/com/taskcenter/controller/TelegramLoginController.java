package com.taskcenter.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.taskcenter.dto.ApiResponse;
import com.taskcenter.dto.AuthResponse;
import com.taskcenter.model.User;
import com.taskcenter.security.TelegramInitDataValidator;
import com.taskcenter.security.TelegramProfile;
import com.taskcenter.service.TelegramLoginService;
import com.taskcenter.service.TelegramOidc;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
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
    private final TelegramInitDataValidator validator;
    private final ObjectMapper mapper;
    private final TelegramLoginService login;
    private final TelegramOidc oidc;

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
            @RequestParam(name = "android_challenge", required = false) String androidChallenge) {
        var auth = oidc.begin(androidChallenge);
        return redirect(auth.url(), cookie(auth.state(), Duration.ofMinutes(5)));
    }

    @SecurityRequirements
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "303",
            description = "Kirish oqimining navbatdagi sahifasiga yo'naltiriladi")
    @GetMapping("/callback")
    public ResponseEntity<Void> callback(@RequestParam(required = false) String code,
                                         @RequestParam(required = false) String state,
                                         @CookieValue(name = COOKIE, required = false) String browserState) {
        TelegramLoginService.TelegramLoginResult flow;
        try {
            var result = oidc.exchange(code, state, browserState);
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

    private static ResponseEntity<Void> redirect(URI location, ResponseCookie cookie) {
        return ResponseEntity.status(HttpStatus.SEE_OTHER).location(location).cacheControl(CacheControl.noStore())
                .header("Referrer-Policy", "no-referrer").header(HttpHeaders.SET_COOKIE, cookie.toString()).build();
    }

    private static <T> ResponseEntity<ApiResponse<T>> noStore(T data) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.success("ok", data));
    }
}
