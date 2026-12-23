package com.shad.photosearch;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import com.googlecode.tesseract.android.TessBaseAPI;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Turns a photo or file into plain text, fully offline. Not thread safe. */
public class Reader implements AutoCloseable {

    private static final int MAX_PAGES = 60;
    private static final int MAX_BYTES = 2_000_000;

    private final Context context;
    private final TextRecognizer latin = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
    private TessBaseAPI tess;
    private com.google.mlkit.vision.barcode.BarcodeScanner codes;

    public Reader(Context c) { context = c.getApplicationContext(); }

    public static boolean isImage(String mime) { return mime != null && mime.startsWith("image/"); }

    public static boolean isPdf(String mime) { return "application/pdf".equals(mime); }

    /** English letters and numbers (fast). */
    public String latin(Uri uri, String mime) throws Exception {
        if (isImage(mime)) return latin(load(uri, 2400));
        if (isPdf(mime)) return pdf(uri, false);
        if (mime != null && mime.contains("wordprocessingml")) return docx(uri);
        try (InputStream in = open(uri)) {
            return new String(readSome(in), StandardCharsets.UTF_8);
        }
    }

    /** Bengali script (slower). Only meaningful for images and PDFs. */
    public String bengali(Uri uri, String mime) throws Exception {
        if (isImage(mime)) return bengali(load(uri, 2000));
        if (isPdf(mime)) return pdf(uri, true);
        return "";
    }

    /** Whether a QR or barcode is in the picture. Short bar patterns are often only stripes, so they do not count. */
    boolean hasCode(Uri uri) throws Exception {
        if (codes == null) codes = com.google.mlkit.vision.barcode.BarcodeScanning.getClient();
        Bitmap b = load(uri, 1600);
        try {
            for (com.google.mlkit.vision.barcode.common.Barcode x : Tasks.await(codes.process(InputImage.fromBitmap(b, 0)), 30, TimeUnit.SECONDS)) {
                String v = x.getRawValue();
                boolean square = x.getFormat() == com.google.mlkit.vision.barcode.common.Barcode.FORMAT_QR_CODE;
                if (v != null && (square ? !v.isEmpty() : v.length() >= 8)) return true;
            }
            return false;
        } finally {
            b.recycle();
        }
    }

    String latin(Bitmap b) throws Exception {
        try {
            return Tasks.await(latin.process(InputImage.fromBitmap(b, 0)), 60, TimeUnit.SECONDS).getText();
        } finally {
            b.recycle();
        }
    }

    /** Fails here, before any picture is touched, when the Bengali reader cannot start. */
    void prepareBengali() throws IOException {
        if (tess == null) tess = startTesseract();
    }

    String bengali(Bitmap b) throws IOException {
        prepareBengali();
        try {
            tess.setImage(b);
            String t = tess.getUTF8Text();
            tess.clear();
            return t == null ? "" : t;
        } finally {
            b.recycle();
        }
    }

    private TessBaseAPI startTesseract() throws IOException {
        File dir = new File(context.getFilesDir(), "tess");
        File data = new File(dir, "tessdata/ben.traineddata");
        if (!data.exists()) {
            data.getParentFile().mkdirs();
            File tmp = new File(data.getPath() + ".tmp");
            try (InputStream in = context.getAssets().open("tessdata/ben.traineddata");
                 OutputStream out = new FileOutputStream(tmp)) {
                byte[] buf = new byte[65536];
                for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            }
            if (!tmp.renameTo(data)) throw new IOException("Could not save Bengali data");
        }
        TessBaseAPI api = new TessBaseAPI();
        if (!api.init(dir.getAbsolutePath(), "ben")) throw new IOException("Bengali reader failed to start");
        return api;
    }

    interface PageDone { boolean next(int page, String text); }

    /** Bengali text of a PDF from the given page on. False when the reading was told to stop before the end. */
    boolean bengaliPages(Uri uri, int from, PageDone done) throws Exception {
        try (ParcelFileDescriptor fd = context.getContentResolver().openFileDescriptor(uri, "r");
             PdfRenderer r = new PdfRenderer(fd)) {
            int pages = Math.min(r.getPageCount(), MAX_PAGES);
            for (int i = from; i < pages; i++) {
                if (!done.next(i, bengali(draw(r, i))) && i + 1 < pages) return false;
            }
        }
        return true;
    }

    private String pdf(Uri uri, boolean bn) throws Exception {
        StringBuilder out = new StringBuilder();
        try (ParcelFileDescriptor fd = context.getContentResolver().openFileDescriptor(uri, "r");
             PdfRenderer r = new PdfRenderer(fd)) {
            for (int i = 0; i < Math.min(r.getPageCount(), MAX_PAGES); i++) {
                Bitmap b = draw(r, i);
                out.append(bn ? bengali(b) : latin(b)).append(' ');
            }
        }
        return out.toString();
    }

    private static Bitmap draw(PdfRenderer r, int i) {
        try (PdfRenderer.Page p = r.openPage(i)) {
            float scale = 2000f / Math.max(p.getWidth(), p.getHeight());
            Bitmap b = Bitmap.createBitmap(Math.max(1, (int) (p.getWidth() * scale)),
                    Math.max(1, (int) (p.getHeight() * scale)), Bitmap.Config.ARGB_8888);
            new Canvas(b).drawColor(Color.WHITE);
            p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            return b;
        }
    }

    private String docx(Uri uri) throws IOException {
        try (ZipInputStream zip = new ZipInputStream(open(uri))) {
            for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
                if ("word/document.xml".equals(e.getName())) {
                    return new String(readSome(zip), StandardCharsets.UTF_8)
                            .replace("</w:p>", " ").replaceAll("<[^>]+>", "")
                            .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">");
                }
            }
        }
        return "";
    }

    private InputStream open(Uri uri) throws IOException {
        InputStream in = context.getContentResolver().openInputStream(uri);
        if (in == null) throw new IOException("Cannot open " + uri);
        return in;
    }

    private static byte[] readSome(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[65536];
        for (int n; out.size() < MAX_BYTES && (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
        return out.toByteArray();
    }

    /** Decodes with the camera rotation applied and the long side capped. */
    private Bitmap load(Uri uri, int max) throws IOException {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.getContentResolver(), uri),
                (decoder, info, source) -> {
                    int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                    float scale = Math.min(1f, (float) max / Math.max(w, h));
                    decoder.setTargetSize(Math.max(32, (int) (w * scale)), Math.max(32, (int) (h * scale)));
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    decoder.setMutableRequired(true);
                });
    }

    @Override public void close() {
        latin.close();
        if (codes != null) codes.close();
        if (tess != null) tess.recycle();
        tess = null;
    }
}
