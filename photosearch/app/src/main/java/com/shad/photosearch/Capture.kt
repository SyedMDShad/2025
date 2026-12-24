package com.shad.photosearch

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.MediaRecorder
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.provider.Settings
import android.view.Display
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.LinearLayout
import android.widget.RemoteViews
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File
import kotlin.math.abs

/** Records a video or a sound, also with the screen off, and takes screenshots: from its page, from a touch on the front camera, from the power button or from a widget. */
object Capture {
    @Volatile var running = false; @Volatile var began = 0L; @Volatile var kind = ""; @Volatile var file: File? = null
    fun needs(c: Context, k: String) = (if (k == "video") listOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO) else listOf(Manifest.permission.RECORD_AUDIO)).filter { c.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
    /** from a page of the app: asks for what is missing first */
    fun begin(a: Host, k: String) { val m = needs(a, k); if (m.isEmpty()) go(a, k) else a.askPerms(*(m + if (android.os.Build.VERSION.SDK_INT >= 33) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList()).toTypedArray()) { if (needs(a, k).isEmpty()) go(a, k) else a.toast(if (k == "video") "Allow the camera and the microphone first" else "Allow the microphone first") } }
    fun go(c: Context, k: String) { try { c.startForegroundService(Intent(c, CaptureService::class.java).putExtra("kind", k)) } catch (e: Exception) { android.util.Log.w("SyedGallery", "capture", e); Toast.makeText(c, "The phone did not let it start", Toast.LENGTH_SHORT).show() } }
    fun stop(c: Context) { try { c.startService(Intent(c, CaptureService::class.java).setAction("stop")) } catch (_: Exception) { } }
    /** from outside the app: through a page nobody sees, because Android gives the camera and the microphone only to an app that is in front */
    fun outside(c: Context, k: String) { try { c.startActivity(Intent(c, CaptureStart::class.java).putExtra("kind", k).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)) } catch (_: Exception) { } }
    private val FILMS = listOf("Capture", "SyedPlus-Recorder"); private val SOUNDS = listOf("Capture", "SYED-Recorder", "SyedPlus-Recordings", "Clean voice")
    /** also what the app SYED Recorder and SYED Noise Clean had saved */
    fun saved(): List<File> { fun of(t: String, l: List<String>): List<File> { return l.flatMap { File(Environment.getExternalStoragePublicDirectory(t), it).listFiles()?.filter { f -> f.isFile && f.length() > 0 && !f.name.startsWith(".") } ?: emptyList() } }; return (of(Environment.DIRECTORY_MOVIES, FILMS) + of(Environment.DIRECTORY_MUSIC, SOUNDS)).filter { it != file || !running }.sortedByDescending { it.lastModified() } }
    fun film(f: File) = f.extension.lowercase() in listOf("mp4", "mkv", "mov", "webm", "3gp")
    fun play(a: Host, f: File) { val u = if (film(f)) Safe.uriOf(a, f, true) else null; if (u != null) a.startActivity(Intent(a, ViewerActivity::class.java).setDataAndType(u, "video/mp4")) else listen(a, f) }
    /** a small player for one sound */
    private fun listen(a: Host, f: File) { val p = android.media.MediaPlayer(); try { p.setDataSource(f.path); p.prepare() } catch (_: Exception) { p.release(); a.toast("This file cannot be played"); return }; val s = Sheet(a, f.name, "${Media.clock(p.duration.toLong())}, ${Tools.size(f.length())}"); val bar = android.widget.SeekBar(a).apply { max = maxOf(1, p.duration); progressTintList = android.content.res.ColorStateList.valueOf(Ui.accent); thumbTintList = progressTintList }; val b = Ui.button(a, "Pause") { }; var on = true
        val tick = object : Runnable { override fun run() { if (!on) return; try { bar.progress = p.currentPosition; b.text = if (p.isPlaying) "Pause" else "Play" } catch (_: Exception) { }; mainHandler.postDelayed(this, 300) } }
        bar.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener { override fun onProgressChanged(x: android.widget.SeekBar, v: Int, u: Boolean) { if (u) try { p.seekTo(v) } catch (_: Exception) { } }; override fun onStartTrackingTouch(x: android.widget.SeekBar) {}; override fun onStopTrackingTouch(x: android.widget.SeekBar) {} }); b.setOnClickListener { try { if (p.isPlaying) p.pause() else p.start() } catch (_: Exception) { } }
        s.box.addView(bar, LinearLayout.LayoutParams(-1, Ui.dp(a, 44))); s.box.addView(b, LinearLayout.LayoutParams(-1, -2)); s.d.setOnDismissListener { on = false; try { p.release() } catch (_: Exception) { } }; s.show(); p.start(); tick.run() }
}

