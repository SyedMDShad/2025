package com.shad.photosearch

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.net.Uri
import android.os.Bundle
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import kotlin.math.max
import kotlin.math.min

/** Every way to put some pictures into one frame, as parts of the frame. */
object Layouts {
    private fun parts(n: Int, most: Int, rows: Int): List<List<Int>> = if (n == 0) listOf(emptyList()) else if (rows == 0) emptyList() else (1..min(n, most)).flatMap { k -> parts(n - k, most, rows - 1).map { listOf(k) + it } }
    private fun rows(p: List<Int>, high: List<Float>, turn: Boolean): List<RectF> { val sum = high.sum(); var y = 0f; val o = ArrayList<RectF>(); p.forEachIndexed { i, k -> val h = high[i] / sum; for (x in 0 until k) { val a = x / k.toFloat(); val b = (x + 1) / k.toFloat(); o += if (turn) RectF(y, a, y + h, b) else RectF(a, y, b, y + h) }; y += h }; return o }
    fun of(n: Int): List<List<RectF>> { val o = LinkedHashMap<String, List<RectF>>(); val all = parts(n, if (n > 6) 4 else 3, if (n > 6) 4 else 3).sortedBy { p -> p.max() - p.min() + p.size * 0.1f }
        for (p in all) for (t in listOf(false, true)) { val even = rows(p, p.map { 1f }, t); o.putIfAbsent(key(even), even); if (p.size > 1 && p.first() <= p.last()) { val big = rows(p, p.mapIndexed { i, _ -> if (i == 0) 2f else 1f }, t); o.putIfAbsent(key(big), big) } }
        return o.values.take(24) }
    private fun key(l: List<RectF>) = l.joinToString { "%.2f %.2f %.2f %.2f".format(java.util.Locale.ENGLISH, it.left, it.top, it.right, it.bottom) }
}

