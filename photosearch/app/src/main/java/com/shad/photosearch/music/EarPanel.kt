package com.shad.photosearch

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.util.Locale
import kotlin.math.*

/** Ten sliders with the curve they make, and the sound dancing behind them. */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class EarBars(c: Context, private val told: () -> Unit) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val d = resources.displayMetrics.density; private var held = -1; private val now = FloatArray(40); private val calm = FloatArray(40); private val path = Path(); private var last = 0L; private var lastAt = -1
    private val top get() = 30 * d; private val low get() = height - 26 * d
    init { contentDescription = "Equalizer"; isFocusable = true }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); Tap.open++ }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); Tap.open-- }
    private fun y(db: Float) = (top + low) / 2 - db / Ear.MOST * (low - top) / 2
    private fun value(i: Int) = if (i == 0) Ear.pre else Ear.bands[i - 1]
    private fun set(i: Int, v: Float) { val x = (v.coerceIn(-Ear.MOST, Ear.MOST) * 2).roundToInt() / 2f; if (x == value(i)) return; if (x == 0f) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); if (i == 0) Ear.pre = x else Ear.bands = Ear.bands.copyOf().also { it[i - 1] = x }; Ear.name = ""; Ear.on = true; Ear.changed(false); told(); invalidate() }
    override fun onTouchEvent(e: MotionEvent): Boolean { val w = width / 11f; when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { held = (e.x / w).toInt().coerceIn(0, 10); parent.requestDisallowInterceptTouchEvent(true); val n = System.currentTimeMillis(); if (n - last < 320 && lastAt == held) { set(held, 0f); Ear.changed(); last = 0; held = -1; invalidate(); return true }; last = n; lastAt = held; if (abs(e.y - y(value(held))) > 26 * d) set(held, ((top + low) / 2 - e.y) / ((low - top) / 2) * Ear.MOST) }
        MotionEvent.ACTION_MOVE -> if (held >= 0) set(held, ((top + low) / 2 - e.y) / ((low - top) / 2) * Ear.MOST); MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (held >= 0) { held = -1; Ear.changed() } }; invalidate(); return true }
    override fun onDraw(c: Canvas) { val w = width / 11f; val mid = (top + low) / 2; Tap.bars(now); p.style = Paint.Style.FILL; val bw = (width - w) / now.size; for (i in now.indices) { calm[i] = max(now[i], calm[i] - 0.035f); val h = calm[i] * (low - top) * 0.86f; p.color = Look.alpha(Ui.accent, 0x24); c.drawRoundRect(w + i * bw + d, low - h, w + (i + 1) * bw - d, low, 2 * d, 2 * d, p) }
        p.color = Ui.stroke; c.drawRect(0f, mid - d / 2, width.toFloat(), mid + d / 2, p); p.textAlign = Paint.Align.CENTER; val hz = DoubleArray(64) { 22.0 * (20000 / 22.0).pow(it / 63.0) }; val cv = Shaper.curve(hz); path.reset(); val l0 = ln(31.0); val l1 = ln(16000.0); for (i in hz.indices) { val x = w * 1.5f + ((ln(hz[i]) - l0) / (l1 - l0)).toFloat() * w * 9; val yy = y((cv[i] - Ear.pre).coerceIn(-Ear.MOST * 1.1f, Ear.MOST * 1.1f)); if (i == 0) path.moveTo(x, yy) else path.lineTo(x, yy) }
        p.style = Paint.Style.STROKE; p.strokeWidth = 2 * d; p.color = Look.alpha(Ui.accent2, if (Ear.on) 0xB0 else 0x40); c.drawPath(path, p); p.style = Paint.Style.FILL
        for (i in 0..10) { val x = w * (i + .5f); val v = value(i); val yy = y(v); if (Soft.on) { ear(c, AppTheme.look!!, i, x, yy, mid); continue }; p.color = Ui.track; c.drawRoundRect(x - 1.7f * d, top, x + 1.7f * d, low, 2 * d, 2 * d, p); p.color = if (Ear.on) Ui.accent else Ui.muted; c.drawRoundRect(x - 1.7f * d, min(mid, yy), x + 1.7f * d, max(mid, yy), 2 * d, 2 * d, p); c.drawCircle(x, yy, (if (held == i) 11 else 8) * d, p); p.color = Ui.onFill; c.drawCircle(x, yy, 3 * d, p)
            p.color = if (held == i) Ui.accent else Ui.muted; p.textSize = 10.5f * d; p.typeface = Ui.head; c.drawText(if (i == 0) "All" else Ear.HZ[i - 1].let { if (it >= 1000) "${(it / 1000).toInt()}k" else "${it.toInt()}" }, x, height - 6 * d, p); c.drawText(if (v == 0f) "0" else "%+.0f".format(Locale.US, v).let { if (v != v.toInt().toFloat()) "%+.1f".format(Locale.US, v) else it }, x, 15 * d, p) }
        postInvalidateOnAnimation() }
    /** one slider of the soft style: a groove, the colour from the middle, a raised knob */
    private fun ear(c: Canvas, l: Look, i: Int, x: Float, yy: Float, mid: Float) { val v = value(i); Soft.well(c, RectF(x - 5 * d, top - 5 * d, x + 5 * d, low + 5 * d), 5 * d, 2 * d, l); p.color = if (Ear.on) l.fill1 else Ui.muted; c.drawRoundRect(x - 2 * d, min(mid, yy), x + 2 * d, max(mid, yy), 2 * d, 2 * d, p); Soft.up(c, RectF(x - 10 * d, yy - 10 * d, x + 10 * d, yy + 10 * d), 10 * d, 2.2f * d, l); c.drawCircle(x, yy, (if (held == i) 5 else 3) * d, p)
        p.color = if (held == i) Ui.accent else Ui.muted; p.textSize = 10.5f * d; p.typeface = Ui.head; c.drawText(if (i == 0) "All" else Ear.HZ[i - 1].let { if (it >= 1000) "${(it / 1000).toInt()}k" else "${it.toInt()}" }, x, height - 6 * d, p); c.drawText(if (v == 0f) "0" else (if (v != v.toInt().toFloat()) "%+.1f" else "%+.0f").format(Locale.US, v), x, 15 * d, p) }
}

