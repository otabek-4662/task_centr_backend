package uz.choylashamiz.app.net;

import java.io.IOException;
import java.util.function.BooleanSupplier;
import okhttp3.*;

/** One transfer per selection. The dedicated public client has no session or cookies. */
final class ArcadeTransfer {
    private final Call.Factory client;
    private final BooleanSupplier metered;
    final String op;
    private volatile boolean cancelled;
    private volatile Call call;

    ArcadeTransfer(String op, Call.Factory client, BooleanSupplier metered){
        this.op=op;
        this.client=client;
        this.metered=metered;
    }
    void cancel(){
        cancelled=true;
        Call active=call;
        if(active!=null)active.cancel();
    }
    void check() throws IOException {
        if(cancelled)throw new IOException("CANCELLED");
    }
    private void guard(boolean consent) throws IOException {
        check();
        if(!consent && metered.getAsBoolean())throw new IOException("METERED");
    }
    void download(ArcadeStore store, ArcadeStore.Game game, boolean consent, StreamFiles.Progress progress) throws Exception {
        long total=game.missing(),done=0;
        if(total==0)return;
        guard(consent);
        store.ensureSpace(total);
        for(ArcadeStore.Asset asset:game.assets.values()) {
            if(asset.present())continue;
            guard(consent);
            Request request=new Request.Builder().url(TransportPolicy.ORIGIN+"/app/"+asset.path)
                .header("Accept-Encoding","identity").build();
            call=client.newCall(request);
            final long offset=done;
            final long[] nextCheck={0};
            try {
                guard(consent);
                try(Response response=call.execute()){
                    if(response.code()!=200 || response.body()==null)throw new IOException("NETWORK");
                    ResponseBody body=response.body();
                    if(body.contentLength()!=-1 && body.contentLength()!=asset.size)throw new IOException("CHANGED");
                    asset.install(body.byteStream(),()->{
                        check();
                        long now=System.nanoTime();
                        if(now>=nextCheck[0]){
                            guard(consent);
                            nextCheck[0]=now+200_000_000L;
                        }
                    },(count,size)->progress.changed(offset+count,total));
                    done+=asset.size;
                }
            } finally { call=null; check(); }
        }
    }
}
