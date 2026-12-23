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
    private volatile boolean stopped;
    private int last;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        last = startId;
        if (STOP.equals(action)) {
            stopped = true;
            Indexer.userStop();
            if (!on) stopSelf(startId);
            return START_NOT_STICKY;
        }
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("scan", "Reading", NotificationManager.IMPORTANCE_LOW));
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, note("Starting"), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1, note("Starting"));
        }
        boolean deep = DEEP.equals(action);
        if (on) {
            // The run in progress picks these up by itself.
            if (deep) new Thread(() -> Db.get(this).deepBengali()).start();
            return START_NOT_STICKY;
        }
        on = true;
        stopped = false;
        Indexer.stoppedByUser = false;
        lock = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "photosearch:scan");
        lock.setReferenceCounted(false);
        new Thread(() -> {
            if (deep) Db.get(this).deepBengali();
            if (stopped) {
                main.post(this::end);
                return;
            }
            Indexer.start(this, Indexer.FULL, finished -> {
                if (!Indexer.stoppedByUser) ScanJob.plan(getApplicationContext());
                main.post(this::end);
            });
        }).start();
        main.post(tick);
        return START_NOT_STICKY;
    }

    private void end() {
        if (!on) return;
        on = false;
        main.removeCallbacks(tick);
        if (lock.isHeld()) lock.release();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf(last);
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            // Held only a little longer than one tick, so it can never stay behind.
            lock.acquire(60_000);
            if (!Indexer.status.isEmpty()) getSystemService(NotificationManager.class).notify(1, note(Indexer.status));
            main.postDelayed(this, 3000);
        }
    };

    private Notification note(String text) {
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, HomeActivity.class),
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
        if (on) Indexer.stop(Indexer.FULL);
        if (lock != null && lock.isHeld()) lock.release();
        super.onDestroy();
    }
}
