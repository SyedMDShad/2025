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
    /** a touch asked for the end: the finger is told once the recording is closed */
    @Volatile var told = false
    /** minutes a recording may last, 0 = no limit */
    val most get() = Api.sp.getInt("cap_len", 0).coerceIn(0, 24 * 60)
    fun span(m: Int) = if (m <= 0) "No limit" else listOf(if (m >= 60) "${m / 60} h" else "", if (m % 60 > 0) "${m % 60} min" else "").filter { it.isNotEmpty() }.joinToString(" ")
    fun needs(c: Context, k: String) = (if (k == "video") listOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO) else listOf(Manifest.permission.RECORD_AUDIO)).filter { c.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
    /** True once: the owner was not yet led to the phone's switch for the recording notice, and it is on. */
    fun first(c: Context): Boolean { if (CaptureService.quiet(c) || Api.sp.getBoolean("cap_led", false)) return false; Api.sp.edit().putBoolean("cap_led", true).apply(); return true }
    /** from a page of the app: asks for what is missing first */
    fun begin(a: Host, k: String) { val m = needs(a, k); if (m.isEmpty()) { if (first(a)) Sheet(a, "No notice while recording", "Android shows a line and an icon while an app records, and only you can turn that off. It opens on the right page: switch it off there, once.").apply { row("settings", "Open the phone's page") { CaptureService.notice(a) }; row(if (k == "video") "video" else "audio", "Record now, with the notice") { go(a, k) } }.show() else go(a, k) } else a.askPerms(*m.toTypedArray()) { if (needs(a, k).isEmpty()) go(a, k) else a.toast(if (k == "video") "Allow the camera and the microphone first" else "Allow the microphone first") } }
    fun go(c: Context, k: String) { try { c.startForegroundService(Intent(c, CaptureService::class.java).putExtra("kind", k)) } catch (e: Exception) { android.util.Log.w("SyedGallery", "capture", e); Toast.makeText(c, "The phone did not let it start", Toast.LENGTH_SHORT).show() } }
    fun stop(c: Context) { try { c.startService(Intent(c, CaptureService::class.java).setAction("stop")) } catch (_: Exception) { } }
    /** from outside the app: through a page nobody sees, because Android gives the camera and the microphone only to an app that is in front */
    fun outside(c: Context, k: String) { try { c.startActivity(Intent(c, CaptureStart::class.java).putExtra("kind", k).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)) } catch (_: Exception) { } }
    private val FILMS = listOf("Capture", "SyedPlus-Recorder"); private val SOUNDS = listOf("Capture", "SYED-Recorder", "SyedPlus-Recordings", "Clean voice")
    /** where new ones go: films with the films, sounds with the phone's own voice recordings and not among the songs */
    fun place(film: Boolean) = publicDir(if (film) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_RECORDINGS, "Capture")
    /** also what the app SYED Recorder and SYED Noise Clean had saved */
    fun saved(): List<File> { fun of(t: String, l: List<String>): List<File> { return l.flatMap { File(Environment.getExternalStoragePublicDirectory(t), it).listFiles()?.filter { f -> f.isFile && f.length() > 0 && !f.name.startsWith(".") } ?: emptyList() } }; return (of(Environment.DIRECTORY_MOVIES, FILMS) + of(Environment.DIRECTORY_MUSIC, SOUNDS) + of(Environment.DIRECTORY_RECORDINGS, listOf("Capture"))).filter { it != file || !running }.sortedByDescending { it.lastModified() } }
    fun film(f: File) = f.extension.lowercase() in listOf("mp4", "mkv", "mov", "webm", "3gp")
    fun play(a: Host, f: File) { val u = if (film(f)) Safe.uriOf(a, f, true) else null; if (u != null) a.startActivity(Intent(a, ViewerActivity::class.java).setDataAndType(u, "video/mp4")) else listen(a, f) }
    /** a small player for one sound */
    private fun listen(a: Host, f: File) { val p = android.media.MediaPlayer(); try { p.setDataSource(f.path); p.prepare() } catch (_: Exception) { p.release(); a.toast("This file cannot be played"); return }; val s = Sheet(a, f.name, "${Media.clock(p.duration.toLong())}, ${Tools.size(f.length())}"); val bar = android.widget.SeekBar(a).apply { max = maxOf(1, p.duration); progressTintList = android.content.res.ColorStateList.valueOf(Ui.accent); thumbTintList = progressTintList; Soft.seek(this) }; val b = Ui.button(a, "Pause") { }; var on = true
        val tick = object : Runnable { override fun run() { if (!on) return; try { bar.progress = p.currentPosition; b.text = if (p.isPlaying) "Pause" else "Play" } catch (_: Exception) { }; mainHandler.postDelayed(this, 300) } }
        bar.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener { override fun onProgressChanged(x: android.widget.SeekBar, v: Int, u: Boolean) { if (u) try { p.seekTo(v) } catch (_: Exception) { } }; override fun onStartTrackingTouch(x: android.widget.SeekBar) {}; override fun onStopTrackingTouch(x: android.widget.SeekBar) {} }); b.setOnClickListener { try { if (p.isPlaying) p.pause() else p.start() } catch (_: Exception) { } }
        s.box.addView(bar, LinearLayout.LayoutParams(-1, Ui.dp(a, 44))); s.box.addView(b, LinearLayout.LayoutParams(-1, -2)); s.d.setOnDismissListener { on = false; try { p.release() } catch (_: Exception) { } }; s.show(); p.start(); tick.run() }
}

