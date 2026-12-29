package com.shad.photosearch

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import kotlin.math.abs

/** A scale that is pulled left and right, with its zero in the middle or at the left. */
@SuppressLint("ClickableViewAccessibility", "ViewConstructor")
class Dial(c: Context, private val both: Boolean, start: Float, private val begin: () -> Unit, private val end: () -> Unit, private val move: (Float) -> Unit) : View(c) {
    private var v = start; private val d = resources.displayMetrics.density; private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD) }; private var lx = 0f
    init { layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(c, 58)) }
    override fun onTouchEvent(e: MotionEvent): Boolean { when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { lx = e.x; begin(); parent.requestDisallowInterceptTouchEvent(true) }; MotionEvent.ACTION_MOVE -> { val o = v; v = (v - (e.x - lx) / (width * 0.62f)).coerceIn(if (both) -1f else 0f, 1f); lx = e.x; if (abs(v) < 0.015f && abs(o) >= 0.015f) performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK); move(if (abs(v) < 0.012f) 0f else v); invalidate() }; MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> end() }; return true }
    override fun onDraw(cv: Canvas) { val mid = width / 2f; val gap = width * 0.62f / 50; val y = 40 * d; for (k in (if (both) -50 else 0)..50) { val x = mid + (k / 50f - v) * 50 * gap; if (x < 0 || x > width) continue; val big = k % 10 == 0; val fade = (1 - abs(x - mid) / mid).coerceIn(0f, 1f); p.color = Color.argb(((if (big) 230 else 120) * fade).toInt(), 255, 255, 255); p.strokeWidth = (if (big) 1.8f else 1.2f) * d; cv.drawLine(x, y, x, y + (if (big) 13 else 9) * d, p); if (k == 0) cv.drawCircle(x, y - 6 * d, 2.2f * d, p) }
        p.color = 0xFFB7F34D.toInt(); p.strokeWidth = 2.6f * d; cv.drawLine(mid, y - 4 * d, mid, y + 16 * d, p); p.textSize = 15 * d; cv.drawText((v * 100).toInt().toString(), mid, 20 * d, p) }
}

/** Left and right choose the colour, up and down how much of it. */
@SuppressLint("ClickableViewAccessibility", "ViewConstructor")
class HuePad(c: Context, private var h: Float, private var s: Float, private val begin: () -> Unit, private val end: () -> Unit, private val move: (Float, Float) -> Unit) : View(c) {
    private val d = resources.displayMetrics.density; private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val q = RectF()
    init { layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(c, 66)).apply { setMargins(Ui.dp(c, 16), 0, Ui.dp(c, 16), Ui.dp(c, 10)) }; contentDescription = "Colour and amount" }
    override fun onSizeChanged(w: Int, hh: Int, a: Int, b: Int) { q.set(8 * d, 4 * d, w - 8 * d, hh - 4 * d); val row = LinearGradient(q.left, 0f, q.right, 0f, IntArray(13) { Color.HSVToColor(floatArrayOf(it * 30f % 360, 0.85f, 1f)) }, null, Shader.TileMode.CLAMP); p.shader = ComposeShader(row, LinearGradient(0f, q.top, 0f, q.bottom, 0x0026282C, 0xFF26282C.toInt(), Shader.TileMode.CLAMP), PorterDuff.Mode.SRC_OVER) }
    override fun onTouchEvent(e: MotionEvent): Boolean { when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { begin(); parent.requestDisallowInterceptTouchEvent(true); at(e) }; MotionEvent.ACTION_MOVE -> at(e); MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> end() }; return true }
    private fun at(e: MotionEvent) { h = ((e.x - q.left) / q.width()).coerceIn(0f, 0.999f); s = (1 - (e.y - q.top) / q.height()).coerceIn(0f, 1f); if (s < 0.05f) s = 0f; move(h, s); invalidate() }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.WHITE; strokeWidth = 3 * d; setShadowLayer(3 * d, 0f, 0f, 0x99000000.toInt()) }
    override fun onDraw(c: Canvas) { c.drawRoundRect(q, 14 * d, 14 * d, p); c.drawCircle(q.left + h * q.width(), q.bottom - s * q.height(), 9 * d, ring) }
}

