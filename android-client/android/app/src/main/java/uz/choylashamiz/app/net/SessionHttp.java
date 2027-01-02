package uz.choylashamiz.app.net;

import static uz.choylashamiz.app.net.TransportPolicy.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import okhttp3.Call;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okio.BufferedSink;
import org.json.JSONException;
import org.json.JSONObject;

/** Only authentication requests use the serial queue and scoped cookie jar. */
final class SessionHttp {
    private final Session session;
    private final OkHttpClient client;

    SessionHttp(Session session, OkHttpClient client) {
        this.session = session;
        this.client = client;
    }

    Response execute(long epoch, Request request) throws IOException, Session.Expired {
        return execute(epoch, request, ignored -> {});
    }

    Response execute(long epoch, Request request, java.util.function.Consumer<Call> active) throws IOException, Session.Expired {
        session.check(epoch);
        OkHttpClient scoped = auth(request.url()) ? withCookies(epoch) : client;
        Call call = scoped.newCall(request);
        active.accept(call);
        String path = request.url().encodedPath();
        if ("POST".equals(request.method())
            && path.matches("/api/v2/auth/telegram/android/(attempts|redeem|cancel)")) {
            call.timeout().timeout(12, TimeUnit.SECONDS);
        } else if ("GET".equals(request.method()) && (path.equals("/api/me") || path.equals("/api/workspaces")
            || path.matches("/api/workspaces/[^/]+/(columns|members|labels|directions|sprints)"))) {
            call.timeout().timeout(16, TimeUnit.SECONDS);
        }
        return call.execute();
    }

    private OkHttpClient withCookies(long epoch) throws Session.Expired {
        return client.newBuilder().cookieJar(session.cookies(epoch)).build();
    }

    String login(long epoch, String body, boolean success) throws JSONException, IOException, Session.Expired {
        Session.Login parsed = new Session.Login(body);
        if (success && parsed.refresh != null) save(epoch, parsed.refresh, false);
        session.check(epoch);
        return parsed.body;
    }

    private void save(long epoch, String refresh, boolean rotation) throws IOException, Session.Expired {
        try {
            if (rotation) session.replaceRefresh(epoch, refresh);
            else session.save(epoch, refresh);
        } catch (Session.Expired stale) {
            // Logout won while the server was issuing credentials. Revoke the new session too.
            try { revoke(new Session.Refresh(refresh, null, false)); } catch (IOException | JSONException ignored) {}
            throw stale;
        }
    }

    private static final String LEGACY_REFRESH = "/api/auth/refresh";
    private static final String ANDROID_REFRESH = "/api/auth/android/refresh";
    private static final String RECOVERY_HEADER = "X-Choy-Refresh-Recovery";
    private long capabilityCheckedAt;
    private boolean recoverySupported;
    private long retryEpoch = -1;
    private long retryAt;

    private boolean recoverySupported() throws IOException {
        long now = System.nanoTime();
        if (capabilityCheckedAt != 0 && now - capabilityCheckedAt < TimeUnit.MINUTES.toNanos(2)) {
            return recoverySupported;
        }
        Request probe = new Request.Builder().url(ORIGIN + "/api/v1/config/public").get().build();
        try (Response response = shortCall(client, probe).execute()) {
            if (response.code() == 429) throw rateLimited(response);
            if (!response.isSuccessful()) throw new IOException();
            recoverySupported = "1".equals(response.header(RECOVERY_HEADER));
            capabilityCheckedAt = now;
            return recoverySupported;
        }
    }

    private static Call shortCall(OkHttpClient client, Request request) {
        Call call = client.newCall(request);
        call.timeout().timeout(18, TimeUnit.SECONDS);
        return call;
    }

    String refresh(long epoch) throws IOException, JSONException, Session.Expired {
        long remaining = retryAt - System.nanoTime();
        if (retryEpoch == epoch && remaining > 0) {
            throw new Session.RateLimited(Math.max(1, TimeUnit.NANOSECONDS.toSeconds(remaining) + 1));
        }
        try {
            return rotate(epoch);
        } catch (Session.RateLimited limited) {
            retryEpoch = epoch;
            retryAt = System.nanoTime() + TimeUnit.SECONDS.toNanos(limited.retryAfterSeconds);
            throw limited;
        }
    }

