package com.shad.photosearch

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import com.google.android.gms.common.moduleinstall.InstallStatusListener
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate.InstallState
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.min

/** Cuts a person or a thing out. The finger can add what was missed and take away what is too much. */
class CutoutActivity : Host() {
    private lateinit var src: Uri; private lateinit var pic: Bitmap; private lateinit var paper: Paper; private lateinit var hold: FrameLayout; private lateinit var foot: LinearLayout; private lateinit var say: android.widget.TextView; private var ready = false; private var back = 0; private var brush = 0
    override fun home(): Screen = object : Screen { override val title = "Remove background"; override val view = vbox(this@CutoutActivity).apply { hold = FrameLayout(context); addView(hold, LinearLayout.LayoutParams(-1, 0, 1f)); foot = vbox(context); addView(foot, LinearLayout.LayoutParams(-1, -2)) }
        override fun head(box: LinearLayout) { if (ready) { box.addView(IconBtn(this@CutoutActivity, "restore", "Undo") { paper.undo() }); box.addView(IconBtn(this@CutoutActivity, "check", "Save", Ui.accent) { save() }) } } }
    override fun onCreate(b: Bundle?) { Api.init(this); restyle(this); super.onCreate(b); src = intent.data ?: run { finish(); return }; wait("Opening…")
        bg { val p = try { Tools.load(this, src, 2560).copy(Bitmap.Config.ARGB_8888, false) } catch (_: Throwable) { null }; ui { if (p == null) { toast("This picture cannot be opened"); finish() } else { pic = p; subject() } } } }
    override fun insets() { foot.setPadding(0, 0, 0, bottomInset + Ui.dp(this, 10)) }
    private fun wait(s: String) { hold.removeAllViews(); hold.addView(vbox(this).apply { gravity = Gravity.CENTER; addView(ProgressBar(context)); say = Ui.label(context, s, 14f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(Ui.dp(context, 40), Ui.dp(context, 16), Ui.dp(context, 40), 0) }; addView(say) }, FrameLayout.LayoutParams(-1, -1)) }

