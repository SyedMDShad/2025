package com.shad.photosearch

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.os.CancellationSignal
import android.util.Size
import com.bumptech.glide.Glide
import com.bumptech.glide.Priority
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.Options
import com.bumptech.glide.load.data.DataFetcher
import com.bumptech.glide.load.model.ModelLoader
import com.bumptech.glide.load.model.ModelLoaderFactory
import com.bumptech.glide.load.model.MultiModelLoaderFactory
import com.bumptech.glide.signature.ObjectKey

/** A small picture for the grid. Android keeps one ready for every photo and video, so a 200 megapixel photo is never opened just to fill a small square. */
class Thumb(val uri: Uri, val stamp: String) { override fun equals(other: Any?) = other is Thumb && other.uri == uri && other.stamp == stamp; override fun hashCode() = uri.hashCode() * 31 + stamp.hashCode() }

class ThumbLoader(private val c: Context) : ModelLoader<Thumb, Bitmap> {
    override fun handles(m: Thumb) = true
    override fun buildLoadData(m: Thumb, w: Int, h: Int, o: Options) = ModelLoader.LoadData(ObjectKey("${m.uri}#${m.stamp}#up"), object : DataFetcher<Bitmap> {
        private val stop = CancellationSignal()
        override fun loadData(p: Priority, back: DataFetcher.DataCallback<in Bitmap>) { try { back.onDataReady(Upright.thumb(c, m.uri, m.stamp, 512, stop)) } catch (e: Exception) { back.onLoadFailed(e) } }
        override fun cleanup() {}
        override fun cancel() = stop.cancel()
        override fun getDataClass() = Bitmap::class.java
        override fun getDataSource() = DataSource.LOCAL })
    class Factory(private val c: Context) : ModelLoaderFactory<Thumb, Bitmap> { override fun build(f: MultiModelLoaderFactory): ModelLoader<Thumb, Bitmap> = ThumbLoader(c); override fun teardown() {} }
    companion object { fun plug(c: Context) { Glide.get(c).registry.prepend(Thumb::class.java, Bitmap::class.java, Factory(c.applicationContext)).prepend(Heic::class.java, Bitmap::class.java, HeicLoader.Factory(c.applicationContext)) } }
}

/** An iPhone picture (HEIC). Android's own reader opens it, which also knows which way is up. */
data class Heic(val uri: Uri, val stamp: String, val max: Int)

class HeicLoader(private val c: Context) : ModelLoader<Heic, Bitmap> {
    override fun handles(m: Heic) = true
    override fun buildLoadData(m: Heic, w: Int, h: Int, o: Options) = ModelLoader.LoadData(ObjectKey("${m.uri}#${m.stamp}#${m.max}"), object : DataFetcher<Bitmap> {
        override fun loadData(p: Priority, back: DataFetcher.DataCallback<in Bitmap>) { try { back.onDataReady(Tools.load(c, m.uri, m.max)) } catch (e: Throwable) { back.onLoadFailed(Exception(e)) } }
        override fun cleanup() {}
        override fun cancel() {}
        override fun getDataClass() = Bitmap::class.java
        override fun getDataSource() = DataSource.LOCAL })
    class Factory(private val c: Context) : ModelLoaderFactory<Heic, Bitmap> { override fun build(f: MultiModelLoaderFactory): ModelLoader<Heic, Bitmap> = HeicLoader(c); override fun teardown() {} }
}

val Media.heic get() = !video && (mime.contains("heic") || mime.contains("heif") || name.endsWith(".heic", true) || name.endsWith(".heif", true))

/** what to load for the full screen */
fun Media.full(): Any = if (heic) Heic(uri, "$modified-$size", 3600) else uri

fun Media.thumb(): Any = if (uri.scheme == "content" && uri.authority == "media") Thumb(uri, "$modified-$size") else if (heic) Heic(uri, "$modified-$size", 512) else uri

/** The phone's ready small pictures are now and then turned wrong: a photo can carry an old small picture inside that was never turned with it, and
 *  some kinds are turned twice. The opened picture is always right, because there the file itself is read. So a small picture that could be wrong is
 *  held against the file once, very small, and the answer is remembered. A plain picture without a turn and without a small picture inside is trusted. */
