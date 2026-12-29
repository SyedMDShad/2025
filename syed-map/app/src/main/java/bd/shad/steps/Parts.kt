package bd.shad.steps

import android.content.Context
import android.graphics.*
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import com.shad.syed.core.*
import java.time.LocalDate

// Small pieces that the pages of Steps share.

/** a line across a card */
fun rule(a: Context, over: Int = 0): View = View(a).apply { setBackgroundColor(Ui.stroke); layoutParams = LinearLayout.LayoutParams(-1, maxOf(1, Ui.dp(a, 1))).apply { topMargin = Ui.dp(a, over); bottomMargin = Ui.dp(a, over) } }
/** the title of a card: icon, words, and something small at the right end */
fun head(a: Context, icon: String, col: Int, title: String, end: String = ""): LinearLayout = hbox(a).apply { setPadding(0, 0, 0, Ui.dp(a, 8)); addView(IcoView(a, icon, col, 20, 8.4f)); addView(grow(Ui.label(a, title, 15f, Ui.text, true).apply { setPadding(Ui.dp(a, 9), 0, Ui.dp(a, 8), 0) })); if (end.isNotEmpty()) addView(Ui.label(a, end, 12f, Ui.muted)) }
/** two lines at the left, a number at the right */
fun pair(a: Context, top: String, below: String, value: String, col: Int = Ui.text, click: (() -> Unit)? = null): LinearLayout = hbox(a).apply { minimumHeight = Ui.dp(a, 50); setPadding(0, Ui.dp(a, 7), 0, Ui.dp(a, 7))
    addView(grow(vbox(a).apply { addView(Ui.label(a, top, 14f, Ui.text, true)); if (below.isNotEmpty()) addView(Ui.label(a, below, 12f, Ui.muted).apply { setPadding(0, Ui.dp(a, 4), Ui.dp(a, 8), 0); setLineSpacing(0f, 1.1f) }) })); addView(Ui.label(a, value, 15.5f, col, true)); if (click != null) { setOnClickListener { click() }; Ui.pressable(this) } }
/** a card that is one line and opens, or goes somewhere */
fun opener(a: Context, icon: String, col: Int, title: String, end: String, sign: String, click: () -> Unit): LinearLayout = hbox(a).apply { minimumHeight = Ui.dp(a, 24); contentDescription = title
    addView(IcoView(a, icon, col, 20, 8.4f)); addView(grow(Ui.label(a, title, 15f, Ui.text, true).apply { setPadding(Ui.dp(a, 10), 0, Ui.dp(a, 8), 0) })); if (end.isNotEmpty()) addView(Ui.label(a, end, 12.5f, Ui.muted).apply { setPadding(0, 0, Ui.dp(a, 10), 0) }); addView(IcoView(a, sign, Ui.muted, 14, 5.5f)); setOnClickListener { click() } }

/** a part of a whole, as a thin line */
class Part(c: android.content.Context, private val p: Float, private val hit: Boolean) : View(c) {
    init { layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(c, 6)).apply { topMargin = Ui.dp(c, 6) } }
    override fun onDraw(cv: Canvas) { val q = Draw.paint(); val h = height.toFloat(); Draw.groove(cv, 0f, 0f, width.toFloat(), h, h / 2); if (p <= 0f) return; q.color = if (hit) Themes.hit.second else Themes.plain.second; cv.drawRoundRect(0f, 0f, maxOf(h, width * p.coerceIn(0f, 1f)), h, h / 2, h / 2, q) }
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

