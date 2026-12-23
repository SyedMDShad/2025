package com.shad.photosearch;

import android.content.Context;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.widget.ImageView;

/** Pinch, double tap and drag to zoom; swipe down to close. */
public class ZoomView extends ImageView {

    private final Matrix matrix = new Matrix();
    private final ScaleGestureDetector scaler;
    private final GestureDetector gestures;
    private float zoom = 1f;
    private boolean closing;
    private float startY, startX;
    /** How far the picture was pulled down to close, 0 to 1. */
    java.util.function.Consumer<Float> drag;
    private Runnable tap, close;

    public ZoomView(Context c) {
        super(c);
        setScaleType(ScaleType.MATRIX);
        scaler = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector d) {
                scaleBy(d.getScaleFactor(), d.getFocusX(), d.getFocusY());
                return true;
            }
        });
        gestures = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }

            @Override public boolean onSingleTapConfirmed(MotionEvent e) {
                if (tap != null) tap.run();
                return true;
            }

            @Override public boolean onDoubleTap(MotionEvent e) {
                glide(zoom > 1.05f ? 1f : 3f, e.getX(), e.getY());
                return true;
            }

            @Override public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                if (zoom > 1.01f) {
                    matrix.postTranslate(-dx, -dy);
                    keepInside();
                }
                return true;
            }
        });
    }

    public void setActions(Runnable onTap, Runnable onClose) {
        tap = onTap;
        close = onClose;
    }

    public float zoom() { return zoom; }

    private void scaleBy(float factor, float x, float y) {
        float next = Math.max(1f, Math.min(8f, zoom * factor));
        matrix.postScale(next / zoom, next / zoom, x, y);
        zoom = next;
        keepInside();
    }

    /** Zooms to a size in one soft movement. */
    private void glide(float to, float x, float y) {
        android.animation.ValueAnimator v = android.animation.ValueAnimator.ofFloat(zoom, to);
        v.setDuration(230);
        v.setInterpolator(new android.view.animation.DecelerateInterpolator(1.7f));
        v.addUpdateListener(q -> { scaleBy((float) q.getAnimatedValue() / zoom, x, y); if (to == 1f && q.getAnimatedFraction() >= 1f) fit(); });
        v.start();
    }

    private void fit() {
        Drawable d = getDrawable();
        if (d == null || getWidth() == 0 || d.getIntrinsicWidth() <= 0) return;
        float s = Math.min((float) getWidth() / d.getIntrinsicWidth(), (float) getHeight() / d.getIntrinsicHeight());
        matrix.setScale(s, s);
        matrix.postTranslate((getWidth() - d.getIntrinsicWidth() * s) / 2,
                (getHeight() - d.getIntrinsicHeight() * s) / 2);
        zoom = 1f;
        setImageMatrix(matrix);
    }

    private void keepInside() {
        Drawable d = getDrawable();
        if (d == null) return;
        RectF r = new RectF(0, 0, d.getIntrinsicWidth(), d.getIntrinsicHeight());
        matrix.mapRect(r);
        float dx = r.width() <= getWidth() ? (getWidth() - r.width()) / 2 - r.left
                : r.left > 0 ? -r.left : r.right < getWidth() ? getWidth() - r.right : 0;
        float dy = r.height() <= getHeight() ? (getHeight() - r.height()) / 2 - r.top
                : r.top > 0 ? -r.top : r.bottom < getHeight() ? getHeight() - r.bottom : 0;
        matrix.postTranslate(dx, dy);
        setImageMatrix(matrix);
    }

    @Override public void setImageDrawable(Drawable d) {
        Drawable old = getDrawable();
        super.setImageDrawable(d);
        if (scaler == null) return;
        // The sharp picture takes the place of the small one while the finger zooms: the zoom stays.
        if (zoom > 1.01f && old != null && d != null && old.getIntrinsicWidth() > 0 && d.getIntrinsicWidth() > 0
                && Math.abs(old.getIntrinsicWidth() / (float) old.getIntrinsicHeight() - d.getIntrinsicWidth() / (float) d.getIntrinsicHeight()) < 0.02f) {
            matrix.preScale(old.getIntrinsicWidth() / (float) d.getIntrinsicWidth(), old.getIntrinsicHeight() / (float) d.getIntrinsicHeight());
            keepInside();
        } else fit();
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { fit(); }

    @Override public boolean onTouchEvent(MotionEvent e) {
        scaler.onTouchEvent(e);
        gestures.onTouchEvent(e);
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            startY = e.getRawY();
            startX = e.getRawX();
            closing = false;
        }
        // Stop the pager from swiping while zoomed or pinching.
        if (zoom > 1.01f || e.getPointerCount() > 1) {
            getParent().requestDisallowInterceptTouchEvent(true);
        } else if (action == MotionEvent.ACTION_MOVE) {
            float down = e.getRawY() - startY;
            if (down > Ui.dp(getContext(), 24) || closing) {
                closing = true;
                getParent().requestDisallowInterceptTouchEvent(true);
                float y = Math.max(0, down), k = 1 - Math.min(0.35f, y / Math.max(1, getHeight()) * 0.6f);
                setTranslationY(y); setTranslationX(e.getRawX() - startX); setScaleX(k); setScaleY(k);
                if (drag != null) drag.accept(Math.min(1f, y / (getHeight() * 0.5f)));
            }
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (closing && getTranslationY() > Ui.dp(getContext(), 120) && close != null) close.run();
            else if (closing) { animate().translationY(0).translationX(0).scaleX(1).scaleY(1).setDuration(200).start(); if (drag != null) drag.accept(0f); }
            closing = false;
        }
        return true;
    }
}
