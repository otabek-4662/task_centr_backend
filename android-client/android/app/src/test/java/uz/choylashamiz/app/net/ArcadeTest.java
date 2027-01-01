package uz.choylashamiz.app.net;

import static org.junit.Assert.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import okhttp3.*;
import okio.ByteString;
import org.json.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

public class ArcadeTest {
    @Rule public TemporaryFolder folder=new TemporaryFolder();
    private final byte[] content=new byte[100000];
    private final List<Request> requests=new ArrayList<>();
    private ArcadeStore store;
    private ArcadeStore.Game game;
    private OkHttpClient client;
    private byte[] response=content;

    @Before public void setup() throws Exception {
        JSONObject asset=new JSONObject().put("size",content.length).put("sha",ByteString.of(content).sha256().hex());
        JSONObject manifest=new JSONObject().put("files",new JSONObject().put("games.js",asset))
            .put("games",new JSONArray().put(new JSONObject().put("id","snake").put("title","Snake")
                .put("entry","games.js").put("assets",new JSONArray().put("games.js"))));
        store=new ArcadeStore(folder.getRoot(),new ByteArrayInputStream(manifest.toString().getBytes(StandardCharsets.UTF_8)));
        game=store.game("snake");
        client=TransportPolicy.client().newBuilder().addInterceptor(chain->{
            requests.add(chain.request());
            return new Response.Builder().request(chain.request()).code(200).protocol(Protocol.HTTP_1_1).message("ok")
                .body(ResponseBody.create(response,MediaType.get("application/javascript"))).build();
        }).build();
    }
    private void download(ArcadeTransfer task,boolean accept) throws Exception {
        task.download(store,game,accept,(a,b)->{});
    }
    @Test public void onlyExactCatalogPaths() throws Exception {
        assertEquals("games.js",game.path(game.origin+"games.js?v=2"));
        for(String raw:new String[]{"https://localhost/app/app.js","file:///data","content://x","https://snake.arcade.invalid.evil/games.js",
            game.origin+"../games.js",game.origin+"arcade/04-pong.js",game.origin+"api/me",game.origin+"%2e%2e/games.js"})
            assertEquals("",game.path(raw));
        assertThrows(IOException.class,()->store.game("../snake"));
    }
    @Test public void meteredRequiresConsentAndCacheIsFree() throws Exception {
        ArcadeTransfer task=new ArcadeTransfer("test",client,()->true);
        assertEquals("METERED",assertThrows(IOException.class,()->download(task,false)).getMessage());
        assertTrue(requests.isEmpty());
        AtomicInteger progress=new AtomicInteger();
        task.download(store,game,true,(n,total)->{assertEquals(content.length,total);progress.set((int)n);});
        assertEquals(content.length,progress.get());
        assertEquals(0,game.missing());
        download(task,false);
        assertEquals(1,requests.size());
        Request request=requests.get(0);
        assertEquals(TransportPolicy.ORIGIN+"/app/games.js",request.url().toString());
        assertNull(request.header("Authorization"));
        assertNull(request.header("Cookie"));
        assertSame(CookieJar.NO_COOKIES,client.cookieJar());
        assertFalse(client.followRedirects());
        assertFalse(client.followSslRedirects());
        assertEquals(content.length,store.used(false));
        File unrelated=folder.newFile("draft");
        store.used(true);
        assertTrue(unrelated.exists());
        assertEquals(content.length,game.missing());
    }
    @Test public void badAndShortBodiesNeverPublished() throws Exception {
        ArcadeTransfer task=new ArcadeTransfer("test",client,()->false);
        response=content.clone();response[4]++;
        assertEquals("CHANGED",assertThrows(IOException.class,()->download(task,false)).getMessage());
        response=new byte[10];
        assertThrows(IOException.class,()->download(task,false));
        assertEquals(content.length,game.missing());
        assertEquals(0,store.used(false));
    }
    @Test public void cancelDuringStreamLeavesNoPartial() throws Exception {
        ArcadeTransfer task=new ArcadeTransfer("test",client,()->false);
        assertThrows(IOException.class,()->task.download(store,game,false,(n,total)->{if(n>0)task.cancel();}));
        assertEquals(0,Objects.requireNonNull(new File(folder.getRoot(),"arcade-v1").list()).length);
        assertEquals(content.length,game.missing());
    }
    @Test public void networkSwitchBeforeRequestStopsTransfer() throws Exception {
        AtomicBoolean network=new AtomicBoolean();
        ArcadeTransfer task=new ArcadeTransfer("test",client,()->network.getAndSet(true));
        assertEquals("METERED",assertThrows(IOException.class,()->download(task,false)).getMessage());
        assertTrue(requests.isEmpty());
    }
    @Test public void damagedCacheCannotRun() throws Exception {
        download(new ArcadeTransfer("test",client,()->false),false);
        ArcadeStore.Asset asset=game.assets.get("games.js");
        assertTrue(asset.valid(()->{}));
        byte[] bad=content.clone();bad[1]++;
        Files.write(asset.file.toPath(),bad);
        assertFalse(asset.valid(()->{}));
        assertEquals(content.length,game.missing());
    }
}