class CaptureService : Service() {
    private var cam: CameraDevice? = null; private var rec: MediaRecorder? = null; private var line: HandlerThread? = null
    override fun onBind(i: Intent?): IBinder? = null
    private fun note(k: String): Notification { val m = getSystemService(NotificationManager::class.java); m.createNotificationChannel(NotificationChannel("capture", "Recording", NotificationManager.IMPORTANCE_LOW)); return NotificationCompat.Builder(this, "capture").setSmallIcon(if (k == "video") android.R.drawable.presence_video_online else android.R.drawable.ic_btn_speak_now).setContentTitle(if (k == "video") "Recording a video" else "Recording a sound").setUsesChronometer(true).setOngoing(true)
        .addAction(0, "Stop", PendingIntent.getService(this, 45, Intent(this, CaptureService::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE)).build() }
    @SuppressLint("MissingPermission")
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int { Api.init(this); if (i == null || i.action == "stop") { end(); stopSelf(); return START_NOT_STICKY }; if (Capture.running) return START_NOT_STICKY; val k = i.getStringExtra("kind") ?: "audio"; val film = k == "video"
        try { startForeground(45, note(k), if (film) ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) } catch (e: Exception) { android.util.Log.w("SyedGallery", "capture", e); say("The phone did not let it start"); stopSelf(); return START_NOT_STICKY }
        val out = File(publicDir(if (film) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_MUSIC, "Capture"), "${if (film) "Video" else if (k == "voice") "Voice" else "Sound"} ${Tools.stamp()}.${if (film) "mp4" else "m4a"}"); Capture.file = out; val r = if (android.os.Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else @Suppress("DEPRECATION") MediaRecorder(); rec = r
        r.setOnErrorListener { _, _, _ -> end(); stopSelf() }
        if (!film) { try { r.setAudioSource(if (k == "voice") MediaRecorder.AudioSource.VOICE_COMMUNICATION else MediaRecorder.AudioSource.MIC); r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4); r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC); r.setAudioEncodingBitRate(160_000); r.setAudioSamplingRate(48_000); r.setOutputFile(out.path); r.prepare(); r.start(); on(k) } catch (e: Exception) { fail(e) }; return START_NOT_STICKY }
        val front = Api.sp.getBoolean("cap_front", false); val hd = Api.sp.getBoolean("cap_hd", true); val cm = getSystemService(CameraManager::class.java); val cid = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == if (front) CameraCharacteristics.LENS_FACING_FRONT else CameraCharacteristics.LENS_FACING_BACK }; if (cid == null) { fail(null); return START_NOT_STICKY }; val ch = cm.getCameraCharacteristics(cid)
        val t = HandlerThread("capture").apply { start() }; line = t; val h = Handler(t.looper)
        try { r.setAudioSource(MediaRecorder.AudioSource.CAMCORDER); r.setVideoSource(MediaRecorder.VideoSource.SURFACE); r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4); r.setOutputFile(out.path); r.setVideoEncoder(MediaRecorder.VideoEncoder.H264); r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC); if (hd) { r.setVideoSize(1920, 1080); r.setVideoEncodingBitRate(12_000_000) } else { r.setVideoSize(1280, 720); r.setVideoEncodingBitRate(5_000_000) }
            r.setVideoFrameRate(30); r.setAudioEncodingBitRate(160_000); r.setAudioSamplingRate(48_000); r.setOrientationHint(ch.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90); r.prepare()
            cm.openCamera(cid, object : CameraDevice.StateCallback() {
                override fun onOpened(d: CameraDevice) { cam = d; try { @Suppress("DEPRECATION") d.createCaptureSession(listOf(r.surface), object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(s: CameraCaptureSession) { try { s.setRepeatingRequest(d.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply { addTarget(r.surface); set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF); if (!front && Api.sp.getBoolean("cap_wide", true)) ch.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)?.let { z -> set(CaptureRequest.CONTROL_ZOOM_RATIO, z.lower) } }.build(), null, h); r.start(); on(k) } catch (e: Exception) { fail(e) } }
                    override fun onConfigureFailed(s: CameraCaptureSession) = fail(null) }, h) } catch (e: Exception) { fail(e) } }
                override fun onDisconnected(d: CameraDevice) { say("Another app took the camera"); end(); stopSelf() }
                override fun onError(d: CameraDevice, e: Int) { fail(null) } }, h) } catch (e: Exception) { fail(e) }
        return START_NOT_STICKY }
    private fun say(t: String) = ui { Toast.makeText(applicationContext, t, Toast.LENGTH_SHORT).show() }
    private fun on(k: String) { Capture.kind = k; Capture.began = System.currentTimeMillis(); Capture.running = true; CaptureWidget.draw(this) }
    private fun fail(e: Exception?) { if (e != null) android.util.Log.w("SyedGallery", "capture", e); say("The recording could not start"); val o = Capture.file; val was = Capture.running; end(); if (!was) o?.let { if (it.length() == 0L) it.delete() }; stopSelf() }
    @Synchronized private fun end() { val was = Capture.running; var ok = was; if (was) try { rec?.stop() } catch (_: Exception) { ok = false }; try { rec?.release() } catch (_: Exception) { }; rec = null; try { cam?.close() } catch (_: Exception) { }; cam = null; line?.quitSafely(); line = null; Capture.running = false
        if (was) { val f = Capture.file; if (f != null && ok) { android.media.MediaScannerConnection.scanFile(applicationContext, arrayOf(f.path), null, null); say("Saved") } else f?.let { if (it.length() < 2000) it.delete() }; CaptureWidget.draw(this) } }
    override fun onDestroy() { end(); super.onDestroy() }
}

