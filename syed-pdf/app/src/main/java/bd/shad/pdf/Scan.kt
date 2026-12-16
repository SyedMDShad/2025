package bd.shad.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class Filter(val label: String) { ORIGINAL("Original"), ENHANCE("Magic"), GRAY("Gray"), BW("B&W"), LIGHTEN("No shadow") }

/** Four corners of the paper as parts (0..1) of the photo: top-left, top-right, bottom-right, bottom-left. */
data class Quad(val pts: List<PointF>) {
    fun isFull() = pts.zip(FULL.pts).all { (a, b) -> kotlin.math.abs(a.x - b.x) < 0.002f && kotlin.math.abs(a.y - b.y) < 0.002f }
    fun with(i: Int, p: PointF) = Quad(pts.mapIndexed { j, q -> if (j == i) p else q })
    companion object {
        val FULL = Quad(listOf(PointF(0f, 0f), PointF(1f, 0f), PointF(1f, 1f), PointF(0f, 1f)))
        fun inset(f: Float) = Quad(listOf(PointF(f, f), PointF(1 - f, f), PointF(1 - f, 1 - f), PointF(f, 1 - f)))
    }
}

/** One photo waiting to become a page. */
data class ScanPage(
    val id: Long,
    val source: File,        // the photo as taken (upright, at most 3000 px)
    val quad: Quad,
    val turn: Int = 0,       // 0, 90, 180, 270
    val filter: Filter = Filter.ENHANCE,
    val auto: Boolean = false // corners came from paper finding
)

object Scan {
    private const val MAX_SIDE = 3000

    /** Copies a picture into the app, upright and not bigger than needed. */
    fun importImage(ctx: Context, uri: Uri, dir: File): File {
        val raw = File(dir, "raw_${System.nanoTime()}.img")
        ctx.contentResolver.openInputStream(uri)?.use { i -> raw.outputStream().use { i.copyTo(it) } } ?: error("Picture could not be opened")
        try { return normalize(raw, dir) } finally { raw.delete() }
    }

