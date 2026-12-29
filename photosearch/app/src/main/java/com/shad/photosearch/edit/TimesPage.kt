package com.shad.photosearch

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.net.Uri
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import kotlin.math.max
import kotlin.math.min

/** Two pictures of two times as one. */
class TimesPage(private val a: Host, private var one: Uri, private var two: Uri) : Screen {
    override val title = "Before and after"; private val stage = FrameLayout(a); private val foot = vbox(a); private var way = 0; private var years = true; private val pics = ArrayList<Bitmap>(); private var word = HashMap<Bitmap, String>(); private var both: CollageView? = null; private var slide: SlideView? = null
    override val view: View = vbox(a).apply { addView(stage, LinearLayout.LayoutParams(-1, 0, 1f)); val m = Ui.dp(a, 16); foot.setPadding(m, Ui.dp(a, 6), m, a.bottomInset + Ui.dp(a, 10)); foot.clipToPadding = false; foot.clipChildren = false; addView(foot) }
    init { load(false) }
    private fun load(asIs: Boolean) { if (one == Uri.EMPTY) return; stage.removeAllViews(); stage.addView(waiting(a, "Opening…")); val app = a.applicationContext; bg { val r = try { listOf(one, two).map { u -> Triple(u, Tools.load(app, u, 2000), Dates.sure(app, u)) } } catch (_: Throwable) { null }; ui { if (a.isDestroyed) return@ui; if (r == null) { a.toast("These pictures cannot be opened"); a.finish(); return@ui }
        // the older one stands first
        val l = if (!asIs && r[0].third != null && r[1].third != null && r[0].third!! > r[1].third!!) r.reversed() else r; one = l[0].first; two = l[1].first; show(l.map { it.second }, l.map { it.third }) } } }
    internal fun show(l: List<Bitmap>, t: List<Long?>) { pics.clear(); pics += l; word.clear(); val same = t[0] != null && t[1] != null && DateName.year(t[0]!!) == DateName.year(t[1]!!); for (i in 0..1) t[i]?.let { word[l[i]] = java.text.SimpleDateFormat(if (same) "MMM yyyy" else "yyyy", java.util.Locale.ENGLISH).format(java.util.Date(it)) }; draw() }
    private val d = a.resources.displayMetrics.density
    private fun draw() { stage.removeAllViews(); both = null; slide = null; val r = pics.map { it.width.toFloat() / it.height }.let { (it[0] + it[1]) / 2 }.coerceIn(0.56f, 1.78f)
        if (way == 2) slide = SlideView(a, pics, r).also { v -> v.over = { c, f, b -> tag(c, f, b) }; stage.addView(v, FrameLayout.LayoutParams(-1, -1)) }
        else both = CollageView(a, pics).also { v -> v.back = AppTheme.look?.bg1 ?: Ui.bg1; v.gap = 0.018f; v.round = 0.05f; v.ratio = if (way == 0) 2 * r else r / 2; v.layout = if (way == 0) listOf(RectF(0f, 0f, 0.5f, 1f), RectF(0.5f, 0f, 1f, 1f)) else listOf(RectF(0f, 0f, 1f, 0.5f), RectF(0f, 0.5f, 1f, 1f)); v.over = { c, f, b -> tag(c, f, b) }; stage.addView(v, FrameLayout.LayoutParams(-1, -1)) }
        tools() }
    private var big = 1f
    private fun tag(c: Canvas, f: RectF, b: Bitmap) { val s = word[b]; if (years && s != null) pill(c, s, f.left + 10 * d * big, f.bottom - 38 * d * big, d * big) }
    private fun tools() { foot.removeAllViews(); foot.addView(Ui.label(a, "Layout", 15f, Ui.text, true).apply { setPadding(Ui.dp(a, 4), 0, 0, Ui.dp(a, 10)) }); foot.addView(flow(a).apply { for ((i, n) in listOf("Side by side", "One above", "Slider").withIndex()) addView(Ui.chip(a, n, i == way) { if (way != i) { way = i; draw() } }) })
        if (word.isNotEmpty()) foot.addView(switchCard(a, "Show the years", years) { years = it; both?.invalidate(); slide?.invalidate() }); foot.addView(pair(a, "Change", "Save", first = { change() }, second = { save() })) }
    private fun change() = Sheet(a, "Change").apply { row("image", "The first picture") { Pick.one(a) { u -> one = u; load(true) } }; row("image", "The second picture") { Pick.one(a) { u -> two = u; load(true) } }; row("sort", "Change places") { val x = one; one = two; two = x; pics.reverse(); draw() } }.show().let { }
    /** 2400 wide or high, on white; the pills grow with it */
    private fun save() { val v: View = both ?: slide ?: return; val r = both?.ratio ?: slide!!.ratio; val w = if (r >= 1) 2400 else (2400 * r).toInt(); val seen = both?.let { min(it.width - 28 * d, (it.height - 28 * d) * r) } ?: slide!!.frame().width(); keepNew(a, "Before_after") { val k = w / max(1f, seen); big = k; try { both?.let { val old = it.back; it.back = Color.WHITE; try { it.render(w) } finally { it.back = old } } ?: slide!!.render(w) } finally { big = 1f; v.postInvalidate() } } }
}

