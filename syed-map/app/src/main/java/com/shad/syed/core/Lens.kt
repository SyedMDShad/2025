package com.shad.syed.core

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.drawable.Drawable
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import androidx.annotation.RequiresApi
import kotlin.math.max
import kotlin.math.min

/**
 * The glass of the two "Soft glass" styles: the control under the finger grows a little and turns to clear glass, which makes what is
 * under it larger and bends it at the edge. It lies over the window only while the finger is down; at rest nothing of it is there.
 */
object Lens {
    private var pane: Any? = null; private var wait: Runnable? = null
    /** [soon]: at once; else after a moment, so that the start of a scroll does not flash. [spot]: a part of the view, the knob of a slider */
    fun touch(v: View, e: MotionEvent, soon: Boolean = false, spot: (() -> RectF?)? = null) { if (android.os.Build.VERSION.SDK_INT < 33 || !v.isHardwareAccelerated) return
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { drop(v); val r = Runnable { wait = null; show(v, spot) }; wait = r; if (soon) v.post(r) else v.postDelayed(r, 70) }
            MotionEvent.ACTION_MOVE -> if (spot != null) v.post { if (android.os.Build.VERSION.SDK_INT >= 33) (pane as? Pane)?.let { p -> if (p.v === v) spot()?.let { p.at(it) } } }
            MotionEvent.ACTION_UP -> { val r = wait; if (r != null) { drop(v); r.run() }; leave() }
            MotionEvent.ACTION_CANCEL -> { drop(v); leave() } } }
    /** the same for the pages of the map, which are drawn with Compose: the finger is down, up, or a scroll took it over */
    fun down(v: View, spot: () -> RectF?) { if (android.os.Build.VERSION.SDK_INT < 33 || !v.isHardwareAccelerated) return; drop(v); val r = Runnable { wait = null; show(v, spot) }; wait = r; v.postDelayed(r, 70) }
    fun up(v: View, tapped: Boolean) { val r = wait; drop(v); if (tapped && r != null) r.run(); leave() }
    private fun drop(v: View) { wait?.let { v.removeCallbacks(it) }; wait = null }
    private fun leave() { if (android.os.Build.VERSION.SDK_INT >= 33) (pane as? Pane)?.leave() }
    /** the part moves by itself, for example to the next button of a bar */
    fun follow(v: View, r: RectF) { if (android.os.Build.VERSION.SDK_INT >= 33) (pane as? Pane)?.let { if (it.v === v) { val q = RectF(r); v.post { it.at(q) } } } }
    @RequiresApi(33) private fun show(v: View, spot: (() -> RectF?)?) { (pane as? Pane)?.gone(); pane = null; if (!v.isAttachedToWindow) return; val decor = v.rootView as? ViewGroup ?: return; val under = decor.findViewById<View>(android.R.id.content) ?: return
        val r = spot?.invoke() ?: RectF(0f, 0f, v.width.toFloat(), v.height.toFloat()); if (r.width() < 2 || r.height() < 2 || r.height() > 260 * Soft.d) return
        val bg = v.background as? SoftBg; val q = min(r.width(), r.height()) / 2; val rad = if (spot != null) q else if (bg != null) bg.corner else min(q, 24 * Soft.d)
        pane = Pane(v, decor, under, rad, if (spot == null) bg?.fill ?: 0 else 0) { if (pane === it) pane = null }.apply { at(r); enter() } }
}