/** The frame with its pictures. A finger moves a picture in its place, two fingers make it bigger. Only after the button Swap does a finger carry it to another place. */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class CollageView(c: Context, val pics: ArrayList<Bitmap>) : View(c) {
    class Spot { var x = 0f; var y = 0f; var zoom = 1f }
    var layout: List<RectF> = emptyList(); set(v) { field = v; spots.forEach { it.x = 0f; it.y = 0f; it.zoom = 1f }; invalidate() }
    var ratio = 1f; set(v) { field = v; invalidate() }; var gap = 0.012f; set(v) { field = v; invalidate() }; var round = 0.02f; set(v) { field = v; invalidate() }; var back = Color.WHITE; set(v) { field = v; invalidate() }
    private val spots = pics.map { Spot() }.toMutableList(); private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); private var on = -1; private var carry = false; private var cx = 0f; private var cy = 0f; private var lx = 0f; private var ly = 0f
    private val soft by lazy { var b = pics[0]; while (max(b.width, b.height) > 60) b = Bitmap.createScaledBitmap(b, max(1, b.width / 2), max(1, b.height / 2), true); b }
    private fun frame(): RectF { val m = Ui.dp(context, 14).toFloat(); val w = width - 2 * m; val h = height - 2 * m; val k = min(w, h * ratio); return RectF(width / 2f - k / 2, height / 2f - k / ratio / 2, width / 2f + k / 2, height / 2f + k / ratio / 2) }
    private fun cell(i: Int, f: RectF): RectF { val g = gap * f.width(); val r = layout[i]; val w = f.width() - g; val h = f.height() - g; return RectF(f.left + g + r.left * w, f.top + g + r.top * h, f.left + r.right * w, f.top + r.bottom * h) }
    private fun place(i: Int, c: RectF): Matrix { val b = pics[i]; val s = spots[i]; val k = max(c.width() / b.width, c.height() / b.height) * s.zoom; val fx = max(0f, (b.width * k - c.width()) / 2); val fy = max(0f, (b.height * k - c.height()) / 2); s.x = s.x.coerceIn(-1f, 1f); s.y = s.y.coerceIn(-1f, 1f); return Matrix().apply { setTranslate(-b.width / 2f, -b.height / 2f); postScale(k, k); postTranslate(c.centerX() + s.x * fx, c.centerY() + s.y * fy) } }
    fun paint(cv: Canvas, f: RectF) { cv.save(); cv.clipRect(f); if (back == 0) { val k = max(f.width() / soft.width, f.height() / soft.height) * 1.1f; p.shader = null; p.alpha = 255; cv.drawBitmap(soft, Matrix().apply { setTranslate(-soft.width / 2f, -soft.height / 2f); postScale(k, k); postTranslate(f.centerX(), f.centerY()) }, p); cv.drawColor(0x33000000) } else cv.drawColor(back)
        for (i in layout.indices) { val c = cell(i, f); p.alpha = if (carry && i == on) 90 else 255; p.shader = BitmapShader(pics[i], Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(place(i, c)) }; val r = round * f.width(); cv.drawRoundRect(c, r, r, p); over?.invoke(cv, c, pics[i]) }; p.shader = null; p.alpha = 255; cv.restore() }
    /** draws something more on each picture */
    var over: ((Canvas, RectF, Bitmap) -> Unit)? = null; set(v) { field = v; invalidate() }
    override fun onDraw(cv: Canvas) { if (layout.isEmpty()) return; val f = frame(); paint(cv, f); if (carry && on >= 0) { val b = pics[on]; val k = Ui.dp(context, 110) / max(b.width, b.height).toFloat(); cv.drawBitmap(b, Matrix().apply { setTranslate(-b.width / 2f, -b.height / 2f); postScale(k, k); postTranslate(cx, cy - Ui.dp(context, 30)) }, p) } }
    private val pinch = ScaleGestureDetector(c, object : ScaleGestureDetector.SimpleOnScaleGestureListener() { override fun onScale(g: ScaleGestureDetector): Boolean { if (on >= 0 && !carry) { spots[on].zoom = (spots[on].zoom * g.scaleFactor).coerceIn(1f, 5f); invalidate() }; return true } })
    /** the next finger carries a picture to another place, once */
    var swap = false; set(v) { field = v; invalidate() }; var swapped: () -> Unit = {}
    private fun at(x: Float, y: Float): Int { val f = frame(); return layout.indices.firstOrNull { cell(it, f).contains(x, y) } ?: -1 }
    override fun onTouchEvent(e: MotionEvent): Boolean { pinch.onTouchEvent(e); cx = e.x; cy = e.y
        when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { on = at(e.x, e.y); lx = e.x; ly = e.y; if (on >= 0 && swap) { carry = true; performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); invalidate() } }
            MotionEvent.ACTION_POINTER_UP -> { val k = if (e.actionIndex == 0) 1 else 0; lx = e.getX(k); ly = e.getY(k); return true }
            MotionEvent.ACTION_MOVE -> { val dx = e.x - lx; val dy = e.y - ly; if (carry) { } else if (on >= 0 && !pinch.isInProgress) { val c = cell(on, frame()); val b = pics[on]; val s = spots[on]; val k = max(c.width() / b.width, c.height() / b.height) * s.zoom; val fx = (b.width * k - c.width()) / 2; val fy = (b.height * k - c.height()) / 2; if (fx > 1) s.x += dx / fx; if (fy > 1) s.y += dy / fy }; lx = e.x; ly = e.y; invalidate() }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { if (carry) { val to = at(e.x, e.y); if (to >= 0 && to != on) { java.util.Collections.swap(pics, on, to); java.util.Collections.swap(spots, on, to); spots[on] = Spot(); spots[to] = Spot(); swap = false; swapped() } }; carry = false; on = -1; invalidate() } }
        return true }
    fun render(w: Int): Bitmap { val b = Bitmap.createBitmap(w, (w / ratio).toInt(), Bitmap.Config.ARGB_8888); paint(Canvas(b), RectF(0f, 0f, b.width.toFloat(), b.height.toFloat())); return b }
}

