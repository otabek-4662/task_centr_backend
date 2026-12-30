package uz.choylashamiz.app.net;

import static org.junit.Assert.*;

import java.io.IOException;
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
import org.junit.Test;

public class SessionHttpTest {
    private final Session session = new Session(new SessionTest.Memory());
    private final long epoch = session.generation();
    private final List<String> paths = new ArrayList<>();
    private static final String ROTATED = "{\"data\":{\"accessToken\":\"access\",\"refreshToken\":\"second\"}}";

    // Synthetic responses solely from an application interceptor. No DNS or network calls.
    private SessionHttp http(Interceptor interceptor) throws Exception {
        session.save(epoch, "first");
        return new SessionHttp(session, TransportPolicy.client().newBuilder().addInterceptor(chain -> {
            Request request = chain.request();
            assertTrue(request.url().isHttps());
            assertEquals(TransportPolicy.ORIGIN + request.url().encodedPath(), request.url().toString());
            assertTrue(request.body().isOneShot());
            assertFalse(session.available());
            paths.add(request.url().encodedPath());
            return interceptor.intercept(chain);
        }).build());
    }

    private static String readToken(Request request) throws IOException {
        Buffer sink = new Buffer();
        request.body().writeTo(sink);
        try {
            return new JSONObject(sink.readUtf8()).getString("refreshToken");
        } catch (JSONException malformed) {
            throw new AssertionError("Incorrect credential payload");
        }
    }

    private static Response reply(Request request, int code, String json) {
        return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
            .code(code).message("test").body(ResponseBody.create(json, TransportPolicy.JSON)).build();
    }

    @Test public void rotatesExactlyOnceAndLogsOutWithNewCredential() throws Exception {
        SessionHttp http = http(chain -> {
            Request request = chain.request();
            if (paths.size() == 1) {
                assertEquals("first", readToken(request));
                return reply(request, 200, ROTATED);
            }
            assertEquals("second", readToken(request));
            return reply(request, 200, "{}");
        });
        assertEquals("access", http.refresh(epoch));
        assertTrue(session.available());
        http.revoke(session.logout());
        assertFalse(session.available());
        assertEquals(List.of("/api/auth/refresh", "/api/auth/logout"), paths);
    }

    @Test public void restoresIfNotWritten() throws Exception {
        SessionHttp http = http(chain -> { throw new IOException(); });
        assertThrows(IOException.class, () -> http.refresh(epoch));
        assertEquals("first", session.take(epoch));
        assertEquals(1, paths.size());
    }

    @Test public void neverReplaysALostResponse() throws Exception {
        SessionHttp http = http(chain -> {
            readToken(chain.request());
            throw new IOException();
        });
        assertThrows(IOException.class, () -> http.refresh(epoch));
        assertThrows(Session.Expired.class, () -> http.refresh(epoch));
        assertEquals(1, paths.size());
    }

    @Test public void preservesRateLimitedButDiscardsExpiredCredentials() throws Exception {
        SessionHttp http = http(chain -> {
            assertEquals("first", readToken(chain.request()));
            return reply(chain.request(), paths.size() == 1 ? 429 : 403, "{}");
        });
        assertThrows(IOException.class, () -> http.refresh(epoch));
        assertTrue(session.available());
        assertThrows(Session.Expired.class, () -> http.refresh(epoch));
        assertFalse(session.available());
    }

    @Test public void revokesAResponseThatArrivesAfterLogout() throws Exception {
        SessionHttp http = http(chain -> {
            Request request = chain.request();
            if (paths.size() == 1) {
                readToken(request);
                session.logout();
                return reply(request, 200, ROTATED);
            }
            assertEquals("second", readToken(request));
            return reply(request, 200, "{}");
        });
        assertThrows(Session.Expired.class, () -> http.refresh(epoch));
        assertFalse(session.available());
        assertEquals(List.of("/api/auth/refresh", "/api/auth/logout"), paths);
    }
}
