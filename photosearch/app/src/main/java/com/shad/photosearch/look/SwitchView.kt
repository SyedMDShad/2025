package com.shad.photosearch

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import android.widget.LinearLayout
import kotlin.math.abs
import kotlin.math.min
import com.shad.syed.core.*
import com.shad.syed.core.Ui

/** a real switch: the knob slides, and TalkBack says on or off */
class SwitchView(c: Context, private var on: Boolean, /** told at once, before the knob has arrived */ private val first: ((Boolean) -> Unit)? = null, private val change: (Boolean) -> Unit) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val sp = Sp(if (on) 1f else 0f, 430f, 0.74f); private val beat = Beat(this)
    init { layoutParams = LinearLayout.LayoutParams(Ui.dp(c, 52), Ui.dp(c, 44)); isClickable = true; isFocusable = true; setOnClickListener { on = !on; first?.invoke(on); sp.to = if (on) 1f else 0f; invalidate(); performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK); removeCallbacks(tell); postDelayed(tell, if (Motion.on) 330 else 0) } }
    private val tell: Runnable by lazy { Runnable { if (on != told) { told = on; change(on) } } }; private var told = on
    override fun onDetachedFromWindow() { removeCallbacks(tell); if (on != told) mainHandler.post(tell); super.onDetachedFromWindow() }   // never at once: this runs while the page is being taken apart
    override fun onInitializeAccessibilityNodeInfo(i: android.view.accessibility.AccessibilityNodeInfo) { super.onInitializeAccessibilityNodeInfo(i); i.className = "android.widget.Switch"; i.isCheckable = true; i.isChecked = on }
    /** the knob of the soft switch, for its surface and for the glass over it */
    private fun knob(): RectF { val d = resources.displayMetrics.density; val x = (width - 50 * d) / 2 + 4 * d + 20 * d * sp.x.coerceIn(0f, 1f); val y = height / 2f - 11 * d; return RectF(x, y, x + 22 * d, y + 22 * d) }
    @android.annotation.SuppressLint("ClickableViewAccessibility") override fun onTouchEvent(e: android.view.MotionEvent): Boolean { if (Soft.lens) Lens.touch(this, e, true) { knob() }; return super.onTouchEvent(e) }
    private fun soft(cv: Canvas, l: Look) { val d = resources.displayMetrics.density; val x = (width - 50 * d) / 2; val y = height / 2f; Soft.well(cv, RectF(x, y - 15 * d, x + 50 * d, y + 15 * d), 15 * d, 3 * d, l); val k = knob(); val t = sp.x.coerceIn(0f, 1f); Soft.up(cv, k, 11 * d, 2.2f * d, l); if (t > 0f) { p.shader = null; p.color = Look.alpha(l.fill1, (255 * t).toInt()); cv.drawCircle(k.centerX(), k.centerY(), 11 * d, p) } }
    override fun onDraw(cv: Canvas) { beat.start(); val more = sp.step(beat.dt); if (Soft.on) { soft(cv, AppTheme.look!!); if (more && Soft.lens) Lens.follow(this, knob()); beat.end(more); return }; val pos = sp.x.coerceIn(0f, 1f); val d = resources.displayMetrics.density; val w = 50 * d; val h = 30 * d; val x = (width - w) / 2; val y = (height - h) / 2; val r = minOf(h / 2, (AppTheme.look?.chip ?: 99) * d); val b = RectF(x, y, x + w, y + h)
        p.color = Ui.track; cv.drawRoundRect(b, r, r, p); p.color = Ui.stroke; p.style = Paint.Style.STROKE; p.strokeWidth = d; cv.drawRoundRect(b, r, r, p); p.style = Paint.Style.FILL
        if (pos > 0) { p.wash(LinearGradient(b.left, 0f, b.right, 0f, Ui.fill1, Ui.fill2, Shader.TileMode.CLAMP)); p.alpha = (255 * pos).toInt(); cv.drawRoundRect(b, r, r, p); p.shader = null; p.alpha = 255 }
        val k = h - 7 * d; val long = min(9 * d, abs(sp.v) * 1.1f * d); val kx = x + 3.5f * d + (w - k - long - 7 * d) * pos; val kr = minOf(k / 2, maxOf(0f, r - 3 * d)); p.color = if (pos > 0.5f) Ui.onFill else if (Ui.dark) 0xFFE4E4EA.toInt() else Color.WHITE; if (!Ui.dark) p.setShadowLayer(2 * d, 0f, d, 0x33000000); cv.drawRoundRect(RectF(kx, y + 3.5f * d + long * 0.12f, kx + k + long, y + 3.5f * d + k - long * 0.12f), kr, kr, p); p.clearShadowLayer(); beat.end(more) }
}