class CaptureService : Service() {
    companion object { fun channel() = NotificationChannel("capture", "Capture", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false); description = "One silent line while Gallery records" }
        /** the phone's own page where the owner turns the line off; in a window of its own, or the next touch on a button would only bring this page back */
        fun notice(c: Context) { try { c.getSystemService(NotificationManager::class.java).createNotificationChannel(channel()); c.startActivity(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName).putExtra(Settings.EXTRA_CHANNEL_ID, "capture").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) { try { c.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) { } } }
        fun quiet(c: Context): Boolean { val m = c.getSystemService(NotificationManager::class.java); return !m.areNotificationsEnabled() || m.getNotificationChannel("capture")?.importance == NotificationManager.IMPORTANCE_NONE } }
    private var awake: android.os.PowerManager.WakeLock? = null
    /** looks once a minute whether the phone still has room and power, so that a long recording is saved in time */
    private val watch = object : Runnable { override fun run() { if (!Capture.running) return; val f = Capture.file; val b = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)); val left = b?.getIntExtra("level", 100) ?: 100; val plugged = (b?.getIntExtra("plugged", 0) ?: 0) != 0
        if (f != null && (f.parentFile?.usableSpace ?: Long.MAX_VALUE) < 400_000_000L) { say("The phone is almost full, so the recording was saved"); end(); stopSelf() } else if (left <= 2 && !plugged) { say("The battery is almost empty, so the recording was saved"); end(); stopSelf() } else mainHandler.postDelayed(this, 60_000) } }
    /** how long at most, as the owner chose; without it as long as the phone has room, also past 4 GB */
    private fun limits(r: MediaRecorder) { val m = Capture.most; try { if (m > 0) r.setMaxDuration(m * 60_000) } catch (_: Exception) { }; try { r.setMaxFileSize(1L shl 40) } catch (_: Exception) { }
        r.setOnInfoListener { _, what, _ -> if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED || what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED) { end(); stopSelf() } } }
    private var cam: CameraDevice? = null; private var rec: MediaRecorder? = null; private var line: HandlerThread? = null
    override fun onBind(i: Intent?): IBinder? = null
    private fun note(k: String): Notification { val m = getSystemService(NotificationManager::class.java); m.createNotificationChannel(channel()); return NotificationCompat.Builder(this, "capture").setSmallIcon(if (k == "video") android.R.drawable.presence_video_online else android.R.drawable.ic_btn_speak_now).setContentTitle("Gallery").setWhen(System.currentTimeMillis()).setShowWhen(true).setUsesChronometer(true).setOngoing(true).setSilent(true).setVisibility(NotificationCompat.VISIBILITY_SECRET)
        .addAction(0, "Stop", PendingIntent.getService(this, 45, Intent(this, CaptureService::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE)).build() }
    @SuppressLint("MissingPermission")
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int { Api.init(this); if (i == null || i.action == "stop") { end(); stopSelf(); return START_NOT_STICKY }; if (Capture.running || rec != null) return START_NOT_STICKY; val k = i.getStringExtra("kind") ?: "audio"; val film = k == "video"
        try { startForeground(45, note(k), if (film) ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) } catch (e: Exception) { android.util.Log.w("SyedGallery", "capture", e); say("The phone did not let it start"); stopSelf(); return START_NOT_STICKY }
        val out = File(Capture.place(film), "${if (film) "Video" else if (k == "voice") "Voice" else "Sound"} ${Tools.stamp()}.${if (film) "mp4" else "m4a"}"); Capture.file = out; val r = if (android.os.Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else @Suppress("DEPRECATION") MediaRecorder(); rec = r
        r.setOnErrorListener { _, _, _ -> end(); stopSelf() }
        if (!film) { try { r.setAudioSource(if (k == "voice") MediaRecorder.AudioSource.VOICE_COMMUNICATION else MediaRecorder.AudioSource.MIC); r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4); limits(r); r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC); r.setAudioEncodingBitRate(160_000); r.setAudioSamplingRate(48_000); r.setOutputFile(out.path); r.prepare(); r.start(); on(k) } catch (e: Exception) { fail(e) }; return START_NOT_STICKY }
        val front = Api.sp.getBoolean("cap_front", false); val hd = Api.sp.getBoolean("cap_hd", true); val cm = getSystemService(CameraManager::class.java); val lens = Wide.pick(cm, front); val cid = lens?.first; if (cid == null) { fail(null); return START_NOT_STICKY }; val ch = cm.getCameraCharacteristics(cid)
        val t = HandlerThread("capture").apply { start() }; line = t; val h = Handler(t.looper)
        try { r.setAudioSource(MediaRecorder.AudioSource.CAMCORDER); r.setVideoSource(MediaRecorder.VideoSource.SURFACE); r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4); limits(r); r.setOutputFile(out.path); r.setVideoEncoder(MediaRecorder.VideoEncoder.H264); r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC); if (hd) { r.setVideoSize(1920, 1080); r.setVideoEncodingBitRate(12_000_000) } else { r.setVideoSize(1280, 720); r.setVideoEncodingBitRate(5_000_000) }
            r.setVideoFrameRate(30); r.setAudioEncodingBitRate(160_000); r.setAudioSamplingRate(48_000); r.setOrientationHint(ch.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90); r.prepare()
            cm.openCamera(cid, object : CameraDevice.StateCallback() {
                override fun onOpened(d: CameraDevice) { cam = d; try { @Suppress("DEPRECATION") d.createCaptureSession(listOf(r.surface), object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(s: CameraCaptureSession) { try { s.setRepeatingRequest(d.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply { addTarget(r.surface); set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF); lens?.second?.let { z -> set(CaptureRequest.CONTROL_ZOOM_RATIO, z) } }.build(), null, h); r.start(); on(k) } catch (e: Exception) { fail(e) } }
                    override fun onConfigureFailed(s: CameraCaptureSession) = fail(null) }, h) } catch (e: Exception) { fail(e) } }
                override fun onDisconnected(d: CameraDevice) { say("Another app took the camera"); end(); stopSelf() }
                override fun onError(d: CameraDevice, e: Int) { fail(null) } }, h) } catch (e: Exception) { fail(e) }
        return START_NOT_STICKY }
    private fun say(t: String) = ui { Toast.makeText(applicationContext, t, Toast.LENGTH_SHORT).show() }
    private fun on(k: String) { Capture.kind = k; Capture.began = System.currentTimeMillis(); Capture.running = true; CaptureWidget.draw(this); try { awake = getSystemService(android.os.PowerManager::class.java).newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "gallery:capture").apply { setReferenceCounted(false); acquire(48 * 3600_000L) } } catch (_: Exception) { }; mainHandler.postDelayed(watch, 60_000) }
    private fun fail(e: Exception?) { if (e != null) android.util.Log.w("SyedGallery", "capture", e); say("The recording could not start"); val o = Capture.file; val was = Capture.running; end(); if (!was) o?.let { if (it.length() == 0L) it.delete() }; stopSelf() }
    @Synchronized private fun end() { val was = Capture.running; var ok = was; if (was) try { rec?.stop() } catch (_: Exception) { ok = false }; try { rec?.release() } catch (_: Exception) { }; rec = null; try { cam?.close() } catch (_: Exception) { }; cam = null; line?.quitSafely(); line = null; Capture.running = false; mainHandler.removeCallbacks(watch); try { awake?.release() } catch (_: Exception) { }; awake = null; if (Capture.told) { Capture.told = false; if (was) Buzz.now(this) }
        if (was) { val f = Capture.file; if (f != null && ok) { android.media.MediaScannerConnection.scanFile(applicationContext, arrayOf(f.path), null, null); say("Saved") } else f?.let { if (it.length() < 2000) it.delete() }; CaptureWidget.draw(this) } }
    override fun onDestroy() { end(); super.onDestroy() }
}

