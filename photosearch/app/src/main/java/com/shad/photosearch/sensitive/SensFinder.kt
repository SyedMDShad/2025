package com.shad.photosearch

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaMetadataRetriever
import android.util.Size
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.roundToInt

/** The two models that look at a picture. Both lie in the app and work without internet; nothing leaves the phone. */
class SensFinder(c: Context) : AutoCloseable {
    private val env = OrtEnvironment.getEnvironment(); private val a: OrtSession; private val b: OrtSession
    init { val o = OrtSession.SessionOptions().apply { setIntraOpNumThreads(3); setSessionLogLevel(ai.onnxruntime.OrtLoggingLevel.ORT_LOGGING_LEVEL_ERROR) }
        fun load(n: String) = env.createSession(c.assets.open("sensitive/$n").use { it.readBytes() }, o)
        a = load("a.onnx"); b = load("b.onnx") }

    /** one look: the 7 numbers of [SensRules] */
    fun look(p: Bitmap): FloatArray = run(a, first(p), 224) + run(b, second(p), 256)
    private fun run(s: OrtSession, n: FloatBuffer, side: Long): FloatArray = OnnxTensor.createTensor(env, n, longArrayOf(1, 3, side, side)).use { t -> s.run(mapOf(s.inputNames.first() to t)).use { r -> (r.get(0) as OnnxTensor).floatBuffer.let { f -> FloatArray(f.remaining()).also { f.get(it) } } } }

    class Look(val at: Long, val s: FloatArray)
    /** every look at one file that is worth keeping. [on]: false = stop here; then the answer is null and the file is looked at again another time */
    fun file(c: Context, m: Media, on: () -> Boolean): List<Look>? = if (m.video) film(c, m, on) else picture(c, m).filter { SensRules.keep(it.s) }
    private fun picture(c: Context, m: Media): List<Look> { val small = try { c.contentResolver.loadThumbnail(m.uri, Size(512, 512), null) } catch (_: java.io.IOException) { Tools.load(c, m.uri, 512) }.let { if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it }
        val l = max(small.width, small.height); val w = small.width.coerceAtMost(small.height); if (SensRules.pieces(l, w).size == 1) return listOf(Look(0, look(small))).also { small.recycle() }
        small.recycle(); val big = Tools.load(c, m.uri, 2200); val tall = big.height > big.width
        return SensRules.pieces(max(big.width, big.height), big.width.coerceAtMost(big.height)).map { r -> val n = r.last - r.first + 1; val cut = if (tall) Bitmap.createBitmap(big, 0, r.first, big.width, n) else Bitmap.createBitmap(big, r.first, 0, n, big.height); Look(0, look(cut)).also { if (cut !== big) cut.recycle() } }.also { big.recycle() } }
    private fun film(c: Context, m: Media, on: () -> Boolean): List<Look>? { val r = MediaMetadataRetriever(); val out = ArrayList<Look>()
        try { r.setDataSource(c, m.uri); val ms = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: m.duration
            for (t in SensRules.moments(ms)) { if (!on()) return null; val p = frame(r, t, 512) ?: continue; val s = look(p); p.recycle(); if (SensRules.keep(s)) out += Look(t, s) } } finally { r.release() }
        return out }
    override fun close() { a.close(); b.close() }

    companion object {
        fun frame(r: MediaMetadataRetriever, ms: Long, side: Int): Bitmap? = r.getScaledFrameAtTime(ms * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, side, side)
        /** halved as often as possible first, so that nothing fine gets lost by skipping */
        private fun small(p: Bitmap, w: Int, h: Int): Bitmap { var x = p; while (x.width >= w * 2 && x.height >= h * 2) x = Bitmap.createScaledBitmap(x, x.width / 2, x.height / 2, true); return if (x.width == w && x.height == h) x else Bitmap.createScaledBitmap(x, w, h, true) }
        /** the first model wants the whole picture pressed into 224 by 224, the colours from 0 to 255 */
        fun first(p: Bitmap) = numbers(small(p, 224, 224)) { it.toFloat() }
        /** the second one wants it in its own shape on a grey square of 256, the colours from -1 to 1 */
        fun second(p: Bitmap): FloatBuffer { val n = 256; val k = n.toFloat() / max(p.width, p.height); val w = (p.width * k).roundToInt().coerceIn(1, n); val h = (p.height * k).roundToInt().coerceIn(1, n)
            val s = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); Canvas(s).apply { drawColor(Color.rgb(128, 128, 128)); drawBitmap(small(p, w, h), ((n - w) / 2).toFloat(), ((n - h) / 2).toFloat(), Paint(Paint.FILTER_BITMAP_FLAG)) }; return numbers(s) { (it / 255f - 0.5f) / 0.5f } }
        private fun numbers(b: Bitmap, f: (Int) -> Float): FloatBuffer { val n = b.width * b.height; val p = IntArray(n); b.getPixels(p, 0, b.width, 0, 0, b.width, b.height); val o = ByteBuffer.allocateDirect(n * 12).order(ByteOrder.nativeOrder()).asFloatBuffer(); for (i in 0 until n) { o.put(i, f(p[i] shr 16 and 255)); o.put(n + i, f(p[i] shr 8 and 255)); o.put(2 * n + i, f(p[i] and 255)) }; return o }
    }
}
