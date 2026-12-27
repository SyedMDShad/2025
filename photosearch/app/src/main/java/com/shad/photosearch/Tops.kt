package com.shad.photosearch

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.util.Locale

/**
 * The top of the Photos page in six designs; the owner picks one in Settings, Appearance. The numbers are those of the drawings they were picked from.
 * The row with the title and its buttons stays, the part below it ([block]) goes away with the pictures.
 * In every design all of this can be reached: Search, Scan, Order, Select, Settings, and the seven things to see.
 */
object Tops {
    const val TILES = 6; const val SEARCH = 2; const val THREE = 13; const val ROUND = 16; const val HEAD = 17; const val BAR = 19
    val ALL = listOf(TILES to "Tiles", SEARCH to "Search first", THREE to "Three choices", ROUND to "Big round", HEAD to "Orange head", BAR to "Dark bar")
    const val KEY = "photos_top"
    var now get() = Api.sp.getInt(KEY, TILES).takeIf { k -> ALL.any { it.first == k } } ?: TILES; set(v) { Api.sp.edit().putInt(KEY, v).apply() }
    /** a little deeper than the orange of the style, so that white words on it are easy to read */
    const val FIRE = 0xFFE04E10.toInt()
    private const val WHITE = 0xFFFFFFFF.toInt()

    class Item(val key: String, val name: String, val icon: String)
    val ITEMS = listOf(Item("home", "All", "apps"), Item("recent", "Recent", "clock"), Item("biggest", "Biggest", "sort"), Item("photos", "Photos", "image"), Item("videos", "Videos", "video"), Item("screenshots", "Screens", "phone"), Item("favorites", "Loved", "heart"))
    private fun item(k: String) = ITEMS.first { it.key == k }
    private fun ink(i: Item): Int { val l = AppTheme.look!!; return when (i.key) { "biggest" -> l.c4; "photos" -> l.c2; "screenshots" -> l.muted; else -> l.accent } }
    /** what the page knows: how many there are, what is chosen, and what a touch does */
    class Say(val count: (String) -> Int, val on: (String) -> Boolean, val pick: (String) -> Unit, val act: (String) -> Unit)

    // ── small parts ──
    private fun Context.px(v: Number) = (v.toFloat() * resources.displayMetrics.density + 0.5f).toInt()
    private fun up(a: Context, r: Number, deep: Float) = Soft.raised(a.px(r).toFloat(), deep)
    private fun well(a: Context, r: Number, deep: Float) = Soft.recessed(a.px(r).toFloat(), deep)
    private fun full(a: Context, r: Number, col: Int, deep: Float) = Soft.filled(a.px(r).toFloat(), col, deep)
    private fun icon(a: Context, n: String, col: Int, s: Int) = IconView(a, n, col, s).apply { layoutParams = LinearLayout.LayoutParams(a.px(s), a.px(s)) }
    /** one line that gets smaller before it is cut, also with a big font of the phone */
    private fun fit(a: Context, t: String, sp: Float, col: Int, bold: Boolean, g: Int = Gravity.CENTER): TextView = Ui.label(a, t, sp, col, bold).apply { gravity = g; maxLines = 1; includeFontPadding = false; setAutoSizeTextTypeUniformWithConfiguration(7, maxOf(8, sp.toInt()), 1, TypedValue.COMPLEX_UNIT_SP) }
    /** for words that share one line with others: they grow only a little with a big font of the phone */
    private fun lim(a: Context, sp: Float) = a.resources.configuration.fontScale.let { if (it > 1.1f) sp * 1.1f / it else sp }
    private fun press(v: View, name: String, on: Boolean = false, act: () -> Unit) = v.apply { contentDescription = name; isFocusable = true; isSelected = on; setOnClickListener { act() }; Ui.pressable(this) }
    private fun number(n: Int) = "%,d".format(Locale.ENGLISH, n)
    private fun Say.press(a: Context, v: View, i: Item) = press(v, if (i.key == "biggest") "Biggest first" else if (i.key == "recent") "Recent" else "${i.name}, ${number(count(i.key))}", on(i.key)) { pick(i.key) }
    private fun lp(w: Int, h: Int, weight: Float = 0f, f: LinearLayout.LayoutParams.() -> Unit = {}) = LinearLayout.LayoutParams(w, h, weight).apply(f)

