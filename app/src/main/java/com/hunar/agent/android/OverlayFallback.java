package com.hunar.agent.android;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

/**
 * If the OEM refuses the accessibility overlay (or we are behind the keyguard), the loop still has
 * to finish. Same two actions, carried by a persistent notification that opens Hunar with the
 * staged guard waiting.
 */
public final class OverlayFallback {
    private static final String CHANNEL = "hunar_overlay";
    private static final int ID = 4101;

    private OverlayFallback() {}

    public static void post(Context ctx, String title, String text) {
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            // Android 13 and up: without the runtime grant the notify call throws. The overlay is the
            // primary path, so a missing permission costs the fallback, not the run.
            if (android.os.Build.VERSION.SDK_INT >= 33
                    && ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                android.util.Log.i("HunarFallback", "notification permission not granted, overlay only");
                return;
            }
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                NotificationChannel ch = new NotificationChannel(CHANNEL, "Hunar overlay", NotificationManager.IMPORTANCE_LOW);
                ch.setShowBadge(false);
                nm.createNotificationChannel(ch);
            }
            Intent open = new Intent(ctx, MainActivity.class);
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            open.putExtra("approve_pending", true);
            PendingIntent pi = PendingIntent.getActivity(ctx, 0, open,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder b = new Notification.Builder(ctx, CHANNEL)
                    .setSmallIcon(android.R.drawable.stat_notify_sync)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setStyle(new Notification.BigTextStyle().bigText(text))
                    .setOngoing(true)
                    .setContentIntent(pi)
                    .addAction(new Notification.Action.Builder(null, "Open Hunar", pi).build());
            nm.notify(ID, b.build());
        } catch (RuntimeException e) {
            android.util.Log.w("HunarFallback", "notification failed: " + e.getMessage());
        }
    }

    public static void clear(Context ctx) {
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(ID);
        } catch (RuntimeException ignored) {
            // nothing to clear
        }
    }
}
