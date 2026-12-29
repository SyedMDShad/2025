package com.shad.photosearch

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import com.shad.syed.core.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

class FaceAt(val x: Float, val y: Float, val w: Float, val h: Float, val score: Float, /** eyes, nose, corners of the mouth */ val p: FloatArray)

/** The numbers around the two models, without the models, so they can be tested. */
object FaceMath {
    const val SIDE = 640; const val CUT = 112; const val LEN = 128
    /** what the three layers of the finder say, as faces in the 640 square */
    fun read(cls: Array<FloatArray>, obj: Array<FloatArray>, box: Array<FloatArray>, pts: Array<FloatArray>, least: Float = 0.8f): List<FaceAt> { val out = ArrayList<FaceAt>()
        for (l in 0..2) { val s = 8 shl l; val n = SIDE / s; for (i in 0 until n * n) { val q = sqrt(cls[l][i].coerceIn(0f, 1f) * obj[l][i].coerceIn(0f, 1f)); if (q < least) continue; val c = i % n; val r = i / n; val b = box[l]; val w = exp(b[i * 4 + 2]) * s; val h = exp(b[i * 4 + 3]) * s
            out += FaceAt((c + b[i * 4]) * s - w / 2, (r + b[i * 4 + 1]) * s - h / 2, w, h, q, FloatArray(10) { k -> (pts[l][i * 10 + k] + if (k % 2 == 0) c else r) * s }) } }
        val keep = ArrayList<FaceAt>(); for (f in out.sortedByDescending { it.score }) if (keep.none { over(it, f) > 0.3f }) keep += f; return keep }
    private fun over(a: FaceAt, b: FaceAt): Float { val w = min(a.x + a.w, b.x + b.w) - max(a.x, b.x); val h = min(a.y + a.h, b.y + b.h) - max(a.y, b.y); if (w <= 0 || h <= 0) return 0f; val i = w * h; return i / (a.w * a.h + b.w * b.h - i) }
    private val AT = floatArrayOf(38.2946f, 51.6963f, 73.5318f, 51.5014f, 56.0252f, 71.7366f, 41.5493f, 92.3655f, 70.7299f, 92.2041f)
    /** turn, size and shift that bring the five points of a face to where the second model wants them: x' = a·x − b·y + c, y' = b·x + a·y + d */
    fun fit(p: FloatArray): FloatArray { var px = 0f; var py = 0f; var tx = 0f; var ty = 0f; for (i in 0..4) { px += p[2 * i] / 5; py += p[2 * i + 1] / 5; tx += AT[2 * i] / 5; ty += AT[2 * i + 1] / 5 }; var d = 0f; var a = 0f; var b = 0f
        for (i in 0..4) { val x = p[2 * i] - px; val y = p[2 * i + 1] - py; val u = AT[2 * i] - tx; val v = AT[2 * i + 1] - ty; d += x * x + y * y; a += x * u + y * v; b += x * v - y * u }; if (d < 1e-6f) d = 1e-6f; a /= d; b /= d; return floatArrayOf(a, b, tx - (a * px - b * py), ty - (b * px + a * py)) }
    fun unit(v: FloatArray): FloatArray { var s = 0f; for (x in v) s += x * x; s = sqrt(s); if (s > 0) for (i in v.indices) v[i] /= s; return v }
    fun like(a: FloatArray, b: FloatArray): Float { var s = 0f; for (i in a.indices) s += a[i] * b[i]; return s }
    fun pack(v: FloatArray): ByteArray = ByteBuffer.allocate(v.size * 4).order(ByteOrder.LITTLE_ENDIAN).apply { asFloatBuffer().put(v) }.array()
    fun unpack(b: ByteArray): FloatArray = FloatArray(b.size / 4).also { ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(it) }
}

/** YuNet finds the faces, SFace turns each into 128 numbers that are near each other for the same person. */
class FaceReader(c: Context) : AutoCloseable {
    private val env = OrtEnvironment.getEnvironment(); private val find: OrtSession; private val know: OrtSession
    init { val o = OrtSession.SessionOptions().apply { setIntraOpNumThreads(3); setSessionLogLevel(ai.onnxruntime.OrtLoggingLevel.ORT_LOGGING_LEVEL_ERROR) }; fun load(n: String) = env.createSession(c.assets.open("faces/$n").use { it.readBytes() }, o)
        find = load("find.onnx"); know = load("know.onnx") }
    /** [at]: in a video, the moment in milliseconds */
    class Got(val face: FaceAt, val v: FloatArray, var at: Long = 0)
    /** [b]: the picture the right way up; the faces come back in parts of its width and height */
    fun read(b: Bitmap): List<Got> { val n = FaceMath.SIDE; val k = n.toFloat() / max(b.width, b.height); val s = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); val small = Bitmap.createScaledBitmap(b, max(1, (b.width * k).toInt()), max(1, (b.height * k).toInt()), true); Canvas(s).apply { drawColor(Color.BLACK); drawBitmap(small, 0f, 0f, null) }; if (small !== b) small.recycle()
        val faces = OnnxTensor.createTensor(env, numbers(s, false), longArrayOf(1, 3, n.toLong(), n.toLong())).use { t -> find.run(mapOf("input" to t)).use { r -> fun all(w: String): Array<FloatArray> { return Array(3) { l -> val f = (r.get("${w}_${8 shl l}").get() as OnnxTensor).floatBuffer; FloatArray(f.remaining()).also { f.get(it) } } }; FaceMath.read(all("cls"), all("obj"), all("bbox"), all("kps")) } }; s.recycle()
        val name = know.inputNames.first(); return faces.filter { it.w / k >= 36 && it.h / k >= 36 }.take(40).map { f -> val m = FaceMath.fit(FloatArray(10) { f.p[it] / k }); val cut = Bitmap.createBitmap(FaceMath.CUT, FaceMath.CUT, Bitmap.Config.ARGB_8888); Canvas(cut).drawBitmap(b, Matrix().apply { setValues(floatArrayOf(m[0], -m[1], m[2], m[1], m[0], m[3], 0f, 0f, 1f)) }, Paint(Paint.FILTER_BITMAP_FLAG))
            val v = OnnxTensor.createTensor(env, numbers(cut, true), longArrayOf(1, 3, FaceMath.CUT.toLong(), FaceMath.CUT.toLong())).use { t -> know.run(mapOf(name to t)).use { r -> val q = (r.get(0) as OnnxTensor).floatBuffer; FloatArray(q.remaining()).also { q.get(it) } } }; cut.recycle(); val w = b.width * k; val h = b.height * k
            Got(FaceAt(f.x / w, f.y / h, f.w / w, f.h / h, f.score, f.p), FaceMath.unit(v)) } }
    private fun numbers(b: Bitmap, rgb: Boolean): FloatBuffer { val n = b.width * b.height; val p = IntArray(n); b.getPixels(p, 0, b.width, 0, 0, b.width, b.height); val o = ByteBuffer.allocateDirect(n * 12).order(ByteOrder.nativeOrder()).asFloatBuffer(); val a = if (rgb) 16 else 0; val z = if (rgb) 0 else 16; for (i in 0 until n) { o.put(i, ((p[i] shr a) and 255).toFloat()); o.put(n + i, ((p[i] shr 8) and 255).toFloat()); o.put(2 * n + i, ((p[i] shr z) and 255).toFloat()) }; return o }
    override fun close() { find.close(); know.close() }
}
