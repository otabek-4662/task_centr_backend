package uz.choylashamiz.app.net;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.ViewGroup;
import android.webkit.*;
import android.widget.*;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import java.io.*;
import java.util.*;
import uz.choylashamiz.app.R;

/** Deliberately not a BridgeActivity. The only input is a catalog ID. */
public final class ArcadeActivity extends Activity {
    private WebView player;
    private static final String POLICY="default-src 'none'; script-src 'self' 'wasm-unsafe-eval'; "+
        "style-src 'self' 'unsafe-inline'; connect-src 'self' blob:; img-src 'self' data: blob:; "+
        "media-src 'self' blob: data:; font-src 'self' data:; worker-src blob:; "+
        "object-src 'none'; frame-src 'none'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'";

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        try {
            ArcadeStore.Game game=ArcadePlugin.readIndex(this).game(getIntent().getStringExtra("game"));
            if(game.missing()!=0)throw new IOException();
            LinearLayout frame=new LinearLayout(this);
            frame.setOrientation(LinearLayout.VERTICAL);
            frame.setBackgroundColor(Color.rgb(40,29,65));
            ViewCompat.setOnApplyWindowInsetsListener(frame,(view,insets)->{
                androidx.core.graphics.Insets bars=insets.getInsets(WindowInsetsCompat.Type.systemBars()|
                    WindowInsetsCompat.Type.displayCutout());
                view.setPadding(bars.left,bars.top,bars.right,bars.bottom);
                return WindowInsetsCompat.CONSUMED;
            });
            Button back=new Button(this);
            back.setText("‹  Chiqish   ·   "+game.title);
            back.setAllCaps(false);
            back.setTextColor(Color.rgb(42,29,64));
            back.setBackgroundColor(Color.rgb(255,232,166));
            back.setMinimumHeight((int)Math.ceil(48*getResources().getDisplayMetrics().density));
            back.setOnClickListener(v->finish());
            frame.addView(back,ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT);
            player=new WebView(this);
            frame.addView(player,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,0,1));
            setContentView(frame);
            WebSettings settings=player.getSettings();
            settings.setBlockNetworkLoads(true);
            settings.setAllowContentAccess(false);
            settings.setAllowFileAccess(false);
            settings.setDomStorageEnabled(false);
            settings.setGeolocationEnabled(false);
            settings.setJavaScriptCanOpenWindowsAutomatically(false);
            settings.setMediaPlaybackRequiresUserGesture(true);
            settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
            CookieManager.getInstance().setAcceptThirdPartyCookies(player,false);
            player.setDownloadListener((url,ua,cd,type,size)->{});
            String start=game.entry.equals("games.js")?"start.html":game.entry;
            player.setWebViewClient(new WebViewClient(){
                @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest r){return true;}
                @Override public boolean shouldOverrideUrlLoading(WebView view,String url){return true;}
                @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest r){
                    String path=game.path(r.getUrl().toString());
                    if(!"GET".equals(r.getMethod()) || path.isEmpty() ||
                            (r.isForMainFrame() && !start.equals(path)))return denied();
                    try {
                        InputStream in;
                        if(path.equals("start.html"))in=getResources().openRawResource(R.raw.arcade_shell);
                        else if(path.equals("style.css"))in=getAssets().open("public/app/style.css");
                        else in=new FileInputStream(game.assets.get(path).file);
                        Map<String,String> headers=new HashMap<>();
                        headers.put("Content-Security-Policy",path.equals("start.html")?
                            POLICY.replace("'wasm-unsafe-eval'","'unsafe-inline'"):POLICY);
                        headers.put("Referrer-Policy","no-referrer");
                        headers.put("Cache-Control","no-store");
                        headers.put("X-Content-Type-Options","nosniff");
                        return new WebResourceResponse(mime(path),null,200,"OK",headers,in);
                    }catch(IOException e){return denied();}
                }
                @Override public void onReceivedError(WebView view,WebResourceRequest r,WebResourceError e){
                    if(r.isForMainFrame())failed();
                }
                @Override public boolean onRenderProcessGone(WebView view,RenderProcessGoneDetail detail){
                    release();failed();return true;
                }
            });
            settings.setJavaScriptEnabled(true);
            player.loadUrl(game.origin+start+(game.id.equals("island")?"?quality=low&fps=30":""));
        }catch(Exception e){failed();}
    }
    private static String mime(String path){
        switch(path.substring(path.lastIndexOf('.')+1)){
            case "html":return "text/html";
            case "js":case "mjs":return "application/javascript";
            case "css":return "text/css";
            case "txt":case "md":return "text/plain";
            case "json":return "application/json";
            case "wasm":return "application/wasm";
            case "png":return "image/png";
            case "jpg":return "image/jpeg";
            case "avif":return "image/avif";
            case "woff2":return "font/woff2";
            case "ogg":return "audio/ogg";
            case "glb":return "model/gltf-binary";
            default:return "application/octet-stream";
        }
    }
    private static WebResourceResponse denied(){
        return new WebResourceResponse("text/plain","UTF-8",403,"Forbidden",
                Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));
    }
    private void failed(){
        Toast.makeText(this,"O‘yin ochilmadi. Keshni tozalab qayta yuklang.",Toast.LENGTH_LONG).show();
        finish();
    }
    private void release(){
        WebView view=player;
        player=null;
        if(view==null)return;
        if(view.getParent() instanceof ViewGroup)((ViewGroup)view.getParent()).removeView(view);
        view.destroy();
    }
    // Do not use pauseTimers(): it also freezes the main Capacitor WebView.
    @Override protected void onPause(){
        release();
        if(!isFinishing())finish();
        super.onPause();
    }
    @Override protected void onDestroy(){release();super.onDestroy();}
}
