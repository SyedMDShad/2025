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
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Where a finger starts a recording or a screenshot: a clear place of any size, at first around the front camera, or a floating button. */
object Spot {
    private val sp get() = Api.sp
    val button get() = sp.getString("cap_where", "hole") == "button"
    /** the pictures of the floating button */
    val ICONS = listOf("camera", "recorder", "phone", "audio", "dot", "bolt", "heart", "moon", "apps", "hand", "plus", "keyboard")
    val icon get() = sp.getString("cap_bicon", null)?.takeIf { it in ICONS } ?: "camera"
    val size get() = sp.getInt("cap_bsize", 52).coerceIn(28, 96)
    val clear get() = sp.getInt("cap_bclear", 80).coerceIn(15, 100)
    var bx get() = sp.getFloat("cap_bx", 1f); set(v) { sp.edit().putFloat("cap_bx", v.coerceIn(0f, 1f)).apply() }
    var by get() = sp.getFloat("cap_by", 0.45f); set(v) { sp.edit().putFloat("cap_by", v.coerceIn(0f, 1f)).apply() }
    /** the owner's own place: middle in parts of the screen, size in dp; without one it lies around the camera */
    val own get() = sp.contains("cap_w")
    fun reset() = sp.edit().remove("cap_w").remove("cap_h").remove("cap_x").remove("cap_y").apply()
    fun put(r: Rect, sw: Int, sh: Int, d: Float) = sp.edit().putFloat("cap_w", r.width() / d).putFloat("cap_h", r.height() / d).putFloat("cap_x", r.exactCenterX() / sw).putFloat("cap_y", r.exactCenterY() / sh).apply()
    /** a finger that aims at the camera lands beside it and mostly a little below it */
    const val WIDE = 108; const val BELOW = 10
    fun around(sw: Int, hole: Rect?, bar: Int, d: Float): Rect { val wide = max((WIDE * d).toInt(), (hole?.width() ?: 0) + (60 * d).toInt()); val mid = if (hole == null || hole.isEmpty) sw / 2 else hole.centerX(); return Rect(mid - wide / 2, 0, mid - wide / 2 + wide, bar + (BELOW * d).toInt()) }
    fun area(sw: Int, sh: Int, hole: Rect?, bar: Int, d: Float): Rect { if (!own) return around(sw, hole, bar, d); val w = (sp.getFloat("cap_w", 84f) * d).toInt(); val h = (sp.getFloat("cap_h", 30f) * d).toInt(); return fit(Rect(0, 0, w, h).apply { offset((sp.getFloat("cap_x", .5f) * sw - w / 2f).toInt(), (sp.getFloat("cap_y", 0f) * sh - h / 2f).toInt()) }, sw, sh, d) }
    /** the same place of the phone while it lies on its side: [turn] is the display's rotation, [w] and [h] are the upright screen */
    fun lying(r: Rect, turn: Int, w: Int, h: Int): Rect = if (turn == 3) Rect(h - r.bottom, r.left, h - r.top, r.right) else Rect(r.top, w - r.right, r.bottom, w - r.left)
    /** the camera hole as it is on the upright phone, from where the lying phone says it is */
    fun upright(r: Rect, turn: Int, w: Int, h: Int): Rect = if (turn == 3) Rect(r.top, h - r.right, r.bottom, h - r.left) else Rect(w - r.bottom, r.left, w - r.top, r.right)
    /** never smaller than a fingertip can find, never outside the screen, never most of it */
    fun fit(r: Rect, sw: Int, sh: Int, d: Float): Rect { val w = r.width().coerceIn((24 * d).toInt(), sw); val h = r.height().coerceIn((16 * d).toInt(), sh / 3); val x = r.left.coerceIn(0, max(0, sw - w)); val y = r.top.coerceIn(0, max(0, sh - h)); return Rect(x, y, x + w, y + h) }
}

