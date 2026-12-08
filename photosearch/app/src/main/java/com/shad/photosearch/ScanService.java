package com.shad.photosearch;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ContentUris;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.IBinder;
import android.os.PowerManager;
import android.provider.MediaStore;
import android.util.Log;

import java.util.List;

/** Reads every photo and file once; later runs only read what is new or changed. */
public class ScanService extends Service {

    public static final String STOP = "stop", DEEP = "deep";
    public static volatile boolean running;
    public static volatile String status = "";
    private volatile boolean cancel;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (STOP.equals(action)) {
            cancel = true;
            if (!running) stopSelf();
            return START_NOT_STICKY;
        }
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("scan", "Scanning", NotificationManager.IMPORTANCE_LOW));
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, note("Starting"), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1, note("Starting"));
        }
        if (DEEP.equals(action)) Db.get(this).deepBengali();
        if (!running) {
            running = true;
            cancel = false;
            new Thread(this::scan, "scan").start();
        }
        return START_NOT_STICKY;
    }

    private Notification note(String text) {
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, ScanService.class).setAction(STOP),
                PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, "scan").setSmallIcon(android.R.drawable.ic_menu_search)
                .setContentTitle("Syed Photo Search").setContentText(text).setContentIntent(open)
                .setOngoing(true).setOnlyAlertOnce(true)
                .addAction(new Notification.Action.Builder(null, "Pause", stop).build()).build();
    }

    private void report(String text) {
        status = text;
        getSystemService(NotificationManager.class).notify(1, note(text));
    }

    private void scan() {
        PowerManager.WakeLock lock = getSystemService(PowerManager.class)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "photosearch:scan");
        lock.acquire(12 * 60 * 60 * 1000L);
        Db db = Db.get(this);
        try (Reader reader = new Reader(this)) {
            report("Looking for photos and files");
            listAll(db);
            // Fast pass first so English words and numbers become searchable early.
            pass(db, reader, false);
            pass(db, reader, true);
            status = cancel ? "Paused" : "";
        } catch (Throwable t) {
            Log.e("PhotoSearch", "scan failed", t);
            status = "Scan stopped: " + t.getMessage();
        } finally {
            if (lock.isHeld()) lock.release();
            running = false;
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
        }
    }

    private void pass(Db db, Reader reader, boolean bn) {
        String column = bn ? "bn" : "en";
        int total = db.count(column + "=0"), done = 0;
        while (!cancel) {
            List<Db.Doc> batch = db.pending(column, 50);
            if (batch.isEmpty()) return;
            for (Db.Doc d : batch) {
                if (cancel) return;
                report((bn ? "Reading Bengali " : "Reading English ") + (++done) + " / " + total);
                Uri uri = Uri.parse(d.uri);
                try {
                    if (bn) {
                        db.setBengali(d.id, reader.bengali(uri, d.mime), true);
                    } else {
                        String text = reader.latin(uri, d.mime);
                        // A Bengali page still produces some marks in the fast pass; a plain photo gives nothing.
                        boolean needs = Reader.isPdf(d.mime) || (Reader.isImage(d.mime) && !text.trim().isEmpty());
                        db.setLatin(d.id, text, true, needs);
                    }
                } catch (Throwable t) {
                    Log.w("PhotoSearch", "cannot read " + d.name, t);
                    if (bn) db.setBengali(d.id, "", false);
                    else db.setLatin(d.id, "", false, false);
                }
            }
        }
    }

    private void listAll(Db db) {
        db.getWritableDatabase().execSQL("UPDATE docs SET seen=0");
        boolean ok = list(db, MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL), null);
        if (Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager()) {
            ok &= list(db, MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL),
                    "mime_type IN ('application/pdf','text/plain','text/csv',"
                            + "'application/vnd.openxmlformats-officedocument.wordprocessingml.document')");
        }
        // Forget deleted files, but only when listing worked.
        if (ok) db.getWritableDatabase().execSQL("DELETE FROM docs WHERE seen=0");
    }

    private boolean list(Db db, Uri base, String where) {
        String[] columns = {"_id", "_display_name", "relative_path", "mime_type", "date_modified", "_size"};
        try (Cursor c = getContentResolver().query(base, columns, where, null, null)) {
            if (c == null) return false;
            db.getWritableDatabase().beginTransaction();
            try {
                while (c.moveToNext()) {
                    db.upsert(ContentUris.withAppendedId(base, c.getLong(0)).toString(),
                            c.getString(1) == null ? "" : c.getString(1),
                            c.getString(2) == null ? "" : c.getString(2),
                            c.getString(3), c.getLong(4), c.getLong(5));
                }
                db.getWritableDatabase().setTransactionSuccessful();
            } finally {
                db.getWritableDatabase().endTransaction();
            }
            return true;
        }
    }
}
