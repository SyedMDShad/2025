package com.shad.photosearch

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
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
import android.widget.ProgressBar
import android.widget.SeekBar
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.min

/** The helper that fills a gap in a picture: LaMa, made free for all under Apache 2.0. It comes once, and works on the phone. */
object Filler {
    const val SIZE = 92_591_623L; const val SIDE = 512
    private const val SUM = "7df918ac3921d3daf0aae1d219776cf0dc4e4935f035af81841b40adcf74fdf2"
    private const val FROM = "https://media.githubusercontent.com/media/opencv/opencv_zoo/48b10fa505aeb51fbd127fc60a5c660040e823b7/models/inpainting_lama/inpainting_lama_2025jan.onnx"
    fun file(c: Context) = File(c.filesDir, "m/erase/fill.onnx")
    fun ready(c: Context) = file(c).length() == SIZE
    /** goes on where it stopped; the file counts only when every byte of it is the right one */
    fun fetch(c: Context, on: () -> Boolean, say: (Long) -> Unit) { val to = file(c); to.parentFile!!.mkdirs(); val part = File(to.path + ".part"); if (part.length() > SIZE) part.delete(); if (to.parentFile!!.usableSpace < SIZE + (100L shl 20)) error("The phone is almost full")
        if (part.length() < SIZE) { val had = part.length(); val h = URL(FROM).openConnection() as HttpURLConnection; h.connectTimeout = 20_000; h.readTimeout = 30_000; if (had > 0) h.setRequestProperty("Range", "bytes=$had-"); try { val code = h.responseCode; if (code != 200 && code != 206) error("The helper could not be reached ($code)"); RandomAccessFile(part, "rw").use { o -> var n = if (code == 206) had else 0L; o.setLength(n); o.seek(n); val b = ByteArray(1 shl 16); var last = 0L
                h.inputStream.use { i -> while (true) { if (!on()) error("Stopped"); val k = i.read(b); if (k < 0) break; o.write(b, 0, k); n += k; if (n > SIZE) error("The helper came in wrong"); if (n - last > 400_000) { last = n; say(n) } } } } } finally { h.disconnect() } }
        if (part.length() != SIZE) error("The internet stopped. Try again, it goes on from there."); val d = MessageDigest.getInstance("SHA-256"); part.inputStream().use { i -> val b = ByteArray(1 shl 18); while (true) { val k = i.read(b); if (k < 0) break; d.update(b, 0, k) } }
        if (d.digest().joinToString("") { "%02x".format(it) } != SUM) { part.delete(); error("The helper came in wrong. Try again.") }; if (!part.renameTo(to)) error("The helper could not be kept") }