/** Knows one touch, two touches and holding. The phone's own reader lost a touch that slid a few steps of the screen or stayed a little long, and both happen all the time on so small a place.
 *  [uses]: is "tap", "double" or "long" in use; [ends]: would it stop a recording, then the finger is told later; [go] gets "felt" the moment a touch is taken, then what it was, or "down" for a pull down. */
class Taps(private val d: Float, private val uses: (String) -> Boolean, private val ends: (String) -> Boolean, private val go: (String) -> Unit) {
    companion object { const val SLIP = 26f; const val HOLD = 600L; const val AGAIN = 300L }
    private var x = 0f; private var y = 0f; private var down = false; private var far = false; private var held = false; private var first = false; private var second = false
    private val hold = Runnable { if (down && !far && uses("long")) { held = true; if (first) { first = false; second = false }; go("long") } }
    private val single = Runnable { if (first) { first = false; if (uses("tap")) { if (ends("double") && !ends("tap")) go("felt"); go("tap") } } }
    fun drop() { down = false; mainHandler.removeCallbacks(hold) }
    fun on(e: MotionEvent) { when (e.actionMasked) {
        MotionEvent.ACTION_DOWN -> { x = e.rawX; y = e.rawY; down = true; far = false; held = false; second = first; if (first) mainHandler.removeCallbacks(single); mainHandler.removeCallbacks(hold); mainHandler.postDelayed(hold, HOLD) }
        MotionEvent.ACTION_MOVE -> if (down && !far && (abs(e.rawX - x) > SLIP * d || abs(e.rawY - y) > SLIP * d)) { far = true; mainHandler.removeCallbacks(hold) }
        MotionEvent.ACTION_UP -> { if (!down) return; drop(); if (abs(e.rawX - x) > SLIP * d || abs(e.rawY - y) > SLIP * d) far = true; if (held) return
            if (far) { if (first) single.run(); if (e.rawY - y > SLIP * d && e.rawY - y > abs(e.rawX - x)) go("down"); return }
            if (second) { first = false; second = false; if (!ends("double")) go("felt"); go("double"); return }
            if (uses("double")) { first = true; if (uses("tap") && !ends("double") && !ends("tap")) go("felt"); mainHandler.postDelayed(single, AGAIN) } else if (uses("tap")) { if (!ends("tap")) go("felt"); go("tap") } }
        MotionEvent.ACTION_CANCEL -> { drop(); if (first) single.run() } } }
}

/** The small picture of a screenshot and its tools in one slim column at its right edge, from its top to its bottom. */
object Side {
    class Key(val icon: String, val name: String, val sign: String = "", val act: () -> Unit)
    const val WIDE = 64; private const val LEAST = 27; private const val MORE = 8
    /** The marks are tiny, but what feels the finger is wider and leaves no gap between two of them; the first and the last reach a little further. [h]: height of the picture in pixels, [left] and [bottom]: what the phone keeps for itself. */
    fun row(c: Context, pic: View?, h: Int, keys: List<Key>, left: Int, bottom: Int): LinearLayout = LinearLayout(c).apply { gravity = Gravity.BOTTOM; clipChildren = false; val q = Ui.dp(c, 12); setPadding(left + q, 0, 0, bottom + Ui.dp(c, 10 - MORE)); val more = Ui.dp(c, MORE); val cell = max(Ui.dp(c, LEAST), h / keys.size); val s = Ui.dp(c, 24)
        if (pic != null) addView(pic, LinearLayout.LayoutParams(Ui.dp(c, WIDE), h).apply { bottomMargin = more })
        addView(LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; keys.forEachIndexed { i, k -> val up = if (i == 0) more else 0; val low = if (i == keys.lastIndex) more else 0
            addView(FrameLayout(c).apply { contentDescription = k.name; isFocusable = true; Ui.pressable(this); setOnClickListener { k.act() }
                addView(FrameLayout(c).apply { background = Ui.roundBg(c, 0xE6202226.toInt(), 12, 0x59FFFFFF); if (k.sign.isEmpty()) addView(IconView(c, k.icon, Color.WHITE, 14), FrameLayout.LayoutParams(Ui.dp(c, 14), Ui.dp(c, 14), Gravity.CENTER)) else addView(Ui.label(c, k.sign, 10.5f, Color.WHITE, true), FrameLayout.LayoutParams(-2, -2, Gravity.CENTER)) }, FrameLayout.LayoutParams(s, s, Gravity.CENTER_VERTICAL or Gravity.START).apply { leftMargin = Ui.dp(c, 6); topMargin = up / 2; bottomMargin = low / 2 }) }, LinearLayout.LayoutParams(Ui.dp(c, 46), cell + up + low)) } }, LinearLayout.LayoutParams(-2, -2)) }
}

