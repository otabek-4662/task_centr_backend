package uz.choylashamiz.app.net;

import static uz.choylashamiz.app.net.TransportPolicy.*;

import android.util.Base64;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import uz.choylashamiz.app.MainActivity;
import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;
import okhttp3.Call;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import okhttp3.ResponseBody;
import okio.BufferedSink;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import okio.ByteString;
import org.json.JSONException;

@CapacitorPlugin(name = "Transport")
public final class TransportPlugin extends Plugin {
    // The Android activity can be recreated during a rotation. Share one queue and vault
    // across bridge instances so they can never consume the same refresh token.
    private static final Executor HANDOFF_STORAGE = Executors.newSingleThreadExecutor();
    private static final Executor AUTH = Executors.newSingleThreadExecutor();
    private static final Executor REST = Executors.newFixedThreadPool(4);
    private static final OkHttpClient CLIENT = TransportPolicy.client();
    private static Session session;
    private SessionHttp http;
    private volatile boolean destroyed;
    private WebSocket socket;
    private int socketId;
    private static final Executor FILES = Executors.newSingleThreadExecutor();
    private static final AtomicBoolean TRANSFER_BUSY = new AtomicBoolean();
    private static boolean recoveryInitialized, recoveredTransfer;
    private volatile FileOperation fileOperation;
    private File transferDirectory;
    private SharedPreferences transferState;

    private final class FileOperation {
        final int id;
        final long epoch;
        final PluginCall call;
        volatile Call httpCall;
        volatile boolean cancelled;
        final AtomicBoolean done = new AtomicBoolean();
        File stage;
        private long lastTime;
        FileOperation(int id, PluginCall call) {
            this.id=id; this.call=call; this.epoch=session.generation();
        }
        void check() throws IOException {
            if (cancelled || destroyed) throw new IOException("Cancelled");
            try { session.check(epoch); } catch (Session.Expired expired) { throw new IOException("Session expired"); }
        }
        void progress(String phase,long count,long total) {
            long now=System.nanoTime();
            if(count!=0 && count!=total && now-lastTime < 120_000_000L) return;
            lastTime=now;
            if(!destroyed) getBridge().execute(() -> {
                if(!done.get() && !destroyed) notifyListeners("fileProgress", new JSObject()
                    .put("id",id).put("phase",phase).put("bytes",count).put("total",total));
            });
        }
        void cancel() { cancelled=true; Call active=httpCall; if(active!=null)active.cancel(); }
        void setCall(Call active) { httpCall=active; if(cancelled)active.cancel(); }
        void finish(int status,String error) { finish(status,error,null,null); }
        void finish(int status,String error,String receiptJson,String name) {
            if(!done.compareAndSet(false,true))return;
            if(stage!=null) stage.delete();
            fileOperation=null;
            transferState.edit().remove("active").apply();
            TRANSFER_BUSY.set(false);
            if(!destroyed) {
                if(error==null) {
                    JSObject result=new JSObject().put("status",status);
                    if(receiptJson!=null)result.put("receiptJson",receiptJson).put("name",name);
                    call.resolve(result);
                }
                else call.reject(error,cancelled && !error.startsWith("Saqlash yakunlanmadi")?"CANCELLED":"FILE_TRANSFER_FAILED");
            }
        }
    }


    @Override public void load() {
        synchronized (TransportPlugin.class) {
            if (session == null) session = new Session(new SecretFiles(getContext()));
            http = new SessionHttp(session, CLIENT);
            transferState=getContext().getSharedPreferences("native_file_transfer",0);
            transferDirectory=new File(getContext().getCacheDir(),"native-file-transfer");
            if(!recoveryInitialized){
                recoveryInitialized=true;
                recoveredTransfer=transferState.getBoolean("active",false);
                transferState.edit().remove("active").apply();
                File[] stale=transferDirectory.listFiles();
                if(stale!=null) for(File file:stale) if(file.isFile()) file.delete();
            }
        }
    }

    private interface Action {
        JSObject run(long epoch) throws IOException, JSONException, Session.Expired;
    }

