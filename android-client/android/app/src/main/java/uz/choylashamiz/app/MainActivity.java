package uz.choylashamiz.app;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.WindowManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.splashscreen.SplashScreen;
import com.getcapacitor.BridgeActivity;
import com.getcapacitor.BridgeWebViewClient;
import com.getcapacitor.PluginCall;
import java.io.ByteArrayInputStream;
import java.io.OutputStream;
import java.util.Collections;
import java.util.function.Consumer;
import android.provider.DocumentsContract;
import uz.choylashamiz.app.net.TransportPlugin;

public final class MainActivity extends BridgeActivity {
    // No files or bearer data go through activity saved-state bundles.
    private byte[] pendingFile;
    private PluginCall pendingCall;
    private final ActivityResultLauncher<Intent> exportFile = registerForActivityResult(
        new ActivityResultContracts.StartActivityForResult(), result -> {
            PluginCall call = pendingCall;
            byte[] data = pendingFile;
            pendingCall = null;
            pendingFile = null;
            if (call == null || data == null) return;
            Uri uri = result.getData() == null ? null : result.getData().getData();
            if (result.getResultCode() != RESULT_OK || uri == null || !"content".equals(uri.getScheme())) {
                call.reject("Saqlash bekor qilindi.", "CANCELLED");
                return;
            }
            new Thread(() -> {
                try (OutputStream output = getContentResolver().openOutputStream(uri, "w")) {
                    if (output == null) throw new java.io.IOException();
                    output.write(data);
                } catch (Exception error) {
                    call.reject("Faylni saqlab bo‘lmadi.", "WRITE_FAILED");
                    return;
                }
                call.resolve();
            }, "choy-export").start();
        });

    void saveFile(PluginCall call, String filename, String mime, byte[] contents) {
        if (pendingCall != null || isFinishing() || isDestroyed()) {
            call.reject("Saqlash oynasi band."); return;
        }
        pendingCall = call;
        pendingFile = contents;
        try {
            exportFile.launch(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType(mime).putExtra(Intent.EXTRA_TITLE, filename));
        } catch (RuntimeException ex) {
            pendingCall = null;
            pendingFile = null;
            call.reject("Fayl tanlash oynasi ochilmadi.");
        }
    }

    // A result from a destroyed app instance cannot be attached to a new authenticated transaction.
    private Consumer<Uri> transferResult;
    private boolean transferCreatesDocument;
    private final ActivityResultLauncher<Intent> transferDocument = registerForActivityResult(
        new ActivityResultContracts.StartActivityForResult(), result -> {
            Consumer<Uri> callback = transferResult;
            transferResult = null;
            Uri uri = result.getResultCode() == RESULT_OK && result.getData() != null
                ? result.getData().getData() : null;
            if (uri != null && !"content".equals(uri.getScheme())) uri = null;
            if (callback != null) callback.accept(uri);
            else if (uri != null && transferCreatesDocument) {
                final Uri incomplete = uri;
                new Thread(() -> {
                    try { DocumentsContract.deleteDocument(getContentResolver(), incomplete); }
                    catch (Exception ignored) { /* The document provider may forbid cleanup. */ }
                }, "choy-document-cleanup").start();
            }
            transferCreatesDocument = false;
        });

    public void pickTransferDocument(Intent intent, Consumer<Uri> callback) {
        runOnUiThread(() -> {
            if (transferResult != null || isFinishing() || isDestroyed()) {
                callback.accept(null); return;
            }
            transferResult = callback;
            transferCreatesDocument = Intent.ACTION_CREATE_DOCUMENT.equals(intent.getAction());
            try { transferDocument.launch(intent); }
            catch (RuntimeException ex) {
                transferResult = null;
                transferCreatesDocument = false;
                callback.accept(null);
            }
        });
    }

    @Override public void onSaveInstanceState(Bundle state) {
        state.putBoolean("interrupted_create_document", transferCreatesDocument);
        super.onSaveInstanceState(state);
    }

    @Override public void onDestroy() {
        Consumer<Uri> callback = transferResult;
        transferResult = null;
        if (callback != null) callback.accept(null);
        super.onDestroy();
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        transferCreatesDocument = savedInstanceState != null &&
            savedInstanceState.getBoolean("interrupted_create_document");
        SplashScreen.installSplashScreen(this);
        registerPlugin(TransportPlugin.class);
        registerPlugin(DevicePlugin.class);
        super.onCreate(savedInstanceState);
        if (getBridge() == null) return;
        if ((getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) == 0)
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager manager = getSystemService(NotificationManager.class);
            manager.createNotificationChannel(new NotificationChannel("tasks.v1","Vazifalar",NotificationManager.IMPORTANCE_DEFAULT));
            manager.createNotificationChannel(new NotificationChannel("chat.v1","Jamoa xabarlari",NotificationManager.IMPORTANCE_DEFAULT));
        }
        WebSettings settings = getBridge().getWebView().getSettings();
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setGeolocationEnabled(false);
        getBridge().setWebViewClient(new BridgeWebViewClient(getBridge()) {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return !AppPolicy.local(request.getUrl().toString(),true);
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return !AppPolicy.local(url,true);
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                if (!"GET".equals(request.getMethod()) ||
                        !AppPolicy.local(request.getUrl().toString(),request.isForMainFrame())) {
                    return new WebResourceResponse("text/plain","utf-8",403,"Forbidden",
                        Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));
                }
                return super.shouldInterceptRequest(view,request);
            }
        });
    }
}
