package com.shad.photosearch

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Environment
import android.provider.Settings
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.Toast
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** The helper the owner turns on once in Accessibility. It knows a touch on the front camera, on the floating button and quick presses of the power button, and moves a page up for a long screenshot. It reads nothing of what is on the screen. */
class CaptureTouch : AccessibilityService() {
    companion object { var me: CaptureTouch? = null
        fun on(c: Context) = (Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: "").split(":").any { it.startsWith(c.packageName + "/") }
        /** as he asked: one touch, two touches, holding */
        val TOUCH = listOf(Triple("tap", "One touch", "shot"), Triple("double", "Two touches", "audio"), Triple("long", "Holding", "video"))
        fun act(g: String) = Api.sp.getString("cap_$g", null) ?: TOUCH.first { it.first == g }.third
        /** while the page for it is open the place can be seen, moved and pulled bigger */
        var editing = false; var moved: (() -> Unit)? = null }
    private var strip: View? = null; private val presses = ArrayList<Long>(); private val wm by lazy { getSystemService(WindowManager::class.java) }; private val dp get() = resources.displayMetrics.density
    private val screen = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { if (i.action == Intent.ACTION_SCREEN_OFF) tools?.close(); val n = Api.sp.getInt("cap_power", 0); if (n < 2) return; val now = System.currentTimeMillis(); presses.removeAll { now - it > 800L * (n - 1) }; presses += now; if (presses.size >= n) { presses.clear(); fire(Api.sp.getString("cap_power_act", "video") ?: "video") } } }
    override fun onServiceConnected() { super.onServiceConnected(); Api.init(this); me = this; registerReceiver(screen, IntentFilter().apply { addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON) }); getSystemService(android.hardware.display.DisplayManager::class.java).registerDisplayListener(turned, mainHandler); lay() }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) = check()
    /** The phone tells about a turn before the new screen is measured, and some phones take the place away. So it is looked at again, and laid anew only when it does not fit. */
    /** from lying on one side to the other Android tells only here */
    private val turned = object : android.hardware.display.DisplayManager.DisplayListener { override fun onDisplayAdded(i: Int) {}; override fun onDisplayRemoved(i: Int) {}; override fun onDisplayChanged(i: Int) { if (i == Display.DEFAULT_DISPLAY && !laid.startsWith("${disp.rotation}|")) { mainHandler.removeCallbacks(again); mainHandler.postDelayed(again, 200) } } }
    private var laid = ""; private val again = Runnable { check() }
    private fun now(): String { val d = disp; val p = real(); return "${d.rotation}|${p.x}|${p.y}" }
    private fun check() { if (editing) return; if (laid != now() || strip?.isAttachedToWindow == false) lay() }
    private val disp: Display get() = getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
    @Suppress("DEPRECATION") private fun real() = android.graphics.Point().also { disp.getRealSize(it) }
    override fun onInterrupt() {}
    override fun onConfigurationChanged(c: android.content.res.Configuration) { super.onConfigurationChanged(c); tools?.close(); lay(); for (t in listOf(200L, 700L, 1800L)) mainHandler.postDelayed(again, t) }
    override fun onDestroy() { me = null; mainHandler.removeCallbacks(again); getSystemService(android.hardware.display.DisplayManager::class.java).unregisterDisplayListener(turned); tools?.close(); try { unregisterReceiver(screen) } catch (_: Exception) { }; lift(); super.onDestroy() }
    private fun lift() { strip?.let { try { wm.removeView(it) } catch (_: Exception) { } }; strip = null }

    @SuppressLint("InternalInsetResource", "DiscouragedApi")
    private fun statusBar() = resources.getIdentifier("status_bar_height", "dimen", "android").let { if (it > 0) resources.getDimensionPixelSize(it) else (30 * dp).toInt() }
    private val turn get() = disp.rotation; private val isLying get() = turn == 1 || turn == 3
    /** width and height of the upright phone, and its camera hole */
    private fun screen(): Triple<Int, Int, Rect?> { val p = real(); val w = min(p.x, p.y); val h = max(p.x, p.y); val c = disp.cutout; return Triple(w, h, if (!isLying) c?.boundingRectTop else (if (turn == 1) c?.boundingRectLeft else c?.boundingRectRight)?.takeIf { !it.isEmpty }?.let { Spot.upright(it, turn, w, h) }) }
    fun area(): Rect { val (w, h, hole) = screen(); return Spot.area(w, h, hole, statusBar(), dp).let { if (isLying) Spot.lying(it, turn, w, h) else it } }
    private fun window(w: Int, h: Int) = WindowManager.LayoutParams(w, h, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.START; layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS }

    /** puts the clear place or the floating button on the screen; a pull down on the place still opens the notifications */
    fun lay() { val p0 = real(); val sw = p0.x; val sh = p0.y; laid = now()
        val on = strip; if (editing && on is Place && !Spot.button && sw <= sh) { val r = area(); try { wm.updateViewLayout(on, (on.layoutParams as WindowManager.LayoutParams).apply { x = r.left; y = r.top; width = r.width(); height = r.height() }); on.systemGestureExclusionRects = listOf(Rect(0, 0, r.width(), r.height())); on.invalidate(); return } catch (_: Exception) { } }
        lift(); if (!editing && TOUCH.all { act(it.first) == "off" }) return
        if (Spot.button) { button(sw, sh); return }
        val r = area(); val p = window(r.width(), r.height()).apply { x = r.left; y = r.top }; val v = Place(); if (editing) v.systemGestureExclusionRects = listOf(Rect(0, 0, r.width(), r.height())); try { wm.addView(v, p); strip = v } catch (e: Exception) { android.util.Log.w("SyedGallery", "strip", e) } }

    private fun feel(v: View) = Taps(dp, { act(it) != "off" }, { act(it) != "shot" && Capture.running }) { g -> when (g) { "felt" -> Buzz.now(this); "down" -> if (v is Place) performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS); else -> fire(act(g), g != "long") } }

    /** the place: nothing can be seen of it but while it is being set */
    @SuppressLint("ClickableViewAccessibility", "ViewConstructor")
    private inner class Place : View(this) { private val pt = Paint(Paint.ANTI_ALIAS_FLAG); private val g = feel(this); private var ox = 0f; private var oy = 0f; private var was = Rect(); private var pull = false
        init { contentDescription = "Touch area of Gallery" }
        override fun onDraw(c: Canvas) { if (!editing) return; val w = width.toFloat(); val h = height.toFloat(); val r = min(14 * dp, h / 2); pt.style = Paint.Style.FILL; pt.color = Ui.accent and 0xFFFFFF or 0x66000000; c.drawRoundRect(0f, 0f, w, h, r, r, pt); pt.style = Paint.Style.STROKE; pt.strokeWidth = 2 * dp; pt.color = Color.WHITE; c.drawRoundRect(dp, dp, w - dp, h - dp, r, r, pt); pt.style = Paint.Style.FILL; c.drawCircle(w - 9 * dp, h - 9 * dp, 5 * dp, pt) }
        override fun onTouchEvent(e: MotionEvent): Boolean { if (!editing) { g.on(e); return true }; val m = wm.currentWindowMetrics.bounds; val p = layoutParams as WindowManager.LayoutParams
            when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { ox = e.rawX; oy = e.rawY; was = Rect(p.x, p.y, p.x + p.width, p.y + p.height); pull = e.x > width - 26 * dp && e.y > height - 26 * dp }
                MotionEvent.ACTION_MOVE -> { val dx = (e.rawX - ox).toInt(); val dy = (e.rawY - oy).toInt(); val r = Spot.fit(if (pull) Rect(was.left, was.top, was.right + dx, was.bottom + dy) else Rect(was).apply { offset(dx, dy) }, m.width(), m.height(), dp); p.x = r.left; p.y = r.top; p.width = r.width(); p.height = r.height(); wm.updateViewLayout(this, p); invalidate() }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { Spot.put(Rect(p.x, p.y, p.x + p.width, p.y + p.height), m.width(), m.height(), dp); moved?.invoke() } }
            return true } }

    @SuppressLint("ClickableViewAccessibility")
    private fun button(sw: Int, sh: Int) { val s = (Spot.size * dp).toInt(); val p = window(s, s).apply { x = ((sw - s) * Spot.bx).toInt(); y = ((sh - s) * Spot.by).toInt() }; val v = FrameLayout(this).apply { background = Ui.roundBg(context, 0xE6202226.toInt(), 99, 0x66FFFFFF); alpha = Spot.clear / 100f; contentDescription = "Floating button of Gallery"; val i = (Spot.size * 0.5f).toInt(); addView(IconView(context, Spot.icon, Color.WHITE, i), FrameLayout.LayoutParams((i * dp).toInt(), (i * dp).toInt(), Gravity.CENTER)) }
        val g = feel(v); var ox = 0f; var oy = 0f; var px = 0; var py = 0; var drag = false; val slop = Taps.SLIP * dp
        v.setOnTouchListener { _, e -> when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { ox = e.rawX; oy = e.rawY; px = p.x; py = p.y; drag = false; g.on(e) }
            MotionEvent.ACTION_MOVE -> { if (!drag && (abs(e.rawX - ox) > slop || abs(e.rawY - oy) > slop)) { drag = true; g.drop() }; if (drag) { p.x = (px + e.rawX - ox).toInt().coerceIn(0, sw - s); p.y = (py + e.rawY - oy).toInt().coerceIn(0, sh - s); wm.updateViewLayout(v, p) } else g.on(e) }
            else -> if (drag) { Spot.bx = p.x.toFloat() / (sw - s); Spot.by = p.y.toFloat() / (sh - s) } else g.on(e) }
            true }
        v.systemGestureExclusionRects = listOf(Rect(0, 0, s, s)) // at the edge a pull moves the button and is not the phone's "back"
        try { wm.addView(v, p); strip = v } catch (e: Exception) { android.util.Log.w("SyedGallery", "button", e) } }

    /** [felt]: the finger was already told. A stop is told only after the recording is closed, so that it is not heard in it. */
    private fun fire(k: String, felt: Boolean = false) { if (editing || k == "off") return; val ends = k != "shot" && Capture.running; if (ends) Capture.told = true else if (!felt) Buzz.now(this); when (k) { "shot" -> shot(); "audio", "video", "voice" -> if (ends) Capture.stop(this) else Capture.outside(this, k) } }

    // ── screenshots ──
    private var tools: ShotTools? = null; private fun say(t: String) = Toast.makeText(applicationContext, t, Toast.LENGTH_SHORT).show()
    fun shot() { if (tools?.busy == true) return; tools?.close(); clean { grab { b -> if (b == null) return@grab; if (Api.sp.getString("shot_after", "tools") == "tools") tools = ShotTools(b) else bg { val f = ShotFile.save(applicationContext, b, null); ui { if (f == null) say("The screenshot could not be saved") } } } } }
    /** nothing of the app's own stands in the picture */
    private fun clean(then: () -> Unit) { val v = strip; if (v == null || !Spot.button && !editing) { then(); return }; v.visibility = View.INVISIBLE; mainHandler.postDelayed(then, 130); mainHandler.postDelayed({ v.visibility = View.VISIBLE }, 700) }
    private fun grab(left: Int = 4, then: (Bitmap?) -> Unit) { takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
        override fun onSuccess(r: ScreenshotResult) { bg { val p = try { val b = r.hardwareBuffer; val x = Bitmap.wrapHardwareBuffer(b, r.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false); b.close(); x } catch (e: Throwable) { android.util.Log.w("SyedGallery", "shot", e); null }; ui { if (p == null) say("The screenshot could not be made"); then(p) } } }
        override fun onFailure(e: Int) { if (e == ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT && left > 0) { mainHandler.postDelayed({ grab(left - 1, then) }, 400); return }; say(if (android.os.Build.VERSION.SDK_INT >= 34 && e == ERROR_TAKE_SCREENSHOT_SECURE_WINDOW) "This page does not allow screenshots" else "Try again in a second"); then(null) } }) }
    val canMove get() = (serviceInfo?.capabilities ?: 0) and AccessibilityServiceInfo.CAPABILITY_CAN_PERFORM_GESTURES != 0
    /** moves the page up like a slow finger that stands still at the end, so that it does not run on */
    private fun up(then: (Boolean) -> Unit) { val m = wm.currentWindowMetrics.bounds; val x = m.width() * 0.5f; val a = m.height() * 0.68f; val b = m.height() * 0.27f; val go = GestureDescription.StrokeDescription(Path().apply { moveTo(x, a); lineTo(x, b) }, 0, 480, true)
        val ok = dispatchGesture(GestureDescription.Builder().addStroke(go).build(), object : GestureResultCallback() {
            override fun onCompleted(d: GestureDescription?) { val stay = go.continueStroke(Path().apply { moveTo(x, b); lineTo(x, b - 1) }, 0, 160, false); if (!dispatchGesture(GestureDescription.Builder().addStroke(stay).build(), object : GestureResultCallback() { override fun onCompleted(d: GestureDescription?) = then(true); override fun onCancelled(d: GestureDescription?) = then(true) }, mainHandler)) then(true) }
            override fun onCancelled(d: GestureDescription?) = then(false) }, mainHandler); if (!ok) then(false) }

    /** what stands at the bottom after a screenshot, like the phone's own: edit, long screenshot, share, delete */
    @SuppressLint("ClickableViewAccessibility")
    private inner class ShotTools(first: Bitmap) { private val c: Context = this@CaptureTouch; private val box = FrameLayout(c); private var file: ShotFile? = null; private var pic: Bitmap = first; private var stitch: Stitch? = null; private var gone = false; var busy = false; private var stop = false
        private val bye = Runnable { close() }; private val saved = ArrayList<(ShotFile) -> Unit>()
        init { box.setOnTouchListener { _, e -> if (e.actionMasked == MotionEvent.ACTION_OUTSIDE && !busy && stitch == null) close(); false }
            try { wm.addView(box, window(-2, -2).apply { gravity = Gravity.BOTTOM or Gravity.START; flags = flags and WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS.inv() or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH }) } catch (e: Exception) { gone = true; android.util.Log.w("SyedGallery", "tools", e) }
            draw(); store(first); later() }
        private fun later() { mainHandler.removeCallbacks(bye); mainHandler.postDelayed(bye, if (stitch == null) 6500 else 60_000) }
        fun close() { if (gone) return; gone = true; stop = true; mainHandler.removeCallbacks(bye); try { wm.removeView(box) } catch (_: Exception) { }; if (tools === this) tools = null }
        /** it is saved at once; what is asked for before that waits for it */
        private fun store(b: Bitmap) { val old = file; file = null; bg { val f = ShotFile.save(applicationContext, b, old); ui { if (f == null) say("The screenshot could not be saved") else { file = f; saved.forEach { it(f) }; if (which && !gone) draw() }; saved.clear() } } }
        private fun with(act: (ShotFile) -> Unit) { val f = file; if (f != null) act(f) else saved += act }
        private fun key(icon: String, n: String, sign: String = "", act: () -> Unit) = Side.Key(icon, n, sign) { later(); act() }
        /** at the lower left: the picture, small, and close beside it the tiny tools one under another, so that the rest of the screen stays free */
        private fun draw(low: Boolean = false) { box.removeAllViews(); val i = wm.currentWindowMetrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars() or WindowInsets.Type.displayCutout()); val s = stitch
            fun show(p: View?, h: Int, vararg k: Side.Key) { box.addView(Side.row(c, p, h, k.toList(), i.left, i.bottom), FrameLayout.LayoutParams(-2, -2)) }
            if (low) { val n = "${s?.count ?: 1}"; show(null, 0, Side.Key("", "Long screenshot, $n parts", n) { }, key("check", "Stop") { stop = true }); return }
            val w = Ui.dp(c, Side.WIDE); val h = min(Ui.dp(c, 140), max(Ui.dp(c, 28), w * pic.height / pic.width)); val p = ImageView(c).apply { scaleType = ImageView.ScaleType.CENTER_CROP; setImageBitmap(small(pic, w * 2)); rounded(this, 9); foreground = Ui.roundBg(c, 0, 9, 0xCCFFFFFF.toInt()); contentDescription = "The screenshot"; setOnClickListener { with { f -> out(Intent(c, ViewerActivity::class.java).setDataAndType(f.uri, Docs.mime(f.file)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) } } }
            if (s == null && which) { box.addView(Side.ask(c, p, h, file?.file?.name ?: "", i.left, i.bottom, { edit(true) }, { edit(false) }, { which = false; later(); draw() }), FrameLayout.LayoutParams(-2, -2)); return }
            if (s == null) show(p, h, key("edit", "Edit") { which = true; draw() }, key("expand", "Long") { long(2) }, key("give", "Share") { with { f -> out(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(Docs.mime(f.file)).putExtra(Intent.EXTRA_STREAM, f.uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null)) } }, key("trash", "Delete") { with { f -> close(); bg { val k = Safe.eraseFiles(applicationContext, listOf(f.file)); ui { say(if (k == 1) "Deleted" else "It could not be deleted") } } } }, key("close", "Close") { close() })
            else show(p, h, key("", "1 page more", "+1") { long(2) }, key("", "3 pages more", "+3") { long(6) }, key("down", "To the end") { long(60) }, key("check", "Done") { finish() }) }
        /** Edit was touched: the picture itself, or a copy of it? */
        private var which = false
        private fun edit(own: Boolean) = with { f -> PhotoEditor.open(Out(c), f.uri, how = if (own) PhotoEditor.OWN else PhotoEditor.COPY); close() }
        private fun small(b: Bitmap, w: Int): Bitmap = Bitmap.createScaledBitmap(b, w, max(1, (b.height.toLong() * w / b.width).toInt()).coerceAtMost(4000), true)
        private fun out(i: Intent) { try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) { say("No app can take it") }; close() }

        /** goes on [n] times: the page up, a picture, joined to what is there */
        private fun long(n: Int) { if (busy) return; if (!canMove) { say("Turn the helper off and on once in Accessibility, then this works"); return }; busy = true; stop = false; mainHandler.removeCallbacks(bye); val s = stitch
            if (s == null) hidden { grab { b -> if (b == null) { busy = false; close(); return@grab }; bg { val x = Stitch(b, statusBar(), wm.currentWindowMetrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars()).bottom); ui { if (!gone) { stitch = x; draw(true); step(n) } } } } } else { draw(true); mainHandler.postDelayed({ step(n) }, 350) } } // first the tools get small, else the helper's finger lands on them and not on the page
        private fun hidden(then: () -> Unit) { box.visibility = View.INVISIBLE; val v = strip.takeIf { Spot.button }; v?.visibility = View.INVISIBLE; mainHandler.postDelayed({ then(); mainHandler.postDelayed({ v?.visibility = View.VISIBLE }, 500) }, 140) }
        private fun step(n: Int) { val s = stitch; if (gone || s == null) return; if (n <= 0 || stop || s.tall > 40_000) { rest(""); return }; 
            up { ok -> if (!ok) { rest("The page could not be moved"); return@up }; mainHandler.postDelayed({ hidden { grab { b -> if (b == null) { rest(""); return@grab }; box.visibility = View.VISIBLE; bg { val r = try { s.add(b) } catch (_: Throwable) { Stitch.Add.LOST }; ui { if (gone) return@ui; when (r) { Stitch.Add.JOINED -> { draw(true); mainHandler.postDelayed({ step(n - 1) }, 60) }; Stitch.Add.END -> rest("This is the end of the page"); Stitch.Add.LOST -> rest("The next part did not fit on") } } } } } }, 380) } }
        private fun rest(t: String) { busy = false; if (gone) return; if (t.isNotEmpty()) say(t); val s = stitch; if (s == null || s.count < 2) { stitch = null; box.visibility = View.VISIBLE; draw(); later(); return }; bg { val p = try { s.join() } catch (_: Throwable) { null }; ui { if (gone) return@ui; if (p != null) { pic = p; store(p) }; box.visibility = View.VISIBLE; draw() } } }
        private fun finish() { stitch?.drop(); stitch = null; draw(); later() }
    }
    /** opens pages from here, where no page of the app is open */
    private class Out(c: Context) : android.content.ContextWrapper(c) { override fun startActivity(i: Intent) = super.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
}

/** a saved screenshot, as a file and as a picture of the phone's own list */
class ShotFile(val file: File, val uri: android.net.Uri) { companion object {
    /** a new file, or in place of the shorter one of the same screenshot */
    fun save(c: Context, b: Bitmap, old: ShotFile?): ShotFile? = try { val long = b.height > 9000; val f = File(publicDir(Environment.DIRECTORY_PICTURES, "Screenshots"), "${old?.file?.nameWithoutExtension ?: "Screenshot_${Tools.stamp()}"}.${if (long) "jpg" else "png"}"); f.outputStream().use { if (!b.compress(if (long) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG, 95, it)) error("not written") }
        if (old != null && old.file != f) Safe.eraseFiles(c, listOf(old.file)); val wait = java.util.concurrent.CountDownLatch(1); var u: android.net.Uri? = null; android.media.MediaScannerConnection.scanFile(c, arrayOf(f.path), null) { _, x -> u = x; wait.countDown() }; wait.await(4, java.util.concurrent.TimeUnit.SECONDS); ShotFile(f, u ?: Docs.uri(c, f)) } catch (e: Throwable) { android.util.Log.w("SyedGallery", "shot", e); null }
} }
