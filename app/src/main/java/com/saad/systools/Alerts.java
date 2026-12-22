package com.saad.systools;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

/** Shows phone notifications. The lock screen shows only a neutral text. */
final class Alerts {
    private static final String CHANNEL = "alerts";

    static boolean allowed(Context c) {
        NotificationManager m = c.getSystemService(NotificationManager.class);
        NotificationChannel ch = m.getNotificationChannel(CHANNEL);
        return m.areNotificationsEnabled() && (ch == null || ch.getImportance() != NotificationManager.IMPORTANCE_NONE);
    }

    static void show(Context c, String title, String body, String key) {
        NotificationManager m = c.getSystemService(NotificationManager.class);
        m.createNotificationChannel(new NotificationChannel(CHANNEL, "Alerts", NotificationManager.IMPORTANCE_HIGH));
        PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification hidden = new Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_fg).setContentTitle("System Tools").setContentText("New message").build();
        m.notify(key, 1, new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_fg)
                .setContentTitle(title).setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(hidden)
                .setContentIntent(open).setAutoCancel(true).build());
    }

    private Alerts() { }
}
