package uz.choylashamiz.app.net;

import static org.junit.Assert.*;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.List;
import okhttp3.Interceptor;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;

public class SessionHttpTest {
    private final SessionTest.Memory disk = new SessionTest.Memory();
    private final Session session = new Session(disk);
    private final List<String> paths = new ArrayList<>();
    private static final String ROTATED = "{\"data\":{\"accessToken\":\"access\",\"refreshToken\":\"second\"}}";
    private static final String EXPIRED = "{\"errorCode\":\"SESSION_EXPIRED\"}";

    @Test public void honorsHttpDateAndLongRetryAfter() {
        SessionHttp client = http(session, true, chain -> reply(chain.request(), 429, "{}").newBuilder()
                .header("Date", "Fri, 01 Jan 2027 00:00:00 GMT")
                .header("Retry-After", "Fri, 01 Jan 2027 02:00:00 GMT").build());
        assertEquals(7200, assertThrows(Session.RateLimited.class, () -> client.refresh(0)).retryAfterSeconds);
    }

    @Before public void signedIn() throws Exception {
        session.save(0, "first");
    }

    // Synthetic transport failures and responses. No connection to a real API.
    private SessionHttp http(Session manager, boolean supportsRecovery, Interceptor interceptor) {
        return new SessionHttp(manager, TransportPolicy.client().newBuilder().addInterceptor(chain -> {
            Request request = chain.request();
            String path = request.url().encodedPath();
            assertEquals(TransportPolicy.ORIGIN + path, request.url().toString());
            paths.add(path);
            if (path.equals("/api/v1/config/public")) {
                return reply(request, 200, "{}").newBuilder()
                    .header("X-Choy-Refresh-Recovery", supportsRecovery ? "1" : "0").build();
            }
            assertTrue(request.body().isOneShot());
            return interceptor.intercept(chain);
        }).build());
    }

    private static JSONObject credentials(Request request) throws IOException {
        Buffer sink = new Buffer();
        request.body().writeTo(sink);
        try {
            return new JSONObject(sink.readUtf8());
        } catch (JSONException malformed) {
            throw new AssertionError("Incorrect credential payload");
        }
    }

    private static Response reply(Request request, int code, String json) {
        return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
            .code(code).message("test").body(ResponseBody.create(json, TransportPolicy.JSON)).build();
    }

    @Test public void retrievesLostResponseWithTheSameKeyAfterProcessDeath() throws Exception {
        session.readDrafts(0, "A");
        session.writeDrafts(0, "A", "draft");
        final String[] key = new String[1];
        SessionHttp before = http(session, true, chain -> {
            JSONObject sent = credentials(chain.request());
            assertEquals("first", sent.optString("refreshToken"));
            key[0] = sent.optString("recoveryKey");
            assertEquals(43, key[0].length());
            throw new SocketTimeoutException();
        });
        assertThrows(SocketTimeoutException.class, () -> before.refresh(0));
        Session restarted = new Session(disk);
        SessionHttp after = http(restarted, false, chain -> {
            JSONObject sent = credentials(chain.request());
            assertEquals("first", sent.optString("refreshToken"));
            assertEquals(key[0], sent.optString("recoveryKey"));
            return reply(chain.request(), 200, ROTATED);
        });
        assertEquals("access", after.refresh(0));
        assertEquals("draft", restarted.readDrafts(0, "A"));
        assertEquals("second", restarted.refresh(0).token());
        assertNull(restarted.refresh(0).recoveryKey());
        assertEquals(List.of("/api/v1/config/public", "/api/auth/android/refresh", "/api/auth/android/refresh"), paths);
    }

    @Test public void preservesRecoveryKeyAndDraftAfter503() throws Exception {
        session.readDrafts(0, "A");
        session.writeDrafts(0, "A", "draft");
        SessionHttp busy = http(session, true, chain -> {
            credentials(chain.request());
            return reply(chain.request(), 503, "{}").newBuilder().header("Retry-After", "2").build();
        });
        assertEquals(2, assertThrows(Session.Unavailable.class, () -> busy.refresh(0)).retryAfterSeconds);
        Session restarted = new Session(disk);
        Session.Refresh pending = restarted.refresh(0);
        assertEquals("first", pending.token());
        assertEquals(43, pending.recoveryKey().length());
        SessionHttp recovered = http(restarted, true, chain -> {
            JSONObject sent = credentials(chain.request());
            assertEquals(pending.token(), sent.optString("refreshToken"));
            assertEquals(pending.recoveryKey(), sent.optString("recoveryKey"));
            return reply(chain.request(), 200, ROTATED);
        });
        assertEquals("access", recovered.refresh(0));
        assertEquals("draft", restarted.readDrafts(0, "A"));
    }