/** a page with nothing on it: starts or stops the recording and is gone at once */
class CaptureStart : Activity() {
    override fun onCreate(b: Bundle?) { super.onCreate(b); Api.init(this); setShowWhenLocked(true); setTurnScreenOn(true); val k = intent.getStringExtra("kind") ?: Api.sp.getString("cap_kind", "video") ?: "video"
        if (k == "shot") { val h = CaptureTouch.me; if (h == null) Toast.makeText(this, "Open Capture in Gallery once and turn the helper on", Toast.LENGTH_LONG).show() else { Toast.makeText(this, "Screenshot in 3 seconds", Toast.LENGTH_SHORT).show(); mainHandler.postDelayed({ CaptureTouch.me?.shot() }, 3300) } }
        else if (Capture.running) Capture.stop(this) else if (Capture.needs(this, k).isNotEmpty()) { Toast.makeText(this, "Open Capture in Gallery once and allow the ${if (k == "video") "camera and microphone" else "microphone"}", Toast.LENGTH_LONG).show() } else window.decorView.post { if (Capture.first(this)) { CaptureService.notice(this); Toast.makeText(this, "Switch it off here, once. Then no notice and no icon show while it records", Toast.LENGTH_LONG).show() } else Capture.go(this, k) }
        window.decorView.postDelayed({ finish(); @Suppress("DEPRECATION") overridePendingTransition(0, 0) }, 700) }
}

