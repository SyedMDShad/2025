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
        db.upsert(uri.toString(), "scan_test.png", "Pictures/", "image/png", 1, 1);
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

    @Test public void readsBengali() throws Exception {
        try (Reader reader = new Reader(context)) {
            String text = Db.norm(reader.bengali(page("রোগীর নাম পরীক্ষা", "রংপুর মেডিকেল কলেজ")));
            android.util.Log.i("PhotoSearch", "bengali read: " + text);
            assertTrue(text, text.contains(Db.norm("রংপুর")) || text.contains(Db.norm("কলেজ")));
        }
    }
}