    // ── the buttons beside the title ──
    /** [ink]: their colour */
    fun acts(a: Context, box: LinearLayout, t: Int, ink: Int, act: (String) -> Unit) {
        fun flat(icon: String, name: String) = box.addView(press(FrameLayout(a).apply { addView(IconView(a, icon, ink, 25), FrameLayout.LayoutParams(a.px(25), a.px(25), Gravity.CENTER)) }, name) { act(name) }, lp(a.px(44), a.px(48)))
        fun round(icon: String, name: String) = box.addView(press(FrameLayout(a).apply { addView(View(a).apply { background = up(a, 20, 4f) }, FrameLayout.LayoutParams(a.px(40), a.px(40), Gravity.CENTER)); addView(IconView(a, icon, ink, 23), FrameLayout.LayoutParams(a.px(23), a.px(23), Gravity.CENTER)) }, name) { act(name) }, lp(a.px(50), a.px(48)))
        when (t) { SEARCH -> { round("sort", "Order"); round("select", "Select"); round("gear", "Settings") }
            THREE -> { round("search", "Search"); round("select", "Select"); round("dots", "More") }
            else -> { flat("search", "Search"); flat("code", "Scan"); flat("sort", "Order"); flat("select", "Select"); flat("gear", "Settings") } } }

    // ── the part below the title ──
    fun block(a: Context, t: Int, s: Say): View = when (t) { SEARCH -> search(a, s); THREE -> three(a, s); ROUND -> round(a, s); HEAD -> head(a, s); BAR -> bar(a, s); else -> tiles(a, s) }