/** the buttons on the home screen: one touch starts, the next one stops */
open class CaptureWidget : AppWidgetProvider() {
    companion object { private val ALL = listOf(Triple(CaptureWidget::class.java, "video", "●  Video"), Triple(SoundWidget::class.java, "audio", "●  Audio"), Triple(ShotWidget::class.java, "shot", "Screenshot"))
        fun draw(c: Context) { for ((i, x) in ALL.withIndex()) try { val (cls, k, word) = x; val m = AppWidgetManager.getInstance(c); val ids = m.getAppWidgetIds(ComponentName(c, cls)); if (ids.isEmpty()) continue; val runs = Capture.running && k != "shot" && (Capture.kind == "video") == (k == "video"); val v = RemoteViews(c.packageName, R.layout.capture_widget); v.setTextViewText(R.id.cap_btn, if (runs) "■  Stop" else word)
            v.setOnClickPendingIntent(R.id.cap_btn, PendingIntent.getActivity(c, 46 + i * 100, Intent(c, CaptureStart::class.java).putExtra("kind", k).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)); m.updateAppWidget(ids, v) } catch (_: Exception) { } }
        fun pin(c: Context, cls: Class<*>) = try { val m = AppWidgetManager.getInstance(c); m.isRequestPinAppWidgetSupported && m.requestPinAppWidget(ComponentName(c, cls), null, null) } catch (_: Exception) { false } }
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) { Api.init(c); draw(c) }
}
class SoundWidget : CaptureWidget()
class ShotWidget : CaptureWidget()

/** all black while it records; three touches leave */
class CaptureBlack : Activity() { private var n = 0; private var last = 0L
    override fun onCreate(b: Bundle?) { super.onCreate(b); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); window.attributes = window.attributes.apply { screenBrightness = 0.01f }; setContentView(View(this).apply { setBackgroundColor(0xFF000000.toInt()); setOnClickListener { val t = System.currentTimeMillis(); n = if (t - last < 600) n + 1 else 1; last = t; if (n >= 3) finish() } })
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply { hide(androidx.core.view.WindowInsetsCompat.Type.systemBars()); systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE } } }

