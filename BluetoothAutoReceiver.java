package __PACKAGE__;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

/**
 * Cuando se conecta un dispositivo de audio Bluetooth (audífonos, bocina, carro) y la opción está activada,
 * pide a la app que reproduzca. Si la app no está abierta, Android no permite abrirla sola:
 * en ese caso muestra una notificación "Toca para reproducir".
 */
public class BluetoothAutoReceiver extends BroadcastReceiver {

    @Override public void onReceive(final Context c, Intent i) {
        try {
            if (i == null || !BluetoothDevice.ACTION_ACL_CONNECTED.equals(i.getAction())) return;
            if (!c.getSharedPreferences("reproductor_prefs", Context.MODE_PRIVATE).getBoolean("btAuto", false)) return;
            boolean isAudio = true;
            try {
                BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                if (d != null && d.getBluetoothClass() != null) {
                    int major = d.getBluetoothClass().getMajorDeviceClass();
                    isAudio = (major == BluetoothClass.Device.Major.AUDIO_VIDEO);
                }
            } catch (SecurityException se) { isAudio = true; }
            if (!isAudio) return;
            AudioKeepAliveService.log(c, "Bluetooth de audio conectado");
            final PendingResult pr = goAsync();
            final Context app = c.getApplicationContext();
            new Handler(Looper.getMainLooper()).postDelayed(new Runnable() { public void run() {
                try {
                    AudioKeepAliveService.Callback cb = AudioKeepAliveService.callback;
                    if (cb != null) { cb.onAction("autoplay", 0); AudioKeepAliveService.log(app, "Se pidió reproducir (app abierta)"); }
                    else { askToPlay(app); }
                } catch (Exception e) { AudioKeepAliveService.log(app, "Error al reproducir por Bluetooth: " + e); }
                finally { pr.finish(); }
            }}, 3000);
        } catch (Exception e) { AudioKeepAliveService.log(c, "Error en receptor Bluetooth: " + e); }
    }

    @SuppressWarnings("deprecation")
    private void askToPlay(Context c) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(new NotificationChannel("reproductor_bt", "Bluetooth", NotificationManager.IMPORTANCE_HIGH));
            Intent open = c.getPackageManager().getLaunchIntentForPackage(c.getPackageName());
            if (open == null) return;
            open.putExtra("autoplay", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, "reproductor_bt") : new Notification.Builder(c);
            b.setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("Bluetooth conectado")
             .setContentText("Toca para reproducir tu música").setAutoCancel(true)
             .setContentIntent(PendingIntent.getActivity(c, 7, open, fl));
            nm.notify(4712, b.build());
            AudioKeepAliveService.log(c, "App cerrada: se mostró 'Toca para reproducir'");
        } catch (Exception e) { AudioKeepAliveService.log(c, "No se pudo avisar: " + e); }
    }
}
