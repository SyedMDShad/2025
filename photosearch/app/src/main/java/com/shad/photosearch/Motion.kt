package com.shad.photosearch

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.Picture
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * The movement of the whole app, in one place. Everything here moves only while it is drawn on the screen and stops by itself,
 * and it jumps straight to the end when "Remove animations" is on in the phone's settings.
 */
object Motion {
    val on get() = ValueAnimator.areAnimatorsEnabled()
    private var at = 0L; private var scale = 1f
    /** the animation speed chosen in the phone's developer settings */
    fun scale(c: Context): Float { val n = SystemClock.uptimeMillis(); if (at == 0L || n - at > 2000) { at = n; scale = try { Settings.Global.getFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) } catch (_: Exception) { 1f } }; return scale }
    fun out(t: Float): Float { val q = 1f - t.coerceIn(0f, 1f); return 1f - q * q * q }
    fun inOut(t: Float): Float { val x = t.coerceIn(0f, 1f); return x * x * (3 - 2 * x) }
    fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
    fun mix(a: Int, b: Int, t: Float): Int { val q = t.coerceIn(0f, 1f); fun ch(s: Int) = (((a ushr s) and 255) + (((b ushr s) and 255) - ((a ushr s) and 255)) * q).toInt()
        return (ch(24) shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0) }
}

/** A value on a spring. [stiff] says how fast, [damp] how little it swings (1 = not at all). */
class Sp(var x: Float = 0f, private val stiff: Float = 320f, private val damp: Float = 0.8f) {
    var to = x; var v = 0f; private set
    fun jump(t: Float) { x = t; to = t; v = 0f }
    /** true while it still moves; [dt] in seconds, below zero = go to the end at once */
    fun step(dt: Float): Boolean {
        if (x == to && v == 0f) return false; if (dt < 0f) { jump(to); return false }
        var left = dt; val c = 2 * damp * sqrt(stiff)
        while (left > 0f) { val h = min(left, 0.004f); v += (stiff * (to - x) - c * v) * h; x += v * h; left -= h }
        val near = 0.0012f * max(1f, abs(to)); if (abs(to - x) < near && abs(v) < near * 12) { jump(to); return false }
        return true
    }
}

/** The clock of one view: asks for the next picture only while something still moves. */
class Beat(private val v: View) {
    private var last = 0L; var dt = 0f; private set
    fun start() { val n = SystemClock.uptimeMillis(); val s = Motion.scale(v.context); dt = if (!Motion.on || s <= 0f) -1f else (if (last == 0L) 16L else (n - last).coerceIn(1L, 60L)) / 1000f / s; last = n }
    fun end(more: Boolean) { if (more) v.postInvalidateOnAnimation() else last = 0L }
}

/** Writes texts that change: only the digits that are new roll, one after the other; a word slides up and gives way to the next one. */
class Roller {
    private class S(var old: String, var now: String) { var t = 99f; var up = true }
    private val all = HashMap<String, S>()
    /** true while it moves. [word] = the whole text changes at once */
    fun draw(c: Canvas, key: String, s: String, x: Float, y: Float, p: Paint, dt: Float, word: Boolean = false): Boolean {
        val o = all[key]
        if (o == null) { all[key] = S(s, s); c.drawText(s, x, y, p); return false }
        if (o.now != s) { o.old = o.now; o.now = s; o.t = 0f; o.up = num(s) >= num(o.old) }
        val n = max(o.old.length, s.length); val end = if (word) 0.28f else 0.36f + 0.04f * n
        if (dt < 0f || o.t >= end || o.old == s) { o.t = 99f; o.old = s; c.drawText(s, x, y, p); return false }
        o.t += dt
        val al = p.textAlign; val a0 = p.alpha; val size = p.textSize; val h = size * 0.95f; val wN = p.measureText(s); val wO = p.measureText(o.old); p.textAlign = Paint.Align.LEFT
        fun left(w: Float) = when (al) { Paint.Align.RIGHT -> x - w; Paint.Align.CENTER -> x - w / 2; else -> x }
        c.save(); c.clipRect(min(left(wN), left(wO)) - size, y - size * 1.02f, max(left(wN) + wN, left(wO) + wO) + size, y + size * 0.3f)
        if (word) { val q = Motion.out(o.t / end); p.alpha = (a0 * (1 - q) * (1 - q)).toInt(); c.drawText(o.old, left(wO), y - h * 0.6f * q, p); p.alpha = (a0 * q).toInt(); c.drawText(s, left(wN), y + h * 0.6f * (1 - q), p) }
        else { var k = 0; val e0 = Motion.out(o.t / 0.3f); val xO = FloatArray(o.old.length + 1); val xN = FloatArray(s.length + 1); for (i in o.old.indices) xO[i + 1] = p.measureText(o.old, 0, i + 1); for (i in s.indices) xN[i + 1] = p.measureText(s, 0, i + 1)
            for (i in n downTo 1) { val a = if (i <= o.old.length) o.old[o.old.length - i] else null; val b = if (i <= s.length) s[s.length - i] else null
                val pa = if (a != null) left(wO) + xO[o.old.length - i] else 0f; val pb = if (b != null) left(wN) + xN[s.length - i] else 0f
                if (a == b && a != null) { p.alpha = a0; c.drawText(a.toString(), Motion.mix(pa, pb, e0), y, p); continue }
                val q = Motion.out((o.t - 0.04f * k++) / 0.34f); val d = if (o.up) 1f else -1f
                if (a != null) { p.alpha = (a0 * (1 - q)).toInt(); c.drawText(a.toString(), if (b != null) Motion.mix(pa, pb, e0) else pa, y - d * h * q, p) }
                if (b != null) { p.alpha = (a0 * min(1f, q * 1.3f)).toInt(); c.drawText(b.toString(), if (a != null) Motion.mix(pa, pb, e0) else pb, y + d * h * (1 - q), p) } } }
        c.restore(); p.textAlign = al; p.alpha = a0; return true
    }
    private fun num(s: String): Double { val m = NUM.find(s) ?: return 0.0; val f = when { "GB" in s -> 1e9; "MB" in s -> 1e6; "KB" in s -> 1e3; else -> 1.0 }; return (m.value.replace(",", "").toDoubleOrNull() ?: 0.0) * f }
    private companion object { val NUM = Regex("[0-9][0-9.,]*") }
}

