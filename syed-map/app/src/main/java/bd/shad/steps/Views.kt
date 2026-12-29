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
    private val b0: Typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); private val m0: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    val bold: Typeface get() = Soft.face("SemiBold") ?: b0; val medium: Typeface get() = Soft.face("Medium") ?: m0
    fun paint() = Paint(Paint.ANTI_ALIAS_FLAG)
    fun fit(p: Paint, s: String, size: Float, w: Float) { p.textSize = size; val m = p.measureText(s); if (m > w && m > 0) p.textSize = size * w / m }
    fun text(c: Canvas, s: String, x: Float, y: Float, size: Float, col: Int, w: Float = 1e6f, f: Typeface = medium, al: Paint.Align = Paint.Align.CENTER) { val p = paint(); p.typeface = f; p.color = col; p.textAlign = al; fit(p, s, size, w); c.drawText(s, x, y, p) }
    fun bar(c: Canvas, l: Float, t: Float, r: Float, b: Float, q: Float, top: Int, low: Int, alpha: Int = 255) { if (b <= t || r <= l) return; val p = paint(); p.color = Color.BLACK; p.shader = LinearGradient(0f, t, 0f, b, top, low, Shader.TileMode.CLAMP); p.alpha = alpha; c.drawRoundRect(l, t, r, b, q, q, p) }
    /** a part of a whole, as one line */
    fun meter(c: Canvas, l: Float, t: Float, r: Float, b: Float, part: Float, track: Int = Ui.track, from: Int = Themes.hit.first, to: Int = Themes.hit.second) { val p = paint(); val q = (b - t) / 2; groove(c, l, t, r, b, q, track); if (part <= 0.001f) return
        val e = l + maxOf(b - t, (r - l) * part.coerceAtMost(1f)); val f = paint(); f.color = Color.BLACK; f.shader = LinearGradient(l, 0f, e, 0f, from, to, Shader.TileMode.CLAMP); c.drawRoundRect(l, t, e, b, q, q, f) }
    /** the empty part of a bar: flat, or a groove in the soft themes */
    fun groove(c: Canvas, l: Float, t: Float, r: Float, b: Float, q: Float, track: Int = Ui.track) { val k = AppTheme.look; if (k?.soft == true && track == k.track) { Soft.well(c, RectF(l, t, r, b), q, 2.5f * Soft.d, k); return }; val p = paint(); p.color = track; c.drawRoundRect(l, t, r, b, q, q, p) }
    fun k(v: Double) = if (v >= 999_500) "%.1fM".format(v / 1_000_000) else if (v >= 9_950) "%.0fk".format(v / 1000) else if (v >= 1000) "%.1fk".format(v / 1000) else "%.0f".format(v)
    fun hour(h: Int) = when { h == 0 || h == 24 -> "12 AM"; h < 12 -> "$h AM"; h == 12 -> "12 PM"; else -> "${h - 12} PM" }
}