    @Test public void retriesLegacyOnlyOnExplicitAcquisitionRejection() throws Exception {
        SessionHttp busy = http(session, false, chain -> {
            credentials(chain.request());
            return reply(chain.request(), 503, """
                {"errorCode":"DB_TEMPORARILY_UNAVAILABLE","path":"/api/auth/refresh"}
                """);
        });
        assertThrows(Session.Unavailable.class, () -> busy.refresh(0));
        assertFalse(session.refresh(0).legacyPending());
        SessionHttp ambiguous = http(session, false, chain -> {
            credentials(chain.request());
            return reply(chain.request(), 503, "{}");
        });
        assertThrows(Session.Unavailable.class, () -> ambiguous.refresh(0));
        assertThrows(Session.RecoveryRequired.class, () -> ambiguous.refresh(0));
    }

    @Test public void restoresADefinitelyUnsentLegacyAttempt() throws Exception {
        SessionHttp legacy = http(session, false, chain -> { throw new IOException(); });
        assertThrows(IOException.class, () -> legacy.refresh(0));
        assertFalse(new Session(disk).refresh(0).legacyPending());
        assertEquals("first", session.refresh(0).token());
    }

    @Test public void neverReplaysAnUncertainLegacyAttempt() throws Exception {
        SessionHttp legacy = http(session, false, chain -> {
            assertFalse(credentials(chain.request()).has("recoveryKey"));
            throw new IOException();
        });
        assertThrows(IOException.class, () -> legacy.refresh(0));
        assertTrue(new Session(disk).available());
        assertThrows(Session.RecoveryRequired.class, () -> legacy.refresh(0));
        assertEquals(List.of("/api/v1/config/public", "/api/auth/refresh"), paths);
    }

    @Test public void distinguishesServerOrProxyErrorsFromConfirmedExpiry() throws Exception {
        int[] statuses = {503, 401, 404, 403};
        SessionHttp modern = http(session, true, chain -> {
            credentials(chain.request());
            int index = paths.size() - 2;
            return reply(chain.request(), statuses[index], index == 3 ? EXPIRED : "{}");
        });
        for (int i=0; i<3; i++) {
            assertThrows(IOException.class, () -> modern.refresh(0));
            assertTrue(session.available());
        }
        assertThrows(Session.Expired.class, () -> modern.refresh(0));
        assertFalse(session.available());
    }

    @Test public void honorsRateLimitWithoutConsumingTheLegacyCredential() throws Exception {
        SessionHttp legacy = http(session, false, chain -> {
            credentials(chain.request());
            return reply(chain.request(), 429, "{\"errorCode\":\"RATE_LIMITED\",\"path\":\"/api/auth/refresh\"}").newBuilder().header("Retry-After", "30").build();
        });
        assertEquals(30, assertThrows(Session.RateLimited.class, () -> legacy.refresh(0)).retryAfterSeconds);
        assertFalse(session.refresh(0).legacyPending());
        assertThrows(Session.RateLimited.class, () -> legacy.refresh(0));
        assertEquals(2, paths.size());
    }

    @Test public void revokesPendingRecoveryOnLogoutAndRejectsLateResponse() throws Exception {
        final Session.Refresh[] pending = {null};
        SessionHttp modern = http(session, true, chain -> {
            Request request = chain.request();
            JSONObject sent = credentials(request);
            if (paths.size() == 2) {
                pending[0] = session.logout();
                return reply(request, 200, ROTATED);
            }
            if (paths.size() == 3) assertEquals("second", sent.optString("refreshToken"));
            else assertEquals(pending[0].recoveryKey(), sent.optString("recoveryKey"));
            return reply(request, 200, "{}");
        });
        assertThrows(Session.Expired.class, () -> modern.refresh(0));
        modern.revoke(pending[0]);
        assertFalse(new Session(disk).available());
        assertEquals(List.of("/api/v1/config/public", "/api/auth/android/refresh", "/api/auth/logout", "/api/auth/android/logout"), paths);
    }
}
