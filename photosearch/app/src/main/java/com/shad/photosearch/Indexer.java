package com.shad.photosearch;

import android.content.ContentUris;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Environment;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.util.Log;

import java.util.List;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Reads each photo and file once. Later runs touch only what is new or changed.
 * OPEN: while the app is on screen, new items only, with the slow Bengali reading left for charging.
 * CHARGE: from a system job while the phone is on the charger, everything that is left.
 * FULL: the user asked for everything now.
 */
final class Indexer {

    static final int OPEN = 0, CHARGE = 1, FULL = 2;
    /** On battery, Bengali is read only when this few items wait for it. */
    static final int SMALL = 12;
    /** On battery, codes are looked for only when this few pictures wait. */
    static final int FEW = 60;

    static volatile boolean running;
    static volatile String status = "";
    /** Counts pictures and files really read since the app started. Used by the tests. */
    static volatile int reads;

    private static final ExecutorService line = Executors.newSingleThreadExecutor();
    private static volatile Run current;
    /** The user pressed stop: the charger does not start it again until the app is opened next time. */
    static volatile boolean stoppedByUser;
    /** "Look now" on the People page: the next full run looks for faces and leaves the reading for later. */
    static volatile boolean facesFirst;

    /** On battery, this many new pictures are read each time the app opens; the rest waits for the charger. */
    static final int LITTLE = 40;

    interface Done { void call(boolean finished); }

    private Indexer() { }

    private static final class Run {
        final int mode;
        volatile boolean cancel, relist;
        /** pictures read in this run */
        int read;

        Run(int mode) { this.mode = mode; }
    }

    static synchronized void start(Context c, int mode, Done done) {
        Run now = current;
        if (now != null && !now.cancel) {
            if (now.mode >= mode) {
                // A stronger run is already at it; it only has to look for new photos too.
                now.relist = true;
                if (done != null && mode != OPEN) done.call(false);
                return;
            }
            now.cancel = true;
        }
        Run run = new Run(mode);
        current = run;
        Context app = c.getApplicationContext();
        line.execute(() -> {
            boolean finished = false;
            if (!run.cancel) {
                running = true;
                try {
                    Backup.back(app);
                    finished = work(app, run);
                } catch (Throwable t) {
                    Log.e("PhotoSearch", "reading failed", t);
                } finally {
                    status = "";
                    Backup.after(app);
                    running = false;
                }
            }
            synchronized (Indexer.class) {
                if (current == run) current = null;
            }
            if (done != null) done.call(finished);
        });
    }

    static void userStop() {
        stoppedByUser = true;
        stop(FULL);
    }

