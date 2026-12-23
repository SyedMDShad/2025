package com.shad.photosearch;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The search index. One row per photo or file. */
public class Db extends SQLiteOpenHelper {

    public static class Doc {
        public long id, mtime;
        public String uri, name, folder, mime, text;
    }

    private static Db instance;

    public static synchronized Db get(Context c) {
        if (instance == null) instance = new Db(c.getApplicationContext());
        return instance;
    }

    private Db(Context c) { this(c, "index.db"); }

    Db(Context c, String file) {
        super(c, file, null, 3);
        setWriteAheadLoggingEnabled(true);
    }

    @Override public void onCreate(SQLiteDatabase d) {
        // en / bn: 0 = not read yet, 1 = done, 2 = could not be read
        d.execSQL("CREATE TABLE docs(id INTEGER PRIMARY KEY, uri TEXT UNIQUE, name TEXT, folder TEXT, mime TEXT,"
                + " mtime INTEGER, size INTEGER, text TEXT DEFAULT '', btext TEXT DEFAULT '',"
                + " en INTEGER DEFAULT 0, bn INTEGER DEFAULT 0, seen INTEGER DEFAULT 1)");
        extra(d);
        codes(d);
    }

    /** Versions 2 and 3 only add columns: everything read before stays. */
    @Override public void onUpgrade(SQLiteDatabase d, int a, int b) {
        if (a < 2) extra(d);
        if (a < 3) codes(d);
    }

    /** code: 0 = not looked yet, 1 = no QR or barcode in it, 2 = has one. */
    private static void codes(SQLiteDatabase d) {
        d.execSQL("ALTER TABLE docs ADD COLUMN code INTEGER DEFAULT 0");
        d.execSQL("CREATE INDEX IF NOT EXISTS docs_code ON docs(code, mtime)");
    }

    static final String CODES = "code=0 AND gone=0 AND mime LIKE 'image/%'";

    List<Doc> codesLeft(int limit) {
        return read("SELECT id,uri,name,folder,mime,mtime,'' FROM docs WHERE " + CODES + " ORDER BY mtime DESC LIMIT " + limit, new String[0]);
    }

    void code(long id, int v) { getWritableDatabase().execSQL("UPDATE docs SET code=" + v + " WHERE id=" + id); }

