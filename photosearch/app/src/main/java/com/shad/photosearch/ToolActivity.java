package com.shad.photosearch;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Insets;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.TextureView;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** One screen that hosts each tool. Every tool writes a new file and leaves the original alone. */
public class ToolActivity extends Activity {

    static final int PICK = 10;

    final Handler main = new Handler(Looper.getMainLooper());
    final ExecutorService worker = Executors.newSingleThreadExecutor();
    int tool;
    FrameLayout root;
    ScrollView scroll;
    LinearLayout body;
    TextView primary, busyText;
    LinearLayout busy;
    ProgressBar busyBar;
    Runnable onPrimary;
    Insets insets = Insets.NONE;
    View topBar;

    // Pieces used by the editors.
    final List<Uri> picked = new ArrayList<>();
    Photos photos;
    MediaTools media;
    Scanner scanner;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        tool = getIntent().getIntExtra("tool", 0);
        root = new FrameLayout(this);
        root.setBackground(Ui.backdrop(this));
        scroll = new com.shad.syed.core.Roll(this);
        scroll.setClipToPadding(false);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(18), 0, dp(18), 0);
        scroll.addView(body);
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(Ui.icon(this, Icon.BACK, Ui.BLUE, "Back", v -> finish()), new LinearLayout.LayoutParams(dp(44), dp(48)));
        TextView title = Ui.text(this, Tools.NAMES[tool], 24, Ui.fg(this), true);
        title.setLetterSpacing(-0.01f);
        Ui.shine(title);
        top.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        Glass head = new Glass(this);
        head.setBehind(scroll);
        head.addView(top, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        topBar = head;
        root.addView(head, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));
        scroll.setOnScrollChangeListener((v, a, c, d, e) -> head.invalidate());

        primary = Ui.text(this, "", 17, Ui.ON, true);
        primary.setGravity(Gravity.CENTER);
        primary.setBackground(Ui.aurora(dp(26)));
        primary.setElevation(dp(8));
        primary.setOnClickListener(v -> { if (onPrimary != null) onPrimary.run(); });
        primary.setVisibility(View.GONE);
        root.addView(primary);

        busy = new LinearLayout(this);
        busy.setOrientation(LinearLayout.VERTICAL);
        busy.setGravity(Gravity.CENTER);
        busy.setBackgroundColor(Ui.dark(this) ? 0xCC000000 : 0xB3FFFFFF);
        busy.setClickable(true);
        busyBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        busyBar.setMax(100);
        busyBar.setIndeterminate(true);
        busyBar.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.BLUE));
        busy.addView(busyBar, new LinearLayout.LayoutParams(dp(220), dp(10)));
        busyText = Ui.text(this, "", 15, Ui.fg(this), true);
        busyText.setGravity(Gravity.CENTER);
        busyText.setPadding(dp(30), dp(14), dp(30), 0);
        busy.addView(busyText);
        busy.setVisibility(View.GONE);
        root.addView(busy, new FrameLayout.LayoutParams(-1, -1));

        root.setOnApplyWindowInsetsListener((v, w) -> {
            insets = w.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            head.setPadding(insets.left + dp(4), insets.top + dp(4), insets.right, dp(6));
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, dp(56), Gravity.BOTTOM);
            lp.setMargins(dp(24), 0, dp(24), insets.bottom + dp(18));
            primary.setLayoutParams(lp);
            main.post(() -> scroll.setPadding(0, head.getHeight() + dp(8), 0, insets.bottom + dp(110)));
            return w;
        });
        setContentView(root);
        getWindow().setDecorFitsSystemWindows(false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        WindowInsetsController wic = getWindow().getInsetsController();
        int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        if (wic != null) wic.setSystemBarsAppearance(Ui.dark(this) ? 0 : light, light);

        switch (tool) {
            case Tools.ENHANCE: case Tools.BG: case Tools.COLLAGE: photos = new Photos(this); photos.start(); break;
            case Tools.SCAN: scanner = new Scanner(this); scanner.start(); break;
            default: media = new MediaTools(this); media.start(); break;
        }
        ArrayList<Uri> given = getIntent().getParcelableArrayListExtra("uris");
        if (b == null && given != null && !given.isEmpty()) {
            picked.addAll(given);
            main.post(this::handOver);
        }
    }

    // ---------------------------------------------------------------- shared building blocks

    int dp(float v) { return Ui.dp(this, v); }

    void setPrimary(String label, Runnable r) {
        onPrimary = r;
        primary.setText(label);
        primary.setVisibility(label == null ? View.GONE : View.VISIBLE);
    }

    void showBusy(String text, int percent) {
        busy.setVisibility(View.VISIBLE);
        busyText.setText(text);
        busyBar.setIndeterminate(percent < 0);
        if (percent >= 0) busyBar.setProgress(percent);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    void hideBusy() {
        busy.setVisibility(View.GONE);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    TextView note(String s) {
        TextView t = Ui.text(this, s, 14, Ui.grey(this), false);
        t.setPadding(dp(2), dp(4), dp(2), dp(8));
        return t;
    }

    TextView heading(String s) {
        TextView t = Ui.text(this, s, 18, Ui.fg(this), true);
        t.setPadding(dp(2), dp(18), 0, dp(6));
        return t;
    }

    /** A large rounded button used to start a tool. */
    View bigButton(String symbol, String name, String about, int[] colors, View.OnClickListener click) {
        if (Boxy.INSTANCE.getOn()) {
            String icon = "♫".equals(symbol) ? "audio" : "+".equals(symbol) ? "plus" : "↺".equals(symbol) ? "restore" : "⇲".equals(symbol) || "▶".equals(symbol) ? "video" : "⌗".equals(symbol) ? "code" : "image";
            View[] v = new View[1];
            v[0] = Boxy.INSTANCE.box(this, icon, name, about, Boxy.INSTANCE.ink(icon), false, () -> { click.onClick(v[0]); return kotlin.Unit.INSTANCE; });
            LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(-1, -2);
            at.setMargins(0, dp(20), 0, dp(6));
            v[0].setLayoutParams(at);
            return v[0];
        }
        LinearLayout card = new LinearLayout(this);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        card.setBackground(Ui.panel(this, dp(22)));
        card.setElevation(dp(2));
        TextView badge = Ui.text(this, symbol, 20, Ui.ON, true);
        badge.setGravity(Gravity.CENTER);
        GradientDrawable g = Ui.aurora(0);
        g.setCornerRadius(dp(14));
        badge.setBackground(g);
        card.addView(badge, new LinearLayout.LayoutParams(dp(46), dp(46)));
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPadding(dp(14), 0, 0, 0);
        words.addView(Ui.text(this, name, 16, Ui.fg(this), true));
        if (!about.isEmpty()) words.addView(Ui.text(this, about, 13, Ui.grey(this), false));
        card.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        card.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(6), 0, dp(6));
        card.setLayoutParams(lp);
        return card;
    }

    interface IntChange { void on(int v); }

    /** A labelled slider. */
    View slider(String label, int min, int max, int value, IntChange change) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(10), dp(14), dp(6));
        box.setBackground(Ui.panel(this, dp(16)));
        LinearLayout row = new LinearLayout(this);
        row.addView(Ui.text(this, label, 15, Ui.fg(this), true), new LinearLayout.LayoutParams(0, -2, 1));
        TextView val = Ui.text(this, String.valueOf(value), 15, Ui.BLUE, true);
        row.addView(val);
        box.addView(row);
        SeekBar s = new SeekBar(this);
        s.setMax(max - min);
        s.setProgress(value - min);
        s.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.BLUE));
        s.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.BLUE));
        com.shad.syed.core.Soft.INSTANCE.seek(s);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int p, boolean user) {
                val.setText(String.valueOf(p + min));
                if (user) change.on(p + min);
            }
            public void onStartTrackingTouch(SeekBar sb) { }
            public void onStopTrackingTouch(SeekBar sb) { }
        });
        box.addView(s);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(4), 0, dp(4));
        box.setLayoutParams(lp);
        return box;
    }

    /** A row of choices; the chosen one is filled with the aurora gradient. */
    View chips(String[] options, int chosen, IntChange change) {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        hs.addView(row);
        TextView[] all = new TextView[options.length];
        for (int i = 0; i < options.length; i++) {
            int index = i;
            TextView t = Ui.text(this, options[i], 14, Ui.fg(this), true);
            t.setPadding(dp(14), dp(8), dp(14), dp(8));
            all[i] = t;
            t.setOnClickListener(v -> {
                for (int k = 0; k < all.length; k++) paintChip(all[k], k == index);
                change.on(index);
            });
            paintChip(t, i == chosen);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.setMargins(0, dp(4), dp(8), dp(4));
            row.addView(t, lp);
        }
        return hs;
    }

    void paintChip(TextView t, boolean on) {
        t.setBackground(on ? Ui.aurora(dp(18)) : Ui.panel(this, dp(18)));
        t.setTextColor(on ? Ui.ON : Ui.fg(this));
    }

    TextView smallButton(String label, View.OnClickListener click) {
        TextView t = Ui.pill(this, label, click);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    ImageView preview() {
        ImageView v = new ImageView(this);
        v.setAdjustViewBounds(true);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setBackground(Ui.panel(this, dp(20)));
        v.setClipToOutline(true);
        v.setPadding(dp(6), dp(6), dp(6), dp(6));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(4), 0, dp(10));
        v.setLayoutParams(lp);
        v.setMaxHeight(getResources().getDisplayMetrics().heightPixels / 2);
        return v;
    }

    /** Opens this app's own list of pictures. */
    void pickMedia(String type, int max) {
        Intent i = new Intent(this, PickActivity.class).setType(type);
        if (max > 1) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true).putExtra("max", max);
        startActivityForResult(i, PICK);
    }

    void pickAudio() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"audio/*", "video/*"});
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(i, PICK);
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != PICK || result != RESULT_OK || data == null) return;
        picked.clear();
        if (data.getClipData() != null) {
            ClipData c = data.getClipData();
            for (int i = 0; i < c.getItemCount(); i++) picked.add(c.getItemAt(i).getUri());
        } else if (data.getData() != null) {
            picked.add(data.getData());
        }
        for (Uri u : picked) {
            try { getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignored) { }
        }
        if (picked.isEmpty()) return;
        handOver();
    }

    private void handOver() {
        if (photos != null) photos.picked(new ArrayList<>(picked));
        if (media != null) media.picked(new ArrayList<>(picked));
        if (scanner != null) scanner.picked(picked.get(0));
    }

    void copy(String s) {
        ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("text", s));
        toast("Copied");
    }

    void saved(Uri uri, String what) {
        hideBusy();
        new AlertDialog.Builder(this).setTitle("Saved as a copy").setMessage("The original is not changed.")
                .setPositiveButton("Open", (d, w) -> {
                    String t = getContentResolver().getType(uri);
                    Intent i = new Intent(Intent.ACTION_VIEW).setDataAndType(uri, t)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    if (t != null && !t.startsWith("audio")) i.setClass(this, ViewerActivity.class);
                    try { startActivity(i); } catch (Exception e) { toast("No app can open it"); }
                })
                .setNegativeButton("Done", null).show();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (media != null) media.release();
        worker.shutdownNow();
    }
}