    private void submit(PluginCall call, Executor executor, Action action) {
        long epoch = session.generation();
        executor.execute(() -> {
            try {
                JSObject result = action.run(epoch);
                session.check(epoch);
                if (!destroyed) call.resolve(result);
            } catch (Session.Expired stale) {
                call.reject("Sessiya tugagan.", "SESSION_EXPIRED");
            } catch (IllegalArgumentException invalid) {
                invalid(call);
            } catch (Session.RecoveryRequired recovery) {
                call.reject("Avvalgi sessiyani tiklab bo‘lmadi.", "SESSION_RECOVERY_REQUIRED");
            } catch (Session.Unavailable unavailable) {
                call.reject("Server vaqtincha band.", "SESSION_UNAVAILABLE", null,
                    new JSObject().put("retryAfterSeconds", unavailable.retryAfterSeconds));
            } catch (Session.RateLimited limited) {
                call.reject("So‘rovlar soni vaqtincha cheklangan.", "SESSION_RATE_LIMITED", null,
                    new JSObject().put("retryAfterSeconds", limited.retryAfterSeconds));
            } catch (IOException | JSONException failure) {
                failed(call);
            }
        });
    }

    private static void invalid(PluginCall call) {
        call.reject("So‘rov noto‘g‘ri.", "INVALID_REQUEST");
    }

    private static void failed(PluginCall call) {
        // Never expose exceptions, response headers or request data across the bridge.
        call.reject("So‘rovni bajarib bo‘lmadi.", "NETWORK_ERROR");
    }

    @PluginMethod public void request(PluginCall call) {
        try {
            boolean authentication = auth(api(string(call.getData(), "path")));
            submit(call, authentication ? AUTH : REST, epoch -> {
                Request request = TransportPolicy.request(call.getData());
                try (Response response = http.execute(epoch, request)) {
                    byte[] bytes = read(response.body(), authentication ? MiB : 10 * MiB);
                    MediaType type = response.body() == null ? null : response.body().contentType();
                    boolean binary = !authentication && (binary(type) ||
                        response.header("Content-Disposition", "").startsWith("attachment"));
                    String body;
                    if (binary) {
                        body = Base64.encodeToString(bytes, Base64.NO_WRAP);
                    } else {
                        body = new String(bytes, StandardCharsets.UTF_8);
                        if (authentication && !body.isEmpty()) {
                            // Reverse proxies sometimes return HTML for a failed request.
                            if (!response.isSuccessful() && !body.trim().startsWith("{")) body = "";
                            else body = http.login(epoch, body, response.isSuccessful());
                        }
                    }
                    JSObject result = new JSObject().put("status", response.code()).put("body", body)
                        .put("binary", binary).put("contentType", type == null ? "" : type.toString());
                    String retryAfter = response.header("Retry-After");
                    if (retryAfter != null) result.put("retryAfter", retryAfter);
                    return result;
                }
            });
        } catch (IllegalArgumentException malformed) {
            invalid(call);
        }
    }

    @PluginMethod public void interruptedFileTransfer(PluginCall call) {
        synchronized(TransportPlugin.class){
            call.resolve(new JSObject().put("interrupted",recoveredTransfer));
            recoveredTransfer=false;
        }
    }

    private FileOperation beginFile(PluginCall call) {
        int next=id(call);
        if(!TRANSFER_BUSY.compareAndSet(false,true)){call.reject("Boshqa fayl uzatilmoqda.");return null;}
        if(!transferState.edit().putBoolean("active",true).commit()){
            TRANSFER_BUSY.set(false);call.reject("Faylni boshlash imkoni bo‘lmadi.");return null;
        }
        FileOperation result=new FileOperation(next,call);
        fileOperation=result;return result;
    }

    private File stageFile() throws IOException {
        if(!transferDirectory.isDirectory() && !transferDirectory.mkdirs())throw new IOException();
        return File.createTempFile("transfer-", ".part", transferDirectory);
    }