    private String rotate(long epoch) throws IOException, JSONException, Session.Expired {
        Session.Refresh stored = session.refresh(epoch);
        if (stored.legacyPending()) throw new Session.RecoveryRequired();
        boolean recoverable = stored.recoveryKey() != null || recoverySupported();
        Session.Refresh previous = session.beginRefresh(epoch, recoverable);
        Credentials body = new Credentials(previous.token(), previous.recoveryKey());
        try (Response response = shortCall(withCookies(epoch), post(recoverable ? ANDROID_REFRESH : LEGACY_REFRESH, body)).execute()) {
            if (response.code() == 429) {
                // Only our pre-auth limiter can prove a written legacy attempt did not rotate.
                if (!recoverable && legacyRejection(response, "RATE_LIMITED")) session.replaceRefresh(epoch, previous.token());
                throw rateLimited(response);
            }
            if (response.code() == 503) {
                // Modern refresh retains its credentials automatically. Legacy refresh
                // can reuse them only after an explicit rejection before rotation.
                if (!recoverable && legacyRejection(response, "DB_TEMPORARILY_UNAVAILABLE")) {
                    session.replaceRefresh(epoch, previous.token());
                }
                throw new Session.Unavailable(retryAfterSeconds(response));
            }
            if (!response.isSuccessful()) {
                String json = new String(read(response.body(), MiB), StandardCharsets.UTF_8);
                JSONObject error;
                try { error = new JSONObject(json); }
                catch (JSONException malformed) { throw new IOException(); }
                String code = error.optString("errorCode");
                String message = error.optString("message");
                if ("SESSION_RECOVERY_ELAPSED".equals(code)) throw new Session.RecoveryRequired();
                boolean expired = "SESSION_EXPIRED".equals(code) || "AUTH_CHANNEL_REQUIRED".equals(code)
                        || "AUTH_DEVICE_REQUIRED".equals(code)
                        || !recoverable && legacySessionEnded(response.code(), message);
                if (expired) {
                    session.replaceRefresh(epoch, null);
                    throw new Session.Expired();
                }
                throw new IOException();
            }
            String json = new String(read(response.body(), MiB), StandardCharsets.UTF_8);
            JSONObject data = new JSONObject(json).getJSONObject("data");
            String token = Session.required(data, "accessToken");
            String rotated = Session.required(data, "refreshToken");
            if (previous.token().equals(rotated)) throw new IOException();
            save(epoch, rotated, true);
            return token;
        } catch (IOException failure) {
            // A legacy attempt can only be reused when no request body reached the transport.
            if (!recoverable && !body.started) session.replaceRefresh(epoch, previous.token());
            session.check(epoch);
            throw failure;
        }
    }

    private static boolean legacySessionEnded(int status, String message) {
        return status == 404 && (message.equals("Refresh token bazada topilmadi")
                || message.equals("Foydalanuvchi topilmadi"))
            || status == 403 && (message.startsWith("Sessiya tugatilgan.")
                || message.startsWith("Refresh token muddati tugagan.")
                || message.startsWith("Xavfsizlik ogohlantirishi: Ushbu refresh token")
                || message.equals("Foydalanuvchi hisobi faol emas"));
    }

    private static boolean legacyRejection(Response response, String errorCode) throws IOException {
        try {
            JSONObject json = new JSONObject(new String(read(response.body(), MiB), StandardCharsets.UTF_8));
            return errorCode.equals(json.optString("errorCode"))
                && LEGACY_REFRESH.equals(json.optString("path"));
        } catch (JSONException ignored) {
            return false;
        }
    }

    private static Session.RateLimited rateLimited(Response response) {
        return new Session.RateLimited(retryAfterSeconds(response));
    }

    private static long retryAfterSeconds(Response response) {
        long seconds = 5;
        try { seconds = Long.parseLong(response.header("Retry-After", "5")); }
        catch (NumberFormatException ignored) {
            java.util.Date until = response.headers().getDate("Retry-After");
            if (until != null) {
                java.util.Date serverTime = response.headers().getDate("Date");
                long now = serverTime == null ? System.currentTimeMillis() : serverTime.getTime();
                seconds = (until.getTime() - now + 999) / 1000;
            }
        }
        return Math.max(1, Math.min(Integer.MAX_VALUE, seconds));
    }

    void revoke(Session.Refresh refresh) throws IOException, JSONException {
        if (refresh == null) return;
        boolean recoverable = refresh.recoveryKey() != null;
        Request request = post(recoverable ? "/api/auth/android/logout" : "/api/auth/logout",
            new Credentials(refresh.token(), refresh.recoveryKey()));
        try (Response response = shortCall(client, request).execute()) {
            if (!response.isSuccessful() || refresh.legacyPending()) throw new IOException();
        }
    }

    private static Request post(String path, RequestBody body) {
        return new Request.Builder().url(ORIGIN + path).post(body).build();
    }

    private static final class Credentials extends RequestBody {
        private final byte[] json;
        private boolean started;

        Credentials(String refresh, String recoveryKey) throws JSONException {
            json = new JSONObject().put("refreshToken", refresh).put("recoveryKey", recoveryKey)
                .toString().getBytes(StandardCharsets.UTF_8);
        }

        @Override public MediaType contentType() { return JSON; }
        @Override public long contentLength() { return json.length; }
        @Override public boolean isOneShot() { return true; }
        @Override public void writeTo(BufferedSink sink) throws IOException {
            started = true;
            sink.write(json);
        }
    }
}
