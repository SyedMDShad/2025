package com.shad.photosearch

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Size
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.util.concurrent.Executors

/** Looks at the small picture that Android keeps of each photo: is this mostly paper? The answer is kept, so each picture is looked at once. */
object Paper {
    val line = Executors.newSingleThreadExecutor { r -> Thread(r, "paper").apply { priority = Thread.MIN_PRIORITY } }
    private var known: HashMap<Long, Int>? = null; private var fresh = 0
    private fun file(c: Context) = File(c.filesDir, "paper.bin")
    private fun book(c: Context): HashMap<Long, Int> { known?.let { return it }; val o = HashMap<Long, Int>(); try { val f = file(c); if (f.isFile) DataInputStream(f.inputStream().buffered()).use { i -> repeat(i.readInt()) { val k = i.readLong(); o[k] = i.readInt() } } } catch (_: Exception) { }; known = o; return o }
    fun save(c: Context) { val b = known ?: return; if (fresh == 0) return; fresh = 0; try { val t = File(c.filesDir, "paper.tmp"); DataOutputStream(t.outputStream().buffered()).use { o -> o.writeInt(b.size); for ((k, v) in b) { o.writeLong(k); o.writeInt(v) } }; t.renameTo(file(c)) } catch (_: Exception) { } }
    /** the number of the picture with the time it was changed; a picture that was edited is looked at again */
    private fun key(m: Media) = m.id * 1_000_003L + m.modified
    fun known(c: Context, m: Media): Int? = book(c)[key(m)]
    /** how much of it looks like paper, in percent; -1 when it cannot be opened */
    fun look(c: Context, m: Media): Int { val b = book(c); b[key(m)]?.let { return it }; val r = try { val t = c.contentResolver.loadThumbnail(m.uri, Size(128, 128), null); val s = Bitmap.createScaledBitmap(t, 64, 64, true).copy(Bitmap.Config.ARGB_8888, false); val p = IntArray(64 * 64); s.getPixels(p, 0, 64, 0, 0, 64, 64); share(p, 64) } catch (_: Exception) { -1 }; if (r >= 0) { b[key(m)] = r; fresh++ }; return r }

    /** Paper is light, has nearly no colour, is even from one place to the next and lies in the middle. [p]: a square picture of [n] by [n] dots. */
    fun share(p: IntArray, n: Int): Int { val light = IntArray(p.size); val flat = BooleanArray(p.size)
        for (i in p.indices) { val r = p[i] shr 16 and 255; val g = p[i] shr 8 and 255; val b = p[i] and 255; val hi = maxOf(r, g, b); val lo = minOf(r, g, b); light[i] = (r * 3 + g * 6 + b) / 10; flat[i] = hi > 0 && (hi - lo) * 100 / hi <= 26 }
        val top = light.sorted()[p.size * 9 / 10]; if (top < 95) return 0; val from = maxOf(80, top * 66 / 100); val paper = BooleanArray(p.size) { flat[it] && light[it] >= from }
        // dark letters between paper count too, when the paper goes on at both sides of them
        var all = 0; var mid = 0; var midAll = 0; for (y in 0 until n) for (x in 0 until n) { val i = y * n + x; val on = paper[i] || flat[i] && x in 3 until n - 3 && (paper[i - 1] || paper[i - 2] || paper[i - 3]) && (paper[i + 1] || paper[i + 2] || paper[i + 3]); val m = x in n / 5 until n * 4 / 5 && y in n / 5 until n * 4 / 5; if (on) { all++; if (m) mid++ }; if (m) midAll++ }
        return minOf(100, (all * 100 / p.size + 2 * (mid * 100 / midAll)) / 3) }
}
