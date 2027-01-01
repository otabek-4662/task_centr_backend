package uz.choylashamiz.app.net;

import static org.junit.Assert.*;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import org.json.JSONException;
import org.junit.Test;
import okhttp3.Cookie;
import okhttp3.HttpUrl;

public class SessionTest {
    static final class Memory implements Session.Storage {
        final Map<String, String> data = new HashMap<>();
        @Override public String read(String key) { return data.get(key); }
        @Override public void write(String key, String value) {
            if (value == null) data.remove(key);
            else data.put(key, value);
        }
    }

    @Test public void redactsBothKindsOfLoginAndRejectsUnexpectedCredentials() throws Exception {
        String credentials = "{\"token\":\"access\",\"refreshToken\":\"private\"}";
        for (String data : new String[]{credentials, "{\"session\":" + credentials + "}"}) {
            Session.Login result = new Session.Login("{\"data\":" + data + "}");
            assertEquals("private", result.refresh);
            assertFalse(result.body.contains("private"));
            assertTrue(result.body.contains("stored"));
            assertTrue(result.body.contains("access"));
        }
        assertNull(new Session.Login("{\"data\":{\"step\":\"VERIFY_DEVICE\"}}").refresh);
        assertThrows(JSONException.class, () -> new Session.Login("{\"data\":{\"refreshToken\":\"private\"}}"));
        assertThrows(JSONException.class, () -> new Session.Login("{\"refreshToken\":\"private\"}"));
    }

    @Test public void persistsRotationBeforeSendingAndRejectsLateWritesAfterLogout() throws Exception {
        Memory disk = new Memory();
        Session session = new Session(disk);
        long epoch = session.generation();
        session.save(epoch, "one");
        Session.Refresh attempt = session.beginRefresh(epoch, true);
        assertEquals("one", attempt.token());
        assertEquals(43, attempt.recoveryKey().length());
        assertEquals(attempt, new Session(disk).refresh(0));
        session.replaceRefresh(epoch, "two");
        VerificationCookies cookies = session.cookies(epoch);
        assertEquals("two", session.logout().token());
        VerificationCookies current = session.cookies(session.generation());
        assertNotSame(cookies, current);
        HttpUrl auth = TransportPolicy.api("/api/v2/auth/login");
        cookies.saveFromResponse(auth, Arrays.asList(Cookie.parse(auth,
            "__Host-device-old=stale; Path=/; Secure; HttpOnly; Max-Age=3600")));
        assertTrue(current.loadForRequest(auth).isEmpty());
        assertThrows(Session.Expired.class, () -> session.save(epoch, "stale"));
        assertFalse(new Session(disk).available());
    }

    @Test public void onlyPersistsTrustedDevicesAndRestrictsCookiesToSecureAuth() {
        Memory memory = new Memory();
        VerificationCookies cookies = new VerificationCookies(memory);
        HttpUrl auth = TransportPolicy.api("/api/v2/auth/login");
        String secure = "; Path=/; Secure; HttpOnly; Max-Age=3600";
        cookies.saveFromResponse(auth, Arrays.asList(
            Cookie.parse(auth, "__Host-device-abc=trusted" + secure),
            Cookie.parse(auth, "__Host-login-abc=challenge" + secure),
            Cookie.parse(auth, "__Host-device-wrong=bad; Path=/; Secure; Max-Age=3600"),
            Cookie.parse(auth, "__Host-device-domain=bad; Domain=" + auth.host() + secure),
            Cookie.parse(auth, "tc_refresh=bad" + secure)));
        assertEquals(2, cookies.loadForRequest(auth).size());
        assertTrue(cookies.loadForRequest(TransportPolicy.api("/api/tasks")).isEmpty());
        assertTrue(cookies.loadForRequest(HttpUrl.get("https://other.invalid/api/auth/login")).isEmpty());
        assertTrue(cookies.loadForRequest(HttpUrl.get("http://" + auth.host() + "/api/auth/login")).isEmpty());
        assertFalse(memory.data.toString().contains("challenge"));
        var restored = new VerificationCookies(memory).loadForRequest(auth);
        assertEquals(1, restored.size());
        assertEquals("trusted", restored.get(0).value());
    }

