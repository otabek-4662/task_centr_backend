package com.taskcenter.service;

import com.taskcenter.util.InvitationTokenUtil;
import jakarta.servlet.http.Cookie;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Duration;
import java.util.Arrays;

final class DeviceCookies {
    private DeviceCookies() {}

    private static ServletRequestAttributes context() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs ? attrs : null;
    }

    static String header(String name) {
        var attrs = context();
        String value = attrs == null ? null : attrs.getRequest().getHeader(name);
        return value == null ? "" : value;
    }

    static String hash(String name) {
        var attrs = context();
        Cookie[] cookies = attrs == null ? null : attrs.getRequest().getCookies();
        if (cookies == null) return null;
        return Arrays.stream(cookies).filter(c -> name.equals(c.getName())).map(Cookie::getValue)
                .filter(v -> v != null && v.matches("[A-Za-z0-9_-]{43}"))
                .map(InvitationTokenUtil::hashToken).findFirst().orElse(null);
    }

    static String issue(String name, Duration age) {
        String raw = InvitationTokenUtil.generateToken();
        var attrs = context();
        if (attrs != null && attrs.getResponse() != null) {
            var cookie = ResponseCookie.from(name, raw).httpOnly(true).secure(true)
                    .sameSite("Lax").path("/").maxAge(age).build();
            attrs.getResponse().addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
        }
        return InvitationTokenUtil.hashToken(raw);
    }
}