    static boolean allowed(Context c) {
        String p = android.os.Build.VERSION.SDK_INT >= 33 ? android.Manifest.permission.READ_MEDIA_IMAGES
                : android.Manifest.permission.READ_EXTERNAL_STORAGE;
        return Environment.isExternalStorageManager()
                || c.checkSelfPermission(p) == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    /** Stops runs up to this strength; a stronger one keeps going. */
    static synchronized void stop(int mode) {
        Run now = current;
        if (now != null && now.mode <= mode) now.cancel = true;
    }

    // ------------------------------------------------------------------ one run

    private static boolean work(Context c, Run run) {
        // Without permission every item would look broken. Leave the index alone.
        if (!allowed(c)) return true;
        Db db = Db.get(c);
        listIfChanged(c, db);
        db.giveUpOnBroken();
        if (run.mode == FULL && facesFirst) {
            facesFirst = false;
            return faces(c, run);
        }
        boolean text = db.count(Db.WAITING) > 0;
        int codes = db.count(Db.CODES);
        // The first look through a big gallery waits for the charger; a few new pictures are quick.
        boolean look = codes > 0 && (run.mode != OPEN || codes <= FEW);
        if (text || look) {
            try (Reader reader = new Reader(c)) {
                if (text && !words(c, db, reader, run)) return false;
                if (look && !codes(c, db, reader, run)) return false;
            }
        }
        // Looking for faces can take hours, so the words are put away safely before it.
        if (text || look) Backup.after(c);
        // Faces only on the charger, or when the owner asked for everything.
        return run.mode == OPEN || faces(c, run);
    }

    private static boolean faces(Context c, Run run) {
        return People.look(c, new People.Go() {
            @Override public boolean on() { return mayGoOn(c, run); }
            @Override public boolean still() { return run.mode == CHARGE && dark(c, run); }
            @Override public void say(String t) { status = t; }
        });
    }

    private static boolean codes(Context c, Db db, Reader reader, Run run) {
        int total = db.count(Db.CODES), done = 0;
        while (true) {
            List<Db.Doc> batch = db.codesLeft(50);
            if (batch.isEmpty()) return true;
            for (Db.Doc d : batch) {
                if (!mayGoOn(c, run)) return false;
                status = "Looking for codes " + (++done) + " of " + total;
                // Written first, so a picture that brings the app down is not tried again.
                db.code(d.id, 1);
                try {
                    if (reader.hasCode(Uri.parse(d.uri))) db.code(d.id, 2);
                } catch (Throwable t) {
                    if (!allowed(c)) {
                        db.code(d.id, 0);
                        return true;
                    }
                    Log.w("PhotoSearch", "no look at item " + d.id, t);
                }
            }
        }
    }

    private static boolean words(Context c, Db db, Reader reader, Run run) {
        {
            // Fast pass first so English words and numbers become searchable early.
            if (!pass(c, db, reader, run, false)) return false;
            int slow = db.count(Db.WAITING);
            if (slow == 0 || (run.mode == OPEN && slow > SMALL)) return true;
            try {
                reader.prepareBengali();
            } catch (Exception e) {
                Log.w("PhotoSearch", "Bengali reader did not start", e);
                return true;
            }
            return pass(c, db, reader, run, true);
        }
    }

    private static boolean pass(Context c, Db db, Reader reader, Run run, boolean bn) {
        String column = bn ? "bn" : "en";
        int total = db.count(column + "=0 AND gone=0"), done = 0;
        while (true) {
            Backup.during(c);
            List<Db.Doc> batch = db.pending(column, 50);
            if (batch.isEmpty()) return true;
            for (Db.Doc d : batch) {
                if (!mayGoOn(c, run)) return false;
                if (run.mode == OPEN && ++run.read > LITTLE && !charging(c)) return false;
                if (run.relist) {
                    run.relist = false;
                    listIfChanged(c, db);
                    if (bn && db.count("en=0 AND gone=0") > 0 && !pass(c, db, reader, run, false)) return false;
                    break;
                }
                status = (bn ? "Reading Bengali " : "Reading ") + (++done) + " of " + total;
                Uri uri = Uri.parse(d.uri);
                // Written before the reading: if this item brings the app down, it is not tried forever.
                db.trying(d.id);
                reads++;
                try {
                    if (!bn) {
                        String text = reader.latin(uri, d.mime);
                        // A Bengali page still leaves some marks in the fast pass; a plain photo gives nothing.
                        boolean needs = Reader.isPdf(d.mime) || (Reader.isImage(d.mime) && !text.trim().isEmpty());
                        db.setLatin(d.id, text, true, needs);
                    } else if (Reader.isPdf(d.mime)) {
                        // Page by page, so an interrupted document goes on where it stopped.
                        boolean all = reader.bengaliPages(uri, db.page(d.id), (page, text) -> {
                            db.addBengaliPage(d.id, text, page + 1);
                            return mayGoOn(c, run);
                        });
                        if (!all) return false;
                        db.doneBengali(d.id);
                    } else {
                        db.setBengali(d.id, reader.bengali(uri, d.mime), true);
                    }
                } catch (Throwable t) {
                    if (!allowed(c)) {
                        // The permission went away in the middle: not the picture's fault.
                        db.notTried(d.id);
                        return true;
                    }
                    Log.w("PhotoSearch", "cannot read item " + d.id, t);
                    if (bn && Reader.isPdf(d.mime)) db.endBengali(d.id);
                    else if (bn) db.setBengali(d.id, "", false);
                    else db.setLatin(d.id, "", false, false);
                }
            }
        }
    }

    /** Only the tests set it: a full run goes on without a window. */
    static volatile boolean anywhere;

    private static boolean charging(Context c) {
        return c.getSystemService(BatteryManager.class).isCharging();
    }

    /** False when the run must stop. Waits while the phone is warm. */
    private static boolean mayGoOn(Context c, Run run) {
        PowerManager power = c.getSystemService(PowerManager.class);
        while (!run.cancel) {
            boolean plugged = charging(c);
            if (run.mode == CHARGE && !plugged) return false;
            // "Now" on battery means: as long as the owner looks at it. After that the charger does it.
            if (run.mode == FULL && !plugged && !App.Companion.getVisible() && !anywhere) return false;
            // The charger's run is for the time the phone lies still: it does not warm a phone in the hand or slow its charging.
            if (run.mode == CHARGE && !App.Companion.getVisible() && power.isInteractive()) {
                status = "Waits until the screen is off";
                for (int i = 0; i < 40 && !run.cancel; i++) SystemClock.sleep(500);
                continue;
            }
            if (power.getCurrentThermalStatus() < PowerManager.THERMAL_STATUS_LIGHT) return true;
            if (run.mode == OPEN) return false;
            status = "Resting, the phone is warm";
            for (int i = 0; i < 40 && !run.cancel; i++) SystemClock.sleep(500);
        }
        return false;
    }

    /** Waits until the screen is off, also when the app itself is on it. False when the run must stop. */
    private static boolean dark(Context c, Run run) {
        PowerManager power = c.getSystemService(PowerManager.class);
        while (mayGoOn(c, run)) {
            if (!power.isInteractive()) return true;
            status = "";
            for (int i = 0; i < 40 && !run.cancel; i++) SystemClock.sleep(500);
        }
        return false;
    }

    // ------------------------------------------------------------------ listing

    /** Android counts every media change. The same count means there is nothing to look for. */
    private static String stamp(Context c) {
        StringBuilder s = new StringBuilder("3|").append(Environment.isExternalStorageManager())
                .append('|').append(c.checkSelfPermission(android.Manifest.permission.READ_MEDIA_IMAGES));
        for (String v : new TreeSet<>(MediaStore.getExternalVolumeNames(c))) {
            s.append('|').append(v).append(':').append(MediaStore.getVersion(c, v))
                    .append(':').append(MediaStore.getGeneration(c, v));
        }
        return s.toString();
    }

    static void listIfChanged(Context c, Db db) {
        SharedPreferences p = c.getSharedPreferences("index", Context.MODE_PRIVATE);
        String now;
        try { now = stamp(c); } catch (Exception e) { now = ""; }
        if (!now.isEmpty() && now.equals(p.getString("stamp", ""))) return;
        Db.Listing l = db.listing();
        boolean ok = list(c, l, MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL), null);
        boolean files = Environment.isExternalStorageManager();
        if (files) {
            ok &= list(c, l, MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL),
                    "mime_type IN ('application/pdf','text/plain','text/csv',"
                            + "'application/vnd.openxmlformats-officedocument.wordprocessingml.document')");
        }
        // Without all files access Android may show only some pictures.
        if (!files && l.looksCut()) ok = false;
        l.save(ok);
        if (ok) p.edit().putString("stamp", now).apply();
    }

    private static boolean list(Context c, Db.Listing l, Uri base, String where) {
        String[] columns = {"_id", "_display_name", "relative_path", "mime_type", "date_modified", "_size"};
        try (Cursor q = c.getContentResolver().query(base, columns, where, null, null)) {
            if (q == null) return false;
            while (q.moveToNext()) {
                l.found(ContentUris.withAppendedId(base, q.getLong(0)).toString(),
                        q.getString(1) == null ? "" : q.getString(1),
                        q.getString(2) == null ? "" : q.getString(2),
                        q.getString(3), q.getLong(4), q.getLong(5));
            }
            return true;
        } catch (Exception e) {
            Log.w("PhotoSearch", "listing failed", e);
            return false;
        }
    }
}