    List<String> withCode() {
        List<String> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT uri FROM docs WHERE code=2 AND gone=0", null)) {
            while (c.moveToNext()) out.add(c.getString(0));
        }
        return out;
    }

    private static void extra(SQLiteDatabase d) {
        // tries: readings begun without an end. gone: when the file went away (its text is kept for a while).
        // deep: already queued once by the deep Bengali reading. page: Bengali pages read so far in a PDF.
        for (String c : new String[]{"tries", "gone", "deep", "page"}) {
            d.execSQL("ALTER TABLE docs ADD COLUMN " + c + " INTEGER DEFAULT 0");
        }
        d.execSQL("CREATE INDEX IF NOT EXISTS docs_en ON docs(en, mtime)");
        d.execSQL("CREATE INDEX IF NOT EXISTS docs_bn ON docs(bn, mtime)");
    }

    static final String WAITING = "(en=0 OR bn=0) AND gone=0";
    private static final long KEEP_GONE = 60L * 24 * 3600;

    private static String clean(String s) {
        if (s == null) return "";
        return Normalizer.normalize(s, Normalizer.Form.NFC)
                .replace("\u200c", "").replace("\u200d", "")
                .replaceAll("\\s+", " ").trim();
    }

    public static String norm(String s) { return clean(s).toLowerCase(Locale.ROOT); }

    private static class Row {
        long id, mtime, size, gone;
        int en, bn;
        String name, folder;
        boolean seen;
    }

    Listing listing() { return new Listing(); }

    /** Compares what the phone has now with the index and writes only the differences. */
    class Listing {
        private final java.util.Map<String, Row> known = new java.util.HashMap<>();
        private final java.util.Map<String, Row> same = new java.util.HashMap<>();
        private final List<Runnable> changes = new ArrayList<>();
        private final java.util.Set<Long> sources = new java.util.HashSet<>();

        Listing() {
            try (Cursor c = getReadableDatabase().rawQuery(
                    "SELECT id,uri,name,folder,mtime,size,gone,en,bn FROM docs", null)) {
                while (c.moveToNext()) {
                    Row r = new Row();
                    r.id = c.getLong(0);
                    r.name = c.getString(2);
                    r.folder = c.getString(3);
                    r.mtime = c.getLong(4);
                    r.size = c.getLong(5);
                    r.gone = c.getLong(6);
                    r.en = c.getInt(7);
                    r.bn = c.getInt(8);
                    known.put(c.getString(1), r);
                    if (r.en == 1 && r.size > 0) {
                        same.put(r.size + "|" + r.name, r);
                        same.put(r.size + "|" + r.mtime, r);
                        same.put(r.size + "|" + r.name + "|" + r.mtime, r);
                    }
                }
            }
        }

        /** A row that surely holds the same picture or file. Its text can be used again. */
        private Row twin(String name, String mime, long mtime, long size, Row self) {
            if (size <= 0) return null;
            boolean packed = Reader.isPdf(mime) || (Reader.isImage(mime) && mime.matches("image/(jpe?g|png|webp|hei[cf]|avif|gif)"));
            Row t = same.get(size + "|" + name + "|" + mtime);
            if (t == null && packed) t = same.get(size + "|" + name);
            if (t == null && packed) t = same.get(size + "|" + mtime);
            return t == self ? null : t;
        }

        private void copy(SQLiteDatabase d, long from, long to) {
            d.execSQL("UPDATE docs SET (text,btext,en,bn,deep,page,code) = (SELECT text,btext,en,bn,deep,page,code FROM twins"
                    + " WHERE twins.id=" + from + ") WHERE id=" + to);
        }

        void found(String uri, String name, String folder, String mime, long mtime, long size) {
            Row r = known.get(uri);
            if (r != null) {
                r.seen = true;
                // A touched date alone is not a new picture. Text files can change and keep their size.
                boolean changed = r.size != size || (r.mtime != mtime && !Reader.isImage(mime));
                boolean moved = !name.equals(r.name) || !folder.equals(r.folder) || r.mtime != mtime || r.gone != 0;
                if (!changed && !moved) return;
                ContentValues v = new ContentValues();
                v.put("name", name);
                v.put("folder", folder);
                v.put("mtime", mtime);
                v.put("size", size);
                v.put("gone", 0);
                if (changed) {
                    v.put("en", 0);
                    v.put("bn", 0);
                    v.put("text", "");
                    v.put("btext", "");
                    v.put("tries", 0);
                    v.put("page", 0);
                    v.put("deep", 0);
                    v.put("code", 0);
                }
                // A rebuilt media list can give this address to another picture that was read before.
                Row other = changed ? twin(name, mime, mtime, size, r) : null;
                if (other != null) sources.add(other.id);
                if (changed) v.put("mime", mime);
                changes.add(() -> {
                    SQLiteDatabase d = getWritableDatabase();
                    d.update("docs", v, "id=?", new String[]{String.valueOf(r.id)});
                    if (other != null) copy(d, other.id, r.id);
                });
                return;
            }
            ContentValues v = new ContentValues();
            v.put("uri", uri);
            v.put("name", name);
            v.put("folder", folder);
            v.put("mime", mime);
            v.put("mtime", mtime);
            v.put("size", size);
            // The same picture under a new id (moved, copied, restored, or a rebuilt media list) keeps its text.
            Row twin = twin(name, mime, mtime, size, null);
            if (twin != null) sources.add(twin.id);
            changes.add(() -> {
                SQLiteDatabase d = getWritableDatabase();
                long id = d.insertWithOnConflict("docs", null, v, SQLiteDatabase.CONFLICT_IGNORE);
                if (id > 0 && twin != null) copy(d, twin.id, id);
            });
        }

        /** Far fewer pictures than before means the list was not whole, not that they were all deleted. */
        boolean looksCut() {
            int before = 0, now = 0;
            for (Row r : known.values()) {
                if (r.gone == 0) before++;
                if (r.gone == 0 && r.seen) now++;
            }
            return before > 40 && now < before / 2;
        }

        void save(boolean complete) {
            SQLiteDatabase d = getWritableDatabase();
            d.beginTransaction();
            try {
                // Texts to be used again are set aside first, so no change can wipe one before it is copied.
                if (!sources.isEmpty()) {
                    d.execSQL("DROP TABLE IF EXISTS temp.twins");
                    d.execSQL("CREATE TEMP TABLE twins AS SELECT id,text,btext,en,bn,deep,page,code FROM docs WHERE 0");
                    for (long id : sources) {
                        d.execSQL("INSERT INTO twins SELECT id,text,btext,en,bn,deep,page,code FROM docs WHERE id=" + id);
                    }
                    d.execSQL("CREATE INDEX temp.twins_id ON twins(id)");
                }
                for (Runnable r : changes) r.run();
                if (!sources.isEmpty()) d.execSQL("DROP TABLE temp.twins");
                if (complete) {
                    // Not on the phone now: hidden from search, forgotten only after two months.
                    long now = System.currentTimeMillis() / 1000;
                    for (Row r : known.values()) {
                        if (!r.seen && r.gone == 0) d.execSQL("UPDATE docs SET gone=" + now + " WHERE id=" + r.id);
                    }
                    d.execSQL("DELETE FROM docs WHERE gone>0 AND gone<" + (now - KEEP_GONE));
                }
                d.setTransactionSuccessful();
            } finally {
                d.endTransaction();
            }
        }
    }

    void notTried(long id) { getWritableDatabase().execSQL("UPDATE docs SET tries=0 WHERE id=" + id); }

    /** The rest of a document cannot be read; the pages read so far stay. */
    void endBengali(long id) { getWritableDatabase().execSQL("UPDATE docs SET bn=2, tries=0 WHERE id=" + id); }

    void trying(long id) { getWritableDatabase().execSQL("UPDATE docs SET tries=tries+1 WHERE id=" + id); }

    /** An item that was begun four times and never ended is left out, so it cannot start over forever. */
    void giveUpOnBroken() {
        SQLiteDatabase d = getWritableDatabase();
        d.execSQL("UPDATE docs SET en=2, bn=2 WHERE en=0 AND tries>=4");
        d.execSQL("UPDATE docs SET bn=2 WHERE bn=0 AND tries>=4");
    }

    int page(long id) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT page FROM docs WHERE id=" + id, null)) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    void addBengaliPage(long id, String text, int next) {
        getWritableDatabase().execSQL("UPDATE docs SET btext=btext || ' ' || ?, page=?, tries=0 WHERE id=?",
                new Object[]{clean(text), next, id});
    }

    void doneBengali(long id) { getWritableDatabase().execSQL("UPDATE docs SET bn=1, tries=0 WHERE id=" + id); }

    public void setLatin(long id, String text, boolean ok, boolean needsBengali) {
        ContentValues v = new ContentValues();
        v.put("text", clean(text));
        v.put("en", ok ? 1 : 2);
        v.put("tries", 0);
        if (!needsBengali) v.put("bn", 1);
        getWritableDatabase().update("docs", v, "id=?", new String[]{String.valueOf(id)});
    }

    public void setBengali(long id, String text, boolean ok) {
        ContentValues v = new ContentValues();
        v.put("btext", clean(text));
        v.put("bn", ok ? 1 : 2);
        v.put("tries", 0);
        getWritableDatabase().update("docs", v, "id=?", new String[]{String.valueOf(id)});
    }

    /** Queue Bengali reading for photos where the fast pass saw no text at all. Each photo only once, ever. */
    public void deepBengali() {
        getWritableDatabase().execSQL("UPDATE docs SET bn=0, deep=1, tries=0 WHERE btext='' AND text='' AND deep=0 AND en=1"
                + " AND gone=0 AND mime LIKE 'image/%'");
    }

    public int count(String where) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM docs WHERE " + where, null)) {
            c.moveToFirst();
            return c.getInt(0);
        }
    }

    public List<Doc> pending(String column, int limit) {
        return read("SELECT id,uri,name,folder,mime,mtime,'' FROM docs WHERE " + column
                + "=0 AND gone=0 ORDER BY tries, mtime DESC LIMIT " + limit, new String[0]);
    }

    /** Every typed word must appear somewhere in the text, file name or folder. */
    public List<Doc> search(String query) {
        String q = norm(query);
        if (q.isEmpty()) return new ArrayList<>();
        StringBuilder where = new StringBuilder("gone=0");
        List<String> args = new ArrayList<>();
        for (String w : q.split(" ")) {
            where.append(" AND (text || ' ' || btext || ' ' || lower(name) || ' ' || lower(folder)) LIKE ? ESCAPE '\\'");
            args.add("%" + w.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%");
        }
        return read("SELECT id,uri,name,folder,mime,mtime,text || ' ' || btext FROM docs WHERE " + where
                + " ORDER BY mtime DESC LIMIT 600", args.toArray(new String[0]));
    }

    interface Words { void on(String uri, String text); }

    /** The words of every picture that has some. */
    void words(Words w) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT uri, text || ' ' || btext FROM docs WHERE gone=0 AND mime LIKE 'image/%'"
                + " AND length(text) + length(btext) > 20", null)) {
            while (c.moveToNext()) w.on(c.getString(0), c.getString(1));
        }
    }

    public String textOf(String uri) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT text, btext FROM docs WHERE uri=?", new String[]{uri})) {
            if (!c.moveToFirst()) return "";
            // The Bengali reader makes noise on English pages, so show it only when it found Bengali letters.
            String bengali = c.getString(1).matches("(?s).*[\\u0985-\\u09b9]{2}.*") ? c.getString(1) : "";
            return (c.getString(0) + "\n" + bengali).trim();
        }
    }

    private List<Doc> read(String sql, String[] args) {
        List<Doc> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(sql, args)) {
            while (c.moveToNext()) {
                Doc x = new Doc();
                x.id = c.getLong(0);
                x.uri = c.getString(1);
                x.name = c.getString(2);
                x.folder = c.getString(3);
                x.mime = c.getString(4);
                x.mtime = c.getLong(5);
                x.text = c.getString(6);
                out.add(x);
            }
        }
        return out;
    }
}