class CollageActivity : Host() {
    private lateinit var hold: FrameLayout; private lateinit var foot: LinearLayout; private var v: CollageView? = null; private var tab = 0; private var pick = 0; private var saving = false
    override fun home(): Screen = object : Screen { override val title = "Collage"; override val view = vbox(this@CollageActivity).apply { hold = FrameLayout(context); addView(hold, LinearLayout.LayoutParams(-1, 0, 1f)); foot = vbox(context); addView(foot, LinearLayout.LayoutParams(-1, -2)) }
        override fun head(box: LinearLayout) { if (v != null) box.addView(NamedBtn(this@CollageActivity, "check", "Save", Ui.accent) { save() }) } }
    override fun insets() { foot.setPadding(0, 0, 0, bottomInset + Ui.dp(this, 10)) }
    override fun onCreate(b: Bundle?) { Api.init(this); restyle(this); super.onCreate(b); @Suppress("DEPRECATION") val l = intent.getParcelableArrayListExtra<Uri>("uris") ?: run { finish(); return }; hold.addView(android.widget.ProgressBar(this), FrameLayout.LayoutParams(-2, -2, android.view.Gravity.CENTER))
        bg { val p = ArrayList<Bitmap>(); for (u in l.take(9)) try { p += Tools.load(this, u, if (l.size > 4) 1400 else 2000) } catch (_: Throwable) { }; ui { if (isDestroyed) return@ui; if (p.size < 2) { toast("Choose at least 2 pictures"); finish() } else { val x = CollageView(this, p); v = x; x.layout = Layouts.of(p.size)[0]; x.swapped = { draw() }; hold.removeAllViews(); hold.addView(x, FrameLayout.LayoutParams(-1, -1)); headline(); draw() } } } }
    private fun strip(fill: (LinearLayout) -> Unit) = foot.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; addView(hbox(context).apply { val q = Ui.dp(context, 14); setPadding(q, Ui.dp(context, 8), q, 0); minimumHeight = Ui.dp(context, 70); fill(this) }) })
    private fun draw() { val x = v ?: return; foot.removeAllViews(); foot.addView(Ui.label(this, if (x.swap) "Pull one picture onto another" else "Move with a finger, pinch to zoom", 12.5f, Ui.muted).apply { gravity = android.view.Gravity.CENTER })
        strip { r -> when (tab) { 0 -> for ((i, l) in Layouts.of(x.pics.size).withIndex()) r.addView(object : View(this) { val p = Paint(Paint.ANTI_ALIAS_FLAG); override fun onDraw(c: Canvas) { p.color = if (i == pick) Ui.accent else Ui.muted; val g = Ui.dp(context, 2).toFloat(); for (q in l) c.drawRoundRect(q.left * width + g / 2, q.top * height + g / 2, q.right * width - g / 2, q.bottom * height - g / 2, g, g, p) } }.apply { val s = Ui.dp(context, 50); layoutParams = LinearLayout.LayoutParams(s, s).apply { marginEnd = Ui.dp(context, 12) }; contentDescription = "Layout ${i + 1}"; isFocusable = true; Ui.pressable(this); setOnClickListener { pick = i; x.layout = l; draw() } })
            1 -> for ((n, k) in listOf("1:1" to 1f, "4:5" to 0.8f, "3:4" to 0.75f, "9:16" to 9f / 16, "4:3" to 4f / 3, "16:9" to 16f / 9)) r.addView(Ui.chip(this, n, x.ratio == k) { x.ratio = k; draw() })
            2 -> { for ((n, k) in listOf("No line" to 0f, "Thin" to 0.012f, "Wide" to 0.03f)) r.addView(Ui.chip(this, n, x.gap == k) { x.gap = k; draw() }); for ((n, k) in listOf("Sharp corners" to 0f, "Round" to 0.02f, "Very round" to 0.06f)) r.addView(Ui.chip(this, n, x.round == k) { x.round = k; draw() }) }
            else -> for (k in listOf(Color.WHITE, Color.BLACK, 0, 0xFFFFD6E7.toInt(), 0xFFCDEFFF.toInt(), 0xFFFFF4DF.toInt(), 0xFFD8F0C4.toInt(), 0xFF26282C.toInt(), 0xFF8C1C2B.toInt(), 0xFF1F3D7A.toInt())) if (k == 0) r.addView(Ui.chip(this, "Blurred photo", x.back == 0) { x.back = 0; draw() }) else r.addView(View(this).apply { val s = Ui.dp(context, 42); layoutParams = LinearLayout.LayoutParams(s, s).apply { marginEnd = Ui.dp(context, 10) }; background = Ui.roundBg(context, k, 99, 0).apply { setStroke(Ui.dp(context, if (x.back == k) 3 else 1), if (x.back == k) Ui.accent else Ui.muted) }; contentDescription = "Colour"; isFocusable = true; Ui.pressable(this); setOnClickListener { x.back = k; draw() } }) } }
        strip { r -> for ((i, n) in listOf("Layout", "Shape", "Lines", "Background").withIndex()) r.addView(Ui.chip(this, n, i == tab) { tab = i; draw() }); r.addView(Ui.chip(this, "Swap", x.swap) { x.swap = !x.swap; draw() }) } }
    private fun save() { val x = v ?: return; if (saving) return; saving = true; toast("Saving…"); bg { val u = try { Tools.saveImage(this, try { x.render(3000) } catch (_: OutOfMemoryError) { x.render(1800) }, "Collage", false) } catch (_: Throwable) { null }; ui { saving = false; if (u == null) toast("It could not be saved") else { Lib.load(this, true); toast("Saved as a new photo"); startActivity(Intent(this, ViewerActivity::class.java).setData(u)); finish() } } } }
    companion object { fun open(a: Context, l: List<Uri>) = a.startActivity(Intent(a, CollageActivity::class.java).putParcelableArrayListExtra("uris", ArrayList(l)))
        fun choose(a: Host) = a.ask(Intent(a, PickActivity::class.java).setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true).putExtra("max", 9)) { r -> val d = r.data ?: return@ask; val l = ArrayList<Uri>(); d.data?.let { l += it }; d.clipData?.let { c -> for (i in 0 until c.itemCount) if (c.getItemAt(i).uri !in l) l += c.getItemAt(i).uri }; if (l.size < 2) a.toast("Choose at least 2 pictures") else open(a, l) } }
}
