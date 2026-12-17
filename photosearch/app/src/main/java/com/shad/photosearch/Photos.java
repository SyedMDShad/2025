package com.shad.photosearch;

import android.annotation.SuppressLint;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Shader;
import android.net.Uri;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;

import com.google.android.gms.common.moduleinstall.ModuleInstall;
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation;
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenter;
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Photo tools: Enhance, Remove background and Collage. */
class Photos {

    private final ToolActivity a;
    private ImageView view;
    private List<Uri> sources = new ArrayList<>();
    private Bitmap original, shown;
    private int generation;

    // Enhance settings
    private int auto = 70, glow = 0, sharp = 30, warm = 0;
    // Background settings
    private Bitmap cut;
    private int bgChoice = 0;
    // Collage settings
    private final List<Bitmap> tiles = new ArrayList<>();
    private int layout = 0, ratio = 0, gap = 12, corner = 18, collageBg = 0;

    static final String[] BGS = {"Clear", "White", "Black", "Blur", "Aurora", "Pink", "Sky", "Cream"};
    static final String[] LAYOUTS = {"Grid", "Big first", "Rows", "Columns"};
    static final String[] RATIOS = {"1:1", "4:5", "9:16", "16:9"};
    static final float[] RATIO_VALUES = {1f, 4f / 5f, 9f / 16f, 16f / 9f};

    Photos(ToolActivity a) { this.a = a; }

    void start() {
        a.body.removeAllViews();
        a.setPrimary(null, null);
        int t = a.tool;
        if (t == Tools.COLLAGE) {
            a.body.addView(a.note("Choose 2 to 9 photos. You can change the layout, shape, spacing and colour."));
            a.body.addView(a.bigButton("▦", "Choose photos", "From your gallery", Tools.COLORS[t], v -> a.pickMedia("image/*", 9)));
        } else {
            a.body.addView(a.note(t == Tools.ENHANCE
                    ? "Fixes light and colour in one tap. Skin glow brightens faces softly. Hold the picture to see the original."
                    : "Finds the person or object and removes everything behind it. Then pick a clear or coloured background."));
            a.body.addView(a.bigButton(Tools.SYMBOL[t], "Choose a photo", "From your gallery", Tools.COLORS[t], v -> a.pickMedia("image/*", 1)));
        }
    }

    void picked(List<Uri> uris) {
        sources = uris;
        a.showBusy("Opening…", -1);
        int t = a.tool;
        a.worker.execute(() -> {
            try {
                if (t == Tools.COLLAGE) {
                    tiles.clear();
                    for (Uri u : uris) tiles.add(Tools.load(a, u, 1600));
                    a.main.post(this::collageScreen);
                } else {
                    original = Tools.load(a, uris.get(0), t == Tools.BG ? 2048 : 1400);
                    a.main.post(t == Tools.ENHANCE ? this::enhanceScreen : this::bgScreen);
                }
            } catch (Exception e) {
                a.main.post(() -> { a.hideBusy(); a.toast("Could not open the photo: " + e.getMessage()); });
            }
        });
    }

    // ---------------------------------------------------------------- Enhance

