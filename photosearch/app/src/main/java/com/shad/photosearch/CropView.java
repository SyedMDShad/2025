package com.shad.photosearch;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** A crop frame over the picture. The frame is kept as fractions (0..1) of the picture. */
public class CropView extends View {

    public final RectF crop = new RectF(0, 0, 1, 1);
    private final RectF picture = new RectF();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float aspect, lastX, lastY;
    private int grab;

    public CropView(Context c) { super(c); }

    /** Tell the view how big the picture is, so it can find where it is drawn. */
    public void setPicture(int w, int h) {
        aspect = (float) w / h;
        crop.set(0, 0, 1, 1);
        invalidate();
    }

    /** Largest centred frame with the given width / height. */
    public void setRatio(float ratio) {
        float w = 1, h = aspect / ratio;
        if (h > 1) {
            w = ratio / aspect;
            h = 1;
        }
        crop.set((1 - w) / 2, (1 - h) / 2, (1 + w) / 2, (1 + h) / 2);
        invalidate();
    }

    private void place() {
        float w = getWidth(), h = w / aspect;
        if (h > getHeight()) {
            h = getHeight();
            w = h * aspect;
        }
        picture.set((getWidth() - w) / 2, (getHeight() - h) / 2, (getWidth() + w) / 2, (getHeight() + h) / 2);
    }

    private RectF frame() {
        return new RectF(picture.left + crop.left * picture.width(), picture.top + crop.top * picture.height(),
                picture.left + crop.right * picture.width(), picture.top + crop.bottom * picture.height());
    }

    @Override protected void onDraw(Canvas c) {
        if (aspect == 0) return;
        place();
        RectF f = frame();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x99000000);
        c.drawRect(picture.left, picture.top, picture.right, f.top, paint);
        c.drawRect(picture.left, f.bottom, picture.right, picture.bottom, paint);
        c.drawRect(picture.left, f.top, f.left, f.bottom, paint);
        c.drawRect(f.right, f.top, picture.right, f.bottom, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(0xFFFFFFFF);
        paint.setStrokeWidth(Ui.dp(getContext(), 1));
        c.drawRect(f, paint);
        for (int i = 1; i < 3; i++) {
            c.drawLine(f.left + f.width() * i / 3, f.top, f.left + f.width() * i / 3, f.bottom, paint);
            c.drawLine(f.left, f.top + f.height() * i / 3, f.right, f.top + f.height() * i / 3, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        float r = Ui.dp(getContext(), 7);
        c.drawCircle(f.left, f.top, r, paint);
        c.drawCircle(f.right, f.top, r, paint);
        c.drawCircle(f.left, f.bottom, r, paint);
        c.drawCircle(f.right, f.bottom, r, paint);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (aspect == 0) return false;
        place();
        float x = e.getX(), y = e.getY();
        RectF f = frame();
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            float near = Ui.dp(getContext(), 36);
            int h = Math.abs(x - f.left) < near ? 1 : Math.abs(x - f.right) < near ? 2 : 0;
            int v = Math.abs(y - f.top) < near ? 4 : Math.abs(y - f.bottom) < near ? 8 : 0;
            grab = h | v;
            if (grab == 0 && f.contains(x, y)) grab = 16;
        } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
            float dx = (x - lastX) / picture.width(), dy = (y - lastY) / picture.height();
            if (grab == 16) {
                crop.offset(Math.max(-crop.left, Math.min(1 - crop.right, dx)),
                        Math.max(-crop.top, Math.min(1 - crop.bottom, dy)));
            } else {
                if ((grab & 1) != 0) crop.left = Math.max(0, Math.min(crop.right - 0.1f, crop.left + dx));
                if ((grab & 2) != 0) crop.right = Math.min(1, Math.max(crop.left + 0.1f, crop.right + dx));
                if ((grab & 4) != 0) crop.top = Math.max(0, Math.min(crop.bottom - 0.1f, crop.top + dy));
                if ((grab & 8) != 0) crop.bottom = Math.min(1, Math.max(crop.top + 0.1f, crop.bottom + dy));
            }
            invalidate();
        }
        lastX = x;
        lastY = y;
        return true;
    }
}
