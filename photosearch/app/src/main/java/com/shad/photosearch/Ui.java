package com.shad.photosearch;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Colours and small building blocks shared by every screen. */
public final class Ui {

    /** SYED Gallery's own "aurora" palette: violet into sky blue. */
    public static int BLUE = 0xFF2F7D46, SKY = 0xFF1D5FC4, RED = 0xFFFF4D67;
    private static int fill1 = BLUE, fill2 = SKY, bgc = 0xFFFBF7EE, fgc = 0xFF14181C, greyc = 0xFF5B6784, cardc = 0xFFFFFFFF, linec = 0x1A000000;
    public static int ON = Color.WHITE;
    private static boolean isDark;

    /** The tool pages wear the style that was chosen for the whole app. */
    public static void look(boolean dark, int bg, int fg, int grey, int card, int line, int accent, int accent2, int f1, int f2, int on, int bad) {
        isDark = dark; bgc = bg; fgc = fg; greyc = grey; cardc = card; linec = line; BLUE = accent; SKY = accent2; fill1 = f1; fill2 = f2; ON = on; RED = bad;
    }

    private Ui() { }

    public static boolean dark(Context c) { return isDark; }

    public static int bg(Context c) { return bgc; }

    public static int fg(Context c) { return fgc; }

    public static int grey(Context c) { return greyc; }

    public static int card(Context c) { return cardc; }

    public static int line(Context c) { return linec; }

    public static int glass(Context c) { return (bgc & 0xFFFFFF) | 0xD0000000; }

    /** The violet-to-sky gradient used for highlights. */
    public static GradientDrawable aurora(float radius) {
        if (com.shad.syed.core.Soft.INSTANCE.getOn()) return com.shad.syed.core.Soft.INSTANCE.filled(radius, fill1, 4f);
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{fill1, fill2});
        d.setCornerRadius(radius);
        return d;
    }

    /** Soft glow painted behind every screen. */
    public static android.graphics.drawable.Drawable backdrop(Context c) { return new com.shad.syed.core.Ui.Backdrop(); }

    /** A rounded card with a fine edge line, like frosted iOS panels. */
    public static GradientDrawable panel(Context c, float radius) {
        if (com.shad.syed.core.Soft.INSTANCE.getOn()) return com.shad.syed.core.Soft.INSTANCE.raised(radius, 5f);
        GradientDrawable d = round(card(c), radius);
        d.setStroke(Math.max(1, dp(c, 0.7f)), line(c));
        return d;
    }

    public static void shine(TextView t) { }

    public static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    public static GradientDrawable round(int color, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    public static TextView text(Context c, String s, float size, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        return t;
    }

    /** Small rounded capsule button, as used in the top bars. */
    public static TextView pill(Context c, String label, View.OnClickListener click) {
        TextView t = text(c, label, 15, BLUE, true);
        GradientDrawable g = round((BLUE & 0xFFFFFF) | 0x26000000, dp(c, 20));
        g.setStroke(Math.max(1, dp(c, 0.7f)), (BLUE & 0xFFFFFF) | 0x40000000);
        t.setBackground(com.shad.syed.core.Soft.INSTANCE.getOn() ? com.shad.syed.core.Soft.INSTANCE.raised(dp(c, 20), 3f) : g);
        t.setPadding(dp(c, 14), dp(c, 7), dp(c, 14), dp(c, 7));
        t.setOnClickListener(click);
        return t;
    }

    public static ImageView icon(Context c, int kind, int color, String description, View.OnClickListener click) {
        ImageView v = new ImageView(c);
        v.setImageDrawable(new Icon(kind, color));
        v.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        int p = dp(c, 10);
        v.setPadding(p, p, p, p);
        v.setContentDescription(description);
        v.setOnClickListener(click);
        return v;
    }

    /** A bottom sheet with a title and any content. */
    public static Dialog sheet(Context c, String title, View content) {
        Dialog d = new Dialog(c);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable shape = round(card(c), 0);
        shape.setStroke(Math.max(1, dp(c, 0.7f)), line(c));
        float r = dp(c, 28);
        shape.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        box.setBackground(shape);
        box.setPadding(dp(c, 20), dp(c, 16), dp(c, 20), dp(c, 28));
        TextView t = text(c, title, 19, fg(c), true);
        t.setPadding(0, 0, 0, dp(c, 8));
        box.addView(t);
        ScrollView scroll = new ScrollView(c);
        scroll.addView(content);
        box.addView(scroll);
        d.setContentView(box);
        Window w = d.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        w.setGravity(Gravity.BOTTOM);
        d.show();
        return d;
    }
}
