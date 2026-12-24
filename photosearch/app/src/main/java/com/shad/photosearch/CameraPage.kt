package com.shad.photosearch

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.GestureDetector
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.OrientationEventListener
import android.view.ScaleGestureDetector
import android.view.Surface
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageProxy
import androidx.camera.extensions.ExtensionMode
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Recording
import androidx.camera.video.VideoRecordEvent
import com.bumptech.glide.Glide
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import kotlin.math.abs
import kotlin.math.atan2

/** Keeps the shape of the photo: width to height, standing. */
class Frame(c: Context) : FrameLayout(c) { var ratio = 4f / 3; set(v) { field = v; requestLayout() }
    override fun onMeasure(w: Int, h: Int) { val x = MeasureSpec.getSize(w); val y = (x * ratio).toInt().coerceAtMost(MeasureSpec.getSize(h).takeIf { it > 0 } ?: Int.MAX_VALUE); super.onMeasure(MeasureSpec.makeMeasureSpec(x, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(y, MeasureSpec.EXACTLY)) } }

/** What lies over the live picture: lines, the level, the ring where it is sharp, the count down. */
class Glare(c: Context) : View(c) { private val d = resources.displayMetrics.density; private val p = Paint(Paint.ANTI_ALIAS_FLAG); var lines = false; var tilt = Float.NaN; var square = false; var count = 0; private var fx = -1f; private var fy = 0f; private var at = 0L; var light = 0f; val ring get() = fx >= 0 && System.currentTimeMillis() - at < 3500
    fun focus(x: Float, y: Float) { fx = x; fy = y; light = 0f; at = System.currentTimeMillis(); invalidate() }
    fun lit(v: Float) { light = v; at = System.currentTimeMillis(); invalidate() }
    override fun onDraw(c: Canvas) { val w = width.toFloat(); val h = height.toFloat(); var t = 0f; var b = h
        if (square) { val g = (h - w) / 2; p.style = Paint.Style.FILL; p.color = 0xD9000000.toInt(); c.drawRect(0f, 0f, w, g, p); c.drawRect(0f, h - g, w, h, p); t = g; b = h - g }
        p.style = Paint.Style.STROKE
        if (lines) { p.color = 0x66FFFFFF; p.strokeWidth = d; for (k in 1..2) { c.drawLine(w * k / 3, t, w * k / 3, b, p); c.drawLine(0f, t + (b - t) * k / 3, w, t + (b - t) * k / 3, p) }
            if (!tilt.isNaN() && abs(tilt) < 12) { val ok = abs(tilt) < 0.7f; p.strokeWidth = 2 * d; p.color = if (ok) Dark.ACC else 0xCCFFFFFF.toInt(); c.save(); c.rotate(if (ok) 0f else tilt, w / 2, (t + b) / 2); c.drawLine(w / 2 - 46 * d, (t + b) / 2, w / 2 + 46 * d, (t + b) / 2, p); c.restore() } }
        if (ring) { p.color = Dark.ACC; p.strokeWidth = 1.8f * d; val r = 36 * d; c.drawRoundRect(RectF(fx - r, fy - r, fx + r, fy + r), 14 * d, 14 * d, p); val x = if (fx > w * 0.75f) fx - r - 18 * d else fx + r + 18 * d; p.color = 0x88FFFFFF.toInt(); c.drawLine(x, fy - r, x, fy + r, p); p.style = Paint.Style.FILL; p.color = Dark.ACC; c.drawCircle(x, fy - light * r, 6 * d, p); postInvalidateDelayed(400) }
        if (count > 0) { p.style = Paint.Style.FILL; p.color = Color.WHITE; p.textAlign = Paint.Align.CENTER; p.textSize = 120 * d; p.typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD); p.setShadowLayer(18 * d, 0f, 0f, 0x88000000.toInt()); c.drawText("$count", w / 2, h / 2 + 42 * d, p); p.clearShadowLayer() } } }