object Upright {
    const val N = 24; private var had: HashMap<Long, Byte>? = null
    private fun file(c: Context) = java.io.File(c.filesDir, "turns.bin")
    @Synchronized private fun book(c: Context): HashMap<Long, Byte> = had ?: HashMap<Long, Byte>().also { b -> had = b; try { java.io.DataInputStream(file(c).inputStream().buffered()).use { i -> while (true) b[i.readLong()] = i.readByte() } } catch (_: java.io.IOException) { }
        if (b.size > 200_000) { b.clear(); file(c).delete() } }
    @Synchronized private fun note(c: Context, k: Long, turn: Int) { book(c)[k] = turn.toByte(); try { java.io.DataOutputStream(java.io.FileOutputStream(file(c), true)).use { val b = java.nio.ByteBuffer.allocate(9).putLong(k).put(turn.toByte()); it.write(b.array()) } } catch (_: java.io.IOException) { } }

    fun thumb(c: Context, u: Uri, stamp: String, px: Int, stop: CancellationSignal?): Bitmap { var b = c.contentResolver.loadThumbnail(u, Size(px, px), stop); if (b.config == Bitmap.Config.HARDWARE) b = b.copy(Bitmap.Config.ARGB_8888, false)
        return try { turned(b, turn(c, u, stamp, b)) } catch (_: Exception) { b } catch (_: OutOfMemoryError) { b } }
    private fun turn(c: Context, u: Uri, stamp: String, b: Bitmap): Int { val g = grey(b); var k = 1125899906842597L; for (x in "$u#$stamp") k = 31 * k + x.code; for (x in g) k = 31 * k + x; synchronized(this) { book(c)[k] }?.let { return it.toInt() }
        val t = c.contentResolver.getType(u) ?: ""; if (!t.startsWith("image/")) return 0; val r = if (plain(c, u, t)) 0 else best(grey(Tools.load(c, u, N * 4)), g); note(c, k, r); return r }
    /** nothing in this file can turn a small picture wrong */
    private fun plain(c: Context, u: Uri, t: String): Boolean { if (t.contains("heic") || t.contains("heif") || t.contains("avif")) return false; if (!t.contains("jpeg") && !t.contains("jpg") && !t.contains("webp") && !t.contains("png") && !t.contains("dng")) return true
        return c.contentResolver.openInputStream(u)?.use { val e = android.media.ExifInterface(it); !e.hasThumbnail() && e.getAttributeInt("Orientation", 1) in 0..1 } ?: true }
    /** N by N shades of grey, light and contrast evened out */
    fun grey(b0: Bitmap): IntArray { var b = b0; if (b.config == Bitmap.Config.HARDWARE) b = b.copy(Bitmap.Config.ARGB_8888, false); while (b.width >= N * 2 && b.height >= N * 2) b = Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true); if (b.width != N || b.height != N) b = Bitmap.createScaledBitmap(b, N, N, true)
        val p = IntArray(N * N); b.getPixels(p, 0, N, 0, 0, N, N); return IntArray(p.size) { val x = p[it]; ((x shr 16 and 255) * 77 + (x shr 8 and 255) * 150 + (x and 255) * 29) shr 8 } }
    /** 0 to 3 quarter turns to the right, and 4 more when it is mirrored first */
    fun at(code: Int, x: Int, y: Int): Int { var a = x; var b = y; repeat(code and 3) { val t = a; a = b; b = N - 1 - t }; if (code and 4 != 0) a = N - 1 - a; return b * N + a }
    /** which turn makes [small] look like [real]; as it is, unless another one is clearly nearer */
    fun best(real: IntArray, small: IntArray): Int { val ma = real.average(); val mb = small.average(); fun far(k: Int): Double { var s = 0.0; for (y in 0 until N) for (x in 0 until N) { val d = real[y * N + x] - ma - (small[at(k, x, y)] - mb); s += d * d }; return s / (N * N) }
        val l = DoubleArray(8) { far(it) }; val k = l.indices.minByOrNull { l[it] }!!; return if (k != 0 && l[0] > 60 && l[k] < l[0] * 0.5) k else 0 }
    fun turned(b: Bitmap, code: Int): Bitmap = if (code == 0) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { if (code and 4 != 0) postScale(-1f, 1f); postRotate(90f * (code and 3)) }, true)
}
