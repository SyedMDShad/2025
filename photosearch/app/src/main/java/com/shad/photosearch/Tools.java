package com.shad.photosearch;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** The list of tools and the small helpers they share. Every tool saves a new file; originals are never touched. */
public final class Tools {

    public static final int ENHANCE = 0, BG = 1, COLLAGE = 2, SCAN = 3, VIDEO = 4, COMPRESS = 5, AUDIO = 6, CLEAN = 7;

    public static final String[] NAMES = {"Enhance", "Remove background", "Collage", "QR & barcode",
            "Video editor", "Compress video", "Audio editor", "Cleaner"};
    public static final String[] ABOUT = {"Auto fix, skin glow, sharpen", "Cut out the subject in one tap",
            "Put 2 to 9 photos together", "Scan with camera or a photo", "Merge, cut, crop, glow, no limit",
            "Make videos much smaller", "Merge, cut, volume, from video", "Duplicates, big files, APKs"};
    public static final String[] SYMBOL = {"✦", "◐", "▦", "⌗", "▶", "⇲", "♫", "✧"};
    public static final int[][] COLORS = {
            {0xFF7B5CFF, 0xFFB57BFF}, {0xFF2EC5F0, 0xFF3F7BFF}, {0xFFFF5FA2, 0xFFFF9A62}, {0xFF14B8A6, 0xFF2EC5F0},
            {0xFFFF4D67, 0xFFFF8A4C}, {0xFF3F7BFF, 0xFF7B5CFF}, {0xFFB57BFF, 0xFFFF5FA2}, {0xFF2BD98A, 0xFF14B8A6}};

    public static final String FOLDER = "Syed Gallery";

    private Tools() { }

    public static String stamp() { return new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()); }

    /** Opens SYED Store, which installs every update of this app and keeps all data. */
    public static void openStore(Context c) {
        Intent i = c.getPackageManager().getLaunchIntentForPackage("bd.shad.store");
        if (i != null) c.startActivity(i);
        else Toast.makeText(c, "Install SYED Store to get updates. It updates this app and keeps all your data.", Toast.LENGTH_LONG).show();
    }

    /** Reads a photo the right way up, no bigger than max pixels on its long side. */
    public static Bitmap load(Context c, Uri uri, int max) throws Exception {
        ImageDecoder.Source src = ImageDecoder.createSource(c.getContentResolver(), uri);
        return ImageDecoder.decodeBitmap(src, (d, info, s) -> {
            d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            d.setMutableRequired(true);
            int w = info.getSize().getWidth(), h = info.getSize().getHeight(), big = Math.max(w, h);
            if (big > max) d.setTargetSize(Math.max(1, w * max / big), Math.max(1, h * max / big));
        });
    }

    /** Saves a new photo in Pictures/SYED Gallery and returns its address. */
    public static Uri saveImage(Context c, Bitmap b, String base, boolean png) throws Exception {
        ContentResolver r = c.getContentResolver();
        ContentValues v = new ContentValues();
        v.put(MediaStore.MediaColumns.DISPLAY_NAME, base + "_" + stamp() + (png ? ".png" : ".jpg"));
        v.put(MediaStore.MediaColumns.MIME_TYPE, png ? "image/png" : "image/jpeg");
        v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/" + FOLDER);
        v.put(MediaStore.MediaColumns.IS_PENDING, 1);
        Uri uri = r.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), v);
        if (uri == null) throw new Exception("Could not make the new file");
        try (OutputStream out = r.openOutputStream(uri)) {
            if (out == null || !b.compress(png ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.JPEG, 95, out)) throw new Exception("The picture could not be written");
        } catch (Exception e) {
            r.delete(uri, null, null);   // the new, unfinished file only
            throw e;
        }
        v.clear();
        v.put(MediaStore.MediaColumns.IS_PENDING, 0);
        r.update(uri, v, null, null);
        return uri;
    }

    /** Copies a finished video or audio file into Movies or Music / SYED Gallery. */
    public static Uri saveMedia(Context c, File file, boolean audio) throws Exception {
        ContentResolver r = c.getContentResolver();
        ContentValues v = new ContentValues();
        v.put(MediaStore.MediaColumns.DISPLAY_NAME, file.getName());
        v.put(MediaStore.MediaColumns.MIME_TYPE, audio ? "audio/mp4" : "video/mp4");
        v.put(MediaStore.MediaColumns.RELATIVE_PATH, (audio ? Environment.DIRECTORY_MUSIC : Environment.DIRECTORY_MOVIES) + "/" + FOLDER);
        v.put(MediaStore.MediaColumns.IS_PENDING, 1);
        Uri collection = audio ? MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                : MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        Uri uri = r.insert(collection, v);
        if (uri == null) throw new Exception("Could not make the new file");
        try (InputStream in = new FileInputStream(file); OutputStream out = r.openOutputStream(uri)) {
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        } catch (Exception e) {
            r.delete(uri, null, null);   // the new, unfinished file only
            throw e;
        }
        v.clear();
        v.put(MediaStore.MediaColumns.IS_PENDING, 0);
        r.update(uri, v, null, null);
        file.delete();
        return uri;
    }

    public static String size(long bytes) {
        if (bytes >= 1L << 30) return String.format(Locale.US, "%.2f GB", bytes / (double) (1L << 30));
        if (bytes >= 1L << 20) return String.format(Locale.US, "%.1f MB", bytes / (double) (1L << 20));
        return Math.max(1, bytes / 1024) + " KB";
    }
}
