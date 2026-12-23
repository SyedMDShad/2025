package com.shad.photosearch;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

/** Only for "Read everything now": keeps the reading alive when the user leaves the app. */
public class ScanService extends Service {

    static final String STOP = "stop", DEEP = "deep";
    private final Handler main = new Handler(Looper.getMainLooper());
    private PowerManager.WakeLock lock;
    private boolean on;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (STOP.equals(action)) {
            Indexer.stop(Indexer.FULL);
            if (!on) stopSelf();
            return START_NOT_STICKY;
        }
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("scan", "Reading", NotificationManager.IMPORTANCE_LOW));
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, note("Starting"), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1, note("Starting"));
        }
        if (on) return START_NOT_STICKY;
        on = true;
        lock = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "photosearch:scan");
        lock.setReferenceCounted(false);
        lock.acquire(2 * 60 * 60 * 1000L);
        boolean deep = DEEP.equals(action);
        new Thread(() -> {
            if (deep) Db.get(this).deepBengali();
            Indexer.start(this, Indexer.FULL, finished -> main.post(() -> {
                stopForeground(STOP_FOREGROUND_REMOVE);
                stopSelf();
            }));
        }).start();
        main.postDelayed(tick, 1000);
        return START_NOT_STICKY;
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!Indexer.status.isEmpty()) getSystemService(NotificationManager.class).notify(1, note(Indexer.status));
            main.postDelayed(this, 3000);
        }
    };

    private Notification note(String text) {
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, ScanService.class).setAction(STOP),
                PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, "scan").setSmallIcon(android.R.drawable.ic_menu_search)
                .setContentTitle("SYED Gallery").setContentText(text).setContentIntent(open)
                .setOngoing(true).setOnlyAlertOnce(true)
                .addAction(new Notification.Action.Builder(null, "Stop", stop).build()).build();
    }

    @Override public void onDestroy() {
        main.removeCallbacksAndMessages(null);
        Indexer.stop(Indexer.FULL);
        if (lock != null && lock.isHeld()) lock.release();
        super.onDestroy();
    }
}