/** Touch the line to make a point, pull it, and pull it out at the side or press it twice to take it away. */
@SuppressLint("ClickableViewAccessibility", "ViewConstructor")
class CurveView(c: Context, private var pts: FloatArray, private val col: Int, private val begin: () -> Unit, private val end: () -> Unit, private val move: (FloatArray) -> Unit) : View(c) {
    private val d = resources.displayMetrics.density; private val p = Paint(Paint.ANTI_ALIAS_FLAG); private var grab = -1; private var tap = 0L; private var tapAt = -1
    private val box get() = RectF(24 * d, 12 * d, width - 24 * d, height - 12 * d)
    init { contentDescription = "Curve" }
    private fun set(x: List<Pair<Float, Float>>) { pts = FloatArray(x.size * 2) { if (it % 2 == 0) x[it / 2].first else x[it / 2].second }; move(pts); invalidate() }
    private fun list() = (0 until pts.size / 2).map { pts[it * 2] to pts[it * 2 + 1] }
    override fun onTouchEvent(e: MotionEvent): Boolean { val b = box; val x = ((e.x - b.left) / b.width()).coerceIn(0f, 1f); val y = ((b.bottom - e.y) / b.height()).coerceIn(0f, 1f)
        when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { begin(); parent.requestDisallowInterceptTouchEvent(true); val l = list(); val near = l.indices.minByOrNull { abs(l[it].first - x) * b.width() }!!; if (abs(l[near].first - x) * b.width() < 24 * d) { grab = near; if (tapAt == near && e.eventTime - tap < 320 && near in 1 until l.size - 1) { set(l.filterIndexed { i, _ -> i != near }); grab = -1; tapAt = -1 } else { tap = e.eventTime; tapAt = near } } else if (l.size < 9) { val i = l.indexOfFirst { it.first > x }; if (i > 0) { set(l.toMutableList().apply { add(i, x to y) }); grab = i } } }
            MotionEvent.ACTION_MOVE -> if (grab >= 0) { val l = list().toMutableList(); val last = l.size - 1; if (grab in 1 until last && (e.y < b.top - 36 * d || e.y > b.bottom + 36 * d)) { l.removeAt(grab); grab = -1 } else l[grab] = (if (grab == 0) x.coerceIn(0f, l[1].first - 0.03f) else if (grab == last) x.coerceIn(l[last - 1].first + 0.03f, 1f) else x.coerceIn(l[grab - 1].first + 0.03f, l[grab + 1].first - 0.03f)) to y; set(l) }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { grab = -1; end() } }; return true }
    override fun onDraw(c: Canvas) { val b = box; p.style = Paint.Style.FILL; p.color = 0xFF1A1C20.toInt(); c.drawRoundRect(b, 12 * d, 12 * d, p); p.style = Paint.Style.STROKE; p.strokeWidth = d; p.color = 0x26FFFFFF; for (k in 1..3) { c.drawLine(b.left + b.width() * k / 4, b.top, b.left + b.width() * k / 4, b.bottom, p); c.drawLine(b.left, b.top + b.height() * k / 4, b.right, b.top + b.height() * k / 4, p) }; c.drawLine(b.left, b.bottom, b.right, b.top, p)
        val t = Curve.table(pts); val q = Path(); for (k in 0..255) { val x = b.left + b.width() * k / 255f; val y = b.bottom - t[k] * b.height(); if (k == 0) q.moveTo(x, y) else q.lineTo(x, y) }; p.color = col; p.strokeWidth = 2.6f * d; c.drawPath(q, p); for ((x, y) in list()) { p.style = Paint.Style.FILL; p.color = 0xFF0E0F11.toInt(); c.drawCircle(b.left + x * b.width(), b.bottom - y * b.height(), 7 * d, p); p.style = Paint.Style.STROKE; p.color = col; c.drawCircle(b.left + x * b.width(), b.bottom - y * b.height(), 7 * d, p) } }
}
