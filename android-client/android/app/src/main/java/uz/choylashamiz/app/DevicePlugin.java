package uz.choylashamiz.app;

import android.app.ActivityManager;
import android.content.Intent;
import android.net.Uri;
import android.util.Base64;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

@CapacitorPlugin(name="Device")
public final class DevicePlugin extends Plugin {
    @PluginMethod public void info(PluginCall call) {
        ActivityManager manager = getContext().getSystemService(ActivityManager.class);
        ActivityManager.MemoryInfo memory = new ActivityManager.MemoryInfo();
        manager.getMemoryInfo(memory);
        boolean low = manager.isLowRamDevice() || memory.lowMemory || memory.totalMem <= 4L * 1024 * 1024 * 1024;
        call.resolve(new JSObject().put("low",low));
    }

    @PluginMethod public void open(PluginCall call) {
        String target = call.getString("url");
        if (!AppPolicy.external(target)) { call.reject("Manzilga ruxsat yo‘q."); return; }
        getActivity().runOnUiThread(() -> {
            try {
                getActivity().startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(target))
                    .addCategory(Intent.CATEGORY_BROWSABLE));
                call.resolve();
            } catch (RuntimeException err) { call.reject("Havolani ochib bo‘lmadi."); }
        });
    }

    @PluginMethod public void save(PluginCall call) {
        String name = call.getString("name","").replaceAll("[\\p{Cntrl}/\\\\:*?\"<>|\\u202A-\\u202E\\u2066-\\u2069]","_").trim();
        String mime = call.getString("mime","application/octet-stream");
        String data = call.getString("base64","");
        if (name.length()>180 || name.isEmpty() || name.startsWith(".") || data.length()>13981016 ||
             !mime.matches("[A-Za-z0-9.+_-]+/[A-Za-z0-9.+_-]+")) { call.reject("Noto‘g‘ri fayl."); return; }
        try {
            byte[] bytes = Base64.decode(data,Base64.NO_WRAP);
            if (bytes.length>10485760) throw new IllegalArgumentException();
            MainActivity activity=(MainActivity)getActivity();
            activity.runOnUiThread(()-> activity.saveFile(call,name,mime,bytes));
        } catch (IllegalArgumentException error) { call.reject("Noto‘g‘ri fayl."); }
    }
}
