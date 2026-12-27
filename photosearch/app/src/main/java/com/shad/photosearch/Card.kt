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
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** One side of a card: its picture, and where the four corners of the card are in it. */
class CardSide(val pic: Bitmap) {
    /** x, y of top left, top right, bottom right, bottom left */
    var q: FloatArray; var found = false; var out: Bitmap; private set
    init { val k = min(1f, 300f / max(pic.width, pic.height)); val s = Bitmap.createScaledBitmap(pic, max(1, (pic.width * k).toInt()), max(1, (pic.height * k).toInt()), true); val px = IntArray(s.width * s.height); s.getPixels(px, 0, s.width, 0, 0, s.width, s.height); val c = try { Edges.card(px, s.width, s.height) } catch (_: Exception) { null }
        if (c != null) { found = true; val mx = (c[0] + c[2] + c[4] + c[6]) / 4; val my = (c[1] + c[3] + c[5] + c[7]) / 4; q = FloatArray(8) { val m = if (it % 2 == 0) mx else my; ((m + (c[it] - m) * 1.012f + 0.5f) / k).coerceIn(0f, (if (it % 2 == 0) pic.width else pic.height).toFloat()) } }
        else { val lie = pic.width >= pic.height; val r = if (lie) Edges.CARD else 1 / Edges.CARD; val w = min(pic.width * 0.94f, pic.height * 0.94f * r); val h = w / r; val x = (pic.width - w) / 2; val y = (pic.height - h) / 2; q = floatArrayOf(x, y, x + w, y, x + w, y + h, x, y + h) }
        if (Edges.shape(q) < 1f) q = turned(q, 3); out = cut() }
    private fun turned(p: FloatArray, by: Int) = FloatArray(8) { p[(it + by * 2) % 8] }
    fun turn() { q = turned(q, 2); out = cut() }
    fun set(p: FloatArray) { q = p; found = true; out = cut() }
    /** the card alone, flat and upright, 450 dots to the inch */
    private fun cut(): Bitmap { val w = 1516; val h = 956; val m = Matrix(); m.setPolyToPoly(q, 0, floatArrayOf(0f, 0f, w.toFloat(), 0f, w.toFloat(), h.toFloat(), 0f, h.toFloat()), 0, 4); val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); Canvas(b).apply { drawColor(Color.WHITE); drawBitmap(pic, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)) }; return b }
}

/** Both sides of a National ID or another card on one sheet of A4, as big as they are in the hand. */
class CardPage(private val a: Host, l: List<Uri>) : Screen {
    override val title = "ID page"; private val box = vbox(a); override val view: View = scroll(a, box); private val sides = arrayOfNulls<CardSide>(2); private var grey = false
    private val say = small(a, ""); private val sheet = PaperView(a) { c -> draw(c, true) }
    init { sheet.touched = { _, y -> touch(if (y < (Y1 + CH + Y2) / 2) 0 else 1) }; sheet.contentDescription = "The page, touch a side to change it"
        box.paper(sheet); box.addView(say); box.addView(switchCard(a, "Black and white", false) { grey = it; sheet.invalidate() })
        box.addView(pair(a, "Save PDF", "Print", first = { ready { A4.savePdf(a, "ID page") { c -> draw(c, false) } } }, second = { ready { A4.print(a, "ID page") { c -> draw(c, false) } } })); l.take(2).forEachIndexed { i, u -> load(i, u) }; tell() }
    internal fun put(i: Int, s: CardSide) { sides[i] = s; tell() }
    private fun ready(f: () -> Unit) { if (sides.all { it == null }) a.toast("Add a side first") else f() }
    private fun load(i: Int, u: Uri) { say.text = "Looking for the card…"; val app = a.applicationContext; bg { val s = try { CardSide(Tools.load(app, u, 2600)) } catch (_: Throwable) { null }; ui { if (a.isDestroyed) return@ui; if (s == null) a.toast("This picture cannot be opened") else sides[i] = s; tell() } } }
    private fun tell() { say.text = if (sides.any { it != null && !it.found }) "Touch a side to set its corners" else if (sides.all { it != null }) "A4, both sides at their real size" else if (sides.all { it == null }) "Looking for the card…" else "Touch the empty place to add the other side"; sheet.invalidate() }
    private fun touch(i: Int) { val s = sides[i]; if (s == null) { Pick.one(a) { u -> load(i, u) }; return }
        Sheet(a, if (i == 0) "First side" else "Second side").apply { row("select", "Set the corners") { a.open("Corners", CornerPage(a, s) { tell() }) }; row("rotate", "Upside down") { s.turn(); tell() }; row("sort", "Change places") { sides.reverse(); tell() }; row("image", "Another picture") { Pick.one(a) { u -> load(i, u) } }; row("close", "Take it off") { sides[i] = null; tell() } }.show() }
    private val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private fun draw(c: Canvas, screen: Boolean) { for (i in 0..1) { val r = RectF((A4.W - CW) / 2, if (i == 0) Y1 else Y2, (A4.W + CW) / 2, (if (i == 0) Y1 else Y2) + CH); val s = sides[i]; val round = 3.18f
            if (s != null) { c.save(); c.clipPath(Path().apply { addRoundRect(r, round, round, Path.Direction.CW) }); p.colorFilter = if (grey) GREY else null; c.drawBitmap(s.out, null, r, p); c.restore(); p.colorFilter = null }
            if (s != null || screen) { p.style = Paint.Style.STROKE; p.strokeWidth = 0.2f; p.color = 0xFFB9BDC6.toInt(); if (s == null) p.pathEffect = DashPathEffect(floatArrayOf(2f, 2f), 0f); c.drawRoundRect(r, round, round, p); p.pathEffect = null; if (s == null) { p.strokeWidth = 0.7f; c.drawLine(r.centerX() - 5, r.centerY(), r.centerX() + 5, r.centerY(), p); c.drawLine(r.centerX(), r.centerY() - 5, r.centerX(), r.centerY() + 5, p) }; p.style = Paint.Style.FILL } } }
    companion object { const val CW = 85.6f; const val CH = 53.98f; const val Y1 = 48f; const val Y2 = 128f }
}