/** A round button that is turned by pulling up or down. */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class Knob(c: Context, private val name: String, /** 0 to 1 */ private var v: Float, private val rest: Float, private val say: (Float) -> String, private val move: (Float, Boolean) -> Unit) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val d = resources.displayMetrics.density; private var y0 = 0f; private var x0 = 0f; private var v0 = 0f; private var last = 0L
    init { contentDescription = name; isFocusable = true }
    fun put(x: Float) { v = x.coerceIn(0f, 1f); invalidate() }
    override fun onTouchEvent(e: MotionEvent): Boolean { when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { parent.requestDisallowInterceptTouchEvent(true); y0 = e.y; x0 = e.x; v0 = v; val n = System.currentTimeMillis(); if (n - last < 320) { v = rest; v0 = rest; move(v, true) }; last = n }
        MotionEvent.ACTION_MOVE -> { val was = v; v = (v0 + (y0 - e.y + e.x - x0) / (190 * d)).coerceIn(0f, 1f); if (abs(v - rest) < 0.025f) v = rest; if (v != was) { if (v == rest) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); move(v, false) } }; MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> move(v, true) }; invalidate(); return true }
    override fun onDraw(c: Canvas) { val r = min(width * 0.36f, 30 * d); val x = width / 2f; val y = r + 6 * d; p.style = Paint.Style.STROKE; p.strokeWidth = 4 * d; p.strokeCap = Paint.Cap.ROUND; p.color = Ui.track; c.drawArc(x - r, y - r, x + r, y + r, 135f, 270f, false, p); p.color = Ui.accent; val a = 135f + 270f * rest; c.drawArc(x - r, y - r, x + r, y + r, a, 270f * (v - rest), false, p)
        p.style = Paint.Style.FILL; p.color = Look.over(Ui.card, Ui.bg1); if (Soft.on) Soft.up(c, RectF(x - r + 7 * d, y - r + 7 * d, x + r - 7 * d, y + r - 7 * d), r, 4 * d, AppTheme.look!!) else c.drawCircle(x, y, r - 7 * d, p); val g = Math.toRadians(135.0 + 270.0 * v); p.color = Ui.accent; c.drawCircle((x + cos(g) * (r - 14 * d)).toFloat(), (y + sin(g) * (r - 14 * d)).toFloat(), 3.4f * d, p); p.textAlign = Paint.Align.CENTER; p.typeface = Ui.head; p.textSize = 12 * d; p.color = Ui.text; c.drawText(name, x, y + r + 16 * d, p); p.textSize = 11 * d; p.color = Ui.muted; c.drawText(say(v), x, y + r + 31 * d, p) }
}

