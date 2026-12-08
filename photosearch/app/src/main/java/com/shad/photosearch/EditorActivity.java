package com.shad.photosearch;

import android.app.Activity;
import android.content.ContentValues;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.ImageDecoder;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.io.OutputStream;

/** Crop, rotate, filters and light adjustments. Always saves a new copy. */
public class EditorActivity extends Activity {

    private static final String[] FILTERS = {"Original", "Vivid", "Warm", "Cool", "Mono", "Noir", "Fade"};
    private static final String[] SLIDERS = {"Brightness", "Contrast", "Saturation", "Warmth"};

    private Bitmap bitmap;
    private ImageView image;
    private CropView crop;
    private LinearLayout panel;
    private final int[] values = {0, 0, 0, 0};
    private int filter;
    private boolean saving;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);
        root.setOnApplyWindowInsetsListener((v, w) -> {
            android.graphics.Insets i = w.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(i.left, i.top, i.right, i.bottom);
            return w;
        });

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(12), dp(8), dp(12), dp(8));
        top.addView(dim(Ui.pill(this, "Cancel", v -> finish())));
        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        top.addView(dim(Ui.pill(this, "Revert", v -> revert())));
        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        top.addView(dim(Ui.pill(this, "Save copy", v -> save())));
        root.addView(top);

        FrameLayout stage = new FrameLayout(this);
        stage.setPadding(dp(14), dp(14), dp(14), dp(14));
        stage.setClipToPadding(false);
        image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        stage.addView(image, new FrameLayout.LayoutParams(-1, -1));
        crop = new CropView(this);
        stage.addView(crop, new FrameLayout.LayoutParams(-1, -1));
        root.addView(stage, new LinearLayout.LayoutParams(-1, 0, 1));

        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setMinimumHeight(dp(190));
        root.addView(panel);

        LinearLayout modes = new LinearLayout(this);
        String[] names = {"Adjust", "Filters", "Crop"};
        for (int i = 0; i < names.length; i++) {
            int mode = i;
            TextView t = Ui.text(this, names[i], 16, Color.WHITE, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(14), 0, dp(14));
            t.setOnClickListener(v -> show(mode));
            modes.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        }
        root.addView(modes);
        setContentView(root);
        show(0);
        load();
    }

    private TextView dim(TextView t) {
        t.setBackground(Ui.round(0xFF2C2C2E, dp(20)));
        return t;
    }

    private int dp(float v) { return Ui.dp(this, v); }

    private void load() {
        Uri uri = getIntent().getData();
        new Thread(() -> {
            try {
                Bitmap b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), uri),
                        (decoder, info, source) -> {
                            int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                            float s = Math.min(1f, 4096f / Math.max(w, h));
                            decoder.setTargetSize(Math.max(1, (int) (w * s)), Math.max(1, (int) (h * s)));
                            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                        });
                runOnUiThread(() -> use(b));
            } catch (Exception e) {
                runOnUiThread(() -> {
                    Toast.makeText(this, "Cannot edit this picture", Toast.LENGTH_SHORT).show();
                    finish();
                });
            }
        }).start();
    }

    private void use(Bitmap b) {
        bitmap = b;
        image.setImageBitmap(b);
        crop.setPicture(b.getWidth(), b.getHeight());
        apply();
    }

    private void revert() {
        filter = 0;
        java.util.Arrays.fill(values, 0);
        image.setColorFilter(null);
        load();
        show(0);
    }

    private void show(int mode) {
        panel.removeAllViews();
        crop.setVisibility(mode == 2 || !crop.crop.equals(new android.graphics.RectF(0, 0, 1, 1))
                ? View.VISIBLE : View.INVISIBLE);
        if (mode == 0) {
            for (int i = 0; i < SLIDERS.length; i++) {
                int index = i;
                LinearLayout row = new LinearLayout(this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(16), dp(6), dp(8), dp(6));
                row.addView(Ui.text(this, SLIDERS[i], 13, Color.WHITE, false), new LinearLayout.LayoutParams(dp(90), -2));
                SeekBar bar = new SeekBar(this);
                bar.setMax(200);
                bar.setProgress(values[i] + 100);
                bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                    public void onProgressChanged(SeekBar s, int p, boolean user) {
                        values[index] = p - 100;
                        apply();
                    }

                    public void onStartTrackingTouch(SeekBar s) { }

                    public void onStopTrackingTouch(SeekBar s) { }
                });
                row.addView(bar, new LinearLayout.LayoutParams(0, -2, 1));
                panel.addView(row);
            }
        } else if (mode == 1) {
            panel.addView(chips(FILTERS, i -> {
                filter = i;
                apply();
            }));
        } else {
            panel.addView(chips(new String[]{"Free", "Square", "4:3", "3:4", "16:9", "9:16"}, i -> {
                if (bitmap == null) return;
                float[] ratios = {0, 1, 4f / 3, 3f / 4, 16f / 9, 9f / 16};
                if (i == 0) crop.setPicture(bitmap.getWidth(), bitmap.getHeight());
                else crop.setRatio(ratios[i]);
            }));
            panel.addView(chips(new String[]{"Rotate", "Flip"}, i -> {
                if (bitmap == null) return;
                Matrix m = new Matrix();
                if (i == 0) m.postRotate(90);
                else m.postScale(-1, 1);
                use(Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), m, true));
            }));
        }
    }

    private interface Pick {
        void pick(int index);
    }

    private View chips(String[] names, Pick pick) {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        LinearLayout row = new LinearLayout(this);
        row.setPadding(dp(10), dp(14), dp(10), dp(10));
        for (int i = 0; i < names.length; i++) {
            int index = i;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.setMargins(dp(5), 0, dp(5), 0);
            row.addView(dim(Ui.pill(this, names[i], v -> pick.pick(index))), lp);
        }
        scroll.addView(row);
        return scroll;
    }

    private ColorMatrix colours() {
        ColorMatrix out = new ColorMatrix();
        ColorMatrix s = new ColorMatrix();
        s.setSaturation(1 + values[2] / 100f);
        out.postConcat(s);
        float c = 1 + values[1] / 200f, shift = 128 * (1 - c) + values[0] * 0.8f, warm = values[3] * 0.0015f;
        out.postConcat(new ColorMatrix(new float[]{
                c * (1 + warm), 0, 0, 0, shift,
                0, c, 0, 0, shift,
                0, 0, c * (1 - warm), 0, shift,
                0, 0, 0, 1, 0}));
        ColorMatrix f = new ColorMatrix();
        switch (filter) {
            case 1:
                f.setSaturation(1.45f);
                break;
            case 2:
                f.setScale(1.12f, 1.02f, 0.88f, 1);
                break;
            case 3:
                f.setScale(0.9f, 1.0f, 1.12f, 1);
                break;
            case 4:
                f.setSaturation(0);
                break;
            case 5:
                f.setSaturation(0);
                f.postConcat(new ColorMatrix(new float[]{1.4f, 0, 0, 0, -50, 0, 1.4f, 0, 0, -50,
                        0, 0, 1.4f, 0, -50, 0, 0, 0, 1, 0}));
                break;
            case 6:
                f.set(new float[]{0.82f, 0, 0, 0, 32, 0, 0.82f, 0, 0, 32, 0, 0, 0.82f, 0, 32, 0, 0, 0, 1, 0});
                break;
        }
        out.postConcat(f);
        return out;
    }

    private void apply() { image.setColorFilter(new ColorMatrixColorFilter(colours())); }

    private void save() {
        if (bitmap == null || saving) return;
        saving = true;
        Bitmap source = bitmap;
        int x = Math.round(crop.crop.left * source.getWidth()), y = Math.round(crop.crop.top * source.getHeight());
        int w = Math.max(1, Math.min(source.getWidth() - x, Math.round(crop.crop.width() * source.getWidth())));
        int h = Math.max(1, Math.min(source.getHeight() - y, Math.round(crop.crop.height() * source.getHeight())));
        ColorMatrixColorFilter filterNow = new ColorMatrixColorFilter(colours());
        new Thread(() -> {
            Uri target = null;
            try {
                Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
                p.setColorFilter(filterNow);
                new Canvas(out).drawBitmap(source, -x, -y, p);
                ContentValues v = new ContentValues();
                v.put("_display_name", "Edited_" + System.currentTimeMillis() + ".jpg");
                v.put("mime_type", "image/jpeg");
                v.put("relative_path", "Pictures/Syed Gallery");
                target = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
                try (OutputStream o = getContentResolver().openOutputStream(target)) {
                    if (!out.compress(Bitmap.CompressFormat.JPEG, 95, o)) throw new IOException("compress");
                }
                runOnUiThread(() -> {
                    Toast.makeText(this, "Saved to Pictures/Syed Gallery", Toast.LENGTH_SHORT).show();
                    finish();
                });
            } catch (Exception e) {
                if (target != null) getContentResolver().delete(target, null, null);
                runOnUiThread(() -> {
                    saving = false;
                    Toast.makeText(this, "Could not save", Toast.LENGTH_SHORT).show();
                });
            }
        }).start();
    }
}
