package com.shad.photosearch;

import android.app.Dialog;
import android.content.Context;
import android.content.res.Configuration;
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
    public static final int BLUE = 0xFF7B5CFF, SKY = 0xFF2EC5F0, PINK = 0xFFFF5FA2, RED = 0xFFFF4D67, GREEN = 0xFF2BD98A;

    private Ui() { }

    public static boolean dark(Context c) {
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    public static int bg(Context c) { return dark(c) ? 0xFF09080F : 0xFFF6F5FC; }

    public static int fg(Context c) { return dark(c) ? Color.WHITE : Color.BLACK; }

    public static int grey(Context c) { return dark(c) ? 0xFF9A98AE : 0xFF77758A; }

    public static int card(Context c) { return dark(c) ? 0xFF17151F : 0xFFFFFFFF; }

    public static int line(Context c) { return dark(c) ? 0x26FFFFFF : 0x1A2B1B66; }

    public static int glass(Context c) { return dark(c) ? 0xA6141220 : 0xB8FFFFFF; }

    /** The violet-to-sky gradient used for highlights. */
    public static GradientDrawable aurora(float radius) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{BLUE, SKY});
        d.setCornerRadius(radius);
        return d;
    }

    /** Soft glow painted behind every screen. */
    public static android.graphics.drawable.Drawable backdrop(Context c) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, dark(c)
                ? new int[]{0xFF15102A, 0xFF09080F, 0xFF09080F} : new int[]{0xFFEDE8FF, 0xFFF6F5FC, 0xFFF6F5FC});
        return d;
    }

    /** A rounded card with a fine edge line, like frosted iOS panels. */
    public static GradientDrawable panel(Context c, float radius) {
        GradientDrawable d = round(card(c), radius);
        d.setStroke(Math.max(1, dp(c, 0.7f)), line(c));
        return d;
    }

    /** Paints text with the aurora gradient. */
    public static void shine(TextView t) {
        t.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            String last = null;
            @Override public boolean onPreDraw() {
                int now = t.getWidth();
                String txt = t.getText().toString();
                if (now > 0 && !txt.equals(last)) {
                    last = txt;
                    float tw = Math.min(now, t.getPaint().measureText(t.getText().toString()));
                    t.getPaint().setShader(new android.graphics.LinearGradient(0, 0, Math.max(1, tw), 0,
                            BLUE, SKY, android.graphics.Shader.TileMode.CLAMP));
                    t.invalidate();
                }
                return true;
            }
        });
    }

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
        TextView t = text(c, label, 15, dark(c) ? 0xFFC9BDFF : BLUE, true);
        GradientDrawable g = round(dark(c) ? 0x337B5CFF : 0x1F7B5CFF, dp(c, 20));
        g.setStroke(Math.max(1, dp(c, 0.7f)), 0x407B5CFF);
        t.setBackground(g);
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