/** One short push of the phone under the finger. */
object Buzz {
    /** Sent as the answer of an accessibility helper: Android lets this kind through while the phone is muted, with the touch vibration turned off and from an app that is not in front. While the phone saves power only the kind of its own buttons gets through. */
    fun now(c: Context) { try { val v = c.getSystemService(android.os.VibratorManager::class.java).defaultVibrator; if (!v.hasVibrator()) return; val e = android.os.VibrationEffect.createOneShot(35, if (v.hasAmplitudeControl()) 220 else android.os.VibrationEffect.DEFAULT_AMPLITUDE)
        if (android.os.Build.VERSION.SDK_INT >= 33) v.vibrate(e, android.os.VibrationAttributes.createForUsage(if (c.getSystemService(android.os.PowerManager::class.java).isPowerSaveMode) android.os.VibrationAttributes.USAGE_HARDWARE_FEEDBACK else android.os.VibrationAttributes.USAGE_ACCESSIBILITY)) else @Suppress("DEPRECATION") v.vibrate(e, android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY).build()) } catch (e: Exception) { android.util.Log.w("SyedGallery", "buzz", e) } }
}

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
        private fun store(b: Bitmap) { val old = file; file = null; bg { val f = ShotFile.save(applicationContext, b, old); ui { if (f == null) say("The screenshot could not be saved") else { file = f; saved.forEach { it(f) } }; saved.clear() } } }
        private fun with(act: (ShotFile) -> Unit) { val f = file; if (f != null) act(f) else saved += act }
        private fun key(icon: String, n: String, sign: String = "", act: () -> Unit) = Side.Key(icon, n, sign) { later(); act() }
        /** at the lower left: the picture, small, and close beside it the tiny tools one under another, so that the rest of the screen stays free */
        private fun draw(low: Boolean = false) { box.removeAllViews(); val i = wm.currentWindowMetrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars() or WindowInsets.Type.displayCutout()); val s = stitch
            fun show(p: View?, h: Int, vararg k: Side.Key) { box.addView(Side.row(c, p, h, k.toList(), i.left, i.bottom), FrameLayout.LayoutParams(-2, -2)) }
            if (low) { val n = "${s?.count ?: 1}"; show(null, 0, Side.Key("", "Long screenshot, $n parts", n) { }, key("check", "Stop") { stop = true }); return }
            val w = Ui.dp(c, Side.WIDE); val h = min(Ui.dp(c, 140), max(Ui.dp(c, 28), w * pic.height / pic.width)); val p = ImageView(c).apply { scaleType = ImageView.ScaleType.CENTER_CROP; setImageBitmap(small(pic, w * 2)); rounded(this, 9); foreground = Ui.roundBg(c, 0, 9, 0xCCFFFFFF.toInt()); contentDescription = "The screenshot"; setOnClickListener { with { f -> out(Intent(c, ViewerActivity::class.java).setDataAndType(f.uri, Docs.mime(f.file)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) } } }
            if (s == null) show(p, h, key("edit", "Edit") { with { f -> PhotoEditor.open(Out(c), f.uri); close() } }, key("expand", "Long") { long(2) }, key("share", "Share") { with { f -> out(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(Docs.mime(f.file)).putExtra(Intent.EXTRA_STREAM, f.uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null)) } }, key("trash", "Delete") { with { f -> close(); bg { val k = Safe.eraseFiles(applicationContext, listOf(f.file)); ui { say(if (k == 1) "Deleted" else "It could not be deleted") } } } }, key("close", "Close") { close() })
            else show(p, h, key("", "1 page more", "+1") { long(2) }, key("", "3 pages more", "+3") { long(6) }, key("down", "To the end") { long(60) }, key("check", "Done") { finish() }) }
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