    private var run: OrtSession? = null
    @Synchronized fun close() { try { run?.close() } catch (_: Exception) { }; run = null }
    /** [pic] and [mask] are SIDE by SIDE; white in the mask is what goes */
    @Synchronized fun fill(c: Context, pic: IntArray, mask: BooleanArray): IntArray { val env = OrtEnvironment.getEnvironment(); val s = run ?: env.createSession(file(c).path, OrtSession.SessionOptions().apply { setIntraOpNumThreads(4); setMemoryPatternOptimization(false); setCPUArenaAllocator(false); setSessionLogLevel(ai.onnxruntime.OrtLoggingLevel.ORT_LOGGING_LEVEL_ERROR) }).also { run = it }; val n = SIDE * SIDE; fun room(k: Int): java.nio.FloatBuffer { return ByteBuffer.allocateDirect(k * 4).order(ByteOrder.nativeOrder()).asFloatBuffer() }
        val x = room(3 * n); val m = room(n); for (i in 0 until n) { val p = pic[i]; x.put(i, (p shr 16 and 255) / 255f); x.put(n + i, (p shr 8 and 255) / 255f); x.put(2 * n + i, (p and 255) / 255f); m.put(i, if (mask[i]) 1f else 0f) }; val l = SIDE.toLong()
        OnnxTensor.createTensor(env, x, longArrayOf(1, 3, l, l)).use { a -> OnnxTensor.createTensor(env, m, longArrayOf(1, 1, l, l)).use { b -> s.run(mapOf("image" to a, "mask" to b)).use { r -> val q = (r.get(0) as OnnxTensor).floatBuffer; fun v(i: Int): Int { return q.get(i).toInt().coerceIn(0, 255) }; return IntArray(n) { (0xFF shl 24) or (v(it) shl 16) or (v(n + it) shl 8) or v(2 * n + it) } } } } }
    /** The square that is looked at: 3.6 times as big as what goes. With less around it the helper guesses the colour, and the place turns dark and bluish.
     *  It stays inside the picture where it fits; else it goes over the edge, and the picture is mirrored there. */
    fun around(r: Rect, w: Int, h: Int): Rect { val big = max(r.width(), r.height()); val side = max(SIDE, min((big * 3.6f).toInt(), max((big * 1.3f).toInt(), max(w, h) * 3 / 2)))
        fun line(a: Int, b: Int, all: Int): Int { val s = (a + b) / 2 - side / 2; return if (side <= all) s.coerceIn(0, all - side) else s }
        val x = line(r.left, r.right, w); val y = line(r.top, r.bottom, h); return Rect(x, y, x + side, y + side) }
}

