package uz.choylashamiz.app.net;

import static org.junit.Assert.*;

import java.io.IOException;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.Request;
import okhttp3.ResponseBody;
import okio.Buffer;

public class TransportPolicyTest {
    @Test public void confinesRequestsToTheApiAndKeepsNativeRoutesPrivate() {
        for (String path : new String[] {
            "https://other.invalid/api/x", "//other.invalid/api/x", "/api//x", "/api/../logout",
            "/api/x/./login", "/api/%2e%2e", "/api/x%2frefresh", "/api/x\\other",
            "/api/x#extra", "/api/x\n", "/api/auth/refresh?x", "/api/v1/auth/logout", "/api/auth/android/refresh", "/api/auth/android/logout",
            "/api/auth/browser/resume", "/api/v2/auth/telegram/callback", "/api/v2/auth/telegram/authorize"
        }) assertThrows(path, IllegalArgumentException.class, () -> TransportPolicy.api(path));
        HttpUrl url = TransportPolicy.api("/api/tasks?q=a%2Fb");
        assertEquals("https://task-centr-backend.onrender.com/api/tasks?q=a%2Fb", url.toString());
        assertTrue(TransportPolicy.auth(TransportPolicy.api("/api/v2/auth/login")));
        assertFalse(TransportPolicy.auth(url));
        assertEquals("wss://task-centr-backend.onrender.com/ws", TransportPolicy.SOCKET);
        var client = TransportPolicy.client();
        assertFalse(client.followRedirects());
        assertFalse(client.followSslRedirects());
        assertFalse(client.retryOnConnectionFailure());
    }

    @Test public void streamingChatPathsAreNarrowAndUnicodeSafe() {
        String good="/api/files/chat-attachments/id_hisobot%20%C3%B6z.pdf";
        assertEquals(good,TransportPolicy.api(good).encodedPath());
        assertTrue(TransportPolicy.downloadPath(good));
        assertTrue(TransportPolicy.downloadPath("/api/attachments/id/download"));
        assertTrue(TransportPolicy.downloadPath("/api/workspaces/id/export/csv"));
        assertTrue(TransportPolicy.uploadPath("/api/files/upload"));
        assertTrue(TransportPolicy.uploadPath("/api/tasks/id/attachments"));
        assertFalse(TransportPolicy.downloadPath("/api/tasks/id"));
        assertFalse(TransportPolicy.uploadPath("/api/files/chat-attachments/id"));
        for(String bad:new String[]{"/api/files/chat-attachments/a%2Fb","/api/files/chat-attachments/%2e%2e","/api/files/chat-attachments/a%5Cb","/api/files/chat-attachments/a%0Ab","/api/files/chat-attachments/a?x=1","/api/tasks/a%20b"}) {
            assertFalse(bad,TransportPolicy.downloadPath(bad));
        }
    }

    @Test public void validatesTheMethodBearerAndBody() throws Exception {
        JSONObject options = new JSONObject().put("path", "/api/tasks").put("method", "patch")
            .put("authorization", "Bearer abc.def-gh_xyz").put("body", "[1,2]");
        Request request = TransportPolicy.request(options);
        assertEquals("PATCH", request.method());
        assertEquals("Bearer abc.def-gh_xyz", request.header("Authorization"));
        assertNull(request.header("Cookie"));
        assertNull(request.header("Origin"));
        assertEquals(TransportPolicy.JSON, request.body().contentType());
        assertThrows(IllegalArgumentException.class, () -> TransportPolicy.request(options.put("method", "GET")));
        assertThrows(IllegalArgumentException.class, () -> TransportPolicy.request(options.put("method", "TRACE")));
        options.put("method", "POST");
        for (String invalid : new String[] {"Basic x", "Bearer ", "Bearer a\r\nOther: b"}) {
            assertThrows(IllegalArgumentException.class, () -> TransportPolicy.request(options.put("authorization", invalid)));
        }
    }

    @Test public void sendsMultipartWithoutAllowingHeaderOrFilenameInjection() throws Exception {
        JSONObject file = new JSONObject().put("name", "file").put("filename", "rasm.png")
            .put("base64", "AAEC/w==").put("mime", "image/png");
        JSONObject options = new JSONObject().put("path", "/api/files/upload").put("method", "POST")
            .put("parts", new JSONArray().put(file).put(new JSONObject().put("name", "caption").put("value", "Salom")));
        MultipartBody body = (MultipartBody) TransportPolicy.request(options).body();
        Buffer buffer = new Buffer();
        body.part(0).body().writeTo(buffer);
        assertArrayEquals(new byte[]{0, 1, 2, -1}, buffer.readByteArray());
        assertEquals(2, body.size());
        for (String name : new String[]{"../a", "x\r\nX: unsafe", "a\\b"}) {
            file.put("filename", name);
            assertThrows(IllegalArgumentException.class, () -> TransportPolicy.request(options));
        }
        file.put("filename", "a").put("base64", "!!");
        assertThrows(IllegalArgumentException.class, () -> TransportPolicy.request(options));
        file.put("base64", "AAEC/w==").put("value", "ambiguous");
        assertThrows(IllegalArgumentException.class, () -> TransportPolicy.request(options));
        file.remove("value");
        options.put("body", "{}");
        assertThrows(IllegalArgumentException.class, () -> TransportPolicy.request(options));
    }

    @Test public void limitsUnknownLengthStreamsAndDetectsBinaryData() throws Exception {
        assertFalse(TransportPolicy.binary(MediaType.get("application/problem+json")));
        assertFalse(TransportPolicy.binary(MediaType.get("text/plain")));
        assertTrue(TransportPolicy.binary(MediaType.get("image/png")));
        ResponseBody body = ResponseBody.create(new Buffer().writeUtf8("12345"), null, -1);
        assertThrows(IOException.class, () -> TransportPolicy.read(body, 4));
        assertEquals(4, TransportPolicy.read(ResponseBody.create("1234", null), 4).length);
    }
}