/** The round button: white for a photo, red for a video, a square while it records. */
class Shutter(c: Context) : View(c) { private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val d = resources.displayMetrics.density; var red = false; set(v) { field = v; invalidate() }; var going = false; set(v) { field = v; invalidate() }; var part = 0f; set(v) { field = v; invalidate() }
    init { isFocusable = true; contentDescription = "Take the picture"; Ui.pressable(this) }
    override fun onDraw(c: Canvas) { val x = width / 2f; val y = height / 2f; val r = minOf(x, y) - 3 * d; p.style = Paint.Style.STROKE; p.strokeWidth = 4 * d; p.color = Color.WHITE; c.drawCircle(x, y, r, p); if (part > 0) { p.color = Dark.ACC; p.strokeCap = Paint.Cap.ROUND; c.drawArc(RectF(x - r, y - r, x + r, y + r), -90f, 360 * part, false, p) }; p.style = Paint.Style.FILL; p.color = if (red) 0xFFFF3B30.toInt() else Color.WHITE; if (going) { val q = r * 0.42f; c.drawRoundRect(RectF(x - q, y - q, x + q, y + q), 7 * d, 7 * d, p) } else c.drawCircle(x, y, r - 7 * d, p) } }

/** The camera of Gallery. What is seen is what is saved: the same graphics code colours the live picture and the photo. */
@SuppressLint("ClickableViewAccessibility", "MissingPermission")
class CameraActivity : Host() {
    private companion object { const val PHOTO = 0; const val VIDEO = 1; const val PORTRAIT = 2; const val NIGHT = 3; const val BEST = 4 }
    override fun home(): Screen = object : Screen { override val view = View(this@CameraActivity) }
    private lateinit var cam: Cam; private lateinit var frame: Frame; private lateinit var glare: Glare; private lateinit var top: LinearLayout; private lateinit var strip: LinearLayout; private lateinit var modes: LinearLayout; private lateinit var zooms: LinearLayout; private lateinit var shutter: Shutter; private lateinit var last: ImageView; private lateinit var name: TextView; private lateinit var clock: TextView; private lateinit var sliders: LinearLayout; private lateinit var panel: FrameLayout; private lateinit var white: View; private lateinit var faceBtn: TextView
    private var mode = PHOTO; private var front = false; private var flash = ImageCapture.FLASH_MODE_OFF; private var wait = 0; private var shape = 0; private var lines = false; private var tone = 0; private var fair = 0f; private var soft = 0f; private var busy = false; private var up = false; private var spin = Surface.ROTATION_0; private var tilt = 0f; private var film: Recording? = null; private var lastUri: Uri? = null; private var plain = false; private var bound = false
    private var lens: Any? = null; private var faces: List<RectF> = emptyList(); private var seenAt = 0L; private var lookedAt = 0L; private val live get() = Build.VERSION.SDK_INT >= 33
    private val finder by lazy { FaceDetection.getClient(FaceDetectorOptions.Builder().setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST).setMinFaceSize(0.12f).build()) }
    private val turning = lazy { object : OrientationEventListener(this) { override fun onOrientationChanged(o: Int) { if (o < 0) return; val s = when (o) { in 60..120 -> Surface.ROTATION_270; in 150..210 -> Surface.ROTATION_180; in 240..300 -> Surface.ROTATION_90; in 330..360, in 0..30 -> Surface.ROTATION_0; else -> return }; if (s != spin) { spin = s; if (film == null) { cam.image?.targetRotation = s; cam.video?.targetRotation = s }; val r = when (s) { Surface.ROTATION_90 -> 90f; Surface.ROTATION_270 -> -90f; Surface.ROTATION_180 -> 180f; else -> 0f }; for (v in listOf<View>(last) + (0 until top.childCount).map { top.getChildAt(it) }) v.animate().rotation(r).setDuration(220).start() } } } }
    private val level = object : SensorEventListener { override fun onAccuracyChanged(s: Sensor?, a: Int) {}; override fun onSensorChanged(e: SensorEvent) { val x = e.values[0]; val y = e.values[1]; if (abs(x) + abs(y) < 3) { if (!glare.tilt.isNaN()) { glare.tilt = Float.NaN; glare.invalidate() }; return }; var a = Math.toDegrees(atan2(x.toDouble(), y.toDouble())).toFloat(); a -= Math.round(a / 90f) * 90f; tilt = tilt * 0.8f + a * 0.2f; glare.tilt = tilt; glare.invalidate() } }

    override fun onCreate(b: Bundle?) { Api.init(this); restyle(this); super.onCreate(b); cam = Cam(this); val sp = Api.sp; flash = sp.getInt("cam_flash", ImageCapture.FLASH_MODE_OFF); shape = sp.getInt("cam_shape", 0); lines = sp.getBoolean("cam_lines", false); tone = sp.getInt("cam_tone", 0).coerceIn(TONES.indices); fair = sp.getFloat("cam_fair", 0f); soft = sp.getFloat("cam_soft", 0f)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }; val m = Ui.dp(this, 12)
        frame = Frame(this).apply { rounded(this, 24) }; frame.addView(cam.view, FrameLayout.LayoutParams(-1, -1)); glare = Glare(this); frame.addView(glare, FrameLayout.LayoutParams(-1, -1)); white = View(this).apply { setBackgroundColor(0xFFFFF4EA.toInt()); visibility = View.GONE }
        name = Ui.label(this, "", 26f, Color.WHITE, true).apply { typeface = Ui.head; setShadowLayer(16f, 0f, 2f, 0x99000000.toInt()); alpha = 0f }; frame.addView(name, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        clock = Ui.label(this, "", 14f, Color.WHITE, true).apply { background = Ui.roundBg(context, 0xFFD92D20.toInt(), 99, 0); val h = Ui.dp(context, 12); setPadding(h, h / 2, h, h / 2); visibility = View.GONE }; frame.addView(clock, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = m })
        root.addView(frame, FrameLayout.LayoutParams(-1, -2)); top = hbox(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(m, 0, m, 0) }; root.addView(top, FrameLayout.LayoutParams(-1, Ui.dp(this, 56)))
        val low = vbox(this).apply { gravity = Gravity.CENTER_HORIZONTAL }; zooms = hbox(this).apply { background = Ui.roundBg(context, 0x73000000, 99, 0); val q = Ui.dp(context, 4); setPadding(q, q, q, q) }
        low.addView(LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; addView(View(context), LinearLayout.LayoutParams(0, 1, 1f)); addView(zooms, LinearLayout.LayoutParams(-2, -2)); addView(FrameLayout(context).apply { faceBtn = Dark.chip(context, "Face light", false) { slide(sliders.visibility != View.VISIBLE) }; addView(faceBtn, FrameLayout.LayoutParams(-2, -2, Gravity.END or Gravity.CENTER_VERTICAL)) }, LinearLayout.LayoutParams(0, -2, 1f)) }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(m, 0, m, Ui.dp(context_(), 10)) })
        sliders = vbox(this).apply { background = Ui.roundBg(context, 0xCC17181B.toInt(), 22, 0); setPadding(m, m, m, m); visibility = View.GONE }; low.addView(sliders, LinearLayout.LayoutParams(-1, -2).apply { setMargins(m, 0, m, Ui.dp(context_(), 8)) })
        panel = FrameLayout(this); strip = hbox(this).apply { setPadding(m, 0, m, 0) }; panel.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; addView(strip) }); low.addView(panel, LinearLayout.LayoutParams(-1, Ui.dp(this, 88)))
        modes = hbox(this).apply { gravity = Gravity.CENTER }; low.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; isFillViewport = true; addView(modes, FrameLayout.LayoutParams(-1, -1)) }, LinearLayout.LayoutParams(-1, Ui.dp(this, 40)))
        last = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = Ui.roundBg(context, Dark.BOX, 16, 0); rounded(this, 16); contentDescription = "The last picture"; Ui.pressable(this); setOnClickListener { lastUri?.let { startActivity(Intent(context, ViewerActivity::class.java).setData(it)) } ?: finish() } }; shutter = Shutter(this).apply { setOnClickListener { press() } }
        low.addView(LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; addView(FrameLayout(context).apply { addView(last, FrameLayout.LayoutParams(Ui.dp(context, 54), Ui.dp(context, 54), Gravity.CENTER)) }, LinearLayout.LayoutParams(0, -1, 1f)); addView(shutter, LinearLayout.LayoutParams(Ui.dp(context, 78), Ui.dp(context, 78)))
            addView(FrameLayout(context).apply { addView(FrameLayout(context).apply { background = Ui.roundBg(context, Dark.BOX, 99, 0); contentDescription = "Turn the camera around"; isFocusable = true; Ui.pressable(this); addView(IconView(context, "restore", Color.WHITE, 24), FrameLayout.LayoutParams(Ui.dp(context, 24), Ui.dp(context, 24), Gravity.CENTER)); setOnClickListener { flip() } }, FrameLayout.LayoutParams(Ui.dp(context, 54), Ui.dp(context, 54), Gravity.CENTER)) }, LinearLayout.LayoutParams(0, -1, 1f)) }, LinearLayout.LayoutParams(-1, Ui.dp(this, 100)))
        root.addView(low, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)); root.addView(white, FrameLayout.LayoutParams(-1, -1)); setContentView(root)
        androidx.core.view.WindowCompat.getInsetsController(window, root).apply { isAppearanceLightStatusBars = false; isAppearanceLightNavigationBars = false }
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root) { _, i -> val s = i.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars() or androidx.core.view.WindowInsetsCompat.Type.displayCutout()); (top.layoutParams as FrameLayout.LayoutParams).topMargin = s.top; (frame.layoutParams as FrameLayout.LayoutParams).topMargin = s.top + Ui.dp(this, 56); low.setPadding(0, 0, 0, s.bottom + Ui.dp(this, 4)); root.requestLayout(); i }
        touch(); tops(); seeModes(); slide(false); tones(); latest(); Shots.rescue(this) }
    private fun context_(): Context = this
    override fun leave() { if (film != null) stopFilm() else finish() }

    // ── on and off ──
    override fun onResume() { super.onResume(); up = true; if (cam.allowed()) go() else if (!asked) { asked = true; cam.ask { if (up) go() } }; if (turning.value.canDetectOrientation()) turning.value.enable(); feel() }
    private var asked = false
    override fun onPause() { up = false; stopFilm(); glare.count = 0; getSystemService(SensorManager::class.java).unregisterListener(level); turning.value.disable(); cam.close(); bound = false; Api.sp.edit().putInt("cam_flash", flash).putInt("cam_shape", shape).putBoolean("cam_lines", lines).putInt("cam_tone", tone).putFloat("cam_fair", fair).putFloat("cam_soft", soft).apply(); super.onPause() }
    private fun feel() { val s = getSystemService(SensorManager::class.java); s.unregisterListener(level); if (lines && up) s.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { s.registerListener(level, it, SensorManager.SENSOR_DELAY_UI) } }
    private fun go() = cam.open(true) { if (up) { if (!cam.has(front)) front = !front; bind(); seeModes() } }
    private fun extra() = when (mode) { NIGHT -> ExtensionMode.NIGHT; PORTRAIT -> if (cam.offers(front, ExtensionMode.BOKEH)) ExtensionMode.BOKEH else 0; else -> 0 }
    private fun bind() { frame.ratio = if (shape == 1) 16f / 9 else 4f / 3; glare.square = shape == 2 && mode != VIDEO; glare.lines = lines; glare.invalidate(); faces = emptyList()
        bound = cam.bind(front, extra(), shape == 1 || mode == VIDEO, mode == VIDEO, flash, mode != BEST, if (mode != VIDEO && live) ::watch else null); if (mode == VIDEO) frame.ratio = 16f / 9; cam.image?.targetRotation = spin; cam.video?.targetRotation = spin; if (bound) { cam.camera?.cameraInfo?.zoomState?.observe(this) { zoomed() } }; paint(); tones() }

    // ── faces for the soft light ──
    @androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
    private fun watch(p: ImageProxy) { val now = System.currentTimeMillis(); val i = p.image; if (i == null || now - lookedAt < 110 || (fair == 0f && soft == 0f)) { p.close(); return }; lookedAt = now; val deg = p.imageInfo.rotationDegrees; val w = (if (deg % 180 == 0) p.width else p.height).toFloat(); val h = (if (deg % 180 == 0) p.height else p.width).toFloat()
        try { finder.process(InputImage.fromMediaImage(i, deg)).addOnSuccessListener { l -> val n = l.map { it.boundingBox }.sortedByDescending { it.width() }.take(4).map { r -> val a = r.left / w; val b = r.right / w; if (front) RectF(1 - b, r.top / h, 1 - a, r.bottom / h) else RectF(a, r.top / h, b, r.bottom / h) }
            // the light follows a face softly; one missed look does not switch it off
            if (n.isNotEmpty()) { seenAt = now; faces = n.map { r -> faces.minByOrNull { abs(it.centerX() - r.centerX()) + abs(it.centerY() - r.centerY()) }?.takeIf { abs(it.centerX() - r.centerX()) < 0.15f && abs(it.centerY() - r.centerY()) < 0.15f }?.let { o -> fun mix(a: Float, b: Float) = a + (b - a) * 0.55f
                RectF(mix(o.left, r.left), mix(o.top, r.top), mix(o.right, r.right), mix(o.bottom, r.bottom)) } ?: r }; paint() } else if (now - seenAt > 900 && faces.isNotEmpty()) { faces = emptyList(); paint() } }.addOnCompleteListener { p.close() } } catch (_: Throwable) { p.close() } }
    /** puts the look on the live picture */
    private fun paint() { if (!live) return; if (Build.VERSION.SDK_INT >= 33) { val v = cam.view; if (plain || mode == VIDEO || (tone == 0 && fair == 0f && soft == 0f) || v.width == 0) { v.setRenderEffect(null); return }; try { val l = (lens as? LensPaint) ?: LensPaint().also { lens = it }; l.set(TONES[tone], fair, soft, faces, v.width.toFloat(), v.height.toFloat()); v.setRenderEffect(l.effect()) } catch (x: Throwable) { android.util.Log.e("SyedGallery", "lens", x); v.setRenderEffect(null) } } }

    // ── the buttons above ──
    private fun tops() { top.removeAllViews(); fun b(icon: String, about: String, on: Boolean, word: String = "", f: () -> Unit) { top.addView(FrameLayout(this).apply { contentDescription = about; isFocusable = true; Ui.pressable(this); if (word.isEmpty()) addView(IconView(context, icon, if (on) Dark.ACC else Color.WHITE, 23), FrameLayout.LayoutParams(Ui.dp(context, 23), Ui.dp(context, 23), Gravity.CENTER)) else addView(Ui.label(context, word, 14f, if (on) Dark.ACC else Color.WHITE, true), FrameLayout.LayoutParams(-2, -2, Gravity.CENTER)); setOnClickListener { f() } }, LinearLayout.LayoutParams(0, -1, 1f)) }
        b("close", "Close", false) { finish() }
        val on = flash != ImageCapture.FLASH_MODE_OFF; b("bolt", "Flash", on, if (mode == VIDEO || !on) "" else if (flash == ImageCapture.FLASH_MODE_AUTO) "Flash auto" else "Flash on") { if (mode == VIDEO) { val c = cam.camera ?: return@b; val now = c.cameraInfo.torchState.value == 1; c.cameraControl.enableTorch(!now) } else { flash = when (flash) { ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_AUTO; ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON; else -> ImageCapture.FLASH_MODE_OFF }; cam.image?.flashMode = if (front) ImageCapture.FLASH_MODE_OFF else flash; tops() } }
        b("clock", "Timer", wait > 0, if (wait > 0) "$wait s" else "") { wait = when (wait) { 0 -> 3; 3 -> 10; else -> 0 }; tops() }
        if (mode != VIDEO) b("", "Shape", shape != 0, listOf("4:3", "16:9", "1:1")[shape]) { shape = (shape + 1) % 3; bind(); tops() }
        b("apps", "Lines and level", lines) { lines = !lines; glare.lines = lines; glare.invalidate(); feel(); tops() } }
    private fun seeModes() { modes.removeAllViews(); val l = ArrayList<Pair<Int, String>>(); if (cam.offers(front, ExtensionMode.NIGHT)) l += NIGHT to "Night"; if (live) l += PORTRAIT to "Portrait"; l += PHOTO to "Photo"; l += VIDEO to "Video"; l += BEST to "Best of 5"; if (l.none { it.first == mode }) mode = PHOTO
        for ((k, n) in l) modes.addView(Ui.label(this, n, 14f, if (k == mode) Dark.ACC else 0xFFB8BBC2.toInt(), k == mode).apply { gravity = Gravity.CENTER; val q = Ui.dp(context, 13); setPadding(q, 0, q, 0); isFocusable = true; isSelected = k == mode; setOnClickListener { if (film == null && !busy && mode != k) { mode = k; performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); seeModes(); tops(); if (up && cam.provider != null) bind(); if (k == BEST) flashName("Hold still, the best of 5 is kept"); if (k == PORTRAIT && !cam.offers(front, ExtensionMode.BOKEH)) flashName("The background gets soft after the photo") } } }, LinearLayout.LayoutParams(-2, -1))
        shutter.red = mode == VIDEO; panel.visibility = if (mode == VIDEO || !live) View.GONE else View.VISIBLE; faceBtn.visibility = panel.visibility; if (mode == VIDEO) slide(false) }
    private fun zoomed() { val z = cam.camera?.cameraInfo?.zoomState?.value ?: return; val now = z.zoomRatio; val l = ArrayList<Float>(); if (z.minZoomRatio < 0.95f) l += z.minZoomRatio; for (k in listOf(1f, 2f, 3f, 5f, 10f)) if (k <= z.maxZoomRatio + 0.01f && k >= z.minZoomRatio - 0.01f) l += k; val at = l.lastOrNull { it <= now + 0.02f } ?: l.first(); zooms.removeAllViews()
        for (k in l.take(5)) { val on = k == at; fun word(v: Float) = if (abs(v - Math.round(v)) < 0.05f) "${Math.round(v)}" else "%.1f".format(java.util.Locale.ENGLISH, v)
            zooms.addView(Ui.label(this, if (on) word(now) + "x" else word(k), if (on) 13f else 12f, if (on) Dark.INK else Color.WHITE, true).apply { gravity = Gravity.CENTER; background = if (on) Ui.roundBg(context, Dark.ACC, 99, 0) else null; isFocusable = true; contentDescription = "Zoom ${word(k)}"; setOnClickListener { cam.camera?.cameraControl?.setZoomRatio(k) } }, LinearLayout.LayoutParams(Ui.dp(this, if (on) 44 else 36), Ui.dp(this, 34))) } }

    // ── looks ──
    private var small: List<Bitmap> = emptyList()
    private fun tones() { if (!live) return; strip.removeAllViews(); val z = Ui.dp(this, 56); TONES.forEachIndexed { i, g -> strip.addView(vbox(this).apply { gravity = Gravity.CENTER_HORIZONTAL; addView(ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP; if (small.size == TONES.size) setImageBitmap(small[i]) else background = Ui.roundBg(context, Dark.BOX, 14, 0); rounded(this, 14); if (i == tone) foreground = GradientDrawable().apply { cornerRadius = Ui.dp(context, 14).toFloat(); setStroke(Ui.dp(context, 3), Dark.ACC) } }, LinearLayout.LayoutParams(z, z)); addView(Ui.label(context, g.name, 11f, if (i == tone) Dark.ACC else 0xFFD0D2D8.toInt(), i == tone).apply { gravity = Gravity.CENTER; maxLines = 1; setPadding(0, Ui.dp(context, 5), 0, 0) }); isFocusable = true; contentDescription = "Look ${g.name}"; setOnClickListener { choose(i, false) } }, LinearLayout.LayoutParams(Ui.dp(this, 70), -2)) }
        strip.post { strip.getChildAt(tone)?.let { (strip.parent as HorizontalScrollView).smoothScrollTo(it.left - strip.rootView.width / 2 + it.width / 2, 0) } }; if (small.isEmpty() && bound) strip.postDelayed({ samples() }, 900) }
    /** every look on what the camera sees now */
    private fun samples() { if (!up || small.isNotEmpty() || Build.VERSION.SDK_INT < 33) return; val b = try { cam.view.bitmap } catch (_: Throwable) { null } ?: return; small = listOf(b); bg { val s = minOf(b.width, b.height); val z = Ui.dp(this, 56); val q = Bitmap.createScaledBitmap(Bitmap.createBitmap(b, (b.width - s) / 2, (b.height - s) / 2, s, s), z, z, true).copy(Bitmap.Config.ARGB_8888, false); val l = try { TONES.map { Darkness.lens(q, it, it.fair, it.soft, emptyList()) } } catch (x: Throwable) { android.util.Log.e("SyedGallery", "samples", x); emptyList() }; ui { if (l.isNotEmpty() && !isDestroyed) { small = l; tones() } } } }
    private fun choose(i: Int, say: Boolean) { tone = i; fair = TONES[i].fair; soft = TONES[i].soft; if (say) { frame.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); flashName(TONES[i].name) }; paint(); tones(); if (sliders.visibility == View.VISIBLE) slide(true) }
    private fun flashName(t: String) { name.text = t; name.textSize = if (t.length > 16) 17f else 26f; name.animate().cancel(); name.alpha = 1f; name.animate().alpha(0f).setStartDelay(if (t.length > 16) 1800 else 700).setDuration(400).start() }
    private fun slide(show: Boolean) { sliders.visibility = if (show) View.VISIBLE else View.GONE; faceBtn.background = Ui.roundBg(this, if (show) Dark.ACC else 0x99000000.toInt(), 99, 0); faceBtn.setTextColor(if (show) Dark.INK else Color.WHITE); if (!show) return; sliders.removeAllViews()
        fun one(n: String, v: Float, f: (Float) -> Unit) = sliders.addView(hbox(this).apply { gravity = Gravity.CENTER_VERTICAL; addView(Ui.label(context, n, 14f, Color.WHITE, true), LinearLayout.LayoutParams(Ui.dp(context, 62), -2)); val w = Ui.label(context, "${(v * 100).toInt()}", 13f, Dark.ACC, true).apply { gravity = Gravity.END }; addView(SeekBar(context).apply { max = 100; progress = (v * 100).toInt(); progressTintList = android.content.res.ColorStateList.valueOf(Dark.ACC); thumbTintList = progressTintList; contentDescription = n; setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener { override fun onStartTrackingTouch(s: SeekBar) {}; override fun onStopTrackingTouch(s: SeekBar) {}; override fun onProgressChanged(s: SeekBar, k: Int, u: Boolean) { if (u) { w.text = "$k"; f(k / 100f); paint() } } }) }, LinearLayout.LayoutParams(0, Ui.dp(context, 44), 1f)); addView(w, LinearLayout.LayoutParams(Ui.dp(context, 34), -2)) })
        one("Fair", fair) { fair = it }; one("Smooth", soft) { soft = it } }

    // ── the finger on the picture ──
    private fun touch() { val pinch = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() { override fun onScale(g: ScaleGestureDetector): Boolean { val c = cam.camera ?: return true; val z = c.cameraInfo.zoomState.value ?: return true; c.cameraControl.setZoomRatio((z.zoomRatio * g.scaleFactor).coerceIn(z.minZoomRatio, z.maxZoomRatio)); return true } })
        var many = false; var lit = false; val tap = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() { override fun onDown(e: MotionEvent) = true
            override fun onSingleTapUp(e: MotionEvent): Boolean { if (sliders.visibility == View.VISIBLE) slide(false); cam.camera?.cameraControl?.setExposureCompensationIndex(0); cam.focus(e.x, e.y); glare.focus(e.x, e.y); return true }
            override fun onDoubleTap(e: MotionEvent): Boolean { flip(); return true }
            override fun onLongPress(e: MotionEvent) { if (!many && mode != VIDEO) { plain = true; paint() } }
            override fun onScroll(a: MotionEvent?, b: MotionEvent, dx: Float, dy: Float): Boolean { if (many || !glare.ring || abs(dy) < abs(dx)) return true; val c = cam.camera ?: return true; val r = c.cameraInfo.exposureState; if (!r.isExposureCompensationSupported) return true; lit = true; val v = (glare.light + dy / (frame.height * 0.45f)).coerceIn(-1f, 1f); glare.lit(v); c.cameraControl.setExposureCompensationIndex(Math.round(if (v > 0) v * r.exposureCompensationRange.upper else -v * r.exposureCompensationRange.lower)); return true }
            override fun onFling(a: MotionEvent?, b: MotionEvent, vx: Float, vy: Float): Boolean { if (many || lit || !live || mode == VIDEO || a == null || abs(vx) < abs(vy) * 1.6f || abs(b.x - a.x) < Ui.dp(frame.context, 60)) return true; choose((tone + (if (vx < 0) 1 else -1) + TONES.size) % TONES.size, true); return true } })
        glare.setOnTouchListener { _, e -> if (e.actionMasked == MotionEvent.ACTION_DOWN) { many = false; lit = false }; if (e.pointerCount > 1) many = true; pinch.onTouchEvent(e); if (!many) tap.onTouchEvent(e); if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) if (plain) { plain = false; paint() }; true } }
    private fun flip() { if (film != null || busy) return; if (!cam.has(!front)) { toast("There is no other camera"); return }; front = !front; frame.animate().rotationY(90f).setDuration(130).withEndAction { if (up) bind(); seeModes(); frame.rotationY = -90f; frame.animate().rotationY(0f).setDuration(170).start() }.start() }
    override fun dispatchKeyEvent(e: KeyEvent): Boolean { if (e.keyCode == KeyEvent.KEYCODE_VOLUME_UP || e.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || e.keyCode == KeyEvent.KEYCODE_CAMERA) { if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) press(); return true }; return super.dispatchKeyEvent(e) }

    // ── taking ──
    private fun press() { if (!cam.allowed()) { cam.ask { if (up) go() }; return }; if (film != null) { stopFilm(); return }; if (glare.count > 0) { glare.count = 0; glare.invalidate(); return }; if (busy || !bound) return
        if (wait == 0) { fire(); return }; glare.count = wait; glare.invalidate(); val t = object : Runnable { override fun run() { if (glare.count <= 0 || !up) return; glare.count--; glare.invalidate(); if (glare.count == 0) fire() else { shutter.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); glare.postDelayed(this, 1000) } } }; glare.postDelayed(t, 1000) }
    private fun fire() { if (mode == VIDEO) { startFilm(); return }; busy = true; shutter.performHapticFeedback(HapticFeedbackConstants.CONFIRM); val own = mode == PORTRAIT && !cam.offers(front, ExtensionMode.BOKEH); val wish = Wish(tone, fair, soft, shape == 2, own); val glow = front && flash != ImageCapture.FLASH_MODE_OFF
        fun shoot() { val takes = ArrayList<java.io.File>(); val many = if (mode == BEST) 5 else 1
            fun end() { white.visibility = View.GONE; window.attributes = window.attributes.apply { screenBrightness = -1f }; busy = false; shutter.part = 0f; if (takes.isEmpty()) { toast("The picture could not be taken"); return }; last.alpha = 0.45f; Shots.finish(this, takes, wish) { u -> if (u == null) toast("The picture could not be saved. Is the phone full?") else if (!isDestroyed) show(u); if (Shots.waiting.get() == 0) Lib.load(applicationContext, true) } }
            fun one(k: Int) { val f = Shots.next(this); cam.shoot(f, front, { if (!glow && k == 0) blink() }) { ok -> if (ok) takes += f else f.delete(); shutter.part = if (many > 1) (k + 1f) / many else 0f; if (k + 1 < many && ok && up) one(k + 1) else end() } }
            one(0) }
        // the front camera has no lamp: the screen becomes one
        if (glow) { white.visibility = View.VISIBLE; window.attributes = window.attributes.apply { screenBrightness = 1f }; white.postDelayed({ shoot() }, 420) } else shoot() }
    private fun blink() { frame.animate().alpha(0.15f).setDuration(50).withEndAction { frame.animate().alpha(1f).setDuration(140).start() }.start() }
    private fun show(u: Uri) { lastUri = u; last.alpha = 1f; Glide.with(this).load(u).override(200).centerCrop().into(last); last.scaleX = 0.8f; last.scaleY = 0.8f; last.animate().scaleX(1f).scaleY(1f).setDuration(220).start() }
    private fun latest() { bg { val u = try { contentResolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, arrayOf("_id"), "relative_path LIKE 'DCIM/Camera/%'", null, "date_added DESC")?.use { if (it.moveToFirst()) android.content.ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, it.getLong(0)) else null } } catch (_: Exception) { null }; ui { if (u != null && lastUri == null && !isDestroyed) show(u) } } }

    private fun startFilm() { val v = cam.video ?: return; if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED && !Opt.bool("asked_mic", false)) { Opt.set("asked_mic", true); askPerms(Manifest.permission.RECORD_AUDIO) { toast("Touch the red button again to start") }; return }
        val sound = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED; if (!sound) toast("Without sound, because the microphone is not allowed")
        val to = MediaStoreOutputOptions.Builder(contentResolver, MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)).setContentValues(ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, "VID_${Tools.stamp()}.mp4"); put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4"); put(MediaStore.MediaColumns.RELATIVE_PATH, "DCIM/Camera") }).build()
        try { film = v.output.prepareRecording(this, to).apply { if (sound) withAudioEnabled() }.start(mainExecutor) { e -> when (e) { is VideoRecordEvent.Start -> { shutter.going = true; clock.visibility = View.VISIBLE; clock.text = "0:00" }; is VideoRecordEvent.Status -> clock.text = Media.clock(e.recordingStats.recordedDurationNanos / 1_000_000)
            is VideoRecordEvent.Finalize -> { film = null; shutter.going = false; clock.visibility = View.GONE; val u = e.outputResults.outputUri; if (e.hasError() && e.error != VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE) toast("The video could not be saved") else { Lib.load(applicationContext, true); if (!isDestroyed) show(u) } } } }; shutter.performHapticFeedback(HapticFeedbackConstants.CONFIRM) } catch (x: Exception) { android.util.Log.e("SyedGallery", "film", x); film = null; toast("The video could not start") } }
    private fun stopFilm() { film?.stop(); film = null }
    override fun onDestroy() { super.onDestroy(); if (::cam.isInitialized) cam.end(); if (live) try { finder.close() } catch (_: Exception) { } }
}
