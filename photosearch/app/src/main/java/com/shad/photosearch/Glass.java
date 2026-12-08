package com.shad.photosearch;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.RecordingCanvas;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;

/** A frosted bar: shows a blurred copy of whatever scrolls behind it. */
public class Glass extends FrameLayout {

    private final RenderNode node = new RenderNode("glass");
    private View behind;
    private float radius;

    public Glass(Context c) {
        super(c);
        setWillNotDraw(false);
        node.setRenderEffect(RenderEffect.createBlurEffect(50, 50, Shader.TileMode.CLAMP));
    }

    /** The view to blur. It must be a sibling of this bar, never a parent. */
    public void setBehind(View v) { behind = v; }

    public void setCorner(float r) {
        radius = r;
        setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius);
            }
        });
        setClipToOutline(true);
    }

    @Override protected void onDraw(Canvas canvas) {
        if (behind != null && canvas.isHardwareAccelerated() && getWidth() > 0 && getHeight() > 0) {
            node.setPosition(0, 0, getWidth(), getHeight());
            RecordingCanvas c = node.beginRecording();
            try {
                c.drawColor(Ui.bg(getContext()));
                c.translate(behind.getX() - getX(), behind.getY() - getY());
                behind.draw(c);
            } finally {
                node.endRecording();
            }
            canvas.drawRenderNode(node);
        }
        canvas.drawColor(Ui.glass(getContext()));
    }
}