    @SuppressLint("ClickableViewAccessibility")
    private void enhanceScreen() {
        a.hideBusy();
        a.body.removeAllViews();
        view = a.preview();
        view.setImageBitmap(original);
        view.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) view.setImageBitmap(original);
            else if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) view.setImageBitmap(shown);
            return true;
        });
        a.body.addView(view);
        a.body.addView(a.note("Hold the picture to compare with the original."));
        a.body.addView(a.slider("Auto fix", 0, 100, auto, v -> { auto = v; refresh(); }));
        a.body.addView(a.slider("Skin glow", 0, 100, glow, v -> { glow = v; refresh(); }));
        a.body.addView(a.slider("Sharpen", 0, 100, sharp, v -> { sharp = v; refresh(); }));
        a.body.addView(a.slider("Warmth", -50, 50, warm, v -> { warm = v; refresh(); }));
        a.body.addView(a.bigButton("↺", "Choose another photo", "Start again", Tools.COLORS[0], v -> a.pickMedia("image/*", 1)));
        a.setPrimary("Save copy", this::saveEnhanced);
        refresh();
    }

    private void refresh() {
        int mine = ++generation;
        Bitmap src = original;
        int au = auto, gl = glow, sh = sharp, wa = warm;
        a.worker.execute(() -> {
            Bitmap out = enhance(src, au, gl, sh, wa);
            a.main.post(() -> {
                if (mine != generation) return;
                shown = out;
                view.setImageBitmap(out);
            });
        });
    }

    private void saveEnhanced() {
        a.showBusy("Saving…", -1);
        int au = auto, gl = glow, sh = sharp, wa = warm;
        a.worker.execute(() -> {
            try {
                Bitmap full = Tools.load(a, sources.get(0), 4096);
                Bitmap out = enhance(full, au, gl, sh, wa);
                Uri u = Tools.saveImage(a, out, "Enhanced", false);
                a.main.post(() -> a.saved(u, "The enhanced photo"));
            } catch (Throwable e) {
                a.main.post(() -> { a.hideBusy(); a.toast("Could not save: " + e.getMessage()); });
            }
        });
    }

    /** Auto levels, colour, skin glow and sharpening. Never changes the bitmap it is given. */
    static Bitmap enhance(Bitmap src, int auto, int glow, int sharp, int warm) {
        int w = src.getWidth(), h = src.getHeight();
        int[] px = new int[w * h];
        src.getPixels(px, 0, w, 0, 0, w, h);
        int[][] hist = new int[3][256];
        int counted = 0;
        for (int i = 0; i < px.length; i += 3) {
            int p = px[i];
            hist[0][(p >> 16) & 255]++;
            hist[1][(p >> 8) & 255]++;
            hist[2][p & 255]++;
            counted++;
        }
        float strength = auto / 100f;
        float[] scale = new float[3], offset = new float[3];
        for (int ch = 0; ch < 3; ch++) {
            int lo = 0, hi = 255, sum = 0, cut = Math.max(1, counted / 200);
            while (lo < 254 && (sum += hist[ch][lo]) < cut) lo++;
            sum = 0;
            while (hi > lo + 1 && (sum += hist[ch][hi]) < cut) hi--;
            float sc = Math.min(2.2f, 255f / Math.max(1, hi - lo));
            scale[ch] = 1 + (sc - 1) * strength;
            offset[ch] = -lo * sc * strength;
        }
        ColorMatrix m = new ColorMatrix(new float[]{
                scale[0], 0, 0, 0, offset[0],
                0, scale[1], 0, 0, offset[1],
                0, 0, scale[2], 0, offset[2],
                0, 0, 0, 1, 0});
        ColorMatrix sat = new ColorMatrix();
        sat.setSaturation(1 + 0.22f * strength);
        m.postConcat(sat);
        float g = glow / 100f, wa = warm / 100f;
        float c = 1 - 0.10f * g;
        m.postConcat(new ColorMatrix(new float[]{
                c, 0, 0, 0, 128 * (1 - c) + 26 * g + 40 * wa,
                0, c, 0, 0, 128 * (1 - c) + 20 * g + 6 * wa,
                0, 0, c, 0, 128 * (1 - c) + 16 * g - 40 * wa,
                0, 0, 0, 1, 0}));
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        paint.setColorFilter(new ColorMatrixColorFilter(m));
        canvas.drawBitmap(src, 0, 0, paint);
        if (g > 0) {
            // A soft blurred copy laid on top smooths skin and adds a gentle glow.
            Bitmap small = Bitmap.createScaledBitmap(out, Math.max(1, w / 12), Math.max(1, h / 12), true);
            Bitmap blur = Bitmap.createScaledBitmap(small, w, h, true);
            Paint soft = new Paint(Paint.FILTER_BITMAP_FLAG);
            soft.setAlpha((int) (255 * 0.28f * g));
            canvas.drawBitmap(blur, 0, 0, soft);
            soft.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SCREEN));
            soft.setAlpha((int) (255 * 0.18f * g));
            canvas.drawBitmap(blur, 0, 0, soft);
        }
        if (sharp > 0) sharpen(out, sharp / 100f * 1.1f);
        return out;
    }

    /** Unsharp mask with a 3 x 3 blur. */
    static void sharpen(Bitmap b, float k) {
        int w = b.getWidth(), h = b.getHeight();
        if (w < 3 || h < 3) return;
        int[] p = new int[w * h], o = new int[w * h];
        b.getPixels(p, 0, w, 0, 0, w, h);
        System.arraycopy(p, 0, o, 0, p.length);
        for (int y = 1; y < h - 1; y++) {
            for (int x = 1; x < w - 1; x++) {
                int i = y * w + x;
                int r = 0, gg = 0, bb = 0;
                for (int dy = -1; dy <= 1; dy++) {
                    int row = i + dy * w;
                    for (int dx = -1; dx <= 1; dx++) {
                        int q = p[row + dx];
                        r += (q >> 16) & 255;
                        gg += (q >> 8) & 255;
                        bb += q & 255;
                    }
                }
                int c = p[i];
                int cr = (c >> 16) & 255, cg = (c >> 8) & 255, cb = c & 255;
                int nr = clamp(cr + k * (cr - r / 9f)), ng = clamp(cg + k * (cg - gg / 9f)), nb = clamp(cb + k * (cb - bb / 9f));
                o[i] = (c & 0xFF000000) | (nr << 16) | (ng << 8) | nb;
            }
        }
        b.setPixels(o, 0, w, 0, 0, w, h);
    }

    private static int clamp(float v) { return v < 0 ? 0 : v > 255 ? 255 : (int) v; }

    // ---------------------------------------------------------------- Remove background

    private void bgScreen() {
        a.showBusy("Finding the subject…\nThe first time, the phone gets this tool ready. Keep the internet on.", -1);
        SubjectSegmenter seg = SubjectSegmentation.getClient(
                new SubjectSegmenterOptions.Builder().enableForegroundBitmap().build());
        ModuleInstall.getClient(a).installModules(ModuleInstallRequest.newBuilder().addApi(seg).build())
                .addOnSuccessListener(r -> seg.process(InputImage.fromBitmap(original, 0))
                        .addOnSuccessListener(res -> {
                            cut = res.getForegroundBitmap();
                            if (cut == null) { failBg("No person or object was found in this photo."); return; }
                            showBg();
                        })
                        .addOnFailureListener(e -> failBg("Could not cut out: " + e.getMessage())))
                .addOnFailureListener(e -> failBg("Could not get the tool ready: " + e.getMessage()));
    }

    private void failBg(String why) {
        a.hideBusy();
        a.toast(why);
        start();
    }

    private void showBg() {
        a.hideBusy();
        a.body.removeAllViews();
        view = a.preview();
        a.body.addView(view);
        a.body.addView(a.heading("Background"));
        a.body.addView(a.chips(BGS, bgChoice, v -> { bgChoice = v; view.setImageBitmap(compose(true)); }));
        a.body.addView(a.bigButton("↺", "Choose another photo", "Start again", Tools.COLORS[1], v -> a.pickMedia("image/*", 1)));
        view.setImageBitmap(compose(true));
        a.setPrimary("Save copy", () -> {
            a.showBusy("Saving…", -1);
            a.worker.execute(() -> {
                try {
                    Uri u = Tools.saveImage(a, compose(false), "Cutout", bgChoice == 0);
                    a.main.post(() -> a.saved(u, "The cut-out photo"));
                } catch (Exception e) {
                    a.main.post(() -> { a.hideBusy(); a.toast("Could not save: " + e.getMessage()); });
                }
            });
        });
    }

    /** The cut-out on the chosen background. For the screen, a clear background shows as a checkerboard. */
    private Bitmap compose(boolean forScreen) {
        int w = cut.getWidth(), h = cut.getHeight();
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        switch (bgChoice) {
            case 0:
                if (forScreen) checker(c, w, h);
                break;
            case 1: c.drawColor(Color.WHITE); break;
            case 2: c.drawColor(Color.BLACK); break;
            case 3: {
                Bitmap small = Bitmap.createScaledBitmap(original, Math.max(1, w / 24), Math.max(1, h / 24), true);
                c.drawBitmap(Bitmap.createScaledBitmap(small, w, h, true), 0, 0, null);
                break;
            }
            case 4: {
                Paint p = new Paint();
                p.setShader(new LinearGradient(0, 0, w, h, Ui.BLUE, Ui.SKY, Shader.TileMode.CLAMP));
                c.drawRect(0, 0, w, h, p);
                break;
            }
            case 5: c.drawColor(0xFFFFD6E7); break;
            case 6: c.drawColor(0xFFCDEFFF); break;
            default: c.drawColor(0xFFFFF4DF); break;
        }
        c.drawBitmap(cut, 0, 0, new Paint(Paint.FILTER_BITMAP_FLAG));
        return out;
    }

    private void checker(Canvas c, int w, int h) {
        int s = Math.max(8, w / 40);
        Paint p = new Paint();
        c.drawColor(0xFFFFFFFF);
        p.setColor(0xFFE3E1EA);
        for (int y = 0; y < h; y += s) for (int x = (y / s) % 2 * s; x < w; x += 2 * s) c.drawRect(x, y, x + s, y + s, p);
    }

    // ---------------------------------------------------------------- Collage

    private void collageScreen() {
        a.hideBusy();
        if (tiles.size() < 2) {
            a.toast("Choose at least 2 photos.");
            start();
            return;
        }
        a.body.removeAllViews();
        view = a.preview();
        a.body.addView(view);
        a.body.addView(a.heading("Layout"));
        a.body.addView(a.chips(LAYOUTS, layout, v -> { layout = v; drawCollage(); }));
        a.body.addView(a.heading("Shape"));
        a.body.addView(a.chips(RATIOS, ratio, v -> { ratio = v; drawCollage(); }));
        a.body.addView(a.heading("Background"));
        a.body.addView(a.chips(new String[]{"White", "Black", "Aurora", "Pink", "Sky", "Cream"}, collageBg, v -> { collageBg = v; drawCollage(); }));
        a.body.addView(a.slider("Spacing", 0, 40, gap, v -> { gap = v; drawCollage(); }));
        a.body.addView(a.slider("Rounded corners", 0, 60, corner, v -> { corner = v; drawCollage(); }));
        LinearLayout row = new LinearLayout(a);
        row.addView(a.smallButton("Shuffle order", v -> { Collections.rotate(tiles, 1); drawCollage(); }));
        View space = new View(a);
        row.addView(space, new LinearLayout.LayoutParams(a.dp(10), 1));
        row.addView(a.smallButton("Choose again", v -> a.pickMedia("image/*", 9)));
        row.setPadding(0, a.dp(12), 0, 0);
        a.body.addView(row);
        a.setPrimary("Save collage", () -> {
            a.showBusy("Saving…", -1);
            a.worker.execute(() -> {
                try {
                    Uri u = Tools.saveImage(a, renderCollage(2160), "Collage", false);
                    a.main.post(() -> a.saved(u, "The collage"));
                } catch (Throwable e) {
                    a.main.post(() -> { a.hideBusy(); a.toast("Could not save: " + e.getMessage()); });
                }
            });
        });
        drawCollage();
    }

    private void drawCollage() {
        int mine = ++generation;
        a.worker.execute(() -> {
            Bitmap b = renderCollage(1080);
            a.main.post(() -> { if (mine == generation) view.setImageBitmap(b); });
        });
    }

    Bitmap renderCollage(int width) {
        float r = RATIO_VALUES[ratio];
        int W = width, H = Math.round(width / r);
        Bitmap out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        int[] colors = {Color.WHITE, Color.BLACK, 0, 0xFFFFD6E7, 0xFFCDEFFF, 0xFFFFF4DF};
        if (collageBg == 2) {
            Paint p = new Paint();
            p.setShader(new LinearGradient(0, 0, W, H, Ui.BLUE, Ui.SKY, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, W, H, p);
        } else {
            c.drawColor(colors[collageBg]);
        }
        float g = gap * W / 1080f, rad = corner * W / 1080f;
        List<RectF> rects = rects(tiles.size(), layout, W, H, g);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        for (int i = 0; i < rects.size(); i++) {
            Bitmap t = tiles.get(i);
            RectF box = rects.get(i);
            float s = Math.max(box.width() / t.getWidth(), box.height() / t.getHeight());
            Matrix m = new Matrix();
            m.setScale(s, s);
            m.postTranslate(box.left + (box.width() - t.getWidth() * s) / 2, box.top + (box.height() - t.getHeight() * s) / 2);
            BitmapShader shader = new BitmapShader(t, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            shader.setLocalMatrix(m);
            paint.setShader(shader);
            c.drawRoundRect(box, rad, rad, paint);
        }
        return out;
    }

    /** Where each photo goes. */
    static List<RectF> rects(int n, int layout, float W, float H, float g) {
        List<Integer> rows = new ArrayList<>();
        List<Float> weights = new ArrayList<>();
        if (layout == 2) {
            for (int i = 0; i < n; i++) { rows.add(1); weights.add(1f); }
        } else if (layout == 3) {
            rows.add(n); weights.add(1f);
        } else if (layout == 1 && n >= 3) {
            rows.add(1); weights.add(1.6f);
            int rest = n - 1;
            if (rest <= 3) { rows.add(rest); weights.add(1f); }
            else { rows.add((rest + 1) / 2); weights.add(1f); rows.add(rest / 2); weights.add(1f); }
        } else {
            int cols = (int) Math.ceil(Math.sqrt(n)), lines = (int) Math.ceil(n / (double) cols);
            for (int i = 0; i < lines; i++) {
                rows.add(i == lines - 1 ? n - cols * (lines - 1) : cols);
                weights.add(1f);
            }
        }
        float total = 0;
        for (float w : weights) total += w;
        float usableH = H - g * (rows.size() + 1);
        List<RectF> out = new ArrayList<>();
        float y = g;
        for (int r = 0; r < rows.size(); r++) {
            int k = rows.get(r);
            float h = usableH * weights.get(r) / total, cw = (W - g * (k + 1)) / k;
            for (int i = 0; i < k; i++) {
                float x = g + i * (cw + g);
                out.add(new RectF(x, y, x + cw, y + h));
            }
            y += h + g;
        }
        return out;
    }
}