    static String safeName(String name) {
        String sanitized=name==null?"":name.replace((char)92,'_').replaceAll("[\\/\\p{Cntrl}:*?\"<>|\\u202A-\\u202E\\u2066-\\u2069]","_").trim();
        if(sanitized.isEmpty()||sanitized.startsWith("."))sanitized="fayl";
        // Keep both the bridge limit and a margin below the filesystem byte limit.
        // Truncate the stem, never split a surrogate pair or strip the final extension.
        if (sanitized.length() <= 180 && utf8Size(sanitized) <= 240) return sanitized;
        int dot = sanitized.lastIndexOf('.');
        String suffix = dot > 0 && sanitized.length() - dot <= 40 ? sanitized.substring(dot) : "";
        int maxBytes = 240 - utf8Size(suffix);
        int maxUnits = 180 - suffix.length();
        int end = 0, bytes = 0;
        while (end < maxUnits && end < sanitized.length() - suffix.length()) {
            int cp = sanitized.codePointAt(end);
            int next = end + Character.charCount(cp);
            bytes += cp < 128 ? 1 : cp < 2048 ? 2 : cp < 65536 ? 3 : 4;
            if (next > maxUnits || bytes > maxBytes) break;
            end = next;
        }
        return sanitized.substring(0, end) + suffix;
    }

    private static int utf8Size(String value) {
        return value.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
    }

    private static String safeMime(String mime) {
        return mime!=null && mime.matches("[A-Za-z0-9!#$&^_.+-]+/[A-Za-z0-9!#$&^_.+-]+") && mime.length()<=128
            ? mime:"application/octet-stream";
    }

    @PluginMethod public void cancelFileTransfer(PluginCall call) {
        FileOperation op=fileOperation;
        try {if(op!=null && op.id==id(call))op.cancel();call.resolve();}catch(IllegalArgumentException ex){invalid(call);}
    }

    private String failure(FileOperation op) {
        return op.cancelled || destroyed ? "Fayl uzatish bekor qilindi."
            : "Fayl uzatilmadi. Internet va fayl hajmini tekshirib, qayta urinib ko‘ring.";
    }