// ───── numbers and the date changer ─────
/** a height that follows the letters of the phone, but not without end */
fun tall(c: Context, h: Int) = Ui.dp(c, (h * c.resources.configuration.fontScale.coerceIn(1f, 1.3f)).toInt())
/** one line of a fixed height whose letters get smaller instead of being cut */
fun fit(c: Context, s: String, size: Float, h: Int): android.widget.TextView = one(Ui.label(c, s, size), size).apply { layoutParams = LinearLayout.LayoutParams(-1, tall(c, h)); gravity = android.view.Gravity.CENTER_VERTICAL }
/** a big number, with the small word "steps" behind it */
fun count(t: android.widget.TextView, n: Double, word: Boolean): android.widget.TextView = t.apply { val s = Fmt.n(n); typeface = Draw.bold; setTextColor(Ui.text); letterSpacing = -0.02f
    text = if (!word) s else android.text.SpannableString("$s  steps").apply { setSpan(android.text.style.RelativeSizeSpan(0.47f), s.length, length, 0); setSpan(android.text.style.ForegroundColorSpan(Ui.muted), s.length, length, 0) } }
/** a small round button with an arrow */
fun round(c: Context, icon: String, on: Boolean, name: String, size: Int = 34, click: () -> Unit): View = android.widget.FrameLayout(c).apply { background = Ui.glass(c, 99, Ui.track); contentDescription = name; layoutParams = LinearLayout.LayoutParams(Ui.dp(c, size), Ui.dp(c, size))
    addView(IcoView(c, icon, if (on) Ui.text else Look.alpha(Ui.muted, 90), 16, 5.6f, 2f), android.widget.FrameLayout.LayoutParams(Ui.dp(c, 16), Ui.dp(c, 16), android.view.Gravity.CENTER)); isEnabled = on; if (on) { setOnClickListener { click() }; Ui.pressable(this) } }
/** arrow, title with a small sign that it opens a choice, arrow */
fun turner(c: Context, title: String, tight: Boolean, back: Boolean, next: Boolean, goBack: () -> Unit, goNext: () -> Unit, big: Boolean = false, pick: ((View) -> Unit)? = null): LinearLayout = hbox(c).apply { clipChildren = false; val b = if (tight) 28 else 34
    addView(round(c, "back", back, "Before", b) { goBack() })
    addView(grow(hbox(c).apply { gravity = android.view.Gravity.CENTER; minimumHeight = Ui.dp(c, 38); val s = if (big) 16.5f else if (tight) 13f else 14.5f
        addView(Ui.label(c, title, s, Ui.text, true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; gravity = android.view.Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(-2, -2).apply { weight = 0f } })
        if (pick != null) { addView(IcoView(c, "down", Ui.muted, 14, 4.4f, 1.8f).apply { (layoutParams as? LinearLayout.LayoutParams)?.leftMargin = Ui.dp(c, if (tight) 2 else 5) }); contentDescription = "$title, change"; setOnClickListener { pick(this) } } }))
    addView(round(c, "right", next, "Next", b) { goNext() }) }
/** a small list to choose from, right under what was touched */
fun menu(c: Context, at: View, names: List<String>, sel: Int, go: (Int) -> Unit) {
    val w = Ui.dp(c, 176); val box = vbox(c).apply { background = Ui.cardBg(c); val p = Ui.dp(c, 8); setPadding(p, p, p, p) }; val out = android.widget.FrameLayout(c).apply { clipChildren = false; clipToPadding = false; val p = Ui.dp(c, 12); setPadding(p, Ui.dp(c, 4), p, p); addView(box, android.widget.FrameLayout.LayoutParams(-1, -2)) }
    val pop = android.widget.PopupWindow(out, w + Ui.dp(c, 24), -2, true); pop.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(0)); pop.isOutsideTouchable = true
    names.forEachIndexed { i, n -> box.addView(hbox(c).apply { minimumHeight = Ui.dp(c, 42); setPadding(Ui.dp(c, 14), 0, Ui.dp(c, 12), 0); if (i == sel) background = Ui.holdBg(c, 14); addView(grow(Ui.label(c, n, 14.5f, if (i == sel) Ui.accent else Ui.text, true))); if (i == sel) addView(IcoView(c, "check", Ui.accent, 16, 5.5f, 2f)); setOnClickListener { pop.dismiss(); go(i) } }) }
    try { pop.showAsDropDown(at, (at.width - w) / 2 - Ui.dp(c, 12), -Ui.dp(c, 4)) } catch (_: Exception) { } }