@RequiresApi(33)
private class Pane(val v: View, private val decor: ViewGroup, private val under: View, private val rad: Float, /** the colour of a filled button, 0 = clear */ private val fill: Int, private val done: (Pane) -> Unit) : Drawable() {
    private val d = Soft.d; private val r = RectF(); private var t = 0f; private var an: ValueAnimator? = null; private var leaving = false; private val node = RenderNode("glass"); private val p = Paint(Paint.ANTI_ALIAS_FLAG); private var bad = false
    private val sh = try { RuntimeShader(CODE) } catch (_: Throwable) { bad = true; null }; private val dark = AppTheme.look?.dark != false
    fun at(b: RectF) { val a = IntArray(2); v.getLocationInWindow(a); r.set(b); r.offset(a[0].toFloat(), a[1].toFloat()); invalidateSelf() }
    fun enter() { decor.overlay.add(this); setBounds(0, 0, decor.width, decor.height); run(1f, 150) }
    /** a short touch: it still comes up fully before it goes */
    fun leave() { if (leaving) return; leaving = true; if (an?.isRunning != true) run(0f, 200) }
    fun gone() { an?.removeAllUpdateListeners(); an?.removeAllListeners(); an?.cancel(); decor.overlay.remove(this); node.discardDisplayList(); done(this) }
    private fun run(to: Float, ms: Long) { an = ValueAnimator.ofFloat(t, to).apply { duration = ms; interpolator = DecelerateInterpolator(); addUpdateListener { t = it.animatedValue as Float; invalidateSelf() }
        addListener(object : android.animation.AnimatorListenerAdapter() { override fun onAnimationEnd(x: android.animation.Animator) { if (to == 0f || !decor.isAttachedToWindow) gone() else if (leaving) run(0f, 200) } }); start() } }
    override fun draw(c: Canvas) { val s = sh ?: return; if (bad || t <= 0f || !c.isHardwareAccelerated) return; val g = 8 * d * t; val m = 36 * d; val x = (r.left - g - m).toInt(); val y = (r.top - g - m).toInt(); val w = (r.width() + 2 * (g + m)).toInt(); val h = (r.height() + 2 * (g + m)).toInt(); val long = max(r.width(), r.height())
        try { s.setFloatUniform("size", w.toFloat(), h.toFloat()); s.setFloatUniform("box", r.width() / 2 + g, r.height() / 2 + g); s.setFloatUniform("rad", min(rad + g, min(r.width(), r.height()) / 2 + g)); s.setFloatUniform("t", t); s.setFloatUniform("dp", d); s.setFloatUniform("mag", 1f + min(0.12f, 14 * d / long)); s.setFloatUniform("dark", if (dark) 1f else 0f); s.setFloatUniform("tint", if (fill != 0) 1f else 0f)
            node.setPosition(x, y, x + w, y + h); node.setRenderEffect(RenderEffect.createRuntimeShaderEffect(s, "content")); val rc = node.beginRecording()
            try { rc.translate(-x.toFloat(), -y.toFloat()); val a = IntArray(2); under.getLocationInWindow(a); rc.save(); rc.translate(a[0].toFloat(), a[1].toFloat()); under.draw(rc); rc.restore()
                if (fill != 0) { p.color = fill; val b = RectF(r).apply { inset(-g, -g) }; rc.drawRoundRect(b, rad + g, rad + g, p); rc.translate(r.left, r.top); face(rc) } } finally { node.endRecording() }
            c.drawRenderNode(node) } catch (e: Throwable) { bad = true; android.util.Log.w("BdMap", "glass", e) } }
    /** only the word or the icon of a filled button, without its surface */
    private fun face(c: Canvas) { if (v is ViewGroup) for (i in 0 until v.childCount) { val k = v.getChildAt(i); if (k.visibility != View.VISIBLE) continue; c.save(); c.translate((k.left - v.scrollX).toFloat(), (k.top - v.scrollY).toFloat()); k.draw(c); c.restore() }
        else if (v is android.widget.TextView) v.layout?.let { c.save(); c.translate((v.totalPaddingLeft - v.scrollX).toFloat(), v.totalPaddingTop.toFloat()); it.draw(c); c.restore() } }
    override fun setAlpha(a: Int) {}
    override fun setColorFilter(f: ColorFilter?) {}
    @Deprecated("x") override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
    companion object { const val CODE = """
uniform shader content; uniform float2 size; uniform float2 box; uniform float rad; uniform float t; uniform float dp; uniform float mag; uniform float dark; uniform float tint;
float edge(float2 q) { float2 a = abs(q) - box + rad; return length(max(a, float2(0.0))) + min(max(a.x, a.y), 0.0) - rad; }
float sq(float x) { return x * x; }
half4 main(float2 at) {
    float2 q = at - size * 0.5; float sd = edge(q); float3 deep = mix(float3(0.274, 0.329, 0.451), float3(0.0), dark);
    float sh = (1.0 - smoothstep(-10.0 * dp, 16.0 * dp, edge(q - float2(0.0, 7.0 * dp)))) * mix(0.34, 0.55, dark) * t;
    half4 shade = half4(half3(deep * sh), half(sh)); if (sd > 0.5) return shade;
    float d = max(-sd, 0.0); float2 a = abs(q) - box + rad; float2 m = max(a, float2(0.0));
    float2 n = (a.x > 0.0 && a.y > 0.0) ? m / max(length(m), 0.001) : ((a.x > a.y) ? float2(1.0, 0.0) : float2(0.0, 1.0)); n = n * sign(q);
    float bz = min(rad, 0.84 * min(box.x, box.y)); float f = pow(clamp(1.0 - d / bz, 0.0, 1.0), 2.2);
    float2 s = size * 0.5 + q / mix(1.0, mag, t); float2 bend = n * f * 12.0 * dp * t;
    half4 g = content.eval(s + bend * 1.1); float al = float(g.a); float3 o = float3(float(content.eval(s + bend).r), float(g.g), float(content.eval(s + bend * 1.22).b)); float3 white = float3(al);
    o = mix(o, white, mix(0.20, 0.04, max(dark, tint)) * t);
    float y = (q.y + box.y) / (2.0 * box.y);
    o = mix(o, white, mix(mix(0.42, 0.20, dark), 0.30, tint) * pow(clamp(1.0 - y / 0.55, 0.0, 1.0), 1.5) * clamp(d / (3.0 * dp), 0.0, 1.0) * t);
    float up = n.x * 0.6 + n.y * 0.8;
    o = mix(o, deep * al, pow(f, 1.5) * mix(0.20, 0.30, dark) * clamp(up, 0.0, 1.0) * t);
    o = mix(o, white, exp(-sq((d - 1.6 * dp) / (1.1 * dp))) * (0.25 + 0.75 * up * up) * mix(1.0, 0.85, dark) * t);
    o = mix(o, white, exp(-sq((d - 5.0 * dp) / (2.6 * dp))) * sq(clamp(-up, 0.0, 1.0)) * 0.45 * t);
    o = mix(o, float3(0.353, 0.408, 0.549) * al, exp(-sq(d / (0.7 * dp))) * 0.35 * (1.0 - dark) * t);
    return mix(shade, half4(half3(o), half(al)), half(clamp(0.5 - sd, 0.0, 1.0)));
}""" }
}
