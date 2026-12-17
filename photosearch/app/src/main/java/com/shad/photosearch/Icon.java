package com.shad.photosearch;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/** Our own thin line icons, drawn on a 24 x 24 grid. */
public class Icon extends Drawable {

    public static final int LIBRARY = 0, ALBUMS = 1, SEARCH = 2, BACK = 3, SHARE = 4, HEART = 5, HEART_FILLED = 6,
            INFO = 7, EDIT = 8, TRASH = 9, PLAY = 10, MORE = 11, CHECK = 12, TOOLS = 13;

    private final int kind;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public Icon(int kind, int color) {
        this.kind = kind;
        paint.setColor(color);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
    }

    @Override public void draw(Canvas c) {
        c.save();
        float s = Math.min(getBounds().width(), getBounds().height()) / 24f;
        c.translate(getBounds().exactCenterX() - 12 * s, getBounds().exactCenterY() - 12 * s);
        c.scale(s, s);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.8f);
        Path p = new Path();
        switch (kind) {
            case LIBRARY:
                c.drawRoundRect(new RectF(3, 7, 21, 21), 3, 3, paint);
                c.drawLine(6, 3.5f, 18, 3.5f, paint);
                p.moveTo(5, 19);
                p.lineTo(10, 13);
                p.lineTo(13, 16);
                p.lineTo(16, 13);
                p.lineTo(20, 18);
                break;
            case ALBUMS:
                for (int x = 0; x < 2; x++) {
                    for (int y = 0; y < 2; y++) {
                        c.drawRoundRect(new RectF(3 + x * 10, 3 + y * 10, 11 + x * 10, 11 + y * 10), 2, 2, paint);
                    }
                }
                break;
            case TOOLS:
                // A magic wand with two sparkles.
                c.drawLine(4, 20, 14, 10, paint);
                c.drawLine(13, 8.5f, 15.5f, 11, paint);
                p.moveTo(17, 2.5f); p.lineTo(18, 5.5f); p.lineTo(21, 6.5f); p.lineTo(18, 7.5f);
                p.lineTo(17, 10.5f); p.lineTo(16, 7.5f); p.lineTo(13, 6.5f); p.lineTo(16, 5.5f); p.close();
                c.drawLine(7, 4, 7, 8, paint);
                c.drawLine(5, 6, 9, 6, paint);
                break;
            case SEARCH:
                c.drawCircle(10, 10, 6.5f, paint);
                c.drawLine(15, 15, 21, 21, paint);
                break;
            case BACK:
                p.moveTo(15, 4);
                p.lineTo(7, 12);
                p.lineTo(15, 20);
                break;
            case SHARE:
                p.moveTo(8, 9);
                p.lineTo(5, 9);
                p.lineTo(5, 21);
                p.lineTo(19, 21);
                p.lineTo(19, 9);
                p.lineTo(16, 9);
                c.drawLine(12, 3, 12, 15, paint);
                c.drawLine(8, 7, 12, 3, paint);
                c.drawLine(16, 7, 12, 3, paint);
                break;
            case HEART:
            case HEART_FILLED:
                p.moveTo(12, 20);
                p.cubicTo(5, 15.5f, 2.5f, 12, 3.2f, 8.5f);
                p.cubicTo(4.2f, 4, 9.8f, 3, 12, 7.5f);
                p.cubicTo(14.2f, 3, 19.8f, 4, 20.8f, 8.5f);
                p.cubicTo(21.5f, 12, 19, 15.5f, 12, 20);
                p.close();
                if (kind == HEART_FILLED) paint.setStyle(Paint.Style.FILL_AND_STROKE);
                break;
            case INFO:
                c.drawCircle(12, 12, 9, paint);
                c.drawLine(12, 11, 12, 16.5f, paint);
                c.drawLine(12, 7.5f, 12, 7.6f, paint);
                break;
            case EDIT:
                c.drawLine(3, 7, 21, 7, paint);
                c.drawLine(3, 17, 21, 17, paint);
                paint.setStyle(Paint.Style.FILL);
                c.drawCircle(9, 7, 3, paint);
                c.drawCircle(15, 17, 3, paint);
                break;
            case TRASH:
                c.drawLine(4, 6, 20, 6, paint);
                c.drawLine(9, 3, 15, 3, paint);
                p.moveTo(6, 6);
                p.lineTo(7, 21);
                p.lineTo(17, 21);
                p.lineTo(18, 6);
                c.drawLine(10, 10, 10.3f, 17, paint);
                c.drawLine(14, 10, 13.7f, 17, paint);
                break;
            case PLAY:
                p.moveTo(8, 5);
                p.lineTo(19, 12);
                p.lineTo(8, 19);
                p.close();
                paint.setStyle(Paint.Style.FILL_AND_STROKE);
                break;
            case MORE:
                paint.setStyle(Paint.Style.FILL);
                for (int i = 0; i < 3; i++) c.drawCircle(5 + 7 * i, 12, 1.8f, paint);
                break;
            case CHECK:
                paint.setStyle(Paint.Style.FILL);
                int colour = paint.getColor();
                c.drawCircle(12, 12, 11, paint);
                paint.setColor(0xFFFFFFFF);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2.4f);
                c.drawLine(7, 12.5f, 10.5f, 16, paint);
                c.drawLine(10.5f, 16, 17, 8.5f, paint);
                paint.setColor(colour);
                break;
        }
        c.drawPath(p, paint);
        c.restore();
    }

    @Override public int getIntrinsicWidth() { return 72; }

    @Override public int getIntrinsicHeight() { return 72; }

    @Override public void setAlpha(int a) { paint.setAlpha(a); }

    @Override public void setColorFilter(ColorFilter f) { paint.setColorFilter(f); }

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