    fun normalize(src: File, dir: File): File {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(src.absolutePath, o)
        if (o.outWidth <= 0) error("This is not a picture")
        var sample = 1
        while (max(o.outWidth, o.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        var bmp = BitmapFactory.decodeFile(src.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: error("Picture could not be read")
        val turn = try {
            when (ExifInterface(src.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } catch (e: Exception) { 0 }
        if (turn != 0) bmp = rotate(bmp, turn)
        if (max(bmp.width, bmp.height) > MAX_SIDE) {
            val s = MAX_SIDE.toFloat() / max(bmp.width, bmp.height)
            val sc = Bitmap.createScaledBitmap(bmp, (bmp.width * s).roundToInt(), (bmp.height * s).roundToInt(), true)
            if (sc != bmp) bmp.recycle(); bmp = sc
        }
        val out = File(dir, "page_${System.nanoTime()}.jpg")
        FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        bmp.recycle()
        return out
    }

    fun rotate(b: Bitmap, deg: Int): Bitmap {
        if (deg % 360 == 0) return b
        val m = Matrix().apply { postRotate(deg.toFloat()) }
        val r = Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
        if (r != b) b.recycle()
        return r
    }

    fun decodeMax(f: File, maxSide: Int): Bitmap {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.absolutePath, o)
        var sample = 1
        while (max(o.outWidth, o.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val b = BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: error("Picture could not be read")
        if (max(b.width, b.height) <= maxSide) return b
        val s = maxSide.toFloat() / max(b.width, b.height)
        val sc = Bitmap.createScaledBitmap(b, max(1, (b.width * s).roundToInt()), max(1, (b.height * s).roundToInt()), true)
        if (sc != b) b.recycle()
        return sc
    }

    // ------------------------------------------------------------ finding the paper

    /**
     * Finds the paper in a photo: the biggest bright area that stands out from the background.
     * Returns null when it is not sure.
     */
    fun findPaper(photo: Bitmap): Quad? {
        val maxSide = 320
        val s = maxSide.toFloat() / max(photo.width, photo.height)
        val w = max(8, (photo.width * min(1f, s)).roundToInt()); val h = max(8, (photo.height * min(1f, s)).roundToInt())
        val small = Bitmap.createScaledBitmap(photo, w, h, true)
        val px = IntArray(w * h); small.getPixels(px, 0, w, 0, 0, w, h)
        if (small != photo) small.recycle()
        val lum = IntArray(w * h) { val c = px[it]; ((c shr 16 and 255) * 299 + (c shr 8 and 255) * 587 + (c and 255) * 114) / 1000 }
        // soften
        val soft = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var sum = 0; var n = 0
            for (dy in -1..1) for (dx in -1..1) {
                val xx = x + dx; val yy = y + dy
                if (xx in 0 until w && yy in 0 until h) { sum += lum[yy * w + xx]; n++ }
            }
            soft[y * w + x] = sum / n
        }
        val t = otsu(soft)
        val best = largestRegion(soft, w, h) { it > t } ?: return null
        val area = best.size.toFloat() / (w * h)
        if (area < 0.12f || area > 0.985f) return null
        var tl = 0; var tr = 0; var br = 0; var bl = 0
        var tlV = Int.MAX_VALUE; var brV = Int.MIN_VALUE; var trV = Int.MIN_VALUE; var blV = Int.MAX_VALUE
        for (i in best) {
            val x = i % w; val y = i / w
            if (x + y < tlV) { tlV = x + y; tl = i }
            if (x + y > brV) { brV = x + y; br = i }
            if (x - y > trV) { trV = x - y; tr = i }
            if (x - y < blV) { blV = x - y; bl = i }
        }
        fun p(i: Int) = PointF(((i % w) + 0.5f) / w, ((i / w) + 0.5f) / h)
        val q = Quad(listOf(p(tl), p(tr), p(br), p(bl)))
        // A paper is a 4-sided shape with some size; reject thin or crossed shapes.
        val a = polyArea(q.pts)
        if (a < 0.1f) return null
        return q
    }

    private fun polyArea(p: List<PointF>): Float {
        var s = 0f
        for (i in p.indices) { val a = p[i]; val b = p[(i + 1) % p.size]; s += a.x * b.y - b.x * a.y }
        return kotlin.math.abs(s) / 2f
    }

    private fun otsu(v: IntArray): Int {
        val hist = IntArray(256); v.forEach { hist[it.coerceIn(0, 255)]++ }
        val total = v.size; var sum = 0.0
        for (i in 0..255) sum += i * hist[i].toDouble()
        var sumB = 0.0; var wB = 0; var best = 0.0; var t = 127
        for (i in 0..255) {
            wB += hist[i]; if (wB == 0) continue
            val wF = total - wB; if (wF == 0) break
            sumB += i * hist[i].toDouble()
            val mB = sumB / wB; val mF = (sum - sumB) / wF
            val between = wB.toDouble() * wF * (mB - mF) * (mB - mF)
            if (between > best) { best = between; t = i }
        }
        return t
    }

    private fun largestRegion(v: IntArray, w: Int, h: Int, inside: (Int) -> Boolean): IntArray? {
        val seen = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var bestList: IntArray? = null
        for (start in 0 until w * h) {
            if (seen[start] || !inside(v[start])) continue
            var head = 0; var tail = 0
            queue[tail++] = start; seen[start] = true
            while (head < tail) {
                val i = queue[head++]; val x = i % w; val y = i / w
                if (x > 0) { val j = i - 1; if (!seen[j] && inside(v[j])) { seen[j] = true; queue[tail++] = j } }
                if (x < w - 1) { val j = i + 1; if (!seen[j] && inside(v[j])) { seen[j] = true; queue[tail++] = j } }
                if (y > 0) { val j = i - w; if (!seen[j] && inside(v[j])) { seen[j] = true; queue[tail++] = j } }
                if (y < h - 1) { val j = i + w; if (!seen[j] && inside(v[j])) { seen[j] = true; queue[tail++] = j } }
            }
            if (bestList == null || tail > bestList.size) bestList = queue.copyOf(tail)
        }
        return bestList
    }

    // ------------------------------------------------------------ straightening and filters

    /** Cuts out the paper and makes it a flat rectangle. */
    fun warp(src: Bitmap, q: Quad): Bitmap {
        if (q.isFull()) return src
        val w = src.width.toFloat(); val h = src.height.toFloat()
        val p = q.pts.map { PointF(it.x * w, it.y * h) }
        fun d(a: PointF, b: PointF) = hypot(a.x - b.x, a.y - b.y)
        var ow = max(d(p[0], p[1]), d(p[3], p[2])); var oh = max(d(p[0], p[3]), d(p[1], p[2]))
        val lim = MAX_SIDE.toFloat()
        if (max(ow, oh) > lim) { val s = lim / max(ow, oh); ow *= s; oh *= s }
        val outW = max(16, ow.roundToInt()); val outH = max(16, oh.roundToInt())
        val m = Matrix()
        val srcPts = floatArrayOf(p[0].x, p[0].y, p[1].x, p[1].y, p[2].x, p[2].y, p[3].x, p[3].y)
        val dstPts = floatArrayOf(0f, 0f, outW.toFloat(), 0f, outW.toFloat(), outH.toFloat(), 0f, outH.toFloat())
        if (!m.setPolyToPoly(srcPts, 0, dstPts, 0, 4)) return src
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        Canvas(out).apply {
            drawColor(android.graphics.Color.WHITE)
            drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        }
        return out
    }

    fun applyFilter(src: Bitmap, f: Filter): Bitmap = when (f) {
        Filter.ORIGINAL -> src
        Filter.GRAY -> stretch(colorMatrix(src, ColorMatrix().apply { setSaturation(0f) }), true)
        Filter.ENHANCE -> magic(src, keepColor = true)
        Filter.LIGHTEN -> magic(src, keepColor = true, strength = 0.75f)
        Filter.BW -> blackWhite(src)
    }

    private fun colorMatrix(src: Bitmap, cm: ColorMatrix): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(src, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(cm) })
        return out
    }

    /** Makes the darkest 1% black and the brightest 1% white. */
    private fun stretch(src: Bitmap, gray: Boolean): Bitmap {
        val w = src.width; val h = src.height
        val px = IntArray(w * h); src.getPixels(px, 0, w, 0, 0, w, h)
        val hist = IntArray(256)
        for (c in px) hist[((c shr 16 and 255) * 299 + (c shr 8 and 255) * 587 + (c and 255) * 114) / 1000]++
        val lowN = px.size / 100; val highN = px.size - px.size / 100
        var acc = 0; var lo = 0; var hi = 255
        for (i in 0..255) { acc += hist[i]; if (acc >= lowN) { lo = i; break } }
        acc = 0
        for (i in 0..255) { acc += hist[i]; if (acc >= highN) { hi = i; break } }
        if (hi - lo < 20) return src
        val scale = 255f / (hi - lo)
        val lut = IntArray(256) { ((it - lo) * scale).roundToInt().coerceIn(0, 255) }
        for (i in px.indices) {
            val c = px[i]
            px[i] = if (gray) { val v = lut[c and 255]; (0xFF shl 24) or (v shl 16) or (v shl 8) or v }
            else (0xFF shl 24) or (lut[c shr 16 and 255] shl 16) or (lut[c shr 8 and 255] shl 8) or lut[c and 255]
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        if (src != out) src.recycle()
        return out
    }

    /** Paper becomes white and shadows go away: each spot is divided by the light around it. */
    private fun magic(src: Bitmap, keepColor: Boolean, strength: Float = 1f): Bitmap {
        val w = src.width; val h = src.height
        val bw = max(4, w / 28); val bh = max(4, h / 28)
        var bg = Bitmap.createScaledBitmap(src, bw, bh, true)
        // Soften the light map twice so text does not darken it.
        val tiny = Bitmap.createScaledBitmap(bg, max(2, bw / 3), max(2, bh / 3), true)
        bg.recycle(); bg = Bitmap.createScaledBitmap(tiny, w, h, true); tiny.recycle()
        val px = IntArray(w * h); src.getPixels(px, 0, w, 0, 0, w, h)
        val bp = IntArray(w * h); bg.getPixels(bp, 0, w, 0, 0, w, h); bg.recycle()
        for (i in px.indices) {
            val c = px[i]; val b = bp[i]
            fun ch(v: Int, l: Int): Int {
                val light = max(40, l)
                val norm = (v * 245f / light).coerceAtMost(255f)
                val mixed = v + (norm - v) * strength
                // a little more contrast for ink
                val k = if (mixed < 200) mixed * 0.92f else mixed
                return k.roundToInt().coerceIn(0, 255)
            }
            val r = ch(c shr 16 and 255, b shr 16 and 255)
            val g = ch(c shr 8 and 255, b shr 8 and 255)
            val bl = ch(c and 255, b and 255)
            px[i] = if (keepColor) (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
            else { val v = (r * 299 + g * 587 + bl * 114) / 1000; (0xFF shl 24) or (v shl 16) or (v shl 8) or v }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    /** Sharp black text on white paper (adaptive, so shadows do not turn black). */
    private fun blackWhite(src: Bitmap): Bitmap {
        val w = src.width; val h = src.height
        val px = IntArray(w * h); src.getPixels(px, 0, w, 0, 0, w, h)
        val lum = IntArray(w * h) { val c = px[it]; ((c shr 16 and 255) * 299 + (c shr 8 and 255) * 587 + (c and 255) * 114) / 1000 }
        // Running totals for quick averages of any box.
        val integ = LongArray((w + 1) * (h + 1))
        for (y in 0 until h) {
            var row = 0L
            for (x in 0 until w) {
                row += lum[y * w + x]
                integ[(y + 1) * (w + 1) + (x + 1)] = integ[y * (w + 1) + (x + 1)] + row
            }
        }
        val r = max(8, min(w, h) / 24)
        for (y in 0 until h) {
            val y0 = max(0, y - r); val y1 = min(h - 1, y + r)
            for (x in 0 until w) {
                val x0 = max(0, x - r); val x1 = min(w - 1, x + r)
                val count = (x1 - x0 + 1).toLong() * (y1 - y0 + 1)
                val sum = integ[(y1 + 1) * (w + 1) + (x1 + 1)] - integ[y0 * (w + 1) + (x1 + 1)] - integ[(y1 + 1) * (w + 1) + x0] + integ[y0 * (w + 1) + x0]
                val v = if (lum[y * w + x] * count * 100 < sum * 88) 0 else 255
                px[y * w + x] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    /** The finished page picture: cut, turned and filtered, saved as JPEG. */
    fun render(page: ScanPage, out: File, quality: Int) {
        var b = decodeMax(page.source, MAX_SIDE)
        val warped = warp(b, page.quad); if (warped != b) b.recycle()
        var r = rotate(warped, page.turn)
        if (page.filter == Filter.BW) {
            // B&W needs fewer dots; this keeps memory low on big photos.
            if (max(r.width, r.height) > 2400) {
                val s = 2400f / max(r.width, r.height)
                val sc = Bitmap.createScaledBitmap(r, (r.width * s).roundToInt(), (r.height * s).roundToInt(), true)
                if (sc != r) r.recycle(); r = sc
            }
        }
        val f = applyFilter(r, page.filter); if (f != r) r.recycle()
        FileOutputStream(out).use { f.compress(Bitmap.CompressFormat.JPEG, quality, it) }
        f.recycle()
    }

    /** A quick small picture of the finished page for the screen. */
    fun preview(page: ScanPage, maxSide: Int = 1100): Bitmap {
        val b = decodeMax(page.source, maxSide)
        val warped = warp(b, page.quad); if (warped != b) b.recycle()
        val r = rotate(warped, page.turn)
        val f = applyFilter(r, page.filter); if (f != r) r.recycle()
        return f
    }
}