    private fun col(a: Context, f: LinearLayout.() -> Unit) = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; clipChildren = false; clipToPadding = false; f() }
    private fun row(a: Context, f: LinearLayout.() -> Unit) = LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; clipChildren = false; clipToPadding = false; f() }
    /** goes sideways when it does not fit */
    private fun slide(a: Context, r: LinearLayout) = HorizontalScrollView(a).apply { tag = "slide"; isHorizontalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; clipToPadding = false; addView(r) }

    private fun tiles(a: Context, s: Say) = row(a) { setPadding(a.px(14), a.px(9), a.px(14), a.px(8)); val all = item("home")
        addView(s.press(a, col(a) { background = full(a, 26, FIRE, 4f); setPadding(a.px(14), a.px(14), a.px(12), a.px(12)); addView(icon(a, "apps", WHITE, 27)); addView(View(a), lp(1, 0, 1f))
            addView(fit(a, number(s.count("home")), 25f, WHITE, true, Gravity.START or Gravity.CENTER_VERTICAL).apply { typeface = Ui.head }, lp(-1, a.px(32))); addView(fit(a, "All photos", 13f, WHITE, true, Gravity.START or Gravity.CENTER_VERTICAL), lp(-1, a.px(20))) }, all), lp(0, a.px(120), 150f))
        addView(col(a) { for (k in 0..1) addView(row(a) { for (i in ITEMS.subList(1 + k * 3, 4 + k * 3)) { val on = s.on(i.key); addView(s.press(a, col(a) { gravity = Gravity.CENTER_HORIZONTAL; setPadding(a.px(3), a.px(9), a.px(3), 0); background = if (on) well(a, 18, 4f) else up(a, 18, 4f); addView(icon(a, i.icon, if (on) Ui.accent else ink(i), 24)); addView(fit(a, i.name, 11f, if (on) Ui.accent else Ui.text, on), lp(-1, a.px(18)) { topMargin = a.px(2) }) }, i), lp(0, a.px(57), 1f) { marginStart = a.px(7) }) } }, lp(-1, -2) { if (k == 1) topMargin = a.px(6) }) }, lp(0, -2, 226f) { marginStart = a.px(3) }) }

    private fun search(a: Context, s: Say) = col(a) { setPadding(0, a.px(4), 0, 0)
        addView(row(a) { background = well(a, 23, 4f); setPadding(a.px(13), 0, a.px(4), 0); addView(icon(a, "search", Ui.muted, 24)); addView(fit(a, "Search photos and text", 14.5f, Ui.muted, false, Gravity.START or Gravity.CENTER_VERTICAL), lp(0, a.px(26), 1f) { marginStart = a.px(9) }); press(this, "Search") { s.act("Search") }
            addView(press(FrameLayout(a).apply { background = up(a, 19, 2.5f); addView(IconView(a, "code", Ui.accent, 21), FrameLayout.LayoutParams(a.px(21), a.px(21), Gravity.CENTER)) }, "Scan") { s.act("Scan") }, lp(a.px(44), a.px(38))) }, lp(-1, a.px(46)) { setMargins(a.px(16), 0, a.px(16), 0) })
        addView(slide(a, row(a) { setPadding(a.px(16), a.px(12), a.px(8), a.px(10)); for (i in ITEMS) { val on = s.on(i.key); val c = if (on) WHITE else Ui.text
            addView(s.press(a, row(a) { background = if (on) full(a, 19, FIRE, 3f) else up(a, 19, 3f); setPadding(a.px(10), 0, a.px(13), 0); addView(icon(a, i.icon, if (on) WHITE else ink(i), 18)); addView(Ui.label(a, i.name, 12.5f, c, true).apply { maxLines = 1; includeFontPadding = false }, lp(-2, -2) { marginStart = a.px(5) }) }, i), lp(-2, a.px(38)) { marginEnd = a.px(9) }) } })) }

    private fun three(a: Context, s: Say) = col(a) { setPadding(a.px(14), a.px(4), a.px(14), 0)
        addView(row(a) { background = well(a, 27, 5f); setPadding(a.px(5), a.px(5), a.px(5), a.px(5)); for (k in listOf("home", "photos", "videos")) { val i = item(k); val on = s.on(k)
            addView(s.press(a, row(a) { gravity = Gravity.CENTER; if (on) background = up(a, 22, 3f); addView(icon(a, i.icon, if (on) Ui.accent else Ui.muted, 22)); addView(Ui.label(a, i.name, lim(a, 15f), if (on) Ui.accent else Ui.text, true).apply { maxLines = 1; includeFontPadding = false }, lp(-2, -2) { marginStart = a.px(6) }) }, i), lp(0, a.px(44), 1f)) } }, lp(-1, a.px(54)))
        addView(row(a) { for (k in listOf("recent", "biggest", "screenshots", "favorites")) { val i = item(k); val on = s.on(k); val c = if (on) Ui.accent else Ui.muted
            addView(s.press(a, row(a) { gravity = Gravity.CENTER; addView(icon(a, i.icon, c, 18)); addView(Ui.label(a, i.name, lim(a, 12.8f), c, true).apply { maxLines = 1; includeFontPadding = false }, lp(-2, -2) { marginStart = a.px(5) }) }, i), lp(0, a.px(42), 1f)) } }, lp(-1, -2) { topMargin = a.px(4) }) }

    private fun round(a: Context, s: Say) = slide(a, row(a) { setPadding(a.px(8), a.px(6), a.px(8), a.px(4)); for (i in ITEMS) { val on = s.on(i.key)
        addView(s.press(a, col(a) { gravity = Gravity.CENTER_HORIZONTAL
            addView(FrameLayout(a).apply { clipChildren = false; addView(View(a).apply { background = if (on) well(a, 31, 5f) else up(a, 31, 5f); if (on) foreground = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0); setStroke(a.px(2.6), Ui.fill1) } }, FrameLayout.LayoutParams(a.px(if (on) 62 else 58), a.px(if (on) 62 else 58), Gravity.CENTER)); addView(IconView(a, i.icon, ink(i), 31), FrameLayout.LayoutParams(a.px(31), a.px(31), Gravity.CENTER)) }, lp(a.px(62), a.px(62)))
            addView(fit(a, i.name, 12.5f, if (on) Ui.accent else Ui.text, on), lp(-1, a.px(20)) { topMargin = a.px(6) }) }, i), lp(a.px(78), -2)) } })

    /** the orange of the title row goes on behind the card and ends round */
    private class Under(private val c: Context) : Drawable() { private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = FIRE }
        override fun draw(cv: Canvas) { val r = c.px(34).toFloat(); val w = bounds.width().toFloat(); cv.save(); cv.clipRect(0f, -2f, w, c.px(48).toFloat()); cv.drawRoundRect(0f, -3 * r, w, c.px(48).toFloat(), r, r, p); cv.restore() }
        override fun setAlpha(x: Int) {}; override fun setColorFilter(f: ColorFilter?) {}; @Deprecated("x") override fun getOpacity() = PixelFormat.TRANSLUCENT }
    /** the card on the orange: only a dark shadow, a light one would glow there */
    private class Card(private val c: Context) : Drawable() { private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val l = AppTheme.look!!
        override fun draw(cv: Canvas) { val b = android.graphics.RectF(bounds); val r = c.px(24).toFloat(); p.style = Paint.Style.FILL; p.shader = null; p.color = 0xFF000000.toInt()
            for (i in 6 downTo 1) { val o = c.px(i).toFloat(); p.alpha = if (l.dark) 22 else 9; cv.drawRoundRect(b.left - o * 0.5f, b.top + o * 0.4f, b.right + o * 0.5f, b.bottom + o * 1.4f, r + o * 0.5f, r + o * 0.5f, p) }
            p.alpha = 255; p.shader = android.graphics.LinearGradient(b.left, b.top, b.right, b.bottom, l.card1, l.card2, android.graphics.Shader.TileMode.CLAMP); cv.drawRoundRect(b, r, r, p); Soft.shine(cv, b, r, l) }
        override fun setAlpha(x: Int) {}; override fun setColorFilter(f: ColorFilter?) {}; @Deprecated("x") override fun getOpacity() = PixelFormat.TRANSLUCENT }
    private fun head(a: Context, s: Say) = col(a) { background = Under(a); setPadding(a.px(14), a.px(10), a.px(14), a.px(10))
        addView(row(a) { background = Card(a); setPadding(a.px(3), 0, a.px(3), 0); for (i in ITEMS) { val on = s.on(i.key)
            addView(s.press(a, col(a) { gravity = Gravity.CENTER; addView(icon(a, i.icon, ink(i), 25)); addView(fit(a, i.name, 11f, if (on) Ui.accent else Ui.text, on), lp(-1, a.px(18)) { topMargin = a.px(3) }); addView(View(a).apply { if (on) background = GradientDrawable().apply { setColor(Ui.fill1); cornerRadius = a.px(2).toFloat() } }, lp(a.px(16), a.px(3)) { topMargin = a.px(1) }) }, i), lp(0, -1, 1f)) } }, lp(-1, a.px(68))) }

    private fun bar(a: Context, s: Say) = col(a) { setPadding(a.px(14), a.px(9), a.px(14), a.px(8)); val dark = AppTheme.look!!.dark; val c = 0xFFE2E6F0.toInt()
        addView(row(a) { background = full(a, 28, if (dark) 0xFF444B59.toInt() else 0xFF20232B.toInt(), 4f); setPadding(a.px(6), 0, a.px(6), 0); for (i in ITEMS) { val on = s.on(i.key)
            if (on) addView(s.press(a, row(a) { gravity = Gravity.CENTER; background = GradientDrawable().apply { setColor(FIRE); cornerRadius = a.px(22).toFloat() }; setPadding(a.px(11), 0, a.px(13), 0); addView(icon(a, i.icon, WHITE, 22)); addView(Ui.label(a, i.name, lim(a, 14.5f), WHITE, true).apply { maxLines = 1; includeFontPadding = false }, lp(-2, -2) { marginStart = a.px(5) }) }, i), lp(-2, a.px(44)))
            else addView(s.press(a, FrameLayout(a).apply { addView(IconView(a, i.icon, c, 24), FrameLayout.LayoutParams(a.px(24), a.px(24), Gravity.CENTER)) }, i), lp(0, a.px(48), 1f)) } }, lp(-1, a.px(56))) }
}

