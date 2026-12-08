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

    public static final int BLUE = 0xFF0A84FF, RED = 0xFFFF453A;

    private Ui() { }

    public static boolean dark(Context c) {
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    public static int bg(Context c) { return dark(c) ? Color.BLACK : Color.WHITE; }

    public static int fg(Context c) { return dark(c) ? Color.WHITE : Color.BLACK; }

    public static int grey(Context c) { return 0xFF8E8E93; }

    public static int card(Context c) { return dark(c) ? 0xFF1C1C1E : 0xFFF2F2F7; }

    public static int glass(Context c) { return dark(c) ? 0xB8161618 : 0xC4F9F9F9; }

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
        t.setBackground(round(dark(c) ? 0x593A3A3C : 0x99E5E5EA, dp(c, 20)));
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
        float r = dp(c, 24);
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