/** where the touch works and how the floating button looks */
class SpotPage(private val a: MainActivity) : Screen {
    override val title = "Where to touch"; override val tag = "spot"; private val box = vbox(a); override val view: View = scroll(a, box)
    override fun start() { CaptureTouch.editing = !Spot.button; CaptureTouch.moved = { draw() }; CaptureTouch.me?.lay(); draw() }
    override fun stop() { CaptureTouch.editing = false; CaptureTouch.moved = null; CaptureTouch.me?.lay() }
    private fun put(f: android.content.SharedPreferences.Editor.() -> Unit) { Api.sp.edit().apply(f).apply(); CaptureTouch.me?.lay() }
    private fun slide(p: LinearLayout, name: String, now: Int, from: Int, to: Int, unit: String, f: (Int) -> Unit) { val t = Ui.label(a, "$name  $now$unit", 14f, Ui.text).apply { setPadding(0, Ui.dp(a, 12), 0, 0) }; p.addView(t); p.addView(android.widget.SeekBar(a).apply { max = to - from; progress = now - from; contentDescription = name; progressTintList = android.content.res.ColorStateList.valueOf(Ui.accent); thumbTintList = progressTintList; minimumHeight = Ui.dp(a, 44); Soft.seek(this)
        setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener { override fun onProgressChanged(x: android.widget.SeekBar, v: Int, u: Boolean) { if (u) { t.text = "$name  ${v + from}$unit"; f(v + from) } }; override fun onStartTrackingTouch(x: android.widget.SeekBar) {}; override fun onStopTrackingTouch(x: android.widget.SeekBar) {} }) }) }
    /** a field to push the place around with a finger: at the top edge the phone itself takes the finger and opens the notifications */
    @SuppressLint("ViewConstructor")
    private inner class Pad(private val go: (Int, Int, Boolean) -> Unit) : FrameLayout(a) { private var lx = 0f; private var ly = 0f
        init { background = Ui.roundBg(a, Ui.track, 20, 0); addView(IconView(a, "hand", Ui.accent, 30), FrameLayout.LayoutParams(Ui.dp(a, 30), Ui.dp(a, 30), Gravity.CENTER).apply { bottomMargin = Ui.dp(a, 16) }); addView(Ui.label(a, "Push here to move it", 13.5f, Ui.muted, true), FrameLayout.LayoutParams(-2, -2, Gravity.CENTER).apply { topMargin = Ui.dp(a, 24) }); contentDescription = "Push here to move it" }
        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { parent.requestDisallowInterceptTouchEvent(true); lx = e.rawX; ly = e.rawY }
                MotionEvent.ACTION_MOVE -> { val x = ((e.rawX - lx) * 1.6f).toInt(); val y = ((e.rawY - ly) * 1.6f).toInt(); if (x != 0 || y != 0) { lx = e.rawX; ly = e.rawY; go(x, y, false) } }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> go(0, 0, true)
            }
            return true } }
    private fun draw() { box.removeAllViews(); val me = CaptureTouch.me; box.addView(Ui.card(a).apply { addView(Ui.title(a, "Touch")); addView(flow(a).apply { for ((k, s) in listOf("hole" to "A place on the screen", "button" to "A floating button")) addView(Ui.chip(a, s, (k == "button") == Spot.button) { Api.sp.edit().putString("cap_where", k).apply(); start() }) }); if (me == null) addView(Ui.label(a, "Turn the helper on first, on the page before this one.", 13f, Ui.bad).apply { setPadding(0, Ui.dp(a, 10), 0, 0) }) })
        if (me == null) return
        if (!Spot.button) { val d = a.resources.displayMetrics.density; val m = a.windowManager.currentWindowMetrics.bounds; val r = me.area(); fun set(x: Rect) { Spot.put(Spot.fit(x, m.width(), m.height(), d), m.width(), m.height(), d); me.lay() }
            box.addView(Ui.card(a).apply { addView(Ui.title(a, "Size and place")); addView(Ui.label(a, "The coloured place on the screen is what feels your finger. Make it bigger or smaller with the lines below, or pull its white corner. Nobody sees it later.", 13f, Ui.muted).apply { setLineSpacing(0f, 1.15f) })
                fun now() = me.area()
                slide(this, "Wide", (r.width() / d).roundToInt(), 24, (m.width() / d).toInt(), "") { v -> val o = now(); val w = (v * d).toInt(); set(Rect(o.centerX() - w / 2, o.top, o.centerX() - w / 2 + w, o.bottom)) }
                slide(this, "High", (r.height() / d).roundToInt(), 16, (m.height() / d / 3).toInt(), "") { v -> val o = now(); set(Rect(o.left, o.top, o.right, o.top + (v * d).toInt())) }
                slide(this, "Left or right", (r.centerX() * 100f / m.width()).roundToInt(), 0, 100, "%") { v -> val o = now(); o.offset(m.width() * v / 100 - o.centerX(), 0); set(o) }
                slide(this, "Up or down", (r.centerY() * 100f / m.height()).roundToInt(), 0, 100, "%") { v -> val o = now(); o.offset(0, m.height() * v / 100 - o.centerY()); set(o) }
                addView(Pad { x, y, done -> val o = now(); o.offset(x, y); set(o); if (done) box.post { draw() } }, LinearLayout.LayoutParams(-1, Ui.dp(a, 170)).apply { topMargin = Ui.dp(a, 10) })
                addView(Ui.button(a, "Back around the camera", false) { Spot.reset(); me.lay(); draw() }.apply { layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(a, 10) } }); addView(Ui.label(a, "What lies under this place cannot be touched, so keep it small.", 12.5f, Ui.muted).apply { setPadding(0, Ui.dp(a, 12), 0, 0) }) }) }
        else box.addView(Ui.card(a).apply { addView(Ui.title(a, "The button")); addView(Ui.label(a, "Move it with a finger to any place. It is never in a screenshot.", 13f, Ui.muted).apply { setPadding(0, 0, 0, Ui.dp(a, 12)) })
            addView(flow(a).apply { for (k in Spot.ICONS) addView(FrameLayout(a).apply { val s = Ui.dp(a, 50); layoutParams = android.view.ViewGroup.MarginLayoutParams(s, s).apply { setMargins(0, 0, Ui.dp(a, 8), Ui.dp(a, 8)) }; val on = k == Spot.icon; background = if (on) Ui.fillBg(a, 16) else Ui.choiceBg(a, 16); addView(IconView(a, k, if (on) Ui.onFill else Ui.text, 24), FrameLayout.LayoutParams(Ui.dp(a, 24), Ui.dp(a, 24), Gravity.CENTER)); contentDescription = "Icon $k"; isFocusable = true; Ui.pressable(this); setOnClickListener { put { putString("cap_bicon", k) }; draw() } }) })
            slide(this, "Size", Spot.size, 28, 96, "") { v -> put { putInt("cap_bsize", v) } }; slide(this, "How clearly it shows", Spot.clear, 15, 100, "%") { v -> put { putInt("cap_bclear", v) } } }) }
}
