package com.shad.photosearch

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.net.Uri
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.min

/** The sizes and where the head goes, in millimetres; no Android in it, so it can be tested. */
object PassportMath {
    /** [head]: how much of the height goes from the chin to the top of the hair */
    class Size(val name: String, val w: Float, val h: Float, val head: Float, val row: Int, val said: String)
    val SIZES = listOf(Size("40 × 50", 40f, 50f, 0.68f, 4, "40 × 50 mm"), Size("35 × 45", 35f, 45f, 0.72f, 4, "35 × 45 mm"), Size("2 × 2 inch", 50.8f, 50.8f, 0.6f, 3, "2 × 2 inch"))
    const val COPIES = 8; private const val GAP = 5f; private const val TOP = 16f
    /** left and top of copy [i] on the sheet */
    fun place(s: Size, i: Int): Pair<Float, Float> { val all = s.row * s.w + (s.row - 1) * GAP; return (A4.W - all) / 2 + (i % s.row) * (s.w + GAP) to TOP + (i / s.row) * (s.h + GAP) }
    fun bottom(s: Size) = place(s, COPIES - 1).second + s.h
    /** the part of the picture for one photo: middle x, top y, and dots to the millimetre. [x], [y], [w], [h]: the box of the face, brow to chin */
    fun frame(s: Size, x: Float, y: Float, w: Float, h: Float): FloatArray { val tall = h * 1.36f; val k = tall / (s.head * s.h); val crown = y + h - tall; val above = s.h * (1 - s.head) * 0.42f; return floatArrayOf(x + w / 2, crown - above * k, k) }
}

