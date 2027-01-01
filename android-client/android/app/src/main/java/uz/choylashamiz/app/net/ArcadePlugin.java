package uz.choylashamiz.app.net;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.IOException;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import okhttp3.OkHttpClient;

@CapacitorPlugin(name="Arcade")
public final class ArcadePlugin extends Plugin {
    private static final Executor WORKER=Executors.newSingleThreadExecutor();
    private static final OkHttpClient PUBLIC=TransportPolicy.client();
    private final AtomicReference<ArcadeTransfer> pending=new AtomicReference<>();
    private volatile boolean paused;
    private ArcadeStore store;

    static ArcadeStore readIndex(Context ctx) throws Exception {
        return new ArcadeStore(ctx.getCacheDir(),ctx.getAssets().open("public/app/arcade-index.json"));
    }
    private ArcadeStore store() throws Exception {
        if(store==null)store=readIndex(getContext());
        return store;
    }
    private boolean metered(){
        ConnectivityManager cm=getContext().getSystemService(ConnectivityManager.class);
        if(cm==null || cm.isActiveNetworkMetered())return true;
        NetworkCapabilities caps=cm.getNetworkCapabilities(cm.getActiveNetwork());
        return caps==null || caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR);
    }
    @PluginMethod public void catalog(PluginCall call){
        WORKER.execute(()->{
            try {
                ArcadeStore s=store();
                call.resolve(new JSObject().put("games",s.catalog()).put("used",s.used(false)));
            }catch(Exception e){call.reject("Katalog ochilmadi.","INDEX");}
        });
    }
    @PluginMethod public void clear(PluginCall call){
        if(pending.get()!=null){call.reject("Band","BUSY");return;}
        WORKER.execute(()->{
            try {store().used(true);call.resolve();}
            catch(Exception e){call.reject("Kesh tozalanmadi.","SPACE");}
        });
    }
    @PluginMethod public void cancel(PluginCall call){
        ArcadeTransfer t=pending.get();
        if(t!=null && t.op.equals(call.getString("op")))t.cancel();
        call.resolve();
    }
    @PluginMethod public void download(PluginCall call){run(call,false);}
    @PluginMethod public void play(PluginCall call){run(call,true);}

    private void run(PluginCall call, boolean play){
        String op=call.getString("op","");
        ArcadeTransfer transfer=new ArcadeTransfer(op,PUBLIC,this::metered);
        if(paused || op.isEmpty() || !pending.compareAndSet(null,transfer)){
            call.reject("Band","BUSY");return;
        }
        WORKER.execute(()->{
            try {
                ArcadeStore.Game game=store().game(call.getString("id"));
                if(play){
                    for(ArcadeStore.Asset asset:game.assets.values())
                        if(!asset.valid(transfer::check))throw new IOException("MISSING");
                    Activity activity=getActivity();
                    activity.runOnUiThread(()->{
                        if(paused || activity.isFinishing() || activity.isDestroyed() ||
                           !pending.compareAndSet(transfer,null)){
                            pending.compareAndSet(transfer,null);
                            call.reject("Bekor qilindi","CANCELLED");return;
                        }
                        try {
                            transfer.check();
                            activity.startActivity(new Intent(activity,ArcadeActivity.class).putExtra("game",game.id));
                            call.resolve();
                        }catch(Exception e){call.reject("Ochilmadi","CANCELLED");}
                    });
                    return;
                }
                int limit=call.getInt("limit",0);
                if(limit<=0 || game.missing()>limit)throw new IOException("MISSING");
                long[] last={0};
                transfer.download(store(),game,Boolean.TRUE.equals(call.getBoolean("metered")),(done,total)->{
                    long now=System.nanoTime();
                    if(done==total || now-last[0]>=125_000_000L){
                        last[0]=now;
                        notifyListeners("progress",new JSObject().put("op",op).put("done",done).put("total",total));
                    }
                });
                pending.compareAndSet(transfer,null);
                call.resolve();
            }catch(Exception e){
                pending.compareAndSet(transfer,null);
                String code=String.valueOf(e.getMessage());
                call.reject("O‘yin ochilmadi.",code.matches("METERED|MISSING|SPACE|CHANGED|CANCELLED")?code:"NETWORK");
            }
        });
    }
    private void stop(){
        paused=true;
        ArcadeTransfer t=pending.get();
        if(t!=null)t.cancel();
    }
    @Override protected void handleOnPause(){stop();}
    @Override protected void handleOnResume(){paused=false;}
    @Override protected void handleOnDestroy(){stop();}
}
