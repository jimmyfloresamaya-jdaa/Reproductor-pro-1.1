package __PACKAGE__;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

/**
 * Mantiene viva la app con la pantalla apagada y muestra la notificación con botones.
 * NO reproduce audio: el sonido sigue saliendo del motor de la página (ecualizador, efectos, etc.).
 */
public class AudioKeepAliveService extends Service {

    public interface Callback { void onAction(String name, long positionMs); }

    static final String CHANNEL = "reproductor_playback";
    static final int NOTIF_ID = 4711;
    static volatile AudioKeepAliveService instance;
    static volatile Callback callback;

    private MediaSession session;
    private PowerManager.WakeLock wake;
    private String title = "Reproductor", artist = "", album = "";
    private boolean playing = false;
    private long position = 0, duration = 0;
    private Bitmap art;

    /** Registro corto (se guarda en el teléfono) para el informe de errores. */
    static void log(Context c, String msg) {
        try {
            android.content.SharedPreferences sp = c.getSharedPreferences("kalog", Context.MODE_PRIVATE);
            String all = sp.getString("log", "") + System.currentTimeMillis() + "|" + msg + "\n";
            if (all.length() > 6000) all = all.substring(all.length() - 6000);
            sp.edit().putString("log", all).apply();
        } catch (Exception ignored) { }
    }

    @Override public void onTaskRemoved(Intent rootIntent) { log(this, "Se quitó la app de recientes (el servicio sigue)"); super.onTaskRemoved(rootIntent); }
    @Override public void onTrimMemory(int level) { log(this, "El sistema pide liberar memoria, nivel " + level); super.onTrimMemory(level); }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        instance = this;
        log(this, "Servicio de reproducción iniciado");
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Reproducción", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        session = new MediaSession(this, "Reproductor");
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { fire("play", 0); }
            @Override public void onPause() { fire("pause", 0); }
            @Override public void onSkipToNext() { fire("next", 0); }
            @Override public void onSkipToPrevious() { fire("prev", 0); }
            @Override public void onSeekTo(long pos) { fire("seek", pos); }
        });
        session.setActive(true);
        goForeground();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        goForeground();
        if (intent != null && intent.getAction() != null) {
            String a = intent.getAction();
            if (a.endsWith(".PLAY_PAUSE")) fire(playing ? "pause" : "play", 0);
            else if (a.endsWith(".NEXT")) fire("next", 0);
            else if (a.endsWith(".PREV")) fire("prev", 0);
        }
        return START_STICKY;
    }

    private void fire(String n, long p) { Callback c = callback; if (c != null) c.onAction(n, p); }

    private void goForeground() {
        Notification n = build();
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        else startForeground(NOTIF_ID, n);
    }

    private PendingIntent act(String suffix, int code) {
        Intent i = new Intent(this, AudioKeepAliveService.class).setAction(getPackageName() + suffix);
        int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        return PendingIntent.getService(this, code, i, fl);
    }

    @SuppressWarnings("deprecation")
    private Notification build() {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        Intent open = getPackageManager().getLaunchIntentForPackage(getPackageName());
        int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        b.setSmallIcon(android.R.drawable.ic_media_play)
         .setContentTitle(title).setContentText(artist.isEmpty() ? album : artist)
         .setOngoing(playing).setShowWhen(false).setVisibility(Notification.VISIBILITY_PUBLIC)
         .addAction(android.R.drawable.ic_media_previous, "Anterior", act(".PREV", 1))
         .addAction(playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play, playing ? "Pausa" : "Reproducir", act(".PLAY_PAUSE", 2))
         .addAction(android.R.drawable.ic_media_next, "Siguiente", act(".NEXT", 3))
         .setColor(accent)
         .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0, 1, 2));
        if (Build.VERSION.SDK_INT >= 26) b.setColorized(art != null);
        if (open != null) b.setContentIntent(PendingIntent.getActivity(this, 0, open, fl));
        if (art != null) b.setLargeIcon(art);
        return b.build();
    }

    /** Llamado por el plugin con los datos de la canción y el estado. */
    private int accent = 0xFFFF9100;

    /** Color medio de la portada (se usa para teñir la notificación). */
    private static int avgColor(Bitmap b) {
        try {
            Bitmap s = Bitmap.createScaledBitmap(b, 1, 1, true);
            int c = s.getPixel(0, 0);
            float[] hsv = new float[3];
            android.graphics.Color.colorToHSV(c, hsv);
            hsv[1] = Math.min(1f, hsv[1] * 1.15f); hsv[2] = Math.min(0.55f, Math.max(0.25f, hsv[2]));   /* oscuro, para que el texto blanco se lea */
            return android.graphics.Color.HSVToColor(hsv);
        } catch (Exception e) { return 0xFF333333; }
    }

    void update(String t, String ar, String al, boolean isPlaying, long pos, long dur, Bitmap bmp, boolean hasArt) {
        title = (t == null || t.isEmpty()) ? "Reproduciendo" : t; artist = ar == null ? "" : ar; album = al == null ? "" : al;
        playing = isPlaying; position = pos; duration = dur;
        if (hasArt) { art = bmp; if (bmp != null) accent = avgColor(bmp); }
        MediaMetadata.Builder md = new MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
            .putString(MediaMetadata.METADATA_KEY_ALBUM, album)
            .putLong(MediaMetadata.METADATA_KEY_DURATION, duration);
        if (art != null) { md.putBitmap(MediaMetadata.METADATA_KEY_ART, art); md.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art); md.putBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON, art); }
        session.setMetadata(md.build());
        long actions = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
            | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_SEEK_TO;
        session.setPlaybackState(new PlaybackState.Builder().setActions(actions)
            .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, position, playing ? 1f : 0f).build());
        ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE)).notify(NOTIF_ID, build());
        PlayerWidget.push(this, title, artist.isEmpty() ? album : artist, playing);
        setWake(playing);
    }

    private void setWake(boolean on) {
        try {
            if (wake == null) {
                PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
                wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, getPackageName() + ":audio");
                wake.setReferenceCounted(false);
            }
            if (on) wake.acquire(6 * 60 * 60 * 1000L);   /* renueva el plazo en cada actualización */
            else if (!on && wake.isHeld()) wake.release();
        } catch (Exception ignored) { }
    }

    @Override public void onDestroy() {
        try { setWake(false); if (session != null) { session.setActive(false); session.release(); } } catch (Exception ignored) { }
        log(this, "Servicio de reproducción detenido");
        instance = null;
        super.onDestroy();
    }
}