/** a page with nothing on it: starts or stops the recording and is gone at once */
class CaptureStart : Activity() {
    override fun onCreate(b: Bundle?) { super.onCreate(b); Api.init(this); setShowWhenLocked(true); setTurnScreenOn(true); val k = intent.getStringExtra("kind") ?: Api.sp.getString("cap_kind", "video") ?: "video"
        if (Capture.running) Capture.stop(this) else if (Capture.needs(this, k).isNotEmpty()) { Toast.makeText(this, "Open Capture in Gallery once and allow the ${if (k == "video") "camera and microphone" else "microphone"}", Toast.LENGTH_LONG).show() } else window.decorView.post { Capture.go(this, k); Toast.makeText(this, if (k == "video") "Recording a video" else "Recording a sound", Toast.LENGTH_SHORT).show() }
        window.decorView.postDelayed({ finish(); @Suppress("DEPRECATION") overridePendingTransition(0, 0) }, 700) }
}

/** one touch starts, the next one stops */
class CaptureWidget : AppWidgetProvider() {
    companion object { fun draw(c: Context) { try { val m = AppWidgetManager.getInstance(c); val ids = m.getAppWidgetIds(ComponentName(c, CaptureWidget::class.java)); if (ids.isEmpty()) return; val v = RemoteViews(c.packageName, R.layout.capture_widget); v.setTextViewText(R.id.cap_btn, if (Capture.running) "■  Stop" else "●  Rec")
            v.setOnClickPendingIntent(R.id.cap_btn, PendingIntent.getActivity(c, 46, Intent(c, CaptureStart::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)); m.updateAppWidget(ids, v) } catch (_: Exception) { } }
        fun pin(c: Context) = try { val m = AppWidgetManager.getInstance(c); m.isRequestPinAppWidgetSupported && m.requestPinAppWidget(ComponentName(c, CaptureWidget::class.java), null, null) } catch (_: Exception) { false } }
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) { Api.init(c); draw(c) }
}

