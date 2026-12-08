package com.shad.photosearch;

import static org.junit.Assert.assertEquals;

import android.Manifest;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.view.KeyEvent;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.InputStream;
import java.io.OutputStream;

/** The whole app: open it, let it scan the phone, then type a word. */
@RunWith(AndroidJUnit4.class)
public class AppTest {

    private final Instrumentation in = InstrumentationRegistry.getInstrumentation();
    private final Context context = in.getTargetContext();

    private Uri add(Uri collection, String name, String mime) {
        ContentValues v = new ContentValues();
        v.put("_display_name", name);
        v.put("mime_type", mime);
        return context.getContentResolver().insert(collection, v);
    }

    private void shell(String command) throws Exception {
        try (InputStream out = new ParcelFileDescriptor.AutoCloseInputStream(
                in.getUiAutomation().executeShellCommand(command))) {
            while (out.read() >= 0) { }
        }
    }

    @Test public void scansTheDeviceAndFindsPhotoAndPdf() throws Exception {
        UiAutomation ui = in.getUiAutomation();
        ui.grantRuntimePermission(context.getPackageName(), Manifest.permission.READ_MEDIA_IMAGES);
        ui.grantRuntimePermission(context.getPackageName(), Manifest.permission.POST_NOTIFICATIONS);
        shell("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.BLACK);
        p.setTextSize(48);
        Bitmap b = Bitmap.createBitmap(1000, 700, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawColor(Color.WHITE);
        c.drawText("Prescription: Paracetamol", 60, 200, p);
        Uri photo = add(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "e2e_photo.png", "image/png");
        try (OutputStream out = context.getContentResolver().openOutputStream(photo)) {
            b.compress(Bitmap.CompressFormat.PNG, 100, out);
        }

        PdfDocument pdf = new PdfDocument();
        PdfDocument.Page page = pdf.startPage(new PdfDocument.PageInfo.Builder(595, 842, 1).create());
        p.setTextSize(28);
        page.getCanvas().drawText("Report about Cholesterol", 50, 120, p);
        pdf.finishPage(page);
        Uri doc = add(MediaStore.Downloads.EXTERNAL_CONTENT_URI, "e2e_report.pdf", "application/pdf");
        try (OutputStream out = context.getContentResolver().openOutputStream(doc)) {
            pdf.writeTo(out);
        }
        pdf.close();

        Db db = Db.get(context);
        db.getWritableDatabase().delete("docs", null, null);
        context.startActivity(new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));

        long end = SystemClock.elapsedRealtime() + 180_000;
        while (SystemClock.elapsedRealtime() < end
                && (db.search("paracetamol").isEmpty() || db.search("cholesterol").isEmpty()
                || ScanService.running)) {
            SystemClock.sleep(1000);
        }
        assertEquals(1, db.search("paracetamol").size());
        assertEquals(1, db.search("cholesterol").size());
        assertEquals(0, db.count("en=0 OR bn=0"));

        // Type into the search box and keep a picture of the result.
        in.waitForIdleSync();
        shell("input tap 500 200");
        SystemClock.sleep(1000);
        in.sendStringSync("paracetamol");
        in.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        SystemClock.sleep(3000);
        Bitmap shot = ui.takeScreenshot();
        Uri saved = add(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "ui_shot.png", "image/png");
        try (OutputStream out = context.getContentResolver().openOutputStream(saved)) {
            shot.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }
}
