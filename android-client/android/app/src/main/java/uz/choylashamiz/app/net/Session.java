package uz.choylashamiz.app.net;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.Iterator;

/** Auth network calls are serialized. Logout can interrupt them without waiting for HTTP. */
final class Session {
    interface Storage {
        String read(String name) throws IOException;
        void write(String name, String value) throws IOException;
    }

    static final class Expired extends Exception {}
    static final class RecoveryRequired extends IOException {}
    static final class Unavailable extends IOException {
        final long retryAfterSeconds;
        Unavailable(long retryAfterSeconds) { this.retryAfterSeconds = retryAfterSeconds; }
    }

    static final class RateLimited extends IOException {
        final long retryAfterSeconds;
        RateLimited(long retryAfterSeconds) { this.retryAfterSeconds = retryAfterSeconds; }
    }

    record Refresh(String token, String recoveryKey, boolean legacyPending) {
        @Override public String toString() { return "Refresh[redacted]"; }
    }
    private static final java.security.SecureRandom RECOVERY_RANDOM = new java.security.SecureRandom();
    private static final String PENDING = "pending:";


    private static final String DRAFTS = "drafts.v1";
    private String draftOwner;
    private static final String REFRESH = "refresh.v1";
    private static final String TELEGRAM_HANDOFF = "telegram-handoff.v1";
    private static final long HANDOFF_TTL = 300000;
    private static final java.util.regex.Pattern VERIFIER = java.util.regex.Pattern.compile("[A-Za-z0-9_-]{42}[AEIMQUYcgkosw048]");
    private static final java.util.regex.Pattern ATTEMPT =
        java.util.regex.Pattern.compile("[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}");
    record TelegramHandoff(String verifier, long expires, String attempt) {}

    private final Storage storage;
    private long generation;
    private VerificationCookies cookies;

    Session(Storage storage) {
        this.storage = storage;
    }

    synchronized long generation() { return generation; }

    synchronized void check(long expected) throws Expired {
        if (generation != expected) throw new Expired();
    }

    synchronized VerificationCookies cookies(long expected) throws Expired {
        check(expected);
        if (cookies == null) cookies = new VerificationCookies(storage);
        return cookies;
    }

    synchronized boolean available() throws IOException {
        return storage.read(REFRESH) != null;
    }

    synchronized Refresh refresh(long expected) throws Expired, IOException {
        check(expected);
        Refresh refresh = readRefresh();
        if (refresh == null) throw new Expired();
        return refresh;
    }

    private Refresh readRefresh() throws IOException {
        String stored = storage.read(REFRESH);
        if (stored == null) return null;
        if (!stored.startsWith(PENDING)) return new Refresh(stored, null, false);
        try {
            JSONObject record = new JSONObject(stored.substring(PENDING.length()));
            String token = required(record, "refreshToken");
            String key = record.optString("recoveryKey", "");
            if (!key.isEmpty() && !VERIFIER.matcher(key).matches()) throw new JSONException("Invalid session");
            return new Refresh(token, key.isEmpty() ? null : key, key.isEmpty());
        } catch (JSONException damaged) {
            throw new RecoveryRequired();
        }
    }

    synchronized Refresh beginRefresh(long expected, boolean recoverable) throws Expired, IOException {
        Refresh old = refresh(expected);
        if (old.legacyPending()) throw new RecoveryRequired();
        if (old.recoveryKey() != null) return old;
        byte[] nonce = new byte[32];
        if (recoverable) RECOVERY_RANDOM.nextBytes(nonce);
        String key = recoverable ? okio.ByteString.of(nonce).base64Url().substring(0, 43) : null;
        try {
            String record = new JSONObject().put("refreshToken", old.token()).put("recoveryKey", key).toString();
            storage.write(REFRESH, PENDING + record);
        } catch (JSONException impossible) {
            throw new IOException(impossible);
        }
        return new Refresh(old.token(), key, !recoverable);
    }

    synchronized void replaceRefresh(long expected, String token) throws Expired, IOException {
        check(expected);
        storage.write(REFRESH, token);
        if (token == null) clearDrafts();
    }

    // One encrypted, non-backed-up record. No file names supplied by WebView.
    private void clearDrafts() throws IOException {
        draftOwner = null;
        storage.write(DRAFTS, null);
    }

    synchronized String readDrafts(long expected, String owner) throws Expired, IOException {
        check(expected);
        if (owner == null || !owner.matches("[a-zA-Z0-9_-]{1,128}")) throw new IllegalArgumentException();
        if (!available()) throw new Expired();
        String data = storage.read(DRAFTS);
        String prefix = owner + "\n";
        if (data != null && !data.startsWith(prefix)) {
            clearDrafts();
            data = null;
        }
        draftOwner = owner;
        return data == null ? "" : data.substring(prefix.length());
    }