class CapturePage(private val a: MainActivity) : Screen {
    override val title = "Capture"; override val tag = "capture"; private val box = vbox(a); override val view: View = scroll(a, box); private var on = false; private var was = false; private var many = false; private var clock: android.widget.TextView? = null
    private val tick: Runnable = object : Runnable { override fun run() { if (!on) return; if (Capture.running != was) draw() else clock?.text = Media.clock(System.currentTimeMillis() - Capture.began); PageClock.next(this, 500) } }
    override fun start() { on = true; draw(); PageClock.stop(tick); PageClock.next(tick, 500) }
    override fun stop() { on = false; PageClock.stop(tick) }
    private fun put(k: String, v: Any) { Api.sp.edit().apply { when (v) { is Boolean -> putBoolean(k, v); is Int -> putInt(k, v); else -> putString(k, v.toString()) } }.apply(); CaptureTouch.me?.lay(); draw() }
    /** the way to stop stands at the top, so the page goes there when a recording begins */
    private fun draw() { if (Capture.running && !was) view.post { (view as android.widget.ScrollView).scrollTo(0, 0) }; was = Capture.running; clock = null; box.removeAllViews()
        if (was) box.addView(Ui.card(a).apply { addView(Ui.label(a, if (Capture.kind == "video") "Recording a video" else "Recording a sound", 14f, Ui.bad, true)); addView(Ui.bigNum(a, Media.clock(System.currentTimeMillis() - Capture.began), 40f).also { clock = it }.apply { setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 14)) }); addView(tiles(a, tile(a, "check", "Stop and save", true) { Capture.stop(a) }, tile(a, "moon", "Black screen", false) { a.startActivity(Intent(a, CaptureBlack::class.java)) })) })
        val help = CaptureTouch.on(a); box.addView(Ui.card(a).apply { addView(Ui.title(a, "Touch the front camera")); if (help && CaptureTouch.me == null) { addView(Ui.label(a, "The helper is on, but the phone put it to sleep. Switch it off and on once.", 13.5f, Ui.bad).apply { setLineSpacing(0f, 1.15f); setPadding(0, 0, 0, Ui.dp(a, 12)) }); addView(Ui.button(a, "Open the switch") { helper() }.apply { layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(a, 8) } }) }; if (!help) { addView(Ui.label(a, "Turn the helper on once: Installed apps, Gallery Capture, On. It only feels touches on the camera hole and presses of the power button.", 13.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, 0, 0, Ui.dp(a, 12)) }); addView(Ui.button(a, "Turn it on") { helper() }.apply { layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(a, 8) } }) }
            for ((g, name, _) in CaptureTouch.TOUCH) choose(this, name, WHAT, CaptureTouch.act(g)) { put("cap_$g", it) }; addView(Ui.label(a, "The same again stops the recording.", 12.5f, Ui.muted).apply { setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 6)) })
            addView(linkRow(a, "hand", "Where to touch", if (Spot.button) "A floating button: icon, size, place" else "Size and place of the touch area") { a.open("Where to touch", SpotPage(a)) }) })
        val after = Api.sp.getString("shot_after", "tools")!!; box.addView(Ui.card(a).apply { addView(Ui.title(a, "Screenshots")); choose(this, "After a screenshot", listOf("tools" to "Small tools in the corner", "save" to "Save, show nothing"), after) { put("shot_after", it) }; addView(Ui.label(a, if (after == "tools") "The picture stands small at the lower left, beside it edit, long screenshot over more pages, share and delete. Without a touch they go away and the screenshot stays." else "It is saved at once and nothing covers the screen.", 12.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, Ui.dp(a, 8), 0, 0) }) })
        val len = Capture.most; val own = len !in LENGTHS; box.addView(Ui.card(a).apply { addView(Ui.title(a, "How long it records")); addView(flow(a).apply { for (m in LENGTHS) addView(Ui.chip(a, Capture.span(m), m == len) { put("cap_len", m) }); addView(Ui.chip(a, if (own) Capture.span(len) else "Other", own) { length() }) }); addView(Ui.label(a, if (len == 0) "It goes on until you stop it. It is saved by itself before the phone is full or the battery is empty." else "It stops and is saved by itself after ${Capture.span(len)}.", 12.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, Ui.dp(a, 8), 0, 0) }) })
        val quiet = CaptureService.quiet(a); box.addView(Ui.card(a).apply { addView(Ui.title(a, "Notice while recording")); addView(Ui.label(a, if (quiet) "The line in the notifications is off. The green dot at the top stays, Android draws it itself." else "Android shows one line in the notifications while an app records, and only you can turn it off: open the phone's page and switch \"Capture\" off, once. The green dot at the top stays.", 13f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, 0, 0, Ui.dp(a, 12)) }); addView(Ui.button(a, if (quiet) "Turn it on again" else "Open the phone's page", !quiet) { CaptureService.notice(a) }.apply { layoutParams = LinearLayout.LayoutParams(-1, -2) }) })
        val n = Api.sp.getInt("cap_power", 0); box.addView(Ui.card(a).apply { addView(Ui.title(a, "Power button")); choose(this, "Quick presses", listOf("0" to "Off", "2" to "2 times", "3" to "3 times"), n.toString()) { put("cap_power", it.toInt()) }; if (n > 0) choose(this, "Then", WHAT.drop(1), Api.sp.getString("cap_power_act", "video")!!) { put("cap_power_act", it) }
            addView(Ui.label(a, if (n == 2) "Two presses open the phone's own camera first. Turn that off in Settings, Advanced features, Side button, or choose 3 times." else "Needs the helper above. The screen goes off and on while you press.", 12.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, Ui.dp(a, 6), 0, 0) }) })
        box.addView(Ui.card(a).apply { addView(Ui.title(a, "How videos are made")); val f = Api.sp.getBoolean("cap_front", false); choose(this, "Camera", listOf("0" to "Back", "1" to "Front"), if (f) "1" else "0") { put("cap_front", it == "1") }; choose(this, "Size", listOf("1" to "1080p", "0" to "720p, smaller"), if (Api.sp.getBoolean("cap_hd", true)) "1" else "0") { put("cap_hd", it == "1") }; if (!f) { val low = Wide.lowest(a); if (low != null) choose(this, "Zoom", listOf("1" to "${low}x, wide", "0" to "1x"), if (Wide.on) "1" else "0") { put("cap_wide", it == "1") } else addView(Ui.label(a, "This phone has no wide lens for apps, so videos are made at 1x.", 12.5f, Ui.muted).apply { setPadding(0, Ui.dp(a, 10), 0, 0) }) }
        })
        box.addView(Ui.card(a).apply { addView(Ui.title(a, "Buttons for the home screen")); fun one(icon: String, name: String, cls: Class<*>) = tile(a, icon, name, false) { if (!CaptureWidget.pin(a, cls)) a.toast("Hold the home screen, open Widgets and choose Gallery") }
            addView(tiles(a, one("video", "Video", CaptureWidget::class.java), one("audio", "Audio", SoundWidget::class.java), one("phone", "Screenshot", ShotWidget::class.java))); addView(Ui.label(a, "Each one is a button of its own. Video and Audio start with one touch and stop with the next. Screenshot waits 3 seconds, so you can open what it should show.", 12.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f) }) })
        val list = Ui.card(a); box.addView(list); bg { val l = Past.left(a.applicationContext, "capture", Capture.saved()); ui { if (l.isEmpty()) { box.removeView(list); return@ui }; list.addView(clearHead(a, "Recordings", "These lines go away. The recordings stay in their folders.") { bg { Past.clear(a.applicationContext, "capture", Capture.saved()); ui { if (on) draw() } } }); val d = java.text.SimpleDateFormat("d MMM, h:mm a", java.util.Locale.ENGLISH); for (x in l.take(if (many) 200 else 6)) list.addView(linkRow(a, if (Capture.film(x)) "video" else "audio", x.nameWithoutExtension, d.format(java.util.Date(x.lastModified())) + "  ·  " + Tools.size(x.length())) { more(x) }); if (l.size > 6 && !many) list.addView(flow(a).apply { setPadding(0, Ui.dp(a, 8), 0, 0); addView(Ui.chip(a, "Show all ${l.size}", false) { many = true; draw() }) }); list.addView(Ui.label(a, "Videos are in Movies, Capture. Sounds are in Recordings, Capture. Screenshots are in Pictures, Screenshots.", 12.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, Ui.dp(a, 10), 0, 0) }) } }
        if (!was) box.addView(Ui.card(a).apply { addView(Ui.title(a, "Start now")); addView(tiles(a, tile(a, "video", "Video", true) { Capture.begin(a, "video") }, tile(a, "audio", "Audio", false) { Capture.begin(a, "audio") }, tile(a, "phone", "Screenshot", false) { if (CaptureTouch.me == null) helper() else { a.moveTaskToBack(true); mainHandler.postDelayed({ CaptureTouch.me?.shot() }, 900) } })); addView(Ui.label(a, "It goes on with the screen off. Android always shows its small green dot while it records.", 12.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f) }) }) }
    private val LENGTHS = listOf(0, 5, 15, 30, 60, 120, 300)
    private fun length() { val s = Sheet(a, "How long at most", "From 1 minute to 24 hours."); val m = Capture.most; val h = field(a, "Hours", if (m >= 60) "${m / 60}" else "", true); val x = field(a, "Minutes", if (m % 60 > 0) "${m % 60}" else "", true); s.box.addView(h); s.box.addView(x); s.buttons("Save") { val t = (h.text.toString().toIntOrNull() ?: 0).coerceIn(0, 24) * 60 + (x.text.toString().toIntOrNull() ?: 0).coerceIn(0, 1440); if (t <= 0) { a.toast("Write a time"); false } else { put("cap_len", t.coerceAtMost(1440)); true } }; s.show() }
    private val WHAT = listOf("off" to "Nothing", "shot" to "Screenshot", "audio" to "Audio", "video" to "Video")
    private fun choose(p: LinearLayout, name: String, l: List<Pair<String, String>>, now: String, f: (String) -> Unit) { p.addView(Ui.label(a, name, 14f, Ui.text).apply { setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 6)) }); p.addView(flow(a).apply { for ((k, s) in l) addView(Ui.chip(a, s, k == now) { f(k) }) }) }
    private fun helper() { a.toast("Installed apps, Gallery Capture, On"); try { a.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } catch (_: Exception) { } }
    private fun more(f: File) = Sheet(a, f.nameWithoutExtension, Tools.size(f.length())).apply { row("play", "Play") { Capture.play(a, f) }; row("send", "Share") { Docs.share(a, f) }; row("upload", "Upload to Drive", "Into a folder you choose") { Drive.send(a, listOf(Drive.of(a, f))) }; if (!Capture.film(f)) row("noiseclean", "Cut and edit") { val s = Song.all(a).firstOrNull { it.path == f.path }; if (s == null) a.toast("Try again in a moment") else a.startActivity(Intent(a, ToolActivity::class.java).putExtra("tool", Tools.AUDIO).putParcelableArrayListExtra("uris", arrayListOf<android.net.Uri>(s.uri))) }
        row("trash", "Delete", "", Ui.bad) { askDelete(a, "Delete this recording for good?", f.name, "Delete for good") { bg { val k = Safe.eraseFiles(a.applicationContext, listOf(f)); ui { a.toast(if (k == 1) "Deleted" else "It could not be deleted"); if (on) draw() } } } } }.show()
}

