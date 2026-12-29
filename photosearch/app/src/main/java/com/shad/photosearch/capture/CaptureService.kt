package com.shad.photosearch

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.MediaRecorder
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.shad.syed.core.*
import java.io.File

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

/** all black while it records; three touches leave */
class CaptureBlack : Activity() { private var n = 0; private var last = 0L
    override fun onCreate(b: Bundle?) { super.onCreate(b); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); window.attributes = window.attributes.apply { screenBrightness = 0.01f }; setContentView(View(this).apply { setBackgroundColor(0xFF000000.toInt()); setOnClickListener { val t = System.currentTimeMillis(); n = if (t - last < 600) n + 1 else 1; last = t; if (n >= 3) finish() } })
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply { hide(androidx.core.view.WindowInsetsCompat.Type.systemBars()); systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE } } }
