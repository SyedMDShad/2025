package bd.shad.steps

import android.content.Context
import android.graphics.*
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import com.shad.syed.core.*
import java.time.LocalDate

/** Drawing shared by the pages, the widgets and the picture to share. */
object Draw {
    val bold: Typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); val medium: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    fun paint() = Paint(Paint.ANTI_ALIAS_FLAG)
    fun fit(p: Paint, s: String, size: Float, w: Float) { p.textSize = size; val m = p.measureText(s); if (m > w && m > 0) p.textSize = size * w / m }
    fun text(c: Canvas, s: String, x: Float, y: Float, size: Float, col: Int, w: Float = 1e6f, f: Typeface = medium, al: Paint.Align = Paint.Align.CENTER) { val p = paint(); p.typeface = f; p.color = col; p.textAlign = al; fit(p, s, size, w); c.drawText(s, x, y, p) }
    fun bar(c: Canvas, l: Float, t: Float, r: Float, b: Float, q: Float, top: Int, low: Int, alpha: Int = 255) { if (b <= t || r <= l) return; val p = paint(); p.color = Color.BLACK; p.shader = LinearGradient(0f, t, 0f, b, top, low, Shader.TileMode.CLAMP); p.alpha = alpha; c.drawRoundRect(l, t, r, b, q, q, p) }
    /** how much of the goal is done, as one line */
    fun meter(c: Canvas, l: Float, t: Float, r: Float, b: Float, part: Float, track: Int = Ui.track, from: Int = Themes.hit.first, to: Int = Themes.hit.second) { val p = paint(); val q = (b - t) / 2; p.color = track; c.drawRoundRect(l, t, r, b, q, q, p); if (part <= 0.001f) return
        val e = l + maxOf(b - t, (r - l) * part.coerceAtMost(1f)); val f = paint(); f.color = Color.BLACK; f.shader = LinearGradient(l, 0f, e, 0f, from, to, Shader.TileMode.CLAMP); c.drawRoundRect(l, t, e, b, q, q, f) }
    fun k(v: Double) = if (v >= 999_500) "%.1fM".format(v / 1_000_000) else if (v >= 9_950) "%.0fk".format(v / 1000) else if (v >= 1000) "%.1fk".format(v / 1000) else "%.0f".format(v)
    fun hour(h: Int) = when { h == 0 || h == 24 -> "12 AM"; h < 12 -> "$h AM"; h == 12 -> "12 PM"; else -> "${h - 12} PM" }
}

/** the goal of the day as a thick line */
class GoalBar(c: Context) : View(c) {
    private var part = 0f; private var shown = 0f
    init { layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(c, 16)) }
    fun set(p: Double) { part = p.toFloat().coerceIn(0f, 1f); invalidate() }
    override fun onDraw(cv: Canvas) { val d = part - shown; if (kotlin.math.abs(d) > 0.004f) { shown += d * 0.16f; postInvalidateOnAnimation() } else shown = part; Draw.meter(cv, 0f, 0f, width.toFloat(), height.toFloat(), shown) }
}

/** Bars with an optional goal line. A touch picks a bar; sliding goes along them. */
class Bars(c: Context, private val h: Int = 150) : View(c) {
    class B(val v: Double, val label: String, val hit: Boolean = false, val now: Boolean = false)
    private var list: List<B> = emptyList(); private var goal = 0.0; private var sel = -1; var onPick: ((Int) -> Unit)? = null; var numbers = false; /** labels are already few: draw each one */ var few = false
    init { layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(c, h)) }
    fun set(l: List<B>, g: Double = 0.0, picked: Int = -1) { list = l; goal = g; sel = picked; invalidate() }
    override fun onDraw(cv: Canvas) {
        if (list.isEmpty()) return
        val d = resources.displayMetrics.density; val top = if (numbers) 19 * d else 6 * d; val bot = height - 18 * d; val cw = width.toFloat() / list.size; val bw = minOf(cw * 0.66f, 30 * d); val p = Draw.paint()
        val mx = maxOf(list.maxOf { it.v }, goal * 1.08, 1.0); val every = Math.ceil(30.0 * d / cw).toInt().coerceAtLeast(1); val q = minOf(bw / 2, 8 * d)
        list.forEachIndexed { i, b -> val x = cw * (i + 0.5f)
            p.shader = null; p.color = Ui.track; cv.drawRoundRect(x - bw / 2, top, x + bw / 2, bot, q, q, p)
            if (b.v > 0) { val y = bot - maxOf(((bot - top) * b.v / mx).toFloat(), 3 * d)
                val g = if (b.hit) Themes.hit else Themes.plain; Draw.bar(cv, x - bw / 2, y, x + bw / 2, bot, q, g.first, g.second)
                if (numbers) Draw.text(cv, Draw.k(b.v), x, y - (if (i == sel && y < top + 14 * d) 7 else 5) * d, 11 * d, if (i == sel || sel < 0 && b.now) Ui.text else Ui.muted, cw * 0.98f, if (i == sel) Draw.bold else Draw.medium) }
            if (i == sel) { val o = minOf(2.5f * d, (cw - bw) / 2); p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = 1.6f * d; p.color = Ui.accent; cv.drawRoundRect(x - bw / 2 - o, top - o, x + bw / 2 + o, bot + o, q + o, q + o, p); p.style = Paint.Style.FILL }
            if (b.label.isNotEmpty() && (few || (list.size - 1 - i) % every == 0)) { p.shader = null; p.typeface = Draw.medium; p.textSize = 10.5f * d; val half = p.measureText(b.label) / 2 + 1; Draw.text(cv, b.label, x.coerceIn(half, maxOf(half, width - half)), height - 4 * d, 10.5f * d, if (i == sel || sel < 0 && b.now) Ui.accent else Ui.muted, if (few) 60 * d else maxOf(cw * every * 0.98f, half * 2)) } }
        if (goal > 0) { val y = (bot - (bot - top) * goal / mx).toFloat(); p.shader = null; p.color = Ui.muted; p.alpha = 150; p.strokeWidth = 1.2f * d; p.pathEffect = DashPathEffect(floatArrayOf(5 * d, 5 * d), 0f); cv.drawLine(0f, y, width.toFloat(), y, p) }
    }
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val f = onPick ?: return false; if (list.isEmpty()) return false
        if (e.actionMasked == MotionEvent.ACTION_DOWN || e.actionMasked == MotionEvent.ACTION_MOVE) { if (e.actionMasked == MotionEvent.ACTION_MOVE) parent?.requestDisallowInterceptTouchEvent(true)
            val i = (e.x / (width.toFloat() / list.size)).toInt().coerceIn(0, list.size - 1); if (i != sel) { sel = i; performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); f(i); invalidate() } }
        return true
    }
}

/** A month as a calendar: in each day the steps, and under them a bar that fills up to that day's goal. A touch selects the day. */
class MonthView(c: Context) : View(c) {
    private var first: LocalDate = LocalDate.now().withDayOfMonth(1); private var days: Map<String, Double> = emptyMap(); private var sel: LocalDate? = null; var onDay: ((LocalDate) -> Unit)? = null
    private val d = resources.displayMetrics.density; private val ch = 58 * d; private val top = 22 * d
    fun set(f: LocalDate, m: Map<String, Double>, s: LocalDate?) { first = f; days = m; sel = s; requestLayout(); invalidate() }
    private fun lead() = (first.dayOfWeek.value - Week.first().value + 7) % 7
    private fun rows() = (lead() + first.lengthOfMonth() + 6) / 7
    override fun onMeasure(wm: Int, hm: Int) = setMeasuredDimension(MeasureSpec.getSize(wm), (top + ch * rows()).toInt())
    override fun onDraw(cv: Canvas) {
        val s = width / 7f; val today = LocalDate.now(); val p = Draw.paint()
        for (i in 0..6) Draw.text(cv, Week.first().plus(i.toLong()).getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH), s * (i + 0.5f), 12 * d, 11 * d, Ui.muted)
        for (n in 1..first.lengthOfMonth()) { val i = lead() + n - 1; val x = s * (i % 7); val y = top + ch * (i / 7); val day = first.withDayOfMonth(n); val v = days[day.toString()] ?: 0.0; val g = Body.goal(day); val m = 2 * d; val on = day == sel; val fut = day.isAfter(today)
            if (on) { p.style = Paint.Style.FILL; p.color = Ui.accent; p.alpha = 34; cv.drawRoundRect(x + m, y + m, x + s - m, y + ch - m, 12 * d, 12 * d, p); p.style = Paint.Style.STROKE; p.strokeWidth = 1.8f * d; p.color = Ui.accent; cv.drawRoundRect(x + m, y + m, x + s - m, y + ch - m, 12 * d, 12 * d, p) }
            Draw.text(cv, "$n", x + s / 2, y + 18 * d, 12 * d, if (fut) Look.alpha(Ui.muted, 90) else if (day == today) Ui.accent else Ui.muted, f = if (day == today) Draw.bold else Draw.medium)
            if (!fut) { Draw.text(cv, if (v < 1) "0" else Draw.k(v), x + s / 2, y + 35 * d, 13.5f * d, if (v < 1) Look.alpha(Ui.muted, 130) else Ui.text, s - 6 * d, Draw.bold); val c = if (v >= g) Themes.hit else Themes.plain; Draw.meter(cv, x + 7 * d, y + 42 * d, x + s - 7 * d, y + 47 * d, (v / g).toFloat(), from = if (v >= g) c.first else c.second, to = c.second) } }
    }
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean { if (e.actionMasked == MotionEvent.ACTION_UP && e.y > top) { val i = ((e.y - top) / ch).toInt() * 7 + (e.x / (width / 7f)).toInt() - lead(); if (i in 0 until first.lengthOfMonth()) { val q = first.plusDays(i.toLong()); if (!q.isAfter(LocalDate.now())) { sel = q; invalidate(); performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); onDay?.invoke(q) } } }; return true }
}

/** Small icons that the shared set does not have. */
class Glyph(c: Context, private val kind: String, var col: Int, size: Int = 24) : View(c) {
    init { layoutParams = LinearLayout.LayoutParams(Ui.dp(c, size), Ui.dp(c, size)) }
    override fun onDraw(c: Canvas) { val s = width / 24f; c.scale(s, s); val p = Draw.paint(); p.style = Paint.Style.STROKE; p.strokeWidth = 1.8f; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND; p.color = col
        when (kind) {
            "cup" -> { val a = Path(); a.moveTo(7f, 4f); a.lineTo(17f, 4f); a.lineTo(17f, 9f); a.cubicTo(17f, 15.5f, 7f, 15.5f, 7f, 9f); a.close(); c.drawPath(a, p); c.drawArc(RectF(3.2f, 5f, 10f, 11.5f), 110f, 160f, false, p); c.drawArc(RectF(14f, 5f, 20.8f, 11.5f), 270f, 160f, false, p); c.drawLine(12f, 14f, 12f, 18f, p); c.drawLine(8f, 20f, 16f, 20f, p) }
            "walk" -> { c.drawCircle(13f, 4.2f, 1.9f, p); val a = Path(); a.moveTo(8f, 12.5f); a.lineTo(9.5f, 9f); a.lineTo(13f, 8f); a.lineTo(15f, 11f); a.lineTo(18f, 12f); c.drawPath(a, p); c.drawLine(12.6f, 8.3f, 11.4f, 14f, p); val b = Path(); b.moveTo(11.4f, 14f); b.lineTo(14.5f, 16.5f); b.lineTo(15.5f, 21f); c.drawPath(b, p); val d = Path(); d.moveTo(11.4f, 14f); d.lineTo(10.2f, 17.5f); d.lineTo(7f, 21f); c.drawPath(d, p) }
            "flame" -> { val a = Path(); a.moveTo(12f, 3f); a.cubicTo(13f, 7.5f, 18f, 9f, 18f, 14.5f); a.cubicTo(18f, 18.5f, 15.3f, 21f, 12f, 21f); a.cubicTo(8.7f, 21f, 6f, 18.5f, 6f, 14.5f); a.cubicTo(6f, 12f, 7.5f, 10.5f, 8.5f, 9f); a.cubicTo(9.2f, 10.5f, 10f, 11f, 10.8f, 11f); a.cubicTo(11.5f, 8.5f, 11f, 6f, 12f, 3f); a.close(); c.drawPath(a, p) }
            "tick" -> { c.drawLine(5f, 12.5f, 10f, 17.5f, p); c.drawLine(10f, 17.5f, 19f, 7f, p) }
            "warn" -> { c.drawCircle(12f, 12f, 8.5f, p); c.drawLine(12f, 7.5f, 12f, 13f, p); c.drawPoint(12f, 16.3f, p) }
        } }
}