/** The widest picture for videos: the zoom goes down to 0.5x or 0.6x where the phone allows it, else the back lens that sees the most; 1x when the owner wants that. */
object Wide {
    val on get() = Api.sp.getBoolean("cap_wide", true)
    private fun range(cm: CameraManager, id: String) = cm.getCameraCharacteristics(id).get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)
    private fun short(cm: CameraManager, id: String): Float { val c = cm.getCameraCharacteristics(id); val f = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.minOrNull() ?: return 99f; val w = c.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)?.width ?: return 99f; return f / w }
    private fun backs(cm: CameraManager) = cm.cameraIdList.filter { cm.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK }
    /** the camera to open and the zoom to give it */
    fun pick(cm: CameraManager, front: Boolean): Pair<String, Float?>? {
        if (front) return cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT }?.let { it to null }
        val l = backs(cm); val main = l.firstOrNull() ?: return null; if (!on) return main to null
        val low = range(cm, main)?.lower; if (low != null && low < 0.95f) return main to low
        val other = l.drop(1).minByOrNull { short(cm, it) }?.takeIf { short(cm, it) < short(cm, main) * 0.8f && (cm.getCameraCharacteristics(it).get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)?.getOutputSizes(android.media.MediaRecorder::class.java)?.any { s -> s.width == 1920 && s.height == 1080 } == true) }
        return (other ?: main) to null }
    /** "0.6" for the button; null when there is nothing wider than 1x */
    fun lowest(c: Context): String? = try { val cm = c.getSystemService(CameraManager::class.java); val main = backs(cm).first(); val low = range(cm, main)?.lower ?: 1f
        val z = if (low < 0.95f) low else backs(cm).drop(1).minOfOrNull { short(cm, it) }?.let { it / short(cm, main) }?.takeIf { it < 0.8f }; z?.let { "%.1f".format(java.util.Locale.ENGLISH, it) } } catch (_: Exception) { null }
}
