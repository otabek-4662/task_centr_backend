package uz.choylashamiz.app.net;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import okhttp3.Cookie;
import okhttp3.CookieJar;
import okhttp3.HttpUrl;

/** Scoped to backend auth requests. Persist only trusted-device cookies, never challenge cookies. */
final class VerificationCookies implements CookieJar {
    private static final String DEVICES = "devices.v1";
    private static final HttpUrl BASE = HttpUrl.get(TransportPolicy.ORIGIN);
    private final Map<String, Cookie> cookies = new LinkedHashMap<>();
    private final Session.Storage storage;
    private boolean loaded;
    private boolean detached;

    VerificationCookies(Session.Storage storage) {
        this.storage = storage;
    }

    synchronized void detach() {
        detached = true;
        cookies.clear();
    }

    private static boolean allowed(HttpUrl url) {
        return url.isHttps() && url.host().equals(BASE.host()) && url.port() == BASE.port()
            && TransportPolicy.auth(url);
    }

    private static boolean device(Cookie cookie) {
        return cookie.name().startsWith("__Host-device-") && cookie.persistent();
    }

    private void accept(Cookie cookie) {
        if (!cookie.hostOnly() || !cookie.domain().equals(BASE.host()) || !cookie.secure() || !cookie.httpOnly()) return;
        String name = cookie.name();
        if (!(name.startsWith("__Host-") && "/".equals(cookie.path())) && !name.startsWith("__Secure-")) return;
        if (name.length() > 100 || cookie.value().length() > 128) return;
        cookies.remove(name);
        if (cookie.expiresAt() > System.currentTimeMillis()) cookies.put(name, cookie);
        if (cookies.size() > 24) cookies.remove(cookies.keySet().iterator().next());
    }

    private void load() {
        if (loaded) return;
        loaded = true;
        try {
            String saved = storage.read(DEVICES);
            if (saved == null) return;
            for (String line : saved.split("\n")) {
                Cookie cookie = Cookie.parse(BASE, line);
                if (cookie != null && device(cookie)) accept(cookie);
            }
        } catch (IOException ignored) {
            // The backend can request a new device verification if trust is unavailable.
        }
    }

    @Override
    public synchronized void saveFromResponse(HttpUrl url, List<Cookie> incoming) {
        if (detached || !allowed(url)) return;
        load();
        boolean changed = false;
        for (Cookie cookie : incoming) {
            accept(cookie);
            changed |= device(cookie);
        }
        if (changed) {
            StringBuilder saved = new StringBuilder();
            for (Cookie cookie : cookies.values()) {
                if (device(cookie)) saved.append(cookie).append('\n');
            }
            try {
                storage.write(DEVICES, saved.length() == 0 ? null : saved.toString());
            } catch (IOException ignored) {
                // Trust remains available in memory only.
            }
        }
    }

    @Override
    public synchronized List<Cookie> loadForRequest(HttpUrl url) {
        if (detached || !allowed(url)) return Collections.emptyList();
        load();
        long now = System.currentTimeMillis();
        cookies.values().removeIf(cookie -> cookie.expiresAt() <= now);
        List<Cookie> result = new ArrayList<>();
        for (Cookie cookie : cookies.values()) {
            if (cookie.matches(url)) result.add(cookie);
        }
        return result;
    }
}