    @PluginMethod public void downloadFile(PluginCall call) {
        try {
            String path=string(call.getData(),"path");
            // Only authenticated task/chat attachment and export routes can use SAF.
            if(!TransportPolicy.downloadPath(path))throw new IllegalArgumentException();
            Request request=new Request.Builder().url(api(path))
                .header("Authorization",bearer(string(call.getData(),"authorization"))).get().build();
            String name=safeName(call.getString("name"));
            FileOperation op=beginFile(call);if(op==null)return;
            FILES.execute(()->{
                try {
                    op.check();
                    String mime;
                    try(Response r=http.execute(op.epoch,request,op::setCall)) {
                        if(!r.isSuccessful()){op.finish(r.code(),null);return;}
                        ResponseBody response=r.body();
                        if(response==null || r.code()!=200)throw new IOException();
                        mime=safeMime(response.contentType()==null?null:response.contentType().type()+"/"+response.contentType().subtype());
                        // A successful HTML/JSON response is not a downloadable attachment unless the server names it.
                        if((mime.equals("text/html")||mime.equals("application/json")) &&
                            !r.header("Content-Disposition","").startsWith("attachment"))throw new IOException();
                        op.stage=stageFile();
                        try(InputStream input=response.byteStream();OutputStream output=new FileOutputStream(op.stage)){
                            long count=StreamFiles.copy(input,output,response.contentLength(),10L*MiB,op::check,(n,t)->op.progress("downloading",n,t));
                            if(op.stage.length()!=count)throw new IOException();
                        }
                    }
                    op.check();
                    op.progress("saving",0,op.stage.length());
                    ((MainActivity)getActivity()).pickTransferDocument(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE).setType(mime).putExtra(Intent.EXTRA_TITLE,name),
                        uri-> FILES.execute(()->saveDocument(op,uri)));
                } catch(Exception ex){op.finish(0,failure(op));}
            });
        } catch(IllegalArgumentException ex){invalid(call);}
    }

    private void saveDocument(FileOperation op,Uri uri){
        if(uri==null){op.cancel();op.finish(0,failure(op));return;}
        try {
            op.check();
            try(InputStream input=new FileInputStream(op.stage);OutputStream output=getContext().getContentResolver().openOutputStream(uri,"w")){
                if(output==null)throw new IOException();
                StreamFiles.copy(input,output,op.stage.length(),10L*MiB,op::check,(n,t)->op.progress("saving",n,t));
            }
            op.check();
            op.finish(200,null);
        } catch(Exception ex){
            try { DocumentsContract.deleteDocument(getContext().getContentResolver(),uri); }
            catch(Exception ignored){ /* Provider may forbid deletion; report that to the user. */ }
            op.finish(0,"Saqlash yakunlanmadi. Manzilda chala fayl qolgan bo‘lishi mumkin; tekshirib, qayta urinib ko‘ring.");
        }
    }

    @PluginMethod public void uploadFile(PluginCall call) {
        try {
            String path=string(call.getData(),"path");
            if(!TransportPolicy.uploadPath(path))throw new IllegalArgumentException();
            String authorization=bearer(string(call.getData(),"authorization"));
            api(path);
            FileOperation op=beginFile(call);if(op==null)return;
            try {
                ((MainActivity)getActivity()).pickTransferDocument(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),
                    uri-> FILES.execute(()->sendDocument(op,path,authorization,uri)));
            } catch(RuntimeException ex){op.finish(0,failure(op));}
        } catch(IllegalArgumentException ex){invalid(call);}
    }

    private void sendDocument(FileOperation op,String path,String authorization,Uri uri){
        if(uri==null){op.cancel();op.finish(0,failure(op));return;}
        try{
            op.check();
            String mime=safeMime(getContext().getContentResolver().getType(uri));
            String name="fayl";long expected=-1;
            try(Cursor cursor=getContext().getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE},null,null,null)){
                if(cursor!=null && cursor.moveToFirst()){
                    if(!cursor.isNull(0))name=safeName(cursor.getString(0));
                    if(!cursor.isNull(1))expected=cursor.getLong(1);
                }
            }
            op.stage=stageFile();
            try(InputStream input=getContext().getContentResolver().openInputStream(uri);OutputStream output=new FileOutputStream(op.stage)){
                if(input==null)throw new IOException();
                long count=StreamFiles.copy(input,output,expected,10L*MiB,op::check,(n,t)->op.progress("preparing",n,t));
                if(op.stage.length()!=count)throw new IOException();
            }
            final long size=op.stage.length();
            RequestBody file=new RequestBody(){
                @Override public MediaType contentType(){return MediaType.get(mime);}
                @Override public long contentLength(){return size;}
                @Override public boolean isOneShot(){return true;}
                @Override public void writeTo(BufferedSink sink)throws IOException{
                    try(InputStream input=new FileInputStream(op.stage)){
                        StreamFiles.copy(input,sink.outputStream(),size,10L*MiB,op::check,(n,t)->op.progress("uploading",n,t));
                    }
                }
            };
            RequestBody form=new MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("file",name,file).build();
            Request request=new Request.Builder().url(api(path)).header("Authorization",authorization).post(form).build();
            op.check();
            try(Response response=http.execute(op.epoch,request,op::setCall)){
                op.check();
                if(path.equals("/api/files/upload") && response.isSuccessful()){
                    String receipt=new String(read(response.body(),16*1024),StandardCharsets.UTF_8);
                    op.check();
                    op.finish(response.code(),null,receipt,name);
                }else op.finish(response.code(),null);
            }
        } catch(Exception ex){op.finish(0,failure(op));}
    }

    // Fixed-slot encrypted storage; never expose a generic vault to the WebView.
    @PluginMethod public void loadTelegramHandoff(PluginCall call) {
        submit(call, HANDOFF_STORAGE, epoch -> {
            var value = session.readTelegramHandoff(epoch, System.currentTimeMillis());
            JSObject result = new JSObject().put("available", value != null);
            if (value != null) result.put("verifier", value.verifier()).put("expires", value.expires()).put("attempt", value.attempt());
            return result;
        });
    }

    @PluginMethod public void saveTelegramHandoff(PluginCall call) {
        Object raw = call.getData().opt("expires");
        if (!(raw instanceof Number expires) || expires.doubleValue() != expires.longValue()) {
            invalid(call); return;
        }
        submit(call, HANDOFF_STORAGE, epoch -> {
            session.saveTelegramHandoff(epoch, call.getString("verifier"), expires.longValue(), System.currentTimeMillis(),
                    call.getString("attempt"));
            return new JSObject();
        });
    }

    @PluginMethod public void clearTelegramHandoff(PluginCall call) {
        submit(call, HANDOFF_STORAGE, epoch -> {
            session.clearTelegramHandoff(epoch);
            return new JSObject();
        });
    }

    @PluginMethod public void readDrafts(PluginCall call) {
        submit(call, HANDOFF_STORAGE, epoch -> new JSObject().put("value",
            session.readDrafts(epoch, call.getString("owner"))));
    }

    @PluginMethod public void writeDrafts(PluginCall call) {
        submit(call, HANDOFF_STORAGE, epoch -> {
            session.writeDrafts(epoch, call.getString("owner"), call.getString("value"));
            return new JSObject();
        });
    }

    @PluginMethod public void hasSession(PluginCall call) {
        submit(call, AUTH, epoch -> new JSObject().put("available", session.available()));
    }

    @PluginMethod public void refresh(PluginCall call) {
        submit(call, AUTH, epoch -> new JSObject().put("token", http.refresh(epoch)));
    }

    @PluginMethod public void logout(PluginCall call) {
        disconnect();
        FileOperation active=fileOperation;if(active!=null)active.cancel();
        try {
            // Invalidate immediately on the bridge worker, even when an auth call is running.
            Session.Refresh refresh = session.logout();
            submit(call, AUTH, epoch -> {
                http.revoke(refresh);
                return new JSObject();
            });
        } catch (IOException failure) {
            failed(call);
        }
    }

    private static int id(PluginCall call) {
        Object raw = call.getData().opt("id");
        if (!(raw instanceof Number value) || value.intValue() < 0 || value.doubleValue() != value.intValue()) {
            throw new IllegalArgumentException();
        }
        return value.intValue();
    }

    @PluginMethod public synchronized void connect(PluginCall call) {
        try {
            int next = id(call);
            disconnect();
            socketId = next;
            socket = CLIENT.newWebSocket(new Request.Builder().url(SOCKET).build(), new Listener());
            call.resolve();
        } catch (IllegalArgumentException malformed) {
            invalid(call);
        }
    }

    @PluginMethod public synchronized void send(PluginCall call) {
        try {
            String message = string(call.getData(), "data");
            if (message.length() > 65536 || id(call) != socketId) throw new IllegalArgumentException();
            if (socket != null && socket.send(message)) call.resolve();
            else failed(call);
        } catch (IllegalArgumentException malformed) {
            invalid(call);
        }
    }

    @PluginMethod public synchronized void close(PluginCall call) {
        try {
            if (id(call) == socketId) disconnect();
            call.resolve();
        } catch (IllegalArgumentException malformed) {
            invalid(call);
        }
    }

    private synchronized void disconnect() {
        if (socket != null) {
            socket.cancel();
            socket = null;
            if (!destroyed) notifyListeners("socket", new JSObject().put("id", socketId).put("type", "close"));
        }
    }

    private final class Listener extends WebSocketListener {
        private void event(WebSocket ws, String type, String data) {
            getBridge().execute(() -> {
                synchronized (TransportPlugin.this) {
                    if (destroyed || ws != socket) return;
                    if (type.equals("close") || type.equals("error")) socket = null;
                    JSObject event = new JSObject().put("id", socketId).put("type", type);
                    if (data != null) event.put("data", data);
                    notifyListeners("socket", event);
                }
            });
        }

        @Override public void onOpen(WebSocket ws, Response response) { event(ws, "open", null); }
        @Override public void onMessage(WebSocket ws, String data) {
            if (data.length() > MiB) ws.cancel();
            else event(ws, "message", data);
        }
        @Override public void onMessage(WebSocket ws, ByteString bytes) { ws.cancel(); }
        @Override public void onClosing(WebSocket ws, int code, String reason) { ws.close(1000, null); }
        @Override public void onClosed(WebSocket ws, int code, String reason) { event(ws, "close", null); }
        @Override public void onFailure(WebSocket ws, Throwable error, Response response) { event(ws, "error", null); }
    }

    @Override protected void handleOnDestroy() {
        destroyed = true;
        FileOperation active=fileOperation;
        if(active!=null){
            active.cancel();
            synchronized(TransportPlugin.class){recoveredTransfer=true;}
        }
        disconnect();
        super.handleOnDestroy();
    }
}