/** Bars; the highest one is strong. A touch picks a bar; sliding goes along them. No line goes across them: it cut through the numbers. */
class Bars(c: Context, private val h: Int = 150) : View(c) {
    class B(val v: Double, val label: String, val hit: Boolean = false, val now: Boolean = false, /** has not come yet */ val later: Boolean = false)
    private var list: List<B> = emptyList(); private var sel = -1; var onPick: ((Int) -> Unit)? = null; var numbers = false; /** labels are already few: draw each one */ var few = false; /** thin bars, for hours and small boxes */ var thin = false
    private var downX = 0f; private var downY = 0f; private var slide = false; private val slop = android.view.ViewConfiguration.get(c).scaledTouchSlop
    init { layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(c, h)) }
    fun set(l: List<B>, picked: Int = -1) { list = l; sel = picked; invalidate() }
    override fun onDraw(cv: Canvas) {
        if (list.isEmpty()) return
        val d = resources.displayMetrics.density; val top = if (numbers) 19 * d else 6 * d; val bot = height - 18 * d; val cw = width.toFloat() / list.size; val bw = minOf(cw * 0.66f, (if (thin) 11 else 30) * d); val p = Draw.paint()
        val mx = maxOf(list.maxOf { it.v }, 1.0); val every = Math.ceil(30.0 * d / cw).toInt().coerceAtLeast(1); val q = minOf(bw / 2, 8 * d)
        list.forEachIndexed { i, b -> val x = cw * (i + 0.5f)
            Draw.groove(cv, x - bw / 2, top, x + bw / 2, bot, q)
            if (b.v > 0) { val y = bot - maxOf(((bot - top) * b.v / mx).toFloat(), minOf(bw, 8 * d))
                val g = if (b.hit) Themes.hit else Themes.plain; Draw.bar(cv, x - bw / 2, y, x + bw / 2, bot, q, g.first, g.second)
                if (numbers) Draw.text(cv, Draw.k(b.v), x, y - (if (i == sel && y < top + 14 * d) 7 else 5) * d, 11 * d, if (i == sel || sel < 0 && b.now) Ui.text else Ui.muted, if (i == sel && y >= top + 14 * d) bw - 2 * d else cw * 0.98f, if (i == sel) Draw.bold else Draw.medium) }
            if (i == sel) { val o = minOf(2.5f * d, (cw - bw) / 2); p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = 1.6f * d; p.color = Ui.accent; cv.drawRoundRect(x - bw / 2 - o, top - o, x + bw / 2 + o, bot + o, q + o, q + o, p); p.style = Paint.Style.FILL }
            if (b.label.isNotEmpty() && (few || (list.size - 1 - i) % every == 0)) { p.shader = null; p.typeface = Draw.medium; p.textSize = 10.5f * d; val half = p.measureText(b.label) / 2 + 1; Draw.text(cv, b.label, x.coerceIn(half, maxOf(half, width - half)), height - 4 * d, (if (b.now) 11f else 10.5f) * d, if (i == sel) Ui.accent else if (b.now) Ui.text else Ui.muted, if (few) 60 * d else maxOf(cw * every * 0.98f, half * 2), if (b.now) Draw.bold else Draw.medium) } }
    }
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val f = onPick ?: return false; if (list.isEmpty()) return false
        fun pick() { val i = (e.x / (width.toFloat() / list.size)).toInt().coerceIn(0, list.size - 1); if (i != sel && !list[i].later) { sel = i; performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); f(i); invalidate() } }
        // up and down belongs to the page: a bar is chosen by a touch, or by sliding sideways
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = e.x; downY = e.y; slide = false }
            MotionEvent.ACTION_MOVE -> { if (!slide && kotlin.math.abs(e.x - downX) > slop && kotlin.math.abs(e.x - downX) > kotlin.math.abs(e.y - downY)) { slide = true; parent?.requestDisallowInterceptTouchEvent(true) }; if (slide) pick() }
            MotionEvent.ACTION_UP -> if (!slide) pick()
        }
        return true
    }
}

/** A month as a calendar: in each day all of its steps and its km, and under them a bar next to the best day of the month. A touch selects the day. */
class MonthView(c: Context) : View(c) {
    private var first: LocalDate = LocalDate.now().withDayOfMonth(1); private var days: Map<String, Double> = emptyMap(); private var sel: LocalDate? = null; var onDay: ((LocalDate) -> Unit)? = null
    private val d = resources.displayMetrics.density; private val ch = 65 * d; private val top = 24 * d
    fun set(f: LocalDate, m: Map<String, Double>, s: LocalDate?) { first = f; days = m; sel = s; requestLayout(); invalidate() }
    private fun lead() = (first.dayOfWeek.value - Week.first().value + 7) % 7
    private fun rows() = (lead() + first.lengthOfMonth() + 6) / 7
    override fun onMeasure(wm: Int, hm: Int) = setMeasuredDimension(MeasureSpec.getSize(wm), (top + ch * rows()).toInt())
    override fun onDraw(cv: Canvas) {
        val s = width / 7f; val today = LocalDate.now(); val room = s - 5 * d; val g = maxOf(1.0, (0L until first.lengthOfMonth()).maxOf { days[first.plusDays(it).toString()] ?: 0.0 })
        for (i in 0..6) Draw.text(cv, Week.first().plus(i.toLong()).getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH), s * (i + 0.5f), 12 * d, 11.5f * d, Ui.muted)
        for (n in 1..first.lengthOfMonth()) { val i = lead() + n - 1; val x = s * (i % 7) + s / 2; val y = top + ch * (i / 7); val day = first.withDayOfMonth(n); val v = days[day.toString()] ?: 0.0; val on = day == sel; val fut = day.isAfter(today); val w = minOf(s, 54 * d) / 2 - d
            if (on) Soft.up(cv, RectF(x - w, y + d, x + w, y + ch - 2 * d), 13 * d, 3 * d, AppTheme.look!!)
            Draw.text(cv, "$n", x, y + 18 * d, 11.5f * d, if (fut) Look.alpha(Ui.muted, 110) else if (on || day == today) Ui.accent else Ui.muted, f = if (day == today) Draw.bold else Draw.medium)
            if (!fut) { Draw.text(cv, Fmt.n(v), x, y + 34 * d, 13.5f * d, if (v < 1) Look.alpha(Ui.muted, 130) else Ui.text, room, Draw.bold)
                if (v >= 1) { Draw.text(cv, "%.1f km".format(Body.kmOf(v)), x, y + 48 * d, 11 * d, Ui.accent, room); val c = if (v >= g) Themes.hit else Themes.plain; Draw.meter(cv, x - 16 * d, y + 53 * d, x + 16 * d, y + 57 * d, (v / g).toFloat(), from = c.second, to = c.second) } } }
    }
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean { if (e.actionMasked == MotionEvent.ACTION_UP && e.y > top) { val i = ((e.y - top) / ch).toInt() * 7 + (e.x / (width / 7f)).toInt().coerceIn(0, 6) - lead(); if (i in 0 until first.lengthOfMonth()) { val q = first.plusDays(i.toLong()); if (!q.isAfter(LocalDate.now())) { sel = q; invalidate(); performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); onDay?.invoke(q) } } }; return true }
}