class Toggle(c: Context, private var on: Boolean, private val change: (Boolean) -> Unit) : View(c) {
    private var at = if (on) 1f else 0f
    init { layoutParams = LinearLayout.LayoutParams(Ui.dp(c, 52), Ui.dp(c, 32)); isClickable = true; setOnClickListener { on = !on; android.animation.ValueAnimator.ofFloat(at, if (on) 1f else 0f).apply { duration = 160; addUpdateListener { at = it.animatedValue as Float; invalidate() } }.start(); performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); change(on) } }
    override fun onDraw(c: Canvas) { val p = Draw.paint(); val h = height.toFloat(); p.color = Ui.track; c.drawRoundRect(0f, 0f, width.toFloat(), h, h / 2, h / 2, p); p.color = Ui.fill1; p.alpha = (255 * at).toInt(); c.drawRoundRect(0f, 0f, width.toFloat(), h, h / 2, h / 2, p); p.color = Color.WHITE; p.alpha = 255; c.drawCircle(h / 2 + (width - h) * at, h / 2, h / 2 - Ui.dp(this, 4), p) }
    override fun onInitializeAccessibilityNodeInfo(i: android.view.accessibility.AccessibilityNodeInfo) { super.onInitializeAccessibilityNodeInfo(i); i.isCheckable = true; @Suppress("DEPRECATION") run { i.isChecked = on } }
}