    // ── finding the subject ──
    private var decided = false
    /** Google's part for any person, animal or thing. Android fetches it once (about 10 MB); until it is really there it must not be used. */
    private fun subject() { say.text = "Finding the subject…"; val seg = SubjectSegmentation.getClient(SubjectSegmenterOptions.Builder().enableForegroundConfidenceMask().build()); val mod = ModuleInstall.getClient(this)
        fun go() { if (decided || isDestroyed) return; decided = true; seg.process(InputImage.fromBitmap(pic, 0)).addOnSuccessListener { r -> val m = r.foregroundConfidenceMask; if (m == null) person() else done(m, pic.width, pic.height) }.addOnFailureListener { person() } }
        mod.areModulesAvailable(seg).addOnSuccessListener { a -> if (a.areModulesAvailable()) { go(); return@addOnSuccessListener }
            say.text = "Getting the cut-out tool ready. This happens once."; var ear: InstallStatusListener? = null
            ear = InstallStatusListener { u -> val p = u.progressInfo; if (p != null && p.totalBytesToDownload > 0 && !decided) say.text = "Getting the cut-out tool ready. This happens once.\n${p.bytesDownloaded * 100 / p.totalBytesToDownload}%"
                when (u.installState) { InstallState.STATE_COMPLETED -> { ear?.let { mod.unregisterListener(it) }; go() }; InstallState.STATE_FAILED, InstallState.STATE_CANCELED -> { ear?.let { mod.unregisterListener(it) }; late() } } }
            mod.installModules(ModuleInstallRequest.newBuilder().addApi(seg).setListener(ear!!).build()).addOnSuccessListener { if (it.areModulesAlreadyInstalled()) go() }.addOnFailureListener { late() }
            mainHandler.postDelayed({ late() }, 60_000) }.addOnFailureListener { late() } }
    private fun late() { if (decided || isDestroyed) return; decided = true; person() }
    /** inside the app itself, works without internet, but only for people */
    private fun person() { if (isDestroyed) return; say.text = "Finding the person…"
        try { Segmentation.getClient(SelfieSegmenterOptions.Builder().setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE).build()).process(InputImage.fromBitmap(pic, 0)).addOnSuccessListener { r -> done(r.buffer.asFloatBuffer(), r.width, r.height) }.addOnFailureListener { byHand() } } catch (_: Throwable) { byHand() } }
    private fun byHand() { toast("Nothing was found. Paint over what you want to keep."); show(Bitmap.createBitmap(pic.width, pic.height, Bitmap.Config.ALPHA_8), 1) }
    private fun done(f: FloatBuffer, w: Int, h: Int) { bg { f.rewind(); val row = IntArray(w); val m = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); var sum = 0L
            for (y in 0 until h) { for (x in 0 until w) { val a = (((f.get() - 0.35f) / 0.4f).coerceIn(0f, 1f) * 255).toInt(); sum += a; row[x] = a shl 24 }; m.setPixels(row, 0, w, 0, y, w, 1) }
            val part = sum / 255.0 / (w.toDouble() * h); val a = Bitmap.createBitmap(pic.width, pic.height, Bitmap.Config.ALPHA_8); Canvas(a).drawBitmap(m, null, Rect(0, 0, pic.width, pic.height), Paint(Paint.FILTER_BITMAP_FLAG)); m.recycle()
            ui { if (isDestroyed) return@ui; if (part < 0.004 || part > 0.995) byHand() else show(a, 0) } } }

    private fun show(m: Bitmap, b: Int) { ready = true; brush = b; paper = Paper(this, pic, m); paper.brush = b; paper.back = back; hold.removeAllViews(); hold.addView(paper, FrameLayout.LayoutParams(-1, -1)); tools(); headline() }
    private fun strip(fill: (LinearLayout) -> Unit) = foot.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(hbox(context).apply { val q = Ui.dp(context, 14); setPadding(q, Ui.dp(context, 8), q, 0); fill(this) }) })
    private fun tools() { foot.removeAllViews(); strip { r -> for ((i, n) in listOf("Move", "Keep", "Erase").withIndex()) r.addView(Ui.chip(this, n, brush == i) { brush = i; paper.brush = i; tools() }) }
        strip { r -> for (i in BACKS.indices) r.addView(View(this).apply { val s = Ui.dp(context, 42); layoutParams = LinearLayout.LayoutParams(s, s).apply { marginEnd = Ui.dp(context, 10) }; contentDescription = BACKS[i].first
            background = object : android.graphics.drawable.Drawable() { val p = Paint(Paint.ANTI_ALIAS_FLAG); override fun draw(c: Canvas) { val r0 = s / 2f; val c0 = Path().apply { addCircle(r0, r0, r0 - 4, Path.Direction.CW) }; c.save(); c.clipPath(c0); when (i) { 0 -> checker(c, s, s); 1 -> { val m = min(pic.width, pic.height); c.drawBitmap(pic, Rect((pic.width - m) / 2, (pic.height - m) / 2, (pic.width + m) / 2, (pic.height + m) / 2), Rect(0, 0, s, s), p); c.drawColor(0x66FFFFFF) } else -> fill(c, i, s.toFloat(), s.toFloat()) }; c.restore(); p.style = Paint.Style.STROKE; p.strokeWidth = if (i == back) 6f else 2f; p.color = if (i == back) Ui.accent else 0x44888888; c.drawCircle(r0, r0, r0 - 4, p) }
                override fun setAlpha(a: Int) {}; override fun setColorFilter(f: ColorFilter?) {}; @Deprecated("x") override fun getOpacity() = PixelFormat.TRANSLUCENT }
            setOnClickListener { back = i; paper.back = i; paper.invalidate(); tools() } }) } }
    private fun save() { ready = false; headline(); toast("Saving…"); val k = back; val m = paper.mask.copy(Bitmap.Config.ALPHA_8, false)
        bg { val u = try { val o = Bitmap.createBitmap(pic.width, pic.height, Bitmap.Config.ARGB_8888); val c = Canvas(o); compose(c, pic, m, k, null); Tools.saveImage(this, o, "Cutout", k == 0) } catch (_: Throwable) { null }
            ui { ready = true; headline(); if (u == null) toast("It could not be saved") else { Lib.load(this, true); toast("Saved as a new photo"); setResult(RESULT_OK, Intent().setData(u)); startActivity(Intent(this, ViewerActivity::class.java).setData(u)); finish() } } } }

    companion object {
        val BACKS = listOf("Clear" to 0, "Blurred" to 0, "White" to 0xFFFFFFFF.toInt(), "Black" to 0xFF000000.toInt(), "Grey" to 0xFFD9DDE3.toInt(), "Blue" to 0xFF2D6CDF.toInt(), "Red" to 0xFFD7263D.toInt(), "Green" to 0xFF1FA35C.toInt(), "Pink" to 0xFFFFD6E7.toInt(), "Sky" to 0xFFCDEFFF.toInt(), "Cream" to 0xFFFFF4DF.toInt(), "Sunset" to 1, "Ocean" to 2, "Violet" to 3)
        private val GRADS = listOf(intArrayOf(0xFFFFB88C.toInt(), 0xFFDE6262.toInt()), intArrayOf(0xFF36D1DC.toInt(), 0xFF2B5FD9.toInt()), intArrayOf(0xFFB993FF.toInt(), 0xFF5B3FD6.toInt()))
        fun fill(c: Canvas, i: Int, w: Float, h: Float) { val k = BACKS[i].second; if (k in 1..3) { val g = GRADS[k - 1]; c.drawRect(0f, 0f, w, h, Paint().apply { shader = LinearGradient(0f, 0f, w * 0.4f, h, g[0], g[1], Shader.TileMode.CLAMP) }) } else c.drawColor(k) }
        fun checker(c: Canvas, w: Int, h: Int) { val s = max(8, w / 36); c.drawColor(Color.WHITE); val p = Paint().apply { color = 0xFFDFE1E6.toInt() }; for (y in 0 until h step s) for (x in (y / s) % 2 * s until w step 2 * s) c.drawRect(x.toFloat(), y.toFloat(), (x + s).toFloat(), (y + s).toFloat(), p) }
        private var soft: Bitmap? = null; private var softOf: Bitmap? = null
        private fun soft(b: Bitmap): Bitmap { if (softOf === b) soft?.let { return it }; var s = Bitmap.createScaledBitmap(b, max(1, b.width / 8), max(1, b.height / 8), true); repeat(3) { s = Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(s, max(1, s.width / 2), max(1, s.height / 2), true), s.width, s.height, true) }; soft = s; softOf = b; return s }
        private val cutPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }; private val plain = Paint(Paint.FILTER_BITMAP_FLAG)
        /** [check] draws the squares that stand for a clear background; only on the screen */
        fun compose(c: Canvas, pic: Bitmap, mask: Bitmap, back: Int, check: ((Canvas) -> Unit)?) { val w = pic.width.toFloat(); val h = pic.height.toFloat(); val r = RectF(0f, 0f, w, h); if (back == 0) check?.invoke(c) else if (back == 1) c.drawBitmap(soft(pic), null, r, plain) else { c.save(); c.clipRect(r); fill(c, back, w, h); c.restore() }
            val l = c.saveLayer(r, null); c.drawBitmap(pic, 0f, 0f, plain); c.drawBitmap(mask, 0f, 0f, cutPaint); c.restoreToCount(l) }
        fun open(c: Context, u: Uri) = c.startActivity(Intent(c, CutoutActivity::class.java).setData(u))
    }

    @SuppressLint("ViewConstructor", "ClickableViewAccessibility")
    class Paper(c: Context, private val pic: Bitmap, start: Bitmap) : View(c) {
        var mask: Bitmap = start.copy(Bitmap.Config.ALPHA_8, true); var back = 0; var brush = 0; private val past = ArrayList<Bitmap>(); private var on = Canvas(mask); private val d = resources.displayMetrics.density; private val m = Matrix(); private val inv = Matrix(); private var zoom = 1f
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; color = Color.BLACK }; private var lx = 0f; private var ly = 0f; private var many = false; private var line = false
        private val squares: Bitmap by lazy { val k = 480f / max(pic.width, pic.height); Bitmap.createBitmap(max(1, (pic.width * k).toInt()), max(1, (pic.height * k).toInt()), Bitmap.Config.ARGB_8888).also { checker(Canvas(it), it.width, it.height) } }
        private val pinch = ScaleGestureDetector(c, object : ScaleGestureDetector.SimpleOnScaleGestureListener() { override fun onScale(g: ScaleGestureDetector): Boolean { val z = (zoom * g.scaleFactor).coerceIn(0.8f, 10f); m.postScale(z / zoom, z / zoom, g.focusX, g.focusY); zoom = z; invalidate(); return true } })
        override fun onSizeChanged(w: Int, h: Int, a: Int, b: Int) { val q = 14 * d; val s = min((w - 2 * q) / pic.width, (h - 2 * q) / pic.height); m.setScale(s, s); m.postTranslate((w - pic.width * s) / 2, (h - pic.height * s) / 2); zoom = 1f }
        override fun onDraw(cv: Canvas) { cv.save(); cv.concat(m); compose(cv, pic, mask, back) { it.drawBitmap(squares, null, RectF(0f, 0f, pic.width.toFloat(), pic.height.toFloat()), null) }; cv.restore() }
        fun undo() { if (past.isEmpty()) return; mask = past.removeAt(past.size - 1); on = Canvas(mask); invalidate() }
        private fun keep() { past += mask.copy(Bitmap.Config.ALPHA_8, true); if (past.size > 6) past.removeAt(0) }
        override fun onTouchEvent(e: MotionEvent): Boolean { pinch.onTouchEvent(e); m.invert(inv); val t = floatArrayOf(e.x, e.y); inv.mapPoints(t)
            when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { many = false; line = false; lx = e.x; ly = e.y }
                MotionEvent.ACTION_POINTER_DOWN -> { many = true; if (line) { undo(); line = false } }
                MotionEvent.ACTION_POINTER_UP -> { val k = if (e.actionIndex == 0) 1 else 0; lx = e.getX(k); ly = e.getY(k) }
                MotionEvent.ACTION_MOVE -> if (!pinch.isInProgress) { if (many || brush == 0) m.postTranslate(e.x - lx, e.y - ly) else { if (!line) { keep(); line = true }; p.xfermode = if (brush == 2) PorterDuffXfermode(PorterDuff.Mode.CLEAR) else null; val f = floatArrayOf(lx, ly); inv.mapPoints(f); val s = FloatArray(9); m.getValues(s); p.strokeWidth = 30 * d / s[0]; on.drawLine(f[0], f[1], t[0] + 0.01f, t[1], p) }; lx = e.x; ly = e.y; invalidate() } else { lx = e.x; ly = e.y } }
            return true }
    }
}