/** Rub over what should go, and the place is filled as if it had never been there. */
class ErasePage(private val a: Host, private val src: Uri) : Screen {
    override val title = "Erase object"; private val stage = FrameLayout(a); private val foot = vbox(a); private var v: RubView? = null; private var busy = false; private var stopped = false
    override val view: View = vbox(a).apply { addView(stage, LinearLayout.LayoutParams(-1, 0, 1f)); val m = Ui.dp(a, 16); foot.setPadding(m, Ui.dp(a, 6), m, a.bottomInset + Ui.dp(a, 10)); foot.clipToPadding = false; foot.clipChildren = false; addView(foot) }
    init { if (Filler.ready(a)) open() else need() }
    override fun head(box: LinearLayout) { if (v?.changed == true) box.addView(NamedBtn(a, "check", "Save", Ui.accent) { save() }) }
    private fun card(f: LinearLayout.() -> Unit) { stage.removeAllViews(); stage.addView(FrameLayout(a).apply { val m = Ui.dp(a, 16); setPadding(m, 0, m, 0); addView(Ui.card(a).apply(f), FrameLayout.LayoutParams(-1, -2, Gravity.CENTER)) }, FrameLayout.LayoutParams(-1, -1)) }
    /** nothing is loaded before the owner has seen how big it is and said yes */
    internal fun need() = card { addView(Ui.title(a, "One helper is needed, once")); addView(Ui.label(a, "It is ${Math.round(Filler.SIZE / 1e6)} MB. After that Erase works on the phone itself, without internet, and no picture leaves it.", 14f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, 0, 0, Ui.dp(a, 14)) }); addView(Ui.button(a, "Download, ${Math.round(Filler.SIZE / 1e6)} MB") { load() }) }
    private fun load() { val bar = ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000; progressTintList = android.content.res.ColorStateList.valueOf(Ui.accent) }; val say = small(a, "Starting…"); card { addView(Ui.title(a, "Getting the helper")); addView(bar, LinearLayout.LayoutParams(-1, Ui.dp(a, 10))); addView(say) }; a.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); val app = a.applicationContext
        bg { val bad = try { Filler.fetch(app, { !a.isDestroyed }) { n -> ui { bar.progress = (n * 1000 / Filler.SIZE).toInt(); say.text = "${n / 1_000_000} of ${Filler.SIZE / 1_000_000} MB" } }; null } catch (e: Exception) { if (e is java.io.IOException) "The internet stopped. Try again, it goes on from there." else e.message }; ui { if (a.isDestroyed) return@ui; a.window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); if (bad == null) open() else { need(); a.toast(bad) } } } }
    private fun open() { stage.removeAllViews(); stage.addView(waiting(a, "Opening…")); pictureOf(a, src, 4600) { b -> if (b == null) { a.toast("This picture cannot be opened"); a.finish() } else show(b) } }
    internal fun show(b: Bitmap) { val x = RubView(a, b); v = x; stage.removeAllViews(); stage.addView(x, FrameLayout.LayoutParams(-1, -1)); foot.removeAllViews(); foot.addView(Ui.label(a, "Rub over what should go", 14.5f, Ui.text).apply { gravity = Gravity.CENTER; setPadding(0, 0, 0, Ui.dp(a, 4)) })
        fun dot(k: Int) = View(a).apply { background = Ui.roundBg(a, Ui.muted, 99, 0); layoutParams = LinearLayout.LayoutParams(Ui.dp(a, k), Ui.dp(a, k)) }
        foot.addView(hbox(a).apply { addView(dot(8)); addView(SeekBar(a).apply { max = 100; progress = 36; x.wide = 36; contentDescription = "Size of the brush"; Soft.seek(this); setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener { override fun onProgressChanged(s: SeekBar, k: Int, u: Boolean) { x.wide = k; if (u) x.showBrush = true }; override fun onStartTrackingTouch(s: SeekBar) { x.showBrush = true }; override fun onStopTrackingTouch(s: SeekBar) { x.showBrush = false } }) }, LinearLayout.LayoutParams(0, -2, 1f)); addView(dot(20)) })
        foot.addView(pair(a, "Undo", "Erase", 2f, first = { if (!busy) { x.undo(); a.headline() } }, second = { go() })); a.headline() }
    private fun go() { val x = v ?: return; if (busy) return; if (x.empty) { a.toast("Rub over something first"); return }; busy = true; val app = a.applicationContext
        busy(a, "Erasing", { _ -> try { x.erase(app) } catch (e: ai.onnxruntime.OrtException) { android.util.Log.w("SyedGallery", "erase", e); error("That did not work") }; true }) { x.done(); a.headline() }; x.postDelayed(object : Runnable { override fun run() { if (x.working) x.postDelayed(this, 200) else busy = false } }, 200) }
    private fun save() { val x = v ?: return; if (busy) return; keepEdited(a, src, "Erased") { x.pic.copy(Bitmap.Config.ARGB_8888, false) } }
    override fun onBack(): Boolean { if (v?.changed != true || stopped) return false; Sheet(a, "Leave without saving?", "What was erased will be back.").apply { buttons("Leave", no = "Stay") { stopped = true; a.pop(); true } }.show(); return true }
    override fun stop() { if (!busy) bg { Filler.close() } }
}