/** Small icons that the shared set does not have. */
class Glyph(c: Context, private val kind: String, var col: Int, size: Int = 24) : View(c) {
    init { layoutParams = LinearLayout.LayoutParams(Ui.dp(c, size), Ui.dp(c, size)) }
    override fun onDraw(c: Canvas) { val s = width / 24f; c.scale(s, s); val p = Draw.paint(); p.style = Paint.Style.STROKE; p.strokeWidth = 1.8f; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND; p.color = col
        when (kind) {
            "cup" -> { val a = Path(); a.moveTo(7f, 4f); a.lineTo(17f, 4f); a.lineTo(17f, 9f); a.cubicTo(17f, 15.5f, 7f, 15.5f, 7f, 9f); a.close(); c.drawPath(a, p); c.drawArc(RectF(3.2f, 5f, 10f, 11.5f), 110f, 160f, false, p); c.drawArc(RectF(14f, 5f, 20.8f, 11.5f), 270f, 160f, false, p); c.drawLine(12f, 14f, 12f, 18f, p); c.drawLine(8f, 20f, 16f, 20f, p) }
            "walk" -> { c.drawCircle(13f, 4.2f, 1.9f, p); val a = Path(); a.moveTo(8f, 12.5f); a.lineTo(9.5f, 9f); a.lineTo(13f, 8f); a.lineTo(15f, 11f); a.lineTo(18f, 12f); c.drawPath(a, p); c.drawLine(12.6f, 8.3f, 11.4f, 14f, p); val b = Path(); b.moveTo(11.4f, 14f); b.lineTo(14.5f, 16.5f); b.lineTo(15.5f, 21f); c.drawPath(b, p); val d = Path(); d.moveTo(11.4f, 14f); d.lineTo(10.2f, 17.5f); d.lineTo(7f, 21f); c.drawPath(d, p) }
            "tick" -> { c.drawLine(5f, 12.5f, 10f, 17.5f, p); c.drawLine(10f, 17.5f, 19f, 7f, p) }
            "warn" -> { c.drawCircle(12f, 12f, 8.5f, p); c.drawLine(12f, 7.5f, 12f, 13f, p); c.drawPoint(12f, 16.3f, p) }
        } }
}