/** The equalizer with all its buttons; the same one for songs and films. */
@SuppressLint("ViewConstructor")
class EarPanel(private val a: Activity) : LinearLayout(a) {
    private val names = LinearLayout(a); private lateinit var bars: EarBars; private lateinit var knobs: List<Knob>; private val head = hbox(a); private var shown: String? = null
    init { orientation = VERTICAL; Ear.load(); addView(head); addView(android.widget.HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER; addView(names) }); bars = EarBars(a) { told() }; addView(bars, LayoutParams(-1, Ui.dp(a, 236)).apply { topMargin = Ui.dp(a, 8) })
        fun knob(n: String, v: Float, rest: Float, say: (Float) -> String, set: (Float) -> Unit) = Knob(a, n, v, rest, say) { x, end -> set(x); Ear.on = true; Ear.changed(end); told() }
        knobs = listOf(knob("Bass", Ear.bass, 0f, { "${(it * 100).roundToInt()}%" }) { Ear.bass = it; Ear.name = "" }, knob("Treble", Ear.treble, 0f, { "${(it * 100).roundToInt()}%" }) { Ear.treble = it; Ear.name = "" }, knob("Width", Ear.wide / 2, 0.5f, { if (it == 0.5f) "As it is" else "${(it * 200).roundToInt()}%" }) { Ear.wide = it * 2 }, knob("Balance", (Ear.side + 1) / 2, 0.5f, { val x = ((it - 0.5f) * 200).roundToInt(); if (x == 0) "Middle" else if (x < 0) "Left ${-x}" else "Right $x" }) { Ear.side = it * 2 - 1 })
        addView(LinearLayout(a).apply { for (k in knobs) addView(k, LayoutParams(0, Ui.dp(a, 104), 1f)) }, LayoutParams(-1, -2).apply { topMargin = Ui.dp(a, 10) })
        addView(optRow(a, "Same loudness", "Quiet and loud recordings come out alike", SwitchView(a, Ear.even) { Ear.even = it; Ear.changed() })); addView(optRow(a, "Both ears the same", "Mono", SwitchView(a, Ear.mono) { Ear.mono = it; if (it) Ear.on = true; Ear.changed(); told() })); fill(); told() }
    private fun fill() { names.removeAllViews(); for (x in Ear.PRESETS + Ear.own()) names.addView(Ui.chip(a, x.name, Ear.on && x.name == Ear.name) { Ear.take(x); knobs[0].put(Ear.bass); knobs[1].put(Ear.treble); told() }.apply { if (x.own) setOnLongClickListener { askDelete(a, "Delete ${x.name}?") { Ear.forget(x.name); fill() }; true } }) }
    private fun told() { val k = "${Ear.on}|${Ear.name}"; if (k == shown) return; shown = k; head.removeAllViews(); head.addView(SwitchView(a, Ear.on) { Ear.on = it; Ear.changed(); told(); bars.invalidate() }.apply { contentDescription = "Equalizer on" }); head.addView(Ui.label(a, if (!Ear.on) "Off" else Ear.name.ifEmpty { "Your own" }, 15.5f, Ui.text, true), LayoutParams(0, -2, 1f).apply { marginStart = Ui.dp(a, 10) }); if (Ear.on && Ear.name.isEmpty()) head.addView(Ui.chip(a, "Save", false) { Act.askName(a, "Save this sound", "", "Name", "Save") { t -> if (Ear.PRESETS.any { it.name.equals(t, true) }) "This name is taken" else { Ear.saveAs(t); shown = null; fill(); told(); null } } }); fill() }
}
