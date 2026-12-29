package com.shad.photosearch

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.*
import com.shad.syed.core.*
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.min

/** The helper that fills a gap in a picture: LaMa, made free for all under Apache 2.0. It comes once, and works on the phone. */
object Filler {
    const val SIZE = 92_591_623L; const val SIDE = 512
    private const val SUM = "7df918ac3921d3daf0aae1d219776cf0dc4e4935f035af81841b40adcf74fdf2"
    private const val FROM = "https://media.githubusercontent.com/media/opencv/opencv_zoo/48b10fa505aeb51fbd127fc60a5c660040e823b7/models/inpainting_lama/inpainting_lama_2025jan.onnx"
    fun file(c: Context) = File(c.filesDir, "m/erase/fill.onnx")
    fun ready(c: Context) = file(c).length() == SIZE
    /** goes on where it stopped; the file counts only when every byte of it is the right one */
    fun fetch(c: Context, on: () -> Boolean, say: (Long) -> Unit) { val to = file(c); to.parentFile!!.mkdirs(); val part = File(to.path + ".part"); if (part.length() > SIZE) part.delete(); if (to.parentFile!!.usableSpace < SIZE + (100L shl 20)) error("The phone is almost full")
        if (part.length() < SIZE) { val had = part.length(); val h = URL(FROM).openConnection() as HttpURLConnection; h.connectTimeout = 20_000; h.readTimeout = 30_000; if (had > 0) h.setRequestProperty("Range", "bytes=$had-"); try { val code = h.responseCode; if (code != 200 && code != 206) error("The helper could not be reached ($code)"); RandomAccessFile(part, "rw").use { o -> var n = if (code == 206) had else 0L; o.setLength(n); o.seek(n); val b = ByteArray(1 shl 16); var last = 0L
                h.inputStream.use { i -> while (true) { if (!on()) error("Stopped"); val k = i.read(b); if (k < 0) break; o.write(b, 0, k); n += k; if (n > SIZE) error("The helper came in wrong"); if (n - last > 400_000) { last = n; say(n) } } } } } finally { h.disconnect() } }
        if (part.length() != SIZE) error("The internet stopped. Try again, it goes on from there."); val d = MessageDigest.getInstance("SHA-256"); part.inputStream().use { i -> val b = ByteArray(1 shl 18); while (true) { val k = i.read(b); if (k < 0) break; d.update(b, 0, k) } }
        if (d.digest().joinToString("") { "%02x".format(it) } != SUM) { part.delete(); error("The helper came in wrong. Try again.") }; if (!part.renameTo(to)) error("The helper could not be kept") }

    private var run: OrtSession? = null
    @Synchronized fun close() { try { run?.close() } catch (_: Exception) { }; run = null }
    /** [pic] and [mask] are SIDE by SIDE; white in the mask is what goes */
    @Synchronized fun fill(c: Context, pic: IntArray, mask: BooleanArray): IntArray { val env = OrtEnvironment.getEnvironment(); val s = run ?: env.createSession(file(c).path, OrtSession.SessionOptions().apply { setIntraOpNumThreads(4); setMemoryPatternOptimization(false); setCPUArenaAllocator(false); setSessionLogLevel(ai.onnxruntime.OrtLoggingLevel.ORT_LOGGING_LEVEL_ERROR) }).also { run = it }; val n = SIDE * SIDE; fun room(k: Int): java.nio.FloatBuffer { return ByteBuffer.allocateDirect(k * 4).order(ByteOrder.nativeOrder()).asFloatBuffer() }
        val x = room(3 * n); val m = room(n); for (i in 0 until n) { val p = pic[i]; x.put(i, (p shr 16 and 255) / 255f); x.put(n + i, (p shr 8 and 255) / 255f); x.put(2 * n + i, (p and 255) / 255f); m.put(i, if (mask[i]) 1f else 0f) }; val l = SIDE.toLong()
        OnnxTensor.createTensor(env, x, longArrayOf(1, 3, l, l)).use { a -> OnnxTensor.createTensor(env, m, longArrayOf(1, 1, l, l)).use { b -> s.run(mapOf("image" to a, "mask" to b)).use { r -> val q = (r.get(0) as OnnxTensor).floatBuffer; fun v(i: Int): Int { return q.get(i).toInt().coerceIn(0, 255) }; return IntArray(n) { (0xFF shl 24) or (v(it) shl 16) or (v(n + it) shl 8) or v(2 * n + it) } } } } }
    /** The square that is looked at: 3.6 times as big as what goes. With less around it the helper guesses the colour, and the place turns dark and bluish.
     *  It stays inside the picture where it fits; else it goes over the edge, and the picture is mirrored there. */
    fun around(r: Rect, w: Int, h: Int): Rect { val big = max(r.width(), r.height()); val side = max(SIDE, min((big * 3.6f).toInt(), max((big * 1.3f).toInt(), max(w, h) * 3 / 2)))
        fun line(a: Int, b: Int, all: Int): Int { val s = (a + b) / 2 - side / 2; return if (side <= all) s.coerceIn(0, all - side) else s }
        val x = line(r.left, r.right, w); val y = line(r.top, r.bottom, h); return Rect(x, y, x + side, y + side) }
}
