package bd.shad.cam

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentLinkedQueue

/** Works on every camera picture: motion check, night boost, time/speed stamp, recording and the live stream. */
class Engine(private val svc: CamService) : ImageAnalysis.Analyzer {
    private var src: Bitmap? = null
    private var tmp: ByteBuffer? = null
    private var out: Bitmap? = null
    private var outCanvas: Canvas? = null
    private val small = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
    private val smallCanvas = Canvas(small)
    private val smallPx = IntArray(64 * 64)
    private val gray = IntArray(64 * 64)
    val motion = MotionDetector(64 * 64)
    private var streamBmp: Bitmap? = null
    private var lastStream = 0L
    private var lastPreview = 0L
    private val plain = Paint(Paint.FILTER_BITMAP_FLAG)
    private val boost = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        val g = 1.9f; val o = 22f
        val m = ColorMatrix(floatArrayOf(
            g, 0f, 0f, 0f, o,
            0f, g, 0f, 0f, o,
            0f, 0f, g, 0f, o,
            0f, 0f, 0f, 1f, 0f))
        val sat = ColorMatrix().apply { setSaturation(0.55f) }
        m.postConcat(sat)
        colorFilter = ColorMatrixColorFilter(m)
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        setShadowLayer(4f, 0f, 1.5f, Color.argb(220, 0, 0, 0))
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 59, 48) }
    /** Jobs that want a picture of the next frame (alerts, snapshots). */
    val snapJobs = ConcurrentLinkedQueue<(ByteArray) -> Unit>()
    @Volatile var lastFrameAt = 0L
    @Volatile var frameW = 0; @Volatile var frameH = 0
    private var fpsCount = 0; private var fpsStart = 0L
    @Volatile var fps = 0

    override fun analyze(image: ImageProxy) {
        try { process(image) } catch (t: Throwable) { Log.w("SyedCam", "frame error", t) } finally { image.close() }
    }

    private fun process(image: ImageProxy) {
        val w = image.width; val h = image.height
        val plane = image.planes[0]
        val stride = plane.rowStride
        val rowPx = stride / 4
        val buf = plane.buffer
        buf.rewind()
        var s = src
        if (s == null || s.width != rowPx || s.height != h) {
            s = Bitmap.createBitmap(rowPx, h, Bitmap.Config.ARGB_8888); src = s
        }
        if (buf.remaining() >= stride * h) s.copyPixelsFromBuffer(buf)
        else {
            var t = tmp
            if (t == null || t.capacity() != stride * h) { t = ByteBuffer.allocateDirect(stride * h); tmp = t }
            t!!.clear(); t.put(buf); t.rewind()
            s.copyPixelsFromBuffer(t)
        }
        val now = System.currentTimeMillis()
        lastFrameAt = now; frameW = w; frameH = h
        fpsCount++
        if (now - fpsStart >= 2000) { fps = fpsCount * 1000 / (now - fpsStart).toInt().coerceAtLeast(1); fpsCount = 0; fpsStart = now }
        val rect = Rect(0, 0, w, h)

        // Motion and light level from a 64x64 grey copy.
        smallCanvas.drawBitmap(s, rect, Rect(0, 0, 64, 64), plain)
        small.getPixels(smallPx, 0, 64, 0, 0, 64, 64)
        var sum = 0L
        for (i in smallPx.indices) {
            val c = smallPx[i]
            val g = (((c shr 16) and 0xff) * 77 + ((c shr 8) and 0xff) * 150 + (c and 0xff) * 29) shr 8
            gray[i] = g; sum += g
        }
        val bright = (sum / smallPx.size).toInt()
        val frac = if (svc.wantsMotion()) motion.update(gray, svc.motionSens()) else 0f
        svc.onMotion(frac, now)
        val night = svc.nightActive(bright, now)

        var o = out
        if (o == null || o.width != w || o.height != h) {
            o = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); out = o; outCanvas = Canvas(o)
        }
        val c = outCanvas!!
        c.drawBitmap(s, rect, rect, if (night) boost else plain)
        stamp(c, w, h, now)

        svc.onFrame(o, rect, now)

        if (snapJobs.isNotEmpty()) {
            val jpeg = jpeg(o, 1280, 80)
            while (true) { val job = snapJobs.poll() ?: break; runCatching { job(jpeg) } }
        }
        val wantPreview = Live.previewWanted
        if ((FrameHub.clients > 0 || wantPreview) && now - lastStream >= 66) {
            lastStream = now
            val sb = scaled(o, 854)
            val bos = ByteArrayOutputStream(64 * 1024)
            sb.compress(Bitmap.CompressFormat.JPEG, 70, bos)
            FrameHub.publish(bos.toByteArray())
            if (wantPreview && now - lastPreview >= 90) {
                lastPreview = now
                Live.preview.value = sb.copy(Bitmap.Config.ARGB_8888, false)
            }
        }
    }

    private fun scaled(o: Bitmap, longSide: Int): Bitmap {
        val sc = minOf(1f, longSide.toFloat() / maxOf(o.width, o.height))
        val sw = (o.width * sc).toInt().coerceAtLeast(2); val sh = (o.height * sc).toInt().coerceAtLeast(2)
        var sb = streamBmp
        if (sb == null || sb.width != sw || sb.height != sh) { sb = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888); streamBmp = sb }
        Canvas(sb!!).drawBitmap(o, Rect(0, 0, o.width, o.height), Rect(0, 0, sw, sh), plain)
        return sb
    }

    private fun jpeg(o: Bitmap, longSide: Int, q: Int): ByteArray {
        val sc = minOf(1f, longSide.toFloat() / maxOf(o.width, o.height))
        val b = if (sc < 1f) Bitmap.createScaledBitmap(o, (o.width * sc).toInt(), (o.height * sc).toInt(), true) else o
        val bos = ByteArrayOutputStream(128 * 1024)
        b.compress(Bitmap.CompressFormat.JPEG, q, bos)
        if (b !== o) b.recycle()
        return bos.toByteArray()
    }

    private fun stamp(c: Canvas, w: Int, h: Int, now: Long) {
        val size = (minOf(w, h) * 0.042f).coerceAtLeast(14f)
        text.textSize = size
        val pad = size * 0.8f
        val time = Fmt.stamp(now)
        c.drawText(time, pad, h - pad, text)
        val name = Prefs.camName
        val nw = text.measureText(name)
        c.drawText(name, w - pad - nw, h - pad, text)
        if (svc.mode == Mode.DASH && Prefs.dashSpeed) {
            val sp = Live.speedKmh.value
            val label = if (sp >= 0) "${sp.toInt()} km/h" else "-- km/h"
            text.textSize = size * 1.35f
            c.drawText(label, pad, pad + size * 1.35f, text)
            text.textSize = size
        }
        if (Live.recording.value && (now / 600) % 2 == 0L) {
            c.drawCircle(w - pad - size * 0.4f, pad + size * 0.4f, size * 0.38f, dot)
        }
    }
}