/** One design drawn small, made of the same parts as the real one. */
@android.annotation.SuppressLint("ViewConstructor")
class TopMini(c: Context, private val t: Int, private val on: Boolean) : FrameLayout(c) {
    private val d = resources.displayMetrics.density; private val wide = (384 * d).toInt(); private val high = (300 * d).toInt(); private val inner = FrameLayout(c)
    init { contentDescription = "Top ${Tops.ALL.first { it.first == t }.second}" + if (on) ", chosen" else ""; isFocusable = true; isClickable = true; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES; val fire = t == Tops.HEAD; val ink = if (fire) 0xFFFFFFFF.toInt() else Ui.text
        val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; clipChildren = false; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            addView(LinearLayout(c).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(Ui.dp(c, 16), Ui.dp(c, 12), Ui.dp(c, 8), Ui.dp(c, 6)); if (fire) setBackgroundColor(Tops.FIRE)
                addView(LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; addView(Ui.label(c, "Photos", 28f, ink, true).apply { typeface = Ui.head; maxLines = 1 }); if (t != Tops.TILES && t != Tops.THREE) addView(Ui.label(c, "2,588", 12.5f, if (fire) ink else Ui.muted)) }, LinearLayout.LayoutParams(0, -2, 1f)); Tops.acts(c, this, t, ink) { } })
            addView(Tops.block(c, t, Tops.Say({ 2588 }, { it == "home" }, {}, {})))
            for (r in 0..2) addView(LinearLayout(c).apply { for (i in 0..3) addView(View(c).apply { setBackgroundColor(if ((r * 4 + i) % 3 == 0) Look.alpha(Ui.muted, 0x55) else if (i % 2 == 0) Look.alpha(Ui.muted, 0x38) else Look.alpha(Ui.muted, 0x48)) }, LinearLayout.LayoutParams(0, Ui.dp(c, 96), 1f).apply { val g = maxOf(1, Ui.dp(c, 2)); setMargins(g, g, g, g) }) }, LinearLayout.LayoutParams(-1, -2).apply { if (r == 0) topMargin = Ui.dp(c, 12) }) }
        inner.background = Ui.background(); inner.addView(col, LayoutParams(-1, -2)); addView(inner); setWillNotDraw(false); outlineProvider = object : android.view.ViewOutlineProvider() { override fun getOutline(v: View, o: android.graphics.Outline) = o.setRoundRect(0, 0, v.width, v.height, 18 * d) }; clipToOutline = true
        foreground = GradientDrawable().apply { cornerRadius = 18 * d; setColor(0); setStroke(Ui.dp(c, if (on) 3 else 1), if (on) Ui.fill1 else Ui.stroke) } }
    override fun onMeasure(w: Int, h: Int) { val x = MeasureSpec.getSize(w); inner.measure(MeasureSpec.makeMeasureSpec(wide, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(high, MeasureSpec.EXACTLY)); setMeasuredDimension(x, x * high / wide) }
    override fun onLayout(ch: Boolean, l: Int, t: Int, r: Int, b: Int) { inner.layout(0, 0, wide, high); inner.pivotX = 0f; inner.pivotY = 0f; inner.scaleX = (r - l).toFloat() / wide; inner.scaleY = inner.scaleX }
    override fun onInterceptTouchEvent(e: MotionEvent) = true
}