/** the second picture lies under the first one; the finger pulls the line between them */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class SlideView(c: Context, private val pics: List<Bitmap>, val ratio: Float) : View(c) { private var at = 0.5f; private val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG); private val d = resources.displayMetrics.density; var over: ((Canvas, RectF, Bitmap) -> Unit)? = null
    init { contentDescription = "Pull the line to the side" }
    fun frame(): RectF { val g = 16 * d; val w = min(width - 2 * g, (height - 2 * g) * ratio); val h = w / ratio; return RectF((width - w) / 2, (height - h) / 2, (width + w) / 2, (height + h) / 2) }
    private fun paint(c: Canvas, f: RectF, u: Float, round: Float) { fun one(b: Bitmap) { val k = max(f.width() / b.width, f.height() / b.height); c.drawBitmap(b, Matrix().apply { setTranslate(-b.width / 2f, -b.height / 2f); postScale(k, k); postTranslate(f.centerX(), f.centerY()) }, p) }
        c.save(); c.clipPath(Path().apply { addRoundRect(f, round, round, Path.Direction.CW) }); val x = f.left + f.width() * at; c.save(); c.clipRect(x, f.top, f.right, f.bottom); one(pics[1]); c.restore(); c.save(); c.clipRect(f.left, f.top, x, f.bottom); one(pics[0]); c.restore()
        c.save(); c.clipRect(f.left, f.top, x, f.bottom); over?.invoke(c, f, pics[0]); c.restore(); c.save(); c.clipRect(x, f.top, f.right, f.bottom); over?.invoke(c, RectF(f.centerX(), f.top, f.right, f.bottom), pics[1]); c.restore()
        p.color = Color.WHITE; p.strokeWidth = 3 * u; c.drawLine(x, f.top, x, f.bottom, p); p.color = 0x40000000; c.drawCircle(x, f.centerY() + u, 19 * u, p); p.color = Color.WHITE; c.drawCircle(x, f.centerY(), 18 * u, p); p.color = Ui.accent; for (s in listOf(-1f, 1f)) { val y = f.centerY(); c.drawLine(x + s * 9 * u, y, x + s * 5 * u, y - 4 * u, p); c.drawLine(x + s * 9 * u, y, x + s * 5 * u, y + 4 * u, p) }; p.color = Color.BLACK; c.restore() }
    override fun onDraw(cv: Canvas) = paint(cv, frame(), d, 24 * d)
    override fun onTouchEvent(e: MotionEvent): Boolean { val f = frame(); at = ((e.x - f.left) / f.width()).coerceIn(0f, 1f); invalidate(); return true }
    fun render(w: Int): Bitmap { val b = Bitmap.createBitmap(w, (w / ratio).toInt(), Bitmap.Config.ARGB_8888); paint(Canvas(b).apply { drawColor(Color.WHITE) }, RectF(0f, 0f, b.width.toFloat(), b.height.toFloat()), d * w / max(1f, frame().width()), 0f); return b }
}
