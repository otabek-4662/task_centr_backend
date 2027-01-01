package uz.choylashamiz.app.net;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.IOException;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.ResponseBody;
import okio.Buffer;
import okio.ByteString;

final class TransportPolicy {
    static final String ORIGIN = "https://task-centr-backend.onrender.com";
    static final String SOCKET = "wss://task-centr-backend.onrender.com/ws";
    static final int MiB = 1024 * 1024;
    static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private static final Pattern PATH = Pattern.compile("/api/[A-Za-z0-9._~/-]+");
    private static final Pattern CHAT_FILE = Pattern.compile("/api/files/(?:chat-attachments/)?[A-Za-z0-9._~%-]+");
    private static final Pattern PRIVATE = Pattern.compile(
        "/api/(?:v[0-9]+/)?auth/(?:refresh|logout|android/(?:refresh|logout)|browser|telegram/(?:authorize|callback))(?:/.*)?");
    private static final Pattern AUTH = Pattern.compile("/api/(?:v[0-9]+/)?auth/.*");
    private static final Pattern BEARER = Pattern.compile("Bearer [a-zA-Z0-9._~-]{1,8192}");

    private TransportPolicy() {}

    static HttpUrl api(String value) {
        if (value == null || value.length() > 8192) throw new IllegalArgumentException();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c <= 32 || c == 127 || c == '\\' || c == '#') throw new IllegalArgumentException();
        }
        int query = value.indexOf('?');
        String path = query < 0 ? value : value.substring(0, query);
        if ((!PATH.matcher(path).matches() && !CHAT_FILE.matcher(path).matches()) || path.contains("//") || PRIVATE.matcher(path).matches()) {
            throw new IllegalArgumentException();
        }
        // Reject normalization of dot segments. Escapes are allowed only in the query.
        HttpUrl url = HttpUrl.get(ORIGIN + value);
        if (!url.encodedPath().equals(path)) throw new IllegalArgumentException();
        if(path.contains("%")) {
            if(query>=0 || !CHAT_FILE.matcher(path).matches()) throw new IllegalArgumentException();
            String name=url.pathSegments().get(url.pathSize()-1);
            if(name.isEmpty() || name.equals(".") || name.equals("..") || name.length()>255 ||
              name.codePoints().anyMatch(c->c<32 || c==127 || c=='/' || c==92 || c=='%' || c=='?' || c=='#')) throw new IllegalArgumentException();
        }
        return url;
    }
    static boolean downloadPath(String path) {
        if(path==null || path.contains("?"))return false;
        try {
            api(path);
            return path.matches("/api/attachments/[A-Za-z0-9_-]+/download") ||
                path.matches("/api/workspaces/[A-Za-z0-9_-]+/export/(daily-report[.]pdf|csv)") ||
                CHAT_FILE.matcher(path).matches() && !path.equals("/api/files/upload");
        } catch(IllegalArgumentException e){return false;}
    }
    static boolean uploadPath(String path) {
        if(path==null)return false;
        return path.matches("/api/tasks/[A-Za-z0-9_-]+/attachments") || path.equals("/api/files/upload");
    }

    static boolean auth(HttpUrl url) {
        return AUTH.matcher(url.encodedPath()).matches();
    }

    static String method(String value) {
        if (value == null) throw new IllegalArgumentException();
        String method = value.toUpperCase(Locale.ROOT);
        return switch (method) {
            case "GET", "POST", "PUT", "PATCH", "DELETE" -> method;
            default -> throw new IllegalArgumentException();
        };
    }

    static String bearer(String value) {
        if (!BEARER.matcher(value).matches()) throw new IllegalArgumentException();
        return value;
    }

    static String string(JSONObject object, String name) {
        if (!(object.opt(name) instanceof String value)) throw new IllegalArgumentException();
        return value;
    }

    static Request request(JSONObject options) {
        HttpUrl url = api(string(options, "path"));
        String method = method(string(options, "method"));
        Request.Builder builder = new Request.Builder().url(url);
        if (options.has("authorization")) {
            builder.header("Authorization", bearer(string(options, "authorization")));
        }
        RequestBody body = null;
        if (options.has("body")) {
            String json = string(options, "body");
            if (options.has("parts") || json.length() > MiB) throw new IllegalArgumentException();
            try {
                JSONTokener parser = new JSONTokener(json);
                Object parsed = parser.nextValue();
                if (!(parsed instanceof JSONObject || parsed instanceof JSONArray) || parser.nextClean() != 0) {
                    throw new IllegalArgumentException();
                }
            } catch (JSONException malformed) {
                throw new IllegalArgumentException();
            }
            body = RequestBody.create(json, JSON);
        } else if (options.has("parts")) {
            body = multipart(options.optJSONArray("parts"));
        } else if (!method.equals("GET") && !method.equals("DELETE")) {
            body = RequestBody.create(new byte[0], null);
        }
        return builder.method(method, body).build();
    }

    private static RequestBody multipart(JSONArray parts) {
        if (parts == null || parts.length() < 1 || parts.length() > 32) throw new IllegalArgumentException();
        MultipartBody.Builder builder = new MultipartBody.Builder().setType(MultipartBody.FORM);
        long total = 0;
        for (int i = 0; i < parts.length(); i++) {
            JSONObject part = parts.optJSONObject(i);
            if (part == null) throw new IllegalArgumentException();
            String name = string(part, "name");
            if (!name.matches("[A-Za-z0-9_.-]{1,64}")) throw new IllegalArgumentException();
            if (part.has("value")) {
                String value = string(part, "value");
                if (value.length() > 65536 || part.has("base64") || part.has("filename") || part.has("mime")) {
                    throw new IllegalArgumentException();
                }
                builder.addFormDataPart(name, value);
                continue;
            }
            String filename = part.has("filename") ? string(part, "filename") : "blob";
            String mime = part.has("mime") ? string(part, "mime") : "application/octet-stream";
            if (filename.isEmpty() || filename.length() > 255 || filename.equals(".") || filename.equals("..")
                || filename.matches("(?s).*[\\\\/\\p{Cntrl}\\\"].*") || mime.length() > 128
                || !mime.matches("[A-Za-z0-9!#$&^_.+-]+/[A-Za-z0-9!#$&^_.+-]+")) {
                throw new IllegalArgumentException();
            }
            String encoded = string(part, "base64");
            if (encoded.length() > 4 * ((10 * MiB + 2) / 3) || (encoded.length() & 3) != 0) {
                throw new IllegalArgumentException();
            }
            // Okio also accepts whitespace and URL-safe encodings. Only accept FileReader output.
            int padding = encoded.endsWith("==") ? 2 : encoded.endsWith("=") ? 1 : 0;
            for (int j = 0; j < encoded.length() - padding; j++) {
                char c = encoded.charAt(j);
                if (!(c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z' ||
                    c >= '0' && c <= '9' || c == '+' || c == '/')) throw new IllegalArgumentException();
            }
            ByteString bytes = ByteString.decodeBase64(encoded);
            if (bytes == null || bytes.size() > 10 * MiB || (total += bytes.size()) > 15 * MiB) {
                throw new IllegalArgumentException();
            }
            builder.addFormDataPart(name, filename, RequestBody.create(bytes, MediaType.get(mime)));
        }
        MultipartBody body = builder.build();
        try {
            if (body.contentLength() > 15 * MiB) throw new IllegalArgumentException();
        } catch (IOException badBody) {
            throw new IllegalArgumentException();
        }
        return body;
    }

    static boolean binary(MediaType contentType) {
        if (contentType == null) return true;
        String subtype = contentType.subtype();
        return !contentType.type().equals("text") && !subtype.equals("json") && !subtype.endsWith("+json");
    }

    static byte[] read(ResponseBody body, int limit) throws IOException {
        if (body == null) return new byte[0];
        if (body.contentLength() > limit) throw new IOException();
        // The decompressed size can exceed Content-Length, or be unknown for chunked responses.
        Buffer buffer = new Buffer();
        while (buffer.size() <= limit) {
            long read = body.source().read(buffer, Math.min(8192, limit + 1L - buffer.size()));
            if (read == -1) return buffer.readByteArray();
        }
        throw new IOException();
    }

    static OkHttpClient client() {
        return new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(75, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .callTimeout(90, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            // OkHttp can re-issue e.g. HTTP 503 with Retry-After: 0 even when connection retries are off.
            .addInterceptor(chain -> chain.proceed(chain.request().newBuilder()
                .header("User-Agent", "CHOYLASHAMIZ/1 (Android Mobile)")
                .tag(AtomicBoolean.class, new AtomicBoolean()).build()))
            .addNetworkInterceptor(chain -> {
                Request request = chain.request();
                if (request.tag(AtomicBoolean.class).getAndSet(true)) throw new IOException();
                return chain.proceed(request);
            })
            .build();
    }
}
