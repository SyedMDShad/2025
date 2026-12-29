package com.shad.photosearch

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.MediaRecorder
import android.os.Environment
import android.widget.LinearLayout
import android.widget.Toast
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File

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