class Toggle(c: Context, private var on: Boolean, private val change: (Boolean) -> Unit) : View(c) {
    private var at = if (on) 1f else 0f
    init { layoutParams = LinearLayout.LayoutParams(Ui.dp(c, 52), Ui.dp(c, 32)); isClickable = true; setOnClickListener { on = !on; android.animation.ValueAnimator.ofFloat(at, if (on) 1f else 0f).apply { duration = 160; addUpdateListener { at = it.animatedValue as Float; invalidate() } }.start(); performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); change(on) } }
    private fun knob(): RectF { val h = height.toFloat(); val r = h / 2 - Ui.dp(this, 4); val x = h / 2 + (width - h) * at; return RectF(x - r, h / 2 - r, x + r, h / 2 + r) }
    @android.annotation.SuppressLint("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent): Boolean { if (Soft.lens) Lens.touch(this, e, true) { knob() }; return super.onTouchEvent(e) }
    private fun soft(c: Canvas, l: Look) { val h = height.toFloat(); Soft.well(c, RectF(0f, 0f, width.toFloat(), h), h / 2, 3 * Soft.d, l); val k = knob(); Soft.up(c, k, k.height() / 2, 2.2f * Soft.d, l); if (at > 0f) { val p = Draw.paint(); p.color = Look.alpha(l.fill1, (255 * at).toInt()); c.drawCircle(k.centerX(), k.centerY(), k.height() / 2, p) } }
    override fun onDraw(c: Canvas) { if (Soft.on) { soft(c, AppTheme.look!!); return }; val p = Draw.paint(); val h = height.toFloat(); p.color = Ui.track; c.drawRoundRect(0f, 0f, width.toFloat(), h, h / 2, h / 2, p); p.color = Ui.fill1; p.alpha = (255 * at).toInt(); c.drawRoundRect(0f, 0f, width.toFloat(), h, h / 2, h / 2, p); p.color = Color.WHITE; p.alpha = 255; c.drawCircle(h / 2 + (width - h) * at, h / 2, h / 2 - Ui.dp(this, 4), p) }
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
    background = Ui.holdBg(c, 18); val p = Ui.dp(c, 8); setPadding(p, Ui.dp(c, 10), p, Ui.dp(c, 10)); layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { val m = Ui.dp(c, 3); setMargins(m, m, m, m) }
    val u = c.resources.configuration.fontScale.coerceIn(1f, 1.5f); fun h(x: Int) = LinearLayout.LayoutParams(-1, Ui.dp(c, (x * u).toInt()))
    addView(one(Ui.label(c, v, 17f, Ui.text, true), 17f).apply { gravity = android.view.Gravity.CENTER; layoutParams = h(24) }); addView(one(Ui.label(c, k, 12f, Ui.muted), 12f).apply { gravity = android.view.Gravity.CENTER; layoutParams = h(18) })
}
fun stats(c: Context, vararg kv: Pair<String, String>): LinearLayout = hbox(c).apply { for ((k, v) in kv) addView(stat(c, k, v)) }
/** a few choices side by side */
class Pick4(c: Context, private val names: List<String>, private var sel: Int, private val go: (Int) -> Unit) : LinearLayout(c) {
    init { background = if (Soft.on) Ui.holdBg(c, 99) else Ui.glass(c, 99, Ui.track); val q = Ui.dp(c, if (Soft.on) 4 else 3); setPadding(q, q, q, q); layoutParams = LayoutParams(-1, Ui.dp(c, 48))
        names.forEachIndexed { i, n -> addView(one(Ui.label(c, n, 14f, if (Soft.on) (if (i == sel) Ui.text else Ui.muted) else if (i == sel) Ui.onFill else Ui.text, true), 14f).apply { gravity = android.view.Gravity.CENTER; setPadding(q, 0, q, 0); layoutParams = LayoutParams(0, -1, 1f); if (i == sel) background = if (Soft.on) Ui.glass(c, 99) else Ui.fillBg(c, 99); if (Soft.lens) Ui.pressable(this); setOnClickListener { go(i) } }) } }
}
/** two or three small icons in one groove */
class IconSeg(c: Context, icons: List<Pair<String, String>>, sel: Int, go: (Int) -> Unit) : LinearLayout(c) {
    init { background = Ui.holdBg(c, 99); val q = Ui.dp(c, 3); setPadding(q, q, q, q); clipChildren = false; clipToPadding = false; layoutParams = LayoutParams(-2, Ui.dp(c, 36)).apply { gravity = android.view.Gravity.CENTER_HORIZONTAL }
        icons.forEachIndexed { i, (k, n) -> addView(IcoView(c, k, if (i == sel) Ui.accent else Ui.muted, 30, 7f, 1.8f).apply { layoutParams = LayoutParams(Ui.dp(c, 46), -1); contentDescription = n; if (i == sel) background = Ui.glass(c, 99); if (Soft.lens) Ui.pressable(this); setOnClickListener { go(i) } }) } }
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
fun step(c: Context, on: Boolean, name: String, click: () -> Unit): View = android.widget.FrameLayout(c).apply { layoutParams = LinearLayout.LayoutParams(Ui.dp(c, 44), Ui.dp(c, 44)); background = Ui.glass(c, 14, Ui.track); contentDescription = name; addView(IconView(c, "back", Ui.text, 20).apply { if (name.startsWith("Next")) rotation = 180f }, android.widget.FrameLayout.LayoutParams(Ui.dp(c, 20), Ui.dp(c, 20), android.view.Gravity.CENTER)); (if (Soft.on) getChildAt(0) else this).alpha = if (on) 1f else 0.3f; if (on) { setOnClickListener { click() }; Ui.pressable(this) } }
fun arrow(c: Context) = Ui.label(c, "›", 22f, Ui.muted)