/** The helper the owner turns on once in Accessibility. It knows a touch on the front camera and quick presses of the power button. It reads nothing of what is on the screen. */
class CaptureTouch : AccessibilityService() {
    companion object { var me: CaptureTouch? = null
        fun on(c: Context) = (Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: "").split(":").any { it.startsWith(c.packageName + "/") }
        /** as he asked: one touch, two touches, holding */
        val TOUCH = listOf(Triple("tap", "One touch", "shot"), Triple("double", "Two touches", "audio"), Triple("long", "Holding", "video"))
        fun act(g: String) = Api.sp.getString("cap_$g", null) ?: TOUCH.first { it.first == g }.third }
    private var strip: View? = null; private val presses = ArrayList<Long>()
    private val screen = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { val n = Api.sp.getInt("cap_power", 0); if (n < 2) return; val now = System.currentTimeMillis(); presses.removeAll { now - it > 600L * (n - 1) }; presses += now; if (presses.size >= n) { presses.clear(); fire(Api.sp.getString("cap_power_act", "video") ?: "video") } } }
    override fun onServiceConnected() { super.onServiceConnected(); Api.init(this); me = this; registerReceiver(screen, IntentFilter().apply { addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON) }); lay() }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onConfigurationChanged(c: android.content.res.Configuration) { super.onConfigurationChanged(c); lay() }
    override fun onDestroy() { me = null; try { unregisterReceiver(screen) } catch (_: Exception) { }; lift(); super.onDestroy() }
    private fun lift() { strip?.let { try { getSystemService(WindowManager::class.java).removeView(it) } catch (_: Exception) { } }; strip = null }
    /** a clear strip around the hole of the front camera; pulling down on it still opens the notifications */
    @SuppressLint("ClickableViewAccessibility", "InternalInsetResource", "DiscouragedApi")
    fun lay() { lift(); if (!Api.sp.getBoolean("cap_touch", true) || TOUCH.all { act(it.first) == "off" }) return; val w = getSystemService(WindowManager::class.java); val m = w.currentWindowMetrics; if (m.bounds.width() > m.bounds.height()) return; val d = resources.displayMetrics.density; val hole = m.windowInsets.displayCutout?.boundingRectTop; val bar = resources.getIdentifier("status_bar_height", "dimen", "android").let { if (it > 0) resources.getDimensionPixelSize(it) else (30 * d).toInt() }
        val wide = maxOf((84 * d).toInt(), (hole?.width() ?: 0) + (44 * d).toInt()); val mid = if (hole == null || hole.isEmpty) m.bounds.width() / 2 else hole.centerX(); val v = View(this)
        val g = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() { override fun onDown(e: MotionEvent) = true; override fun onSingleTapConfirmed(e: MotionEvent): Boolean { fire(act("tap")); return true }; override fun onDoubleTap(e: MotionEvent): Boolean { fire(act("double")); return true }; override fun onLongPress(e: MotionEvent) { fire(act("long")) }
            override fun onFling(a: MotionEvent?, b: MotionEvent, x: Float, y: Float): Boolean { if (y > 300 && y > abs(x)) performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS); return true } }); v.setOnTouchListener { _, e -> g.onTouchEvent(e) }
        val p = WindowManager.LayoutParams(wide, bar, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.START; x = mid - wide / 2; y = 0; layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS }
        try { w.addView(v, p); strip = v } catch (e: Exception) { android.util.Log.w("SyedGallery", "strip", e) } }
    private fun fire(k: String) { strip?.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); when (k) { "shot" -> shot(); "audio", "video", "voice" -> if (Capture.running) Capture.stop(this) else Capture.outside(this, k) } }
    fun shot() { takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
        override fun onSuccess(r: ScreenshotResult) { bg { val ok = try { val b = r.hardwareBuffer; val p = Bitmap.wrapHardwareBuffer(b, r.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false); b.close(); val f = File(publicDir(Environment.DIRECTORY_PICTURES, "Screenshots"), "Screenshot_${Tools.stamp()}.png"); f.outputStream().use { p!!.compress(Bitmap.CompressFormat.PNG, 100, it) }; android.media.MediaScannerConnection.scanFile(applicationContext, arrayOf(f.path), null, null); true } catch (e: Throwable) { android.util.Log.w("SyedGallery", "shot", e); false }; ui { Toast.makeText(applicationContext, if (ok) "Screenshot saved" else "The screenshot could not be saved", Toast.LENGTH_SHORT).show() } } }
        override fun onFailure(e: Int) { Toast.makeText(applicationContext, if (e == ERROR_TAKE_SCREENSHOT_SECURE_WINDOW) "This page does not allow screenshots" else "Try again in a second", Toast.LENGTH_SHORT).show() } }) }
}