    @Test public void telegramChoiceCookieIsScopedToAuthAndNeverPersistedOrReplayedAfterLogout() throws Exception {
        Memory memory = new Memory();
        Session session = new Session(memory);
        long epoch = session.generation();
        VerificationCookies jar = session.cookies(epoch);
        HttpUrl exchange = TransportPolicy.api("/api/v2/auth/telegram/android/exchange");
        HttpUrl select = TransportPolicy.api("/api/v2/auth/telegram/select-login");
        String choice = "__Secure-tg_choice=00000000-0000-4000-8000-000000000001; Path=/api/v2/auth/telegram/; Secure; HttpOnly; Max-Age=300";
        jar.saveFromResponse(exchange, Arrays.asList(Cookie.parse(exchange, choice)));
        assertEquals(1, jar.loadForRequest(select).size());
        assertEquals("__Secure-tg_choice", jar.loadForRequest(select).get(0).name());
        assertTrue(memory.data.isEmpty());
        assertTrue(jar.loadForRequest(TransportPolicy.api("/api/v2/auth/login")).isEmpty());
        assertTrue(jar.loadForRequest(TransportPolicy.api("/api/tasks")).isEmpty());
        assertTrue(jar.loadForRequest(HttpUrl.get("https://other.invalid/api/v2/auth/telegram/select-login")).isEmpty());
        session.logout();
        assertTrue(jar.loadForRequest(select).isEmpty());
        assertTrue(session.cookies(session.generation()).loadForRequest(select).isEmpty());
    }

    @Test public void telegramVerifierSurvivesSessionRecreationAndIsBounded() throws Exception {
        Memory memory = new Memory();
        String verifier = "A".repeat(43);
        Session first = new Session(memory);
        String attempt = "12345678-1234-4234-8234-123456789abc";
        first.saveTelegramHandoff(first.generation(), verifier, 301000, 1000, attempt);
        Session second = new Session(memory);
        Session.TelegramHandoff stored = second.readTelegramHandoff(second.generation(), 2000);
        assertEquals(attempt, stored.attempt());
        assertEquals(verifier, stored.verifier());
        assertEquals(301000L, stored.expires());
        assertNull(second.readTelegramHandoff(second.generation(), 301000));
        assertTrue(memory.data.isEmpty());
        assertThrows(IllegalArgumentException.class, () -> second.saveTelegramHandoff(second.generation(), "bad", 3000, 2000));
        assertThrows(IllegalArgumentException.class, () -> second.saveTelegramHandoff(second.generation(), verifier, 302001, 2000));
    }

    @Test public void telegramVerifierIsRemovedOnLoginLogoutAndRejectsStaleGeneration() throws Exception {
        Memory memory = new Memory();
        Session session = new Session(memory);
        String verifier = "A".repeat(43);
        long epoch = session.generation();
        session.saveTelegramHandoff(epoch, verifier, 3000, 1000);
        session.save(epoch, "refresh");
        assertNull(session.readTelegramHandoff(epoch, 1000));
        assertThrows(IllegalArgumentException.class, () -> session.saveTelegramHandoff(epoch, verifier, 3000, 1000));
        session.logout();
        long next = session.generation();
        assertThrows(Session.Expired.class, () -> session.saveTelegramHandoff(epoch, verifier, 3000, 1000));
        session.saveTelegramHandoff(next, verifier, 3000, 1000);
        session.logout();
        assertTrue(memory.data.isEmpty());
    }

    @Test public void draftVaultSurvivesRotationButRejectsOldOwnerAndLateWrites() throws Exception {
        Memory disk = new Memory();
        Session session = new Session(disk);
        session.save(0, "one");
        session.readDrafts(0, "A");
        session.writeDrafts(0, "A", "private");
        session.replaceRefresh(0, "two");
        Session restarted = new Session(disk);
        assertEquals("private", restarted.readDrafts(0, "A"));
        assertEquals("", restarted.readDrafts(0, "B"));
        assertThrows(Session.Expired.class, () -> restarted.writeDrafts(0, "A", "late"));
        restarted.logout();
        assertTrue(disk.data.isEmpty());
        restarted.save(1, "three");
        assertEquals("", restarted.readDrafts(1, "A"));
        assertThrows(Session.Expired.class, () -> restarted.writeDrafts(0, "A", "late"));
        restarted.writeDrafts(1, "A", "new");
        restarted.replaceRefresh(1, null);
        assertTrue(disk.data.isEmpty());
    }
}