/** One line of a number whose digits roll. It gets smaller before its unit would be cut. */
class RollText(c: Context, sp: Float, col: Int = Ui.text) : View(c) {
    private val size = sp * c.resources.displayMetrics.scaledDensity; private val roll = Roller(); private val beat = Beat(this)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); fontFeatureSettings = "tnum" }
    var align: Paint.Align = Paint.Align.LEFT
    var text: String = "0"; set(v) { if (v == field) return; field = v; contentDescription = v; invalidate() }
    init { contentDescription = text }
    override fun onMeasure(w: Int, h: Int) { p.textSize = size; setMeasuredDimension(resolveSize(p.measureText(text).toInt() + 2, w), (size * 1.3f).toInt()) }
    override fun onDraw(cv: Canvas) { beat.start(); p.textSize = size; val room = width - 6 * resources.displayMetrics.density; val m = p.measureText(text); if (m > room && m > 0) p.textSize = size * room / m   // never right against its neighbour
        val x = when (align) { Paint.Align.CENTER -> width / 2f; Paint.Align.RIGHT -> width.toFloat(); else -> 0f }; p.textAlign = align; beat.end(roll.draw(cv, "", text, x, height * 0.79f, p, beat.dt)) }
}

/** A round mark that pops in, and then its check is written. */
class DoneMark(c: Context, private val col: Int = Ui.good, private val sizeDp: Int = 30) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val pop = Sp(0f, 420f, 0.55f).apply { to = 1f }; private val line = Sp(0f, 150f, 1f); private val beat = Beat(this); private val path = Path(); private val part = Path()
    init { layoutParams = android.widget.LinearLayout.LayoutParams(Ui.dp(c, sizeDp), Ui.dp(c, sizeDp)).apply { marginEnd = Ui.dp(c, 12) } }
    override fun onDraw(cv: Canvas) { beat.start(); val a = pop.step(beat.dt); if (pop.x > 0.7f) line.to = 1f; val b = line.step(beat.dt); val s = width / 30f; val r = 13f * max(0f, pop.x)
        cv.save(); cv.scale(s, s); p.style = Paint.Style.FILL; p.color = col; cv.drawCircle(15f, 15f, min(r, 15f), p)
        path.reset(); path.moveTo(9.4f, 15.4f); path.lineTo(13.3f, 19.2f); path.lineTo(20.8f, 11.4f); val m = PathMeasure(path, false); part.reset(); m.getSegment(0f, m.length * line.x.coerceIn(0f, 1f), part, true)
        p.style = Paint.Style.STROKE; p.strokeWidth = 2.6f; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND; p.color = AppTheme.look?.solid ?: Ui.bg1; if (line.x > 0f) cv.drawPath(part, p); cv.restore(); beat.end(a || b || pop.x < 0.7f && beat.dt >= 0f || line.x < line.to) }
}