/** all black while it records; three touches leave */
class CaptureBlack : Activity() { private var n = 0; private var last = 0L
    override fun onCreate(b: Bundle?) { super.onCreate(b); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); window.attributes = window.attributes.apply { screenBrightness = 0.01f }; setContentView(View(this).apply { setBackgroundColor(0xFF000000.toInt()); setOnClickListener { val t = System.currentTimeMillis(); n = if (t - last < 600) n + 1 else 1; last = t; if (n >= 3) finish() } })
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply { hide(androidx.core.view.WindowInsetsCompat.Type.systemBars()); systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE } } }

class CapturePage(private val a: MainActivity) : Screen {
    override val title = "Capture"; override val tag = "capture"; private val box = vbox(a); override val view: View = scroll(a, box); private var on = false; private var was = false; private var clock: android.widget.TextView? = null
    private val tick: Runnable = object : Runnable { override fun run() { if (!on) return; if (Capture.running != was) draw() else clock?.text = Media.clock(System.currentTimeMillis() - Capture.began); mainHandler.postDelayed(this, 500) } }
    override fun start() { on = true; draw(); mainHandler.removeCallbacks(tick); mainHandler.postDelayed(tick, 500) }
    override fun stop() { on = false; mainHandler.removeCallbacks(tick) }
    private fun put(k: String, v: Any) { Api.sp.edit().apply { when (v) { is Boolean -> putBoolean(k, v); is Int -> putInt(k, v); else -> putString(k, v.toString()) } }.apply(); CaptureTouch.me?.lay(); draw() }
    private fun draw() { was = Capture.running; clock = null; box.removeAllViews()
        if (was) box.addView(Ui.card(a).apply { addView(Ui.label(a, if (Capture.kind == "video") "Recording a video" else "Recording a sound", 14f, Ui.bad, true)); addView(Ui.bigNum(a, Media.clock(System.currentTimeMillis() - Capture.began), 40f).also { clock = it }.apply { setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 14)) }); addView(tiles(a, tile(a, "check", "Stop and save", true) { Capture.stop(a) }, tile(a, "moon", "Black screen", false) { a.startActivity(Intent(a, CaptureBlack::class.java)) })) })
        else box.addView(Ui.card(a).apply { addView(Ui.title(a, "Start now")); addView(tiles(a, tile(a, "video", "Video", true) { Capture.begin(a, "video") }, tile(a, "audio", "Audio", false) { Capture.begin(a, "audio") }, tile(a, "phone", "Screenshot", false) { if (CaptureTouch.me == null) helper() else { a.moveTaskToBack(true); mainHandler.postDelayed({ CaptureTouch.me?.shot() }, 900) } })); addView(Ui.label(a, "It goes on with the screen off. Android always shows its small green dot while it records.", 12.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f) }) })
        val help = CaptureTouch.on(a); box.addView(Ui.card(a).apply { addView(Ui.title(a, "Touch the front camera")); if (!help) { addView(Ui.label(a, "Turn the helper on once: Installed apps, Gallery Capture, On. It only feels touches on the camera hole and presses of the power button.", 13.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, 0, 0, Ui.dp(a, 12)) }); addView(Ui.button(a, "Turn it on") { helper() }.apply { layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(a, 8) } }) }
            for ((g, name, _) in CaptureTouch.TOUCH) choose(this, name, WHAT, CaptureTouch.act(g)) { put("cap_$g", it) }; addView(Ui.label(a, "The same again stops the recording.", 12.5f, Ui.muted).apply { setPadding(0, Ui.dp(a, 6), 0, 0) }) })
        val n = Api.sp.getInt("cap_power", 0); box.addView(Ui.card(a).apply { addView(Ui.title(a, "Power button")); choose(this, "Quick presses", listOf("0" to "Off", "2" to "2 times", "3" to "3 times"), n.toString()) { put("cap_power", it.toInt()) }; if (n > 0) choose(this, "Then", WHAT.drop(1), Api.sp.getString("cap_power_act", "video")!!) { put("cap_power_act", it) }
            addView(Ui.label(a, if (n == 2) "Two presses open the phone's own camera first. Turn that off in Settings, Advanced features, Side button, or choose 3 times." else "Needs the helper above. The screen goes off and on while you press.", 12.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, Ui.dp(a, 6), 0, 0) }) })
        box.addView(Ui.card(a).apply { addView(Ui.title(a, "How videos are made")); val f = Api.sp.getBoolean("cap_front", false); choose(this, "Camera", listOf("0" to "Back", "1" to "Front"), if (f) "1" else "0") { put("cap_front", it == "1") }; choose(this, "Size", listOf("1" to "1080p", "0" to "720p, smaller"), if (Api.sp.getBoolean("cap_hd", true)) "1" else "0") { put("cap_hd", it == "1") }; if (!f) addView(optRow(a, "See as much as possible", "The widest lens", SwitchView(a, Api.sp.getBoolean("cap_wide", true)) { put("cap_wide", it) }))
            addView(linkRow(a, "apps", "Button for the home screen", "One touch starts, the next one stops") { if (!CaptureWidget.pin(a)) a.toast("Hold the home screen, open Widgets and choose Gallery") }) })
        val list = Ui.card(a); box.addView(list); bg { val l = Capture.saved(); ui { if (l.isEmpty()) { box.removeView(list); return@ui }; list.addView(Ui.title(a, "Recordings")); val d = java.text.SimpleDateFormat("d MMM, h:mm a", java.util.Locale.ENGLISH); for (x in l.take(60)) list.addView(linkRow(a, if (Capture.film(x)) "video" else "audio", x.nameWithoutExtension, d.format(java.util.Date(x.lastModified())) + "  ·  " + Tools.size(x.length())) { more(x) }) } } }
    private val WHAT = listOf("off" to "Nothing", "shot" to "Screenshot", "audio" to "Audio", "video" to "Video")
    private fun choose(p: LinearLayout, name: String, l: List<Pair<String, String>>, now: String, f: (String) -> Unit) { p.addView(Ui.label(a, name, 14f, Ui.text).apply { setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 6)) }); p.addView(flow(a).apply { for ((k, s) in l) addView(Ui.chip(a, s, k == now) { f(k) }) }) }
    private fun helper() { a.toast("Installed apps, Gallery Capture, On"); try { a.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } catch (_: Exception) { } }
    private fun more(f: File) = Sheet(a, f.nameWithoutExtension, Tools.size(f.length())).apply { row("play", "Play") { Capture.play(a, f) }; row("send", "Share") { Docs.share(a, f) }; if (!Capture.film(f)) row("noiseclean", "Cut and edit") { val s = Song.all(a).firstOrNull { it.path == f.path }; if (s == null) a.toast("Try again in a moment") else a.startActivity(Intent(a, ToolActivity::class.java).putExtra("tool", Tools.AUDIO).putParcelableArrayListExtra("uris", arrayListOf<android.net.Uri>(s.uri))) }
        row("trash", "Delete", "", Ui.bad) { askDelete(a, "Delete this recording for good?", f.name, "Delete for good") { bg { val k = Safe.eraseFiles(a.applicationContext, listOf(f)); ui { a.toast(if (k == 1) "Deleted" else "It could not be deleted"); if (on) draw() } } } } }.show()
}