/** Eight photos of the right size on one sheet, ready to cut. */
class PassportPage(private val a: Host, private val src: Uri) : Screen {
    override val title = "Passport size"; private val box = vbox(a); override val view: View = scroll(a, box); private var pic: Bitmap? = null; private var face: RectF? = null; private var mask: Bitmap? = null; private var one: Bitmap? = null
    private var size = PassportMath.SIZES[Api.sp.getInt("pass_size", 0).coerceIn(0, 2)]; private var back = 1
    /** what the owner moved by hand: millimetres to the side, down, and how much bigger */
    private var mx = 0f; private var my = 0f; private var zoom = 1f
    private val sheet = PaperView(a) { c -> draw(c, true) }; private val tools = vbox(a)
    init { sheet.contentDescription = "The page, touch it to move the face"; sheet.touched = { _, _ -> if (pic != null) a.open("Move the photo", FitPage(a, this)) }; box.addView(waiting(a, "Finding the face…"))
        pictureOf(a, src, 2400) { b -> if (b == null) { a.toast("This picture cannot be opened"); a.finish() } else find(b) } }
    private fun find(b: Bitmap) { fun next(r: RectF?) { if (a.isDestroyed) return; face = r; person(b) }
        try { FaceDetection.getClient(FaceDetectorOptions.Builder().setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE).build()).process(InputImage.fromBitmap(b, 0)).addOnSuccessListener { l -> next(l.maxByOrNull { it.boundingBox.width() }?.boundingBox?.let { RectF(it) }) }.addOnFailureListener { next(null) } } catch (_: Throwable) { next(null) } }
    /** who stands before the background; inside the app, so it needs no internet */
    private fun person(b: Bitmap) { fun next() { if (a.isDestroyed) return; if (mask == null) back = -1; show(b) }
        try { Segmentation.getClient(SelfieSegmenterOptions.Builder().setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE).build()).process(InputImage.fromBitmap(b, 0)).addOnSuccessListener { r -> val f = r.buffer.asFloatBuffer(); bg { val m = try { soft(f, r.width, r.height) } catch (_: Throwable) { null }; ui { mask = m; next() } } }.addOnFailureListener { next() } } catch (_: Throwable) { next() } }
    private fun soft(f: FloatBuffer, w: Int, h: Int): Bitmap? { f.rewind(); val m = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val row = IntArray(w); var sum = 0L; for (y in 0 until h) { for (x in 0 until w) { val v = (((f.get() - 0.4f) / 0.4f).coerceIn(0f, 1f) * 255).toInt(); sum += v; row[x] = v shl 24 }; m.setPixels(row, 0, w, 0, y, w, 1) }; return m.takeIf { sum / 255.0 / (w.toDouble() * h) in 0.02..0.98 } }
    /** the build's own drawings use it */
    internal fun show(b: Bitmap, f: RectF? = face, m: Bitmap? = mask) { pic = b; face = f; mask = m; box.removeAllViews(); box.paper(sheet); box.addView(tools); again() }
    fun again() { one = null; sheet.invalidate(); tools.removeAllViews()
        if (face == null) tools.addView(small(a, "No face was found. Touch the page and move the photo by hand"))
        if (mask != null) tools.addView(hbox(a).apply { clipChildren = false; setPadding(Ui.dp(a, 6), 0, 0, Ui.dp(a, 10)); addView(Ui.label(a, "Background", 15f, Ui.text, true).apply { setPadding(0, 0, Ui.dp(a, 26), 0) }); COLOURS.forEachIndexed { i, (n, k) -> addView(dot(n, k, i == back) { back = if (back == i) -1 else i; again() }) } })
        tools.addView(flow(a).apply { for ((i, s) in PassportMath.SIZES.withIndex()) addView(Ui.chip(a, s.name, s === size) { size = s; Api.sp.edit().putInt("pass_size", i).apply(); again() }) })
        tools.addView(pair(a, "Save", "Print", first = { save() }, second = { photo(); A4.print(a, "Passport photos") { c -> draw(c, false) } })) }
    private fun dot(n: String, k: Int, on: Boolean, f: () -> Unit) = FrameLayout(a).apply { val s = Ui.dp(a, 50); layoutParams = LinearLayout.LayoutParams(s, s).apply { marginEnd = Ui.dp(a, 8) }; contentDescription = "$n background" + if (on) ", chosen" else ""; isFocusable = true; Ui.pressable(this)
        addView(View(a).apply { background = Ui.roundBg(a, k, 99, 0).apply { setStroke(Ui.dp(a, 1), 0x33000000) } }, FrameLayout.LayoutParams(Ui.dp(a, 38), Ui.dp(a, 38), Gravity.CENTER)); if (on) background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setStroke(Ui.dp(a, 2), Ui.accent) }; setOnClickListener { f() } }
    /** one finished photo, 508 dots to the inch */
    fun photo(): Bitmap { one?.let { return it }; val b = Bitmap.createBitmap((size.w * 20).toInt(), (size.h * 20).toInt(), Bitmap.Config.ARGB_8888); paint(Canvas(b).apply { scale(20f, 20f) }); one = b; return b }
    val ratio get() = size.w / size.h; val wide get() = size.w
    fun move(dx: Float, dy: Float, z: Float) { mx += dx; my += dy; zoom = (zoom * z).coerceIn(0.4f, 4f); one = null }
    fun reset() { mx = 0f; my = 0f; zoom = 1f; one = null }
    /** in millimetres */
    fun paint(c: Canvas) { val b = pic ?: return; val s = size; val f = face?.let { PassportMath.frame(s, it.left, it.top, it.width(), it.height()) } ?: max(1f, min(b.width / s.w, b.height / s.h)).let { floatArrayOf(b.width / 2f, (b.height - s.h * it) / 2, it) }
        val m = Matrix().apply { setTranslate(-f[0], -f[1]); postScale(1 / f[2], 1 / f[2]); postTranslate(s.w / 2, 0f); postScale(zoom, zoom, s.w / 2, s.h * 0.45f); postTranslate(mx, my) }; val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG); val all = RectF(0f, 0f, s.w, s.h); c.save(); c.clipRect(all); val q = mask
        if (back < 0 || q == null) { c.drawColor(Color.WHITE); c.drawBitmap(b, m, p) } else { c.drawColor(COLOURS[back].second); val l = c.saveLayer(all, null); c.drawBitmap(b, m, p); p.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN); c.save(); c.concat(m); c.drawBitmap(q, null, RectF(0f, 0f, b.width.toFloat(), b.height.toFloat()), p); c.restore(); c.restoreToCount(l) }; c.restore() }
    private fun draw(c: Canvas, screen: Boolean) { if (pic == null) return; val b = photo(); val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG); for (i in 0 until PassportMath.COPIES) { val (x, y) = PassportMath.place(size, i); val r = RectF(x, y, x + size.w, y + size.h); c.drawBitmap(b, null, r, p); p.style = Paint.Style.STROKE; p.strokeWidth = 0.12f; p.color = 0xFF9AA0AA.toInt(); c.drawRect(r, p); p.style = Paint.Style.FILL }
        if (screen) { p.color = 0xFF7A808C.toInt(); p.textAlign = Paint.Align.CENTER; p.textSize = 8f; p.typeface = Soft.face("Regular"); val y = PassportMath.bottom(size) + 18; c.drawText("${PassportMath.COPIES} copies, ${size.said}", A4.W / 2, y, p); c.drawText("ready to cut", A4.W / 2, y + 12, p) } }
    private fun save() { val one = photo(); Sheet(a, "Save").apply { row("doc", "The page as a PDF", "For a print shop") { A4.savePdf(a, "Passport photos") { c -> draw(c, false) } }; row("image", "The page as a picture") { keepNew(a, "Passport_page") { A4.bitmap(300) { c -> draw(c, false) } } }; row("passport", "One photo", "To send or upload") { keepNew(a, "Passport") { one.copy(Bitmap.Config.ARGB_8888, false) } } }.show() }
    companion object { val COLOURS = listOf("White" to 0xFFFFFFFF.toInt(), "Pale blue" to 0xFFD6E4F5.toInt(), "Blue" to 0xFF6FA3DD.toInt()) }
}

