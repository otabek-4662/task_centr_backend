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
        if (success && parsed.refresh != null) save(epoch, parsed.refresh);
        session.check(epoch);
        return parsed.body;
    }

    private void save(long epoch, String refresh) throws IOException, Session.Expired {
        try {
            session.save(epoch, refresh);
        } catch (Session.Expired stale) {
            // Logout won while the server was issuing credentials. Revoke the new session too.
            try { revoke(refresh); } catch (IOException | JSONException ignored) {}
            throw stale;
        }
    }

    String refresh(long epoch) throws IOException, JSONException, Session.Expired {
        OkHttpClient scoped = withCookies(epoch);
        String previous = session.take(epoch);
        Credentials body = new Credentials(previous);
        try (Response response = scoped.newCall(post("/api/auth/refresh", body)).execute()) {
            switch (response.code()) {
                case 400, 401, 403, 404 -> throw new Session.Expired();
                case 429 -> {
                    // The rate limit is applied before authentication or token rotation.
                    session.save(epoch, previous);
                    throw new IOException();
                }
            }
            if (!response.isSuccessful()) throw new IOException();
            String json = new String(read(response.body(), MiB), StandardCharsets.UTF_8);
            JSONObject data = new JSONObject(json).getJSONObject("data");
            String token = Session.required(data, "accessToken");
            String rotated = Session.required(data, "refreshToken");
            if (previous.equals(rotated)) throw new Session.Expired();
            save(epoch, rotated);
            return token;
        } catch (IOException failure) {
            // No body write means the server definitely could not have consumed the token.
            // A lost response is ambiguous. Never re-submit that credential.
            if (!body.started) session.save(epoch, previous);
            session.check(epoch);
            throw failure;
        }
    }

    void revoke(String refresh) throws IOException, JSONException {
        if (refresh == null) return;
        Request request = post("/api/auth/logout", new Credentials(refresh));
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) throw new IOException();
        }
    }

    private static Request post(String path, RequestBody body) {
        return new Request.Builder().url(ORIGIN + path).post(body).build();
    }

    private static final class Credentials extends RequestBody {
        private final byte[] json;
        private boolean started;

        Credentials(String refresh) throws JSONException {
            json = new JSONObject().put("refreshToken", refresh).toString().getBytes(StandardCharsets.UTF_8);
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
