package __PACKAGE__;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.widget.RemoteViews;

/** Widget de pantalla de inicio: título, artista y botones anterior / play-pausa / siguiente. */
public class PlayerWidget extends AppWidgetProvider {

    private static final String PREFS = "reproductor_widget";

    @Override public void onUpdate(Context c, AppWidgetManager mgr, int[] ids) {
        try {
            SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            draw(c, mgr, ids, p.getString("t", "Reproductor"), p.getString("a", "Toca para abrir"), p.getBoolean("p", false));
        } catch (Exception e) { AudioKeepAliveService.log(c, "Error en el widget: " + e); }
    }

    /** Lo llama el servicio cada vez que cambia la canción o el estado. */
    static void push(Context c, String title, String artist, boolean playing) {
        try {
            c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("t", title == null ? "" : title).putString("a", artist == null ? "" : artist).putBoolean("p", playing).apply();
            AppWidgetManager mgr = AppWidgetManager.getInstance(c);
            int[] ids = mgr.getAppWidgetIds(new ComponentName(c, PlayerWidget.class));
            if (ids != null && ids.length > 0) draw(c, mgr, ids, title, artist, playing);
        } catch (Exception ignored) { }
    }

    private static PendingIntent svc(Context c, String suffix, int code) {
        Intent i = new Intent(c, AudioKeepAliveService.class).setAction(c.getPackageName() + suffix);
        int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        return PendingIntent.getService(c, code, i, fl);
    }

    private static void draw(Context c, AppWidgetManager mgr, int[] ids, String title, String artist, boolean playing) {
        RemoteViews v = new RemoteViews(c.getPackageName(), c.getResources().getIdentifier("widget_player", "layout", c.getPackageName()));
        int idT = c.getResources().getIdentifier("wTitle", "id", c.getPackageName());
        int idA = c.getResources().getIdentifier("wArtist", "id", c.getPackageName());
        int idP = c.getResources().getIdentifier("wPrev", "id", c.getPackageName());
        int idPl = c.getResources().getIdentifier("wPlay", "id", c.getPackageName());
        int idN = c.getResources().getIdentifier("wNext", "id", c.getPackageName());
        int idInfo = c.getResources().getIdentifier("wInfo", "id", c.getPackageName());
        v.setTextViewText(idT, title == null || title.isEmpty() ? "Reproductor" : title);
        v.setTextViewText(idA, artist == null ? "" : artist);
        v.setImageViewResource(idPl, playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play);
        v.setOnClickPendingIntent(idP, svc(c, ".PREV", 11));
        v.setOnClickPendingIntent(idPl, svc(c, ".PLAY_PAUSE", 12));
        v.setOnClickPendingIntent(idN, svc(c, ".NEXT", 13));
        Intent open = c.getPackageManager().getLaunchIntentForPackage(c.getPackageName());
        if (open != null) {
            int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
            v.setOnClickPendingIntent(idInfo, PendingIntent.getActivity(c, 10, open, fl));
        }
        mgr.updateAppWidget(ids, v);
    }
}