/** the picture under the finger: one finger rubs, two move it and make it bigger */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class RubView(c: Context, val pic: Bitmap) : View(c) {
    private class Line(val path: Path, val wide: Float)
    private class Old(val at: Rect, val was: Bitmap, val lines: List<Line>)
    var wide = 36; var showBrush = false; set(v) { field = v; invalidate() }
    private val lines = ArrayList<Line>(); private val past = ArrayList<Old>(); private val m = Matrix(); private val inv = Matrix(); private val d = resources.displayMetrics.density; private var zoom = 1f; private var first = 1f; private var lx = 0f; private var ly = 0f; private var many = false; private var now: Line? = null; @Volatile var working = false; private set
    val empty get() = lines.isEmpty(); val changed get() = past.isNotEmpty()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG); private val b = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    init { contentDescription = "Rub over what should go" }
    override fun onSizeChanged(w: Int, h: Int, x: Int, y: Int) { val g = 16 * d; first = min((w - 2 * g) / pic.width, (h - 2 * g) / pic.height); m.setScale(first, first); m.postTranslate((w - pic.width * first) / 2, (h - pic.height * first) / 2); zoom = 1f }
    private fun brush() = (8 + wide * 0.72f) * d
    override fun onDraw(cv: Canvas) { cv.save(); cv.concat(m); val r = 24 * d / first; val f = RectF(0f, 0f, pic.width.toFloat(), pic.height.toFloat()); if (zoom == 1f) cv.clipPath(Path().apply { addRoundRect(f, r, r, Path.Direction.CW) }); cv.drawBitmap(pic, 0f, 0f, p)
        // one layer, so that lines over each other do not get darker
        val l = cv.saveLayerAlpha(f, 130); b.color = Ui.fill1; for (x in lines) { b.strokeWidth = x.wide; cv.drawPath(x.path, b) }; cv.restoreToCount(l); cv.restore(); if (showBrush) { p.color = 0x66000000; cv.drawCircle(width / 2f, height / 2f, brush() / 2 + 2 * d, p); p.color = Color.WHITE; p.alpha = 200; cv.drawCircle(width / 2f, height / 2f, brush() / 2, p); p.color = Color.BLACK } }
    private val pinch = ScaleGestureDetector(c, object : ScaleGestureDetector.SimpleOnScaleGestureListener() { override fun onScale(g: ScaleGestureDetector): Boolean { val z = (zoom * g.scaleFactor).coerceIn(1f, 12f); m.postScale(z / zoom, z / zoom, g.focusX, g.focusY); zoom = z; hold(); invalidate(); return true } })
    /** the picture does not leave the page */
    private fun hold() { val r = RectF(0f, 0f, pic.width.toFloat(), pic.height.toFloat()); m.mapRect(r); val g = 16 * d; fun fix(a0: Float, a1: Float, all: Int): Float { val room = all - 2 * g; return if (a1 - a0 <= room + 1) all / 2f - (a0 + a1) / 2 else if (a0 > g) g - a0 else if (a1 < all - g) all - g - a1 else 0f }; m.postTranslate(fix(r.left, r.right, width), fix(r.top, r.bottom, height)) }
    override fun onTouchEvent(e: MotionEvent): Boolean { if (working) return true; pinch.onTouchEvent(e); m.invert(inv); val t = floatArrayOf(e.x, e.y); inv.mapPoints(t)
        when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { many = false; lx = e.x; ly = e.y; val s = FloatArray(9); m.getValues(s); now = Line(Path().apply { moveTo(t[0], t[1]); lineTo(t[0] + 0.1f, t[1]) }, brush() / s[0]).also { lines += it }; invalidate() }
            MotionEvent.ACTION_POINTER_DOWN -> { many = true; now?.let { lines -= it }; now = null; invalidate() }
            MotionEvent.ACTION_POINTER_UP -> { val k = if (e.actionIndex == 0) 1 else 0; lx = e.getX(k); ly = e.getY(k) }
            MotionEvent.ACTION_MOVE -> { val x = now; if (x != null) x.path.lineTo(t[0], t[1]) else if (many && e.pointerCount > 1 && !pinch.isInProgress) { m.postTranslate(e.x - lx, e.y - ly); hold() } else if (many && pinch.isInProgress) { m.postTranslate((e.x - lx) * 0.5f, (e.y - ly) * 0.5f); hold() }; lx = e.x; ly = e.y; invalidate() }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> now = null }
        return true }
    /** first the last line, then the last thing that was erased */
    fun undo() { if (working) return; if (lines.isNotEmpty()) lines.removeAt(lines.size - 1) else if (past.isNotEmpty()) { val o = past.removeAt(past.size - 1); Canvas(pic).drawBitmap(o.was, null, o.at, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC) }) }; invalidate() }
    /** away from the screen; the picture changes only at the end, in one step */
    fun erase(c: Context) { working = true; try { val l = lines.toList(); val all = RectF(); for (x in l) { val r = RectF(); x.path.computeBounds(r, true); r.inset(-x.wide / 2 - 4, -x.wide / 2 - 4); if (all.isEmpty) all.set(r) else all.union(r) }; val hit = Rect(); all.roundOut(hit); if (!hit.intersect(0, 0, pic.width, pic.height)) return
            val at = Filler.around(hit, pic.width, pic.height); val n = Filler.SIDE; val step = at.width() / n.toFloat()
            // the square, made small in clean halves so nothing flickers; over the edge the picture stands mirrored
            var over = 1; while (over < 4 && step > over * 1.5f) over *= 2; var small = Bitmap.createBitmap(n * over, n * over, Bitmap.Config.ARGB_8888)
            Canvas(small).drawPaint(Paint(Paint.FILTER_BITMAP_FLAG).apply { shader = BitmapShader(pic, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR).apply { setLocalMatrix(Matrix().apply { setTranslate(-at.left.toFloat(), -at.top.toFloat()); postScale(over / step, over / step) }) } })
            while (small.width > n) small = Bitmap.createScaledBitmap(small, small.width / 2, small.height / 2, true); val px = IntArray(n * n); small.getPixels(px, 0, n, 0, 0, n, n)
            // what goes, a little wider than the finger went, also in the mirrored parts; the edge of the new part melts into the old
            fun mask(more: Float, soft: Float): Bitmap { val o = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); val cv = Canvas(o); val q = Paint(b).apply { color = Color.WHITE; if (soft > 0) maskFilter = BlurMaskFilter(soft, BlurMaskFilter.Blur.NORMAL) }
                for (i in Math.floorDiv(at.left, pic.width)..Math.floorDiv(at.right - 1, pic.width)) for (j in Math.floorDiv(at.top, pic.height)..Math.floorDiv(at.bottom - 1, pic.height)) { val k = Matrix(); val ox = i and 1; val oy = j and 1; k.setScale(1f - 2 * ox, 1f - 2 * oy); k.postTranslate((i + ox) * pic.width.toFloat() - at.left, (j + oy) * pic.height.toFloat() - at.top); k.postScale(1 / step, 1 / step); for (x in l) { q.strokeWidth = x.wide / step + more; cv.drawPath(Path(x.path).apply { transform(k) }, q) } }; return o }
            val hard = mask(18f, 0f); val hx = IntArray(n * n); hard.getPixels(hx, 0, n, 0, 0, n, n); val out = Bitmap.createBitmap(Filler.fill(c, px, BooleanArray(n * n) { (hx[it] ushr 24) > 127 }), n, n, Bitmap.Config.ARGB_8888); val soft = mask(9f, 4f)
            // only the place itself is changed and remembered, not the whole square
            val edge = (step * 20).toInt() + 2; val box = Rect(hit).apply { inset(-edge, -edge); intersect(0, 0, pic.width, pic.height) }; val was = Bitmap.createBitmap(box.width(), box.height(), Bitmap.Config.ARGB_8888); Canvas(was).drawBitmap(pic, -box.left.toFloat(), -box.top.toFloat(), null)
            val part = Bitmap.createBitmap(box.width(), box.height(), Bitmap.Config.ARGB_8888); val f = RectF(at).apply { offset(-box.left.toFloat(), -box.top.toFloat()) }; val q = Paint(Paint.FILTER_BITMAP_FLAG); Canvas(part).apply { drawBitmap(out, null, f, q); q.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN); drawBitmap(soft, null, f, q) }
            next = Triple(box, was, part); nextLines = l } finally { working = false } }
    private var next: Triple<Rect, Bitmap, Bitmap>? = null; private var nextLines: List<Line> = emptyList()
    fun done() { val (at, was, part) = next ?: return; next = null; Canvas(pic).drawBitmap(part, at.left.toFloat(), at.top.toFloat(), null); past += Old(at, was, nextLines); if (past.size > 8) past.removeAt(0); lines.clear(); invalidate() }
}
