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

    private Db(Context c) {
        super(c, "index.db", null, 1);
        setWriteAheadLoggingEnabled(true);
    }

    @Override public void onCreate(SQLiteDatabase d) {
        // en / bn: 0 = not read yet, 1 = done, 2 = could not be read
        d.execSQL("CREATE TABLE docs(id INTEGER PRIMARY KEY, uri TEXT UNIQUE, name TEXT, folder TEXT, mime TEXT,"
                + " mtime INTEGER, size INTEGER, text TEXT DEFAULT '', btext TEXT DEFAULT '',"
                + " en INTEGER DEFAULT 0, bn INTEGER DEFAULT 0, seen INTEGER DEFAULT 1)");
    }

    @Override public void onUpgrade(SQLiteDatabase d, int a, int b) { }

    private static String clean(String s) {
        if (s == null) return "";
        return Normalizer.normalize(s, Normalizer.Form.NFC)
                .replace("\u200c", "").replace("\u200d", "")
                .replaceAll("\\s+", " ").trim();
    }

    public static String norm(String s) { return clean(s).toLowerCase(Locale.ROOT); }

    public void upsert(String uri, String name, String folder, String mime, long mtime, long size) {
        SQLiteDatabase d = getWritableDatabase();
        try (Cursor c = d.rawQuery("SELECT id, mtime, size FROM docs WHERE uri=?", new String[]{uri})) {
            ContentValues v = new ContentValues();
            v.put("name", name);
            v.put("folder", folder);
            v.put("seen", 1);
            if (c.moveToFirst()) {
                if (c.getLong(1) != mtime || c.getLong(2) != size) {
                    v.put("mtime", mtime);
                    v.put("size", size);
                    v.put("en", 0);
                    v.put("bn", 0);
                    v.put("text", "");
                    v.put("btext", "");
                }
                d.update("docs", v, "id=?", new String[]{c.getString(0)});
            } else {
                v.put("uri", uri);
                v.put("mime", mime);
                v.put("mtime", mtime);
                v.put("size", size);
                d.insert("docs", null, v);
            }
        }
    }

    public void setLatin(long id, String text, boolean ok, boolean needsBengali) {
        ContentValues v = new ContentValues();
        v.put("text", clean(text));
        v.put("en", ok ? 1 : 2);
        if (!needsBengali) v.put("bn", 1);
        getWritableDatabase().update("docs", v, "id=?", new String[]{String.valueOf(id)});
    }

    public void setBengali(long id, String text, boolean ok) {
        ContentValues v = new ContentValues();
        v.put("btext", clean(text));
        v.put("bn", ok ? 1 : 2);
        getWritableDatabase().update("docs", v, "id=?", new String[]{String.valueOf(id)});
    }

    /** Queue Bengali reading for photos where the fast pass saw no text at all. */
    public void deepBengali() {
        getWritableDatabase().execSQL("UPDATE docs SET bn=0 WHERE btext=''");
    }

    public int count(String where) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM docs WHERE " + where, null)) {
            c.moveToFirst();
            return c.getInt(0);
        }
    }

    public List<Doc> pending(String column, int limit) {
        return read("SELECT id,uri,name,folder,mime,mtime,'' FROM docs WHERE " + column
                + "=0 ORDER BY mtime DESC LIMIT " + limit, new String[0]);
    }

    /** Every typed word must appear somewhere in the text, file name or folder. */
    public List<Doc> search(String query) {
        String q = norm(query);
        if (q.isEmpty()) return new ArrayList<>();
        StringBuilder where = new StringBuilder("1");
        List<String> args = new ArrayList<>();
        for (String w : q.split(" ")) {
            where.append(" AND (text || ' ' || btext || ' ' || lower(name) || ' ' || lower(folder)) LIKE ? ESCAPE '\\'");
            args.add("%" + w.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%");
        }
        return read("SELECT id,uri,name,folder,mime,mtime,text || ' ' || btext FROM docs WHERE " + where
                + " ORDER BY mtime DESC LIMIT 600", args.toArray(new String[0]));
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
