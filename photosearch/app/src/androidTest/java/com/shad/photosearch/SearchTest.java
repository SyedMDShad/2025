package com.shad.photosearch;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.net.Uri;
import android.provider.MediaStore;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.OutputStream;

@RunWith(AndroidJUnit4.class)
public class SearchTest {

    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();

    private static Bitmap page(String... lines) {
        Bitmap b = Bitmap.createBitmap(1200, 800, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawColor(Color.WHITE);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.BLACK);
        p.setTextSize(64);
        int y = 150;
        for (String line : lines) {
            c.drawText(line, 60, y, p);
            y += 140;
        }
        return b;
    }

    @Test public void readsAndFindsWordsInAGalleryPhoto() throws Exception {
        ContentValues v = new ContentValues();
        v.put(MediaStore.Images.Media.DISPLAY_NAME, "scan_test.png");
        v.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
        Uri uri = context.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
        try (OutputStream out = context.getContentResolver().openOutputStream(uri)) {
            page("Sample Diagnostic Centre", "Patient: TEST PERSON", "Hemoglobin 12.5 gm/dl")
                    .compress(Bitmap.CompressFormat.PNG, 100, out);
        }
        Db db = Db.get(context);
        db.getWritableDatabase().delete("docs", null, null);
        list(db, new Object[]{uri.toString(), "scan_test.png", 1L, 1L});
        try (Reader reader = new Reader(context)) {
            long id = db.pending("en", 1).get(0).id;
            db.setLatin(id, reader.latin(uri, "image/png"), true, true);
        }
        assertEquals(1, db.search("hemoglobin").size());
        assertEquals(1, db.search("DIAGNOSTIC person").size());
        assertEquals(0, db.search("cholesterol").size());
        assertEquals(0, db.search("100%").size());
        context.getContentResolver().delete(uri, null, null);
    }

    private static void list(Db db, Object[]... items) {
        Db.Listing l = db.listing();
        for (Object[] i : items) l.found((String) i[0], (String) i[1], "Pictures/", "image/png", (Long) i[2], (Long) i[3]);
        l.save(true);
    }

    private static final String WAIT = "en=0 AND gone=0";

    /** Nothing that was read once is ever queued again, whatever the phone does to it. */
    @Test public void oldPhotosAreNeverQueuedAgain() {
        context.deleteDatabase("t1.db");
        Db db = new Db(context, "t1.db");
        Object[] a = {"content://m/1", "a.jpg", 100L, 5000L}, b = {"content://m/2", "b.jpg", 200L, 6000L};
        list(db, a, b);
        assertEquals(2, db.count(WAIT));
        for (Db.Doc d : db.pending("en", 9)) db.setLatin(d.id, "words of " + d.name, true, false);
        assertEquals(0, db.count(Db.WAITING));
        list(db, a, b);
        assertEquals("same list", 0, db.count(Db.WAITING));
        list(db, new Object[]{"content://m/1", "a.jpg", 999L, 5000L}, b);
        assertEquals("only the date was touched", 0, db.count(Db.WAITING));
        list(db, new Object[]{"content://m/71", "a.jpg", 100L, 5000L}, new Object[]{"content://m/72", "b.jpg", 200L, 6000L});
        assertEquals("the media list was rebuilt with new ids", 0, db.count(Db.WAITING));
        assertEquals(1, db.search("words a.jpg").size());
        list(db);
        assertEquals("nothing to find when the photos are away", 0, db.search("words").size());
        list(db, a, b);
        assertEquals("they came back", 0, db.count(Db.WAITING));
        assertEquals(2, db.search("words").size());
        list(db, a, b, new Object[]{"content://m/3", "c.jpg", 300L, 7000L});
        assertEquals("only the new one", 1, db.count(WAIT));
        list(db, a, new Object[]{"content://m/2", "b.jpg", 201L, 6100L}, new Object[]{"content://m/3", "c.jpg", 300L, 7000L});
        assertEquals("the edited one too", 2, db.count(WAIT));
        Object[] x = {"content://m/2", "b.jpg", 201L, 6100L}, y = {"content://m/3", "c.jpg", 300L, 7000L};
        for (Db.Doc d : db.pending("en", 9)) db.setLatin(d.id, d.name.equals("c.jpg") ? "" : "new text", true, false);
        list(db, a, new Object[]{x[0], y[1], y[2], y[3]}, new Object[]{y[0], x[1], x[2], x[3]});
        assertEquals("ids changed places", 0, db.count(Db.WAITING));
        assertEquals("content://m/3", db.search("new text").get(0).uri);
        db.deepBengali();
        assertEquals("only the photo without text", 1, db.count("bn=0 AND en=1"));
        for (Db.Doc d : db.pending("bn", 9)) db.setBengali(d.id, "", true);
        db.deepBengali();
        assertEquals("deep reading takes each photo once", 0, db.count("bn=0 AND en=1"));
        db.close();
    }

    @Test public void aBrokenPhotoIsGivenUp() {
        context.deleteDatabase("t2.db");
        Db db = new Db(context, "t2.db");
        list(db, new Object[]{"content://m/1", "a.jpg", 100L, 5000L});
        long id = db.pending("en", 1).get(0).id;
        for (int i = 0; i < 4; i++) {
            db.giveUpOnBroken();
            assertEquals(1, db.count(Db.WAITING));
            db.trying(id);
        }
        db.giveUpOnBroken();
        assertEquals(0, db.count(Db.WAITING));
        db.close();
    }

    /** The index of version 1.0.8 is kept word for word. */
    @Test public void oldIndexSurvivesTheUpdate() {
        context.deleteDatabase("t3.db");
        android.database.sqlite.SQLiteDatabase d = context.openOrCreateDatabase("t3.db", 0, null);
        d.execSQL("CREATE TABLE docs(id INTEGER PRIMARY KEY, uri TEXT UNIQUE, name TEXT, folder TEXT, mime TEXT,"
                + " mtime INTEGER, size INTEGER, text TEXT DEFAULT '', btext TEXT DEFAULT '',"
                + " en INTEGER DEFAULT 0, bn INTEGER DEFAULT 0, seen INTEGER DEFAULT 1)");
        d.execSQL("INSERT INTO docs(uri,name,folder,mime,mtime,size,text,btext,en,bn) VALUES"
                + "('content://m/1','a.jpg','Pictures/','image/png',100,5000,'old words','',1,1)");
        d.setVersion(1);
        d.close();
        Db db = new Db(context, "t3.db");
        assertEquals(1, db.search("old words").size());
        list(db, new Object[]{"content://m/1", "a.jpg", 100L, 5000L});
        assertEquals(0, db.count(Db.WAITING));
        assertEquals(1, db.search("old words").size());
        db.close();
    }

    @Test public void readsBengali() throws Exception {
        try (Reader reader = new Reader(context)) {
            String text = Db.norm(reader.bengali(page("রোগীর নাম পরীক্ষা", "রংপুর মেডিকেল কলেজ")));
            android.util.Log.i("PhotoSearch", "bengali read: " + text);
            assertTrue(text, text.contains(Db.norm("রংপুর")) || text.contains(Db.norm("কলেজ")));
        }
    }
}
