package __PACKAGE__;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Build;
import android.util.Base64;

import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

@CapacitorPlugin(
    name = "AudioKeepAlive",
    permissions = { @Permission(strings = { Manifest.permission.POST_NOTIFICATIONS }, alias = "notif") }
)
public class AudioKeepAlivePlugin extends Plugin {

    @Override public void load() {
        AudioKeepAliveService.callback = new AudioKeepAliveService.Callback() {
            @Override public void onAction(String name, long positionMs) {
                JSObject o = new JSObject();
                o.put("name", name);
                o.put("position", positionMs);
                notifyListeners("action", o);
            }
        };
    }

    @PluginMethod
    public void start(PluginCall call) {
        if (Build.VERSION.SDK_INT >= 33 && getPermissionState("notif") != PermissionState.GRANTED) {
            requestPermissionForAlias("notif", call, "afterNotif");
            return;
        }
        doStart(call);
    }

    @PermissionCallback
    private void afterNotif(PluginCall call) { doStart(call); }   /* si la niegan, igual funciona (sin notificación visible) */

    private void doStart(PluginCall call) {
        try {
            Context c = getContext();
            Intent i = new Intent(c, AudioKeepAliveService.class);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
            call.resolve();
        } catch (Exception e) { call.reject(e.getMessage()); }
    }

    @PluginMethod
    public void stop(PluginCall call) {
        try { getContext().stopService(new Intent(getContext(), AudioKeepAliveService.class)); } catch (Exception ignored) { }
        call.resolve();
    }

    @PluginMethod
    public void update(final PluginCall call) {
        final AudioKeepAliveService s = AudioKeepAliveService.instance;
        if (s == null) { call.resolve(); return; }
        final String artStr = call.getString("art", null);
        new Thread(new Runnable() { public void run() {
            Bitmap bmp = null; boolean hasArt = false;
            if (artStr != null) {
                hasArt = true;
                try {
                    int k = artStr.indexOf(",");
                    byte[] raw = Base64.decode(k >= 0 ? artStr.substring(k + 1) : artStr, Base64.DEFAULT);
                    if (raw.length > 0) bmp = BitmapFactory.decodeByteArray(raw, 0, raw.length);
                } catch (Exception ignored) { }
            }
            try {
                s.update(call.getString("title", ""), call.getString("artist", ""), call.getString("album", ""),
                    Boolean.TRUE.equals(call.getBoolean("playing", false)),
                    call.getData().optLong("position", 0), call.getData().optLong("duration", 0), bmp, hasArt);
            } catch (Exception ignored) { }
            call.resolve();
        }}).start();
    }

    /** Si el servicio está activo, evita que el WebView se congele al apagar la pantalla. */
    @Override protected void handleOnPause() {
        if (AudioKeepAliveService.instance != null && getBridge() != null && getBridge().getWebView() != null) {
            getBridge().getWebView().onResume();
            getBridge().getWebView().resumeTimers();
        }
    }
}
