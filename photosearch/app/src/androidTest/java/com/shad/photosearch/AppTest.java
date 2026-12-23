package com.shad.photosearch;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.Manifest;
import android.app.Activity;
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
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import java.util.List;
import java.util.ArrayList;
import android.widget.TextView;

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

    private void again() throws Exception {
        java.util.concurrent.CountDownLatch end = new java.util.concurrent.CountDownLatch(1);
        Indexer.start(context, Indexer.OPEN, ok -> end.countDown());
        assertTrue(end.await(60, java.util.concurrent.TimeUnit.SECONDS));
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

        int[] colours = {0xFFE57373, 0xFF64B5F6, 0xFF81C784, 0xFFFFB74D, 0xFFBA68C8, 0xFF4DB6AC, 0xFFF06292};
        for (int i = 0; i < colours.length; i++) {
            Bitmap s = Bitmap.createBitmap(600, 800, Bitmap.Config.ARGB_8888);
            s.eraseColor(colours[i]);
            Uri u = add(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "sample" + i + ".jpg", "image/jpeg");
            try (OutputStream out = context.getContentResolver().openOutputStream(u)) {
                s.compress(Bitmap.CompressFormat.JPEG, 90, out);
            }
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

        Uri movie = add(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "e2e_clip.mp4", "video/mp4");
        try (InputStream from = in.getContext().getAssets().open("clip.mp4");
             OutputStream out = context.getContentResolver().openOutputStream(movie)) {
            byte[] chunk = new byte[8192];
            for (int n; (n = from.read(chunk)) > 0; ) out.write(chunk, 0, n);
        }
        Db db = Db.get(context);
        db.getWritableDatabase().delete("docs", null, null);
        ui.grantRuntimePermission(context.getPackageName(), Manifest.permission.READ_MEDIA_VIDEO);
        Instrumentation.ActivityMonitor monitor = in.addMonitor(MainActivity.class.getName(), null, false);
        context.startActivity(new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Activity screen = in.waitForMonitorWithTimeout(monitor, 10_000);
        assertNotNull(screen);

        long end = SystemClock.elapsedRealtime() + 180_000;
        while (SystemClock.elapsedRealtime() < end
                && (db.search("paracetamol").isEmpty() || db.search("cholesterol").isEmpty()
                || Indexer.running)) {
            SystemClock.sleep(1000);
        }
        assertEquals(1, db.search("paracetamol").size());
        assertEquals(1, db.search("cholesterol").size());
        assertEquals(0, db.count("en=0 OR bn=0"));

        // Opening again reads nothing; one new photo means one reading.
        int readsBefore = Indexer.reads;
        again();
        assertEquals("nothing new, nothing read", readsBefore, Indexer.reads);
        Bitmap extra = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888);
        extra.eraseColor(0xFF90A4AE);
        Uri fresh = add(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "fresh.jpg", "image/jpeg");
        try (OutputStream out = context.getContentResolver().openOutputStream(fresh)) {
            extra.compress(Bitmap.CompressFormat.JPEG, 90, out);
        }
        again();
        assertEquals("only the new photo is read", readsBefore + 1, Indexer.reads);

        // Walk through the screens and keep a picture of each.
        Activity main = screen;
        SystemClock.sleep(3000);
        keep("1_library");
        in.runOnMainSync(() -> byText(main.getWindow().getDecorView(), "Select").performClick());
        SystemClock.sleep(1000);
        tap(main, "sample0.jpg");
        tap(main, "sample1.jpg");
        keep("1b_select");
        in.runOnMainSync(() -> byText(main.getWindow().getDecorView(), "Cancel").performClick());
        tap(main, "Albums tab");
        keep("2_albums");
        in.runOnMainSync(() -> ((View) byText(main.getWindow().getDecorView(), "Recents").getParent()).performClick());
        SystemClock.sleep(2000);
        keep("2b_album");
        tap(main, "Search tab");
        in.runOnMainSync(() -> find(main.getWindow().getDecorView(), EditText.class).setText("paracetamol"));
        SystemClock.sleep(2000);
        keep("3_search");

        Media.viewing = Media.load(context.getContentResolver(), false);
        int index = 0;
        for (int i = 0; i < Media.viewing.size(); i++) {
            if (Media.viewing.get(i).name.startsWith("e2e_photo")) index = i;
        }
        Media target = Media.viewing.get(index);
        int clip = -1;
        for (int i = 0; i < Media.viewing.size(); i++) if (Media.viewing.get(i).video) clip = i;
        assertTrue("no video in library", clip >= 0);
        Instrumentation.ActivityMonitor viewer = in.addMonitor(ViewerActivity.class.getName(), null, false);
        context.startActivity(new Intent(context, ViewerActivity.class).putExtra("index", index)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Activity v = in.waitForMonitorWithTimeout(viewer, 10_000);
        assertNotNull(v);
        SystemClock.sleep(3000);
        keep("4_viewer");
        tap(v, "Info");
        keep("5_info");
        in.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        SystemClock.sleep(1000);
        final int video = clip;
        in.runOnMainSync(() -> find(v.getWindow().getDecorView(), androidx.viewpager2.widget.ViewPager2.class)
                .setCurrentItem(video, false));
        SystemClock.sleep(2000);
        tap(v, "Play video");
        keep("5b_video");
        boolean[] running = {false};
        in.runOnMainSync(() -> {
            android.widget.VideoView player = find(v.getWindow().getDecorView(), android.widget.VideoView.class);
            running[0] = player != null && player.getCurrentPosition() > 0;
        });
        assertTrue("video did not play", running[0]);
        in.runOnMainSync(v::finish);

        Instrumentation.ActivityMonitor editor = in.addMonitor(EditorActivity.class.getName(), null, false);
        context.startActivity(new Intent(context, EditorActivity.class).setData(target.uri)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Activity e = in.waitForMonitorWithTimeout(editor, 10_000);
        assertNotNull(e);
        SystemClock.sleep(3000);
        keep("6_editor");
        int before = Media.load(context.getContentResolver(), false).size();
        for (String step : new String[]{"Filters", "Mono", "Crop", "Square", "Rotate", "Square"}) {
            in.runOnMainSync(() -> byText(e.getWindow().getDecorView(), step).performClick());
            SystemClock.sleep(700);
        }
        keep("6b_crop");
        in.runOnMainSync(() -> byText(e.getWindow().getDecorView(), "Save copy").performClick());
        SystemClock.sleep(4000);
        assertTrue(Media.load(context.getContentResolver(), false).size() > before);

        // The new Tools tab and each tool.
        in.runOnMainSync(() -> {
            Intent home = new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
            context.startActivity(home);
        });
        SystemClock.sleep(2000);
        tap(main, "Tools tab");
        SystemClock.sleep(1500);
        keep("8_tools");
        List<Uri> photos = new ArrayList<>();
        for (Media m : Media.load(context.getContentResolver(), false)) if (!m.video && photos.size() < 4) photos.add(m.uri);
        Uri clipUri = Media.viewing.get(clip).uri;

        ToolActivity t = openTool(Tools.ENHANCE);
        in.runOnMainSync(() -> t.photos.picked(new ArrayList<>(photos.subList(0, 1))));
        SystemClock.sleep(5000);
        keep("9_enhance");
        in.runOnMainSync(t::finish);

        ToolActivity col = openTool(Tools.COLLAGE);
        in.runOnMainSync(() -> col.photos.picked(new ArrayList<>(photos)));
        SystemClock.sleep(5000);
        keep("10_collage");
        int beforeCollage = Media.load(context.getContentResolver(), false).size();
        in.runOnMainSync(() -> byText(col.getWindow().getDecorView(), "Save collage").performClick());
        SystemClock.sleep(5000);
        assertTrue("collage not saved", Media.load(context.getContentResolver(), false).size() > beforeCollage);
        in.runOnMainSync(col::finish);

        ToolActivity vid = openTool(Tools.VIDEO);
        List<Uri> two = new ArrayList<>();
        two.add(clipUri);
        two.add(clipUri);
        in.runOnMainSync(() -> vid.media.picked(two));
        SystemClock.sleep(5000);
        keep("11_video_editor");
        int beforeVideo = videos(context);
        in.runOnMainSync(() -> byText(vid.getWindow().getDecorView(), "Save video").performClick());
        long until = SystemClock.elapsedRealtime() + 240_000;
        while (SystemClock.elapsedRealtime() < until && videos(context) <= beforeVideo) SystemClock.sleep(2000);
        keep("11b_video_saved");
        assertTrue("merged video not saved", videos(context) > beforeVideo);
        in.runOnMainSync(vid::finish);

        ToolActivity small = openTool(Tools.COMPRESS);
        in.runOnMainSync(() -> small.media.picked(new ArrayList<>(two.subList(0, 1))));
        SystemClock.sleep(4000);
        keep("12_compress");
        in.runOnMainSync(small::finish);

        ToolActivity au = openTool(Tools.AUDIO);
        in.runOnMainSync(() -> au.media.picked(new ArrayList<>(two.subList(0, 1))));
        SystemClock.sleep(4000);
        keep("13_audio");
        in.runOnMainSync(au::finish);

        ToolActivity sc = openTool(Tools.SCAN);
        SystemClock.sleep(2000);
        keep("14_scan");
        in.runOnMainSync(sc::finish);

        ToolActivity cl = openTool(Tools.CLEAN);
        SystemClock.sleep(8000);
        keep("15_cleaner");
        in.runOnMainSync(cl::finish);

        shell("cmd uimode night yes");
        SystemClock.sleep(4000);
        keep("7_dark");
        shell("cmd uimode night no");
    }

    private ToolActivity openTool(int kind) {
        Instrumentation.ActivityMonitor m = in.addMonitor(ToolActivity.class.getName(), null, false);
        context.startActivity(new Intent(context, ToolActivity.class).putExtra("tool", kind).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Activity got = in.waitForMonitorWithTimeout(m, 10_000);
        assertNotNull(got);
        in.removeMonitor(m);
        SystemClock.sleep(1500);
        return (ToolActivity) got;
    }

    private static int videos(android.content.Context c) {
        try (android.database.Cursor cur = c.getContentResolver().query(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL),
                new String[]{"_id"}, null, null, null)) {
            return cur == null ? 0 : cur.getCount();
        }
    }

    private void tap(Activity a, String description) {
        in.runOnMainSync(() -> byDescription(a.getWindow().getDecorView(), description).performClick());
        SystemClock.sleep(2000);
    }

    private static View byDescription(View v, String d) {
        if (d.contentEquals(String.valueOf(v.getContentDescription()))) return v;
        if (v instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
                View found = byDescription(((ViewGroup) v).getChildAt(i), d);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static View byText(View v, String text) {
        if (v instanceof TextView && text.contentEquals(((TextView) v).getText())) return v;
        if (v instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
                View found = byText(((ViewGroup) v).getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static <T> T find(View v, Class<T> type) {
        if (type.isInstance(v)) return type.cast(v);
        if (v instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
                T found = find(((ViewGroup) v).getChildAt(i), type);
                if (found != null) return found;
            }
        }
        return null;
    }

    /** Screenshots go to Downloads so they stay out of the gallery being tested. */
    private void keep(String name) throws Exception {
        shell("screencap -p /sdcard/Download/shot_" + name + ".png");
    }
}