    synchronized void writeDrafts(long expected, String owner, String value) throws Expired, IOException {
        check(expected);
        if (draftOwner == null || !draftOwner.equals(owner)) throw new Expired();
        if (value == null || value.length() > 262144) throw new IllegalArgumentException();
        storage.write(DRAFTS, value.isEmpty() ? null : owner + "\n" + value);
    }

    private static boolean validHandoff(String verifier, long expires, long now) {
        return verifier != null && VERIFIER.matcher(verifier).matches()
            && expires > now && expires - now <= HANDOFF_TTL;
    }

    synchronized void saveTelegramHandoff(long expected, String verifier, long expires, long now)
        throws Expired, IOException {
        saveTelegramHandoff(expected, verifier, expires, now, null);
    }

    synchronized void saveTelegramHandoff(long expected, String verifier, long expires, long now, String attempt)
        throws Expired, IOException {
        check(expected);
        if ((attempt != null && !ATTEMPT.matcher(attempt).matches())
            || !validHandoff(verifier, expires, now) || storage.read(REFRESH) != null)
            throw new IllegalArgumentException();
        storage.write(TELEGRAM_HANDOFF, expires + "\n" + verifier + (attempt == null ? "" : "\n" + attempt));
    }

    synchronized TelegramHandoff readTelegramHandoff(long expected, long now) throws Expired, IOException {
        check(expected);
        String stored = storage.read(TELEGRAM_HANDOFF);
        if (stored == null) return null;
        if (storage.read(REFRESH) == null && stored.length() <= 100) {
            String[] fields = stored.split("\n", -1);
            if (fields.length == 2 || (fields.length == 3 && ATTEMPT.matcher(fields[2]).matches())) {
                try {
                    long expires = Long.parseLong(fields[0]);
                    if (validHandoff(fields[1], expires, now)) return new TelegramHandoff(fields[1], expires, fields.length == 3 ? fields[2] : null);
                } catch (NumberFormatException malformed) { /* invalidate */ }
            }
        }
        storage.write(TELEGRAM_HANDOFF, null);
        return null;
    }

    synchronized void clearTelegramHandoff(long expected) throws Expired, IOException {
        check(expected);
        storage.write(TELEGRAM_HANDOFF, null);
    }

    synchronized void save(long expected, String token) throws Expired, IOException {
        check(expected);
        clearDrafts();
        storage.write(TELEGRAM_HANDOFF, null);
        storage.write(REFRESH, token);
    }

    synchronized Refresh logout() throws IOException {
        generation++;
        if (cookies != null) cookies.detach();
        cookies = null;
        try {
            return readRefresh();
        } finally {
            try { clearDrafts(); }
            finally {
                try { storage.write(TELEGRAM_HANDOFF, null); }
                finally { storage.write(REFRESH, null); }
            }
        }
    }

    /** Reconstruct JSON before passing it back across the bridge. Never serialize this object. */
    static final class Login {
        final String body;
        final String refresh;

        Login(String response) throws JSONException {
            JSONObject root = new JSONObject(response);
            JSONObject data = root.optJSONObject("data");
            JSONObject nested = data == null ? null : data.optJSONObject("session");
            String direct = strip(data);
            String inner = strip(nested);
            if (direct != null && inner != null) throw new JSONException("Invalid session");
            refresh = direct != null ? direct : inner;
            // Fail closed if a future API introduces an unrecognized session shape.
            checkRedacted(root);
            body = root.toString();
        }

        private static void checkRedacted(Object value) throws JSONException {
            if (value instanceof JSONObject object) {
                if (!object.isNull("refreshToken") && !"stored".equals(object.opt("refreshToken"))) {
                    throw new JSONException("Unexpected credentials");
                }
                Iterator<String> keys = object.keys();
                while (keys.hasNext()) checkRedacted(object.opt(keys.next()));
            } else if (value instanceof JSONArray array) {
                for (int i = 0; i < array.length(); i++) checkRedacted(array.opt(i));
            }
        }

        private static String strip(JSONObject object) throws JSONException {
            if (object == null || object.isNull("refreshToken")) return null;
            String token = required(object, "refreshToken");
            required(object, "token");
            object.put("refreshToken", "stored");
            return token;
        }
    }

    static String required(JSONObject data, String name) throws JSONException {
        Object value = data.opt(name);
        if (!(value instanceof String token) || token.isEmpty() || token.length() > 8192) {
            throw new JSONException("Invalid session");
        }
        return token;
    }
}