/** the finger puts the four corners where the corners of the card are */
class CornerPage(private val a: Host, private val s: CardSide, private val done: () -> Unit) : Screen {
    override val title = "Corners"; private val v = CornerView(a, s.pic, s.q.copyOf()); private val foot = LinearLayout(a)
    override val view: View = vbox(a).apply { addView(v, LinearLayout.LayoutParams(-1, 0, 1f)); addView(small(a, "Pull each ring to a corner of the card")); addView(foot); val m = Ui.dp(a, 16); foot.setPadding(m, 0, m, a.bottomInset + Ui.dp(a, 12)); foot.addView(pair(a, "Cancel", "Done", first = { a.pop() }, second = { s.set(v.q); a.pop(); done() }), LinearLayout.LayoutParams(-1, -2)) }
}
@SuppressLint("ViewConstructor")
class CornerView(c: Context, private val pic: Bitmap, val q: FloatArray) : View(c) { private val m = Matrix(); private val inv = Matrix(); private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); private val d = resources.displayMetrics.density; private var on = -1; private var dx = 0f; private var dy = 0f
    override fun onSizeChanged(w: Int, h: Int, x: Int, y: Int) { val g = 22 * d; val s = min((w - 2 * g) / pic.width, (h - 2 * g) / pic.height); m.setScale(s, s); m.postTranslate((w - pic.width * s) / 2, (h - pic.height * s) / 2); m.invert(inv) }
    override fun onDraw(cv: Canvas) { p.style = Paint.Style.FILL; p.alpha = 255; cv.drawBitmap(pic, m, p); val t = FloatArray(8); m.mapPoints(t, q); val f = Path().apply { moveTo(t[0], t[1]); for (i in 1..3) lineTo(t[i * 2], t[i * 2 + 1]); close() }
        cv.save(); cv.clipRect(RectF(0f, 0f, pic.width.toFloat(), pic.height.toFloat()).also { m.mapRect(it) }); cv.clipOutPath(f); cv.drawColor(0x66000000); cv.restore(); p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f * d; p.color = Ui.accent; cv.drawPath(f, p); for (i in 0..3) { p.style = Paint.Style.FILL; p.color = 0x55FFFFFF; cv.drawCircle(t[i * 2], t[i * 2 + 1], 15 * d, p); p.style = Paint.Style.STROKE; p.color = Ui.accent; cv.drawCircle(t[i * 2], t[i * 2 + 1], 15 * d, p) } }
    @SuppressLint("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent): Boolean { val t = FloatArray(8); m.mapPoints(t, q); when (e.actionMasked) {
        MotionEvent.ACTION_DOWN -> { on = (0..3).minByOrNull { hypot(t[it * 2] - e.x, t[it * 2 + 1] - e.y) }!!; if (hypot(t[on * 2] - e.x, t[on * 2 + 1] - e.y) > 70 * d) on = -1 else { dx = t[on * 2] - e.x; dy = t[on * 2 + 1] - e.y } }
        MotionEvent.ACTION_MOVE -> if (on >= 0) { val z = floatArrayOf(e.x + dx, e.y + dy); inv.mapPoints(z); q[on * 2] = z[0].coerceIn(0f, pic.width.toFloat()); q[on * 2 + 1] = z[1].coerceIn(0f, pic.height.toFloat()); invalidate() }
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> on = -1 }; return true }
}