/** one photo, big; a finger moves the person, two fingers change the size */
class FitPage(private val a: Host, private val p: PassportPage) : Screen {
    override val title = "Move the photo"; private val foot = LinearLayout(a); private val v = FitView(a, p)
    override val view: View = vbox(a).apply { addView(v, LinearLayout.LayoutParams(-1, 0, 1f)); addView(small(a, "Move with a finger, two fingers for the size. The head should stand between the lines.")); val m = Ui.dp(a, 16); foot.setPadding(m, 0, m, a.bottomInset + Ui.dp(a, 12)); foot.addView(pair(a, "As it was", "Done", first = { p.reset(); v.invalidate() }, second = { a.pop() }), LinearLayout.LayoutParams(-1, -2)); addView(foot) }
    override fun stop() { p.again() }
}
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class FitView(c: Context, private val p: PassportPage) : View(c) { private var lx = 0f; private var ly = 0f; private val line = Paint(Paint.ANTI_ALIAS_FLAG)
    private fun frame(): RectF { val g = Ui.dp(context, 24).toFloat(); val w = min(width - 2 * g, (height - 2 * g) * p.ratio); val h = w / p.ratio; return RectF((width - w) / 2, (height - h) / 2, (width + w) / 2, (height + h) / 2) }
    override fun onDraw(cv: Canvas) { val f = frame(); val k = f.width() / p.wide; cv.save(); cv.translate(f.left, f.top); cv.scale(k, k); p.paint(cv); cv.restore(); val h = PassportMath.SIZES.first { it.w == p.wide }; val top = f.top + h.h * (1 - h.head) * 0.42f * k; val low = top + h.head * h.h * k; line.color = Ui.accent; line.strokeWidth = Ui.dp(context, 1).toFloat(); line.pathEffect = DashPathEffect(floatArrayOf(18f, 12f), 0f); cv.drawLine(f.left, top, f.right, top, line); cv.drawLine(f.left, low, f.right, low, line) }
    private val pinch = ScaleGestureDetector(c, object : ScaleGestureDetector.SimpleOnScaleGestureListener() { override fun onScale(g: ScaleGestureDetector): Boolean { p.move(0f, 0f, g.scaleFactor); invalidate(); return true } })
    override fun onTouchEvent(e: MotionEvent): Boolean { pinch.onTouchEvent(e); when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { lx = e.x; ly = e.y }; MotionEvent.ACTION_POINTER_UP -> { val k = if (e.actionIndex == 0) 1 else 0; lx = e.getX(k); ly = e.getY(k) }
        MotionEvent.ACTION_MOVE -> { if (!pinch.isInProgress) { val k = frame().width() / p.wide; p.move((e.x - lx) / k, (e.y - ly) / k, 1f); invalidate() }; lx = e.x; ly = e.y } }; return true }
}
