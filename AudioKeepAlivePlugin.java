package __PACKAGE__;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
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
    permissions = {
        @Permission(strings = { Manifest.permission.POST_NOTIFICATIONS }, alias = "notif"),
        @Permission(strings = { "android.permission.BLUETOOTH_CONNECT" }, alias = "bt")
    }
)
public class AudioKeepAlivePlugin extends Plugin {

    private boolean pendingAutoplay = false;

    @Override public void load() {
        try { Intent it = getActivity().getIntent(); if (it != null && it.getBooleanExtra("autoplay", false)) pendingAutoplay = true; } catch (Exception ignored) { }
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

    /** Motivos reales por los que Android cerró la app (Android 11 o más nuevo). */
    /** Si la app se abrió desde la notificación de Bluetooth, la página lo consulta al arrancar. */
    @PluginMethod
    public void consumeAutoplay(PluginCall call) {
        JSObject r = new JSObject();
        r.put("autoplay", pendingAutoplay);
        pendingAutoplay = false;
        call.resolve(r);
    }

    @Override protected void handleOnNewIntent(Intent it) {
        try {
            if (it != null && it.getBooleanExtra("autoplay", false)) {
                JSObject o = new JSObject(); o.put("name", "autoplay"); o.put("position", 0);
                notifyListeners("action", o);
            }
        } catch (Exception ignored) { }
    }

    /** Activa o desactiva "reproducir al conectar Bluetooth". Pide el permiso de Bluetooth si hace falta. */
    @PluginMethod
    public void setBtAuto(PluginCall call) {
        boolean on = Boolean.TRUE.equals(call.getBoolean("enabled", false));
        boolean silent = Boolean.TRUE.equals(call.getBoolean("silent", false));
        getContext().getSharedPreferences("reproductor_prefs", Context.MODE_PRIVATE).edit().putBoolean("btAuto", on).apply();
        if (on && !silent && Build.VERSION.SDK_INT >= 31 && getPermissionState("bt") != PermissionState.GRANTED) {
            requestPermissionForAlias("bt", call, "afterBt");
            return;
        }
        JSObject r = new JSObject(); r.put("enabled", on); call.resolve(r);
    }

    @PermissionCallback
    private void afterBt(PluginCall call) {
        JSObject r = new JSObject(); r.put("enabled", getPermissionState("bt") == PermissionState.GRANTED); call.resolve(r);
    }

    @PluginMethod
    public void exitInfo(PluginCall call) {
        JSObject r = new JSObject();
        try {
            JSONArray arr = new JSONArray();
            if (Build.VERSION.SDK_INT >= 30) {
                ActivityManager am = (ActivityManager) getContext().getSystemService(Context.ACTIVITY_SERVICE);
                List<ApplicationExitInfo> l = am.getHistoricalProcessExitReasons(getContext().getPackageName(), 0, 6);
                for (ApplicationExitInfo e : l) {
                    JSONObject o = new JSONObject();
                    o.put("time", e.getTimestamp()); o.put("reason", e.getReason()); o.put("status", e.getStatus());
                    o.put("importance", e.getImportance()); o.put("rss", e.getRss());
                    o.put("desc", e.getDescription() == null ? "" : e.getDescription());
                    arr.put(o);
                }
            }
            r.put("list", arr.toString());
        } catch (Exception e) { r.put("error", String.valueOf(e)); }
        call.resolve(r);
    }

    @PluginMethod
    public void nativeLog(PluginCall call) {
        JSObject r = new JSObject();
        try { r.put("log", getContext().getSharedPreferences("kalog", Context.MODE_PRIVATE).getString("log", "")); } catch (Exception e) { r.put("log", ""); }
        call.resolve(r);
    }

    @PluginMethod
    public void batteryStatus(PluginCall call) {
        JSObject r = new JSObject();
        boolean ign = false;
        try {
            PowerManager pm = (PowerManager) getContext().getSystemService(Context.POWER_SERVICE);
            ign = Build.VERSION.SDK_INT >= 23 && pm.isIgnoringBatteryOptimizations(getContext().getPackageName());
        } catch (Exception ignored) { }
        r.put("ignoring", ign);
        call.resolve(r);
    }

    /** Abre la pantalla del sistema para quitar la restricción de batería a la app. */
    @PluginMethod
    public void batteryExempt(PluginCall call) {
        try {
            Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getContext().getPackageName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(i);
            call.resolve();
        } catch (Exception e) {
            try {
                Intent i2 = new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
                i2.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                getContext().startActivity(i2);
                call.resolve();
            } catch (Exception e2) { call.reject(String.valueOf(e2.getMessage())); }
        }
    }

    /** Si el servicio está activo, evita que el WebView se congele al apagar la pantalla. */
    @Override protected void handleOnPause() {
        if (AudioKeepAliveService.instance != null && getBridge() != null && getBridge().getWebView() != null) {
            getBridge().getWebView().onResume();
            getBridge().getWebView().resumeTimers();
        }
    }
}
