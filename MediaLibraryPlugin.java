package __PACKAGE__;

import android.Manifest;
import android.content.ContentUris;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.util.Base64;
import android.util.Size;

import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

import java.io.ByteArrayOutputStream;

/** Lee el índice de música de Android (MediaStore). No abre ni copia archivos. */
@CapacitorPlugin(
    name = "MediaLibrary",
    permissions = {
        @Permission(strings = { Manifest.permission.READ_MEDIA_AUDIO }, alias = "audio33"),
        @Permission(strings = { Manifest.permission.READ_EXTERNAL_STORAGE }, alias = "audioOld")
    }
)
public class MediaLibraryPlugin extends Plugin {

    private String alias() { return Build.VERSION.SDK_INT >= 33 ? "audio33" : "audioOld"; }
    private boolean granted() { return getPermissionState(alias()) == PermissionState.GRANTED; }

    @PluginMethod
    public void scan(PluginCall call) {
        if (!granted()) { requestPermissionForAlias(alias(), call, "afterPermission"); return; }
        doScan(call);
    }

    @PermissionCallback
    private void afterPermission(PluginCall call) {
        if (granted()) doScan(call); else call.reject("Permiso de audio denegado");
    }

    private void doScan(final PluginCall call) {
        final int minMs = call.getInt("minSeconds", 30) * 1000;
        new Thread(new Runnable() { public void run() {
            try {
                Uri uri = Build.VERSION.SDK_INT >= 29
                    ? MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
                    : MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
                String[] proj = {
                    MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
                    MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.SIZE,
                    MediaStore.Audio.Media.DISPLAY_NAME, MediaStore.Audio.Media.YEAR, MediaStore.Audio.Media.DATA
                };
                String sel = MediaStore.Audio.Media.IS_MUSIC + " != 0 AND " + MediaStore.Audio.Media.DURATION + " >= ?";
                JSArray out = new JSArray();
                Cursor c = getContext().getContentResolver().query(uri, proj, sel,
                    new String[] { String.valueOf(minMs) }, MediaStore.Audio.Media.TITLE + " COLLATE NOCASE ASC");
                if (c != null) {
                    try {
                        int iId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID);
                        int iT = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE);
                        int iAr = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST);
                        int iAl = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM);
                        int iD = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION);
                        int iS = c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE);
                        int iN = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME);
                        int iY = c.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR);
                        int iP = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA);
                        while (c.moveToNext()) {
                            long id = c.getLong(iId);
                            JSObject o = new JSObject();
                            o.put("id", id);
                            o.put("uri", ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id).toString());
                            String p = c.getString(iP); o.put("path", p == null ? "" : p);
                            String t = c.getString(iT); o.put("title", t == null ? "" : t);
                            String ar = c.getString(iAr); o.put("artist", (ar == null || "<unknown>".equals(ar)) ? "" : ar);
                            String al = c.getString(iAl); o.put("album", al == null ? "" : al);
                            o.put("durationMs", c.getLong(iD));
                            o.put("size", c.getLong(iS));
                            String n = c.getString(iN); o.put("name", n == null ? "" : n);
                            o.put("year", c.getInt(iY));
                            out.put(o);
                        }
                    } finally { c.close(); }
                }
                JSObject res = new JSObject();
                res.put("tracks", out);
                call.resolve(res);
            } catch (Exception e) {
                call.reject(e.getMessage() == null ? "Error leyendo la biblioteca" : e.getMessage());
            }
        }}).start();
    }

    @PluginMethod
    public void getArt(final PluginCall call) {
        final long id = call.getData().optLong("id", -1);
        final int size = call.getInt("size", 128);
        new Thread(new Runnable() { public void run() {
            JSObject res = new JSObject();
            String data = "";
            try {
                if (Build.VERSION.SDK_INT >= 29 && id >= 0) {
                    Uri u = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id);
                    Bitmap bmp = getContext().getContentResolver().loadThumbnail(u, new Size(size, size), null);
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    bmp.compress(Bitmap.CompressFormat.JPEG, 80, bos);
                    bmp.recycle();
                    data = "data:image/jpeg;base64," + Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP);
                }
            } catch (Exception e) { data = ""; }
            res.put("data", data);
            call.resolve(res);
        }}).start();
    }
}