object Week {
    fun first(): java.time.DayOfWeek = java.time.DayOfWeek.of(Api.sp.getInt("st_week", 1).coerceIn(1, 7))
    fun start(d: LocalDate): LocalDate = d.with(java.time.temporal.TemporalAdjusters.previousOrSame(first()))
}
object Fmt {
    private fun f(p: String) = java.time.format.DateTimeFormatter.ofPattern(p, java.util.Locale.ENGLISH)
    fun day(d: LocalDate): String = if (d == LocalDate.now()) "Today" else if (d == LocalDate.now().minusDays(1)) "Yesterday" else d.format(f("EEE, d MMM yyyy"))
    fun full(d: LocalDate): String = d.format(f("d MMM yyyy")); fun short(d: LocalDate): String = d.format(f("d MMM")); fun wd(d: LocalDate): String = d.format(f("EEE")); fun month(d: LocalDate): String = d.format(f("MMMM yyyy")); fun mon(d: LocalDate): String = d.format(f("MMM"))
    fun time(t: Long): String = java.time.Instant.ofEpochMilli(t).atZone(java.time.ZoneId.systemDefault()).format(f("h:mm a"))
    fun n(v: Double) = "%,.0f".format(v)
    fun mins(m: Int) = if (m >= 60) "${m / 60} h ${m % 60} min" else "$m min"
}
/** one line that gets smaller instead of breaking, whatever text size the phone uses */
fun one(t: android.widget.TextView, max: Float) = t.apply { maxLines = 1; setAutoSizeTextTypeUniformWithConfiguration(8, max.toInt(), 1, android.util.TypedValue.COMPLEX_UNIT_SP) }
fun stat(c: Context, k: String, v: String): LinearLayout = vbox(c).apply {
    background = Ui.glass(c, 18); val p = Ui.dp(c, 8); setPadding(p, Ui.dp(c, 10), p, Ui.dp(c, 10)); layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { val m = Ui.dp(c, 3); setMargins(m, m, m, m) }
    val u = c.resources.configuration.fontScale.coerceIn(1f, 1.5f); fun h(x: Int) = LinearLayout.LayoutParams(-1, Ui.dp(c, (x * u).toInt()))
    addView(one(Ui.label(c, v, 17f, Ui.text, true), 17f).apply { gravity = android.view.Gravity.CENTER; layoutParams = h(24) }); addView(one(Ui.label(c, k, 12f, Ui.muted), 12f).apply { gravity = android.view.Gravity.CENTER; layoutParams = h(18) })
}
fun stats(c: Context, vararg kv: Pair<String, String>): LinearLayout = hbox(c).apply { for ((k, v) in kv) addView(stat(c, k, v)) }
/** a few choices side by side */
class Pick4(c: Context, private val names: List<String>, private var sel: Int, private val go: (Int) -> Unit) : LinearLayout(c) {
    init { background = Ui.glass(c, 99, Ui.track); val q = Ui.dp(c, 3); setPadding(q, q, q, q); layoutParams = LayoutParams(-1, Ui.dp(c, 48))
        names.forEachIndexed { i, n -> addView(one(Ui.label(c, n, 14f, if (i == sel) Ui.onFill else Ui.text, true), 14f).apply { gravity = android.view.Gravity.CENTER; setPadding(q, 0, q, 0); layoutParams = LayoutParams(0, -1, 1f); if (i == sel) background = Ui.fillBg(c, 99); setOnClickListener { go(i) } }) } }
}
fun gap(c: Context, h: Int) = Ui.sp(c, h)
fun grow(v: View) = v.apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
/** a line of words with something at its right end */
fun line(c: Context, title: String, sub: String, end: View?, click: (() -> Unit)? = null): LinearLayout = hbox(c).apply {
    setPadding(0, Ui.dp(c, 9), 0, Ui.dp(c, 9)); minimumHeight = Ui.dp(c, 48)
    addView(grow(vbox(c).apply { addView(Ui.label(c, title, 15f, Ui.text)); if (sub.isNotEmpty()) addView(Ui.label(c, sub, 12.5f, Ui.muted).apply { setPadding(0, Ui.dp(c, 3), Ui.dp(c, 10), 0); setLineSpacing(0f, 1.12f) }) }))
    if (end != null) addView(end); if (click != null) { setOnClickListener { click() }; Ui.pressable(this) }
}
/** back and on, big enough for a finger */
fun step(c: Context, on: Boolean, name: String, click: () -> Unit): View = android.widget.FrameLayout(c).apply { layoutParams = LinearLayout.LayoutParams(Ui.dp(c, 44), Ui.dp(c, 44)); background = Ui.glass(c, 14, Ui.track); contentDescription = name; addView(IconView(c, "back", Ui.text, 20).apply { if (name.startsWith("Next")) rotation = 180f }, android.widget.FrameLayout.LayoutParams(Ui.dp(c, 20), Ui.dp(c, 20), android.view.Gravity.CENTER)); alpha = if (on) 1f else 0.3f; if (on) { setOnClickListener { click() }; Ui.pressable(this) } }
fun arrow(c: Context) = Ui.label(c, "›", 22f, Ui.muted)
