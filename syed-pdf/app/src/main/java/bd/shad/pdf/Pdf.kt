package bd.shad.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Log
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.rendering.PDFRenderer
import com.tom_roush.pdfbox.util.Matrix
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile

class WrongPasswordException : Exception("Wrong password")

/** One step of the page organizer: take page [index] of the source and turn it by [turn] degrees more. */
data class PageOp(val index: Int, val turn: Int = 0)

/** Where a picture goes on a page: left/top/width/height as parts (0..1) of the page as you see it. */
data class Place(val x: Float, val y: Float, val w: Float, val h: Float)

/** All PDF work, on the phone, with PDFBox. Every function writes a new file and never changes its input. */
object Pdf {
    private lateinit var tmpDir: File
    @Volatile private var ready = false

    fun init(ctx: Context) {
        if (ready) return
        PDFBoxResourceLoader.init(ctx.applicationContext)
        tmpDir = File(ctx.cacheDir, "pdfbox").apply { mkdirs() }
        ready = true
    }

    private fun mem(): MemoryUsageSetting = MemoryUsageSetting.setupMixed(48L * 1024 * 1024).setTempDir(tmpDir)

    fun open(f: File, password: String? = null): PDDocument = try {
        PDDocument.load(f, password ?: "", mem())
    } catch (e: InvalidPasswordException) {
        throw WrongPasswordException()
    }

    private fun saveAtomic(doc: PDDocument, out: File) {
        val tmp = File(out.parentFile, out.name + ".part")
        doc.save(tmp)
        if (out.exists()) out.delete()
        if (!tmp.renameTo(out)) { tmp.copyTo(out, overwrite = true); tmp.delete() }
    }

    // ---------------------------------------------------------------- facts about a file

    /** True when the file needs a password to open. */
    fun isEncrypted(f: File): Boolean {
        if (!f.exists() || f.length() == 0L) return false
        if (!mentionsEncrypt(f)) return false
        return try { open(f).close(); false } catch (e: WrongPasswordException) { true } catch (e: Exception) { false }
    }

    private fun mentionsEncrypt(f: File): Boolean = try {
        RandomAccessFile(f, "r").use { r ->
            val len = r.length()
            val chunk = 256 * 1024L
            fun scan(from: Long, n: Long): Boolean {
                val b = ByteArray(n.toInt()); r.seek(from); r.readFully(b)
                return String(b, Charsets.ISO_8859_1).contains("/Encrypt")
            }
            if (len <= chunk * 2) scan(0, len) else scan(len - chunk, chunk) || scan(0, chunk)
        }
    } catch (e: Exception) { true }

    fun pageCountSafe(f: File): Int {
        if (!f.exists()) return 0
        try {
            ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).use { fd -> PdfRenderer(fd).use { return it.pageCount } }
        } catch (e: Exception) { /* try PDFBox below */ }
        return try { open(f).use { it.numberOfPages } } catch (e: Exception) { 0 }
    }

    fun pageCount(f: File, password: String?): Int = open(f, password).use { it.numberOfPages }

    // ---------------------------------------------------------------- make PDFs

    /** Pictures (JPEG or PNG files) become pages. pageSize: A4, Letter or Fit (page as big as the picture). */
    fun fromImages(images: List<File>, out: File, pageSize: String, jpegQuality: Int) {
        PDDocument().use { doc ->
            for (img in images) {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(img.absolutePath, o)
                val iw = o.outWidth.toFloat(); val ih = o.outHeight.toFloat()
                if (iw <= 0 || ih <= 0) continue
                val bytes = jpegBytes(img, jpegQuality)
                val ximg = JPEGFactory.createFromByteArray(doc, bytes)
                val landscape = iw > ih
                val box = when (pageSize) {
                    "Letter" -> if (landscape) PDRectangle(792f, 612f) else PDRectangle(612f, 792f)
                    "A4" -> if (landscape) PDRectangle(842f, 595f) else PDRectangle(595f, 842f)
                    else -> { // Fit: picture fills the page, page width like A4
                        val w = if (landscape) 842f else 595f
                        PDRectangle(w, w * ih / iw)
                    }
                }
                val page = PDPage(box)
                doc.addPage(page)
                val margin = if (pageSize == "Fit") 0f else 18f
                val maxW = box.width - margin * 2; val maxH = box.height - margin * 2
                val s = minOf(maxW / iw, maxH / ih)
                val dw = iw * s; val dh = ih * s
                PDPageContentStream(doc, page).use { cs ->
                    cs.drawImage(ximg, (box.width - dw) / 2f, (box.height - dh) / 2f, dw, dh)
                }
            }
            if (doc.numberOfPages == 0) error("No pictures could be read")
            saveAtomic(doc, out)
        }
    }

    /** JPEG bytes for a picture file: kept as is when already JPEG, else re-saved. */
    private fun jpegBytes(img: File, q: Int): ByteArray {
        val head = ByteArray(3)
        img.inputStream().use { it.read(head) }
        val isJpeg = head[0] == 0xFF.toByte() && head[1] == 0xD8.toByte()
        if (isJpeg) return img.readBytes()
        val bmp = BitmapFactory.decodeFile(img.absolutePath) ?: error("Picture could not be read")
        val flat = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
        Canvas(flat).apply { drawColor(Color.WHITE); drawBitmap(bmp, 0f, 0f, null) }
        bmp.recycle()
        return ByteArrayOutputStream().use { flat.compress(Bitmap.CompressFormat.JPEG, q, it); flat.recycle(); it.toByteArray() }
    }

    // ---------------------------------------------------------------- merge, split, organize

    /** Joins files in the given order. Each pair is (file, password or null). */
    fun merge(inputs: List<Pair<File, String?>>, out: File) {
        PDDocument().use { dest ->
            val opened = mutableListOf<PDDocument>()
            try {
                for ((f, pw) in inputs) {
                    val src = open(f, pw)
                    opened += src
                    if (src.isEncrypted) src.isAllSecurityToBeRemoved = true
                    for (p in src.pages) dest.importPage(p)
                }
                saveAtomic(dest, out)
            } finally { opened.forEach { runCatching { it.close() } } }
        }
    }

    /** Makes one new file for each list of page numbers (0-based). */
    fun split(src: File, password: String?, groups: List<List<Int>>, outs: List<File>) {
        open(src, password).use { s ->
            if (s.isEncrypted) s.isAllSecurityToBeRemoved = true
            groups.forEachIndexed { gi, pages ->
                PDDocument().use { d ->
                    for (i in pages) if (i in 0 until s.numberOfPages) d.importPage(s.getPage(i))
                    saveAtomic(d, outs[gi])
                }
            }
        }
    }

    /** New order, turns and removed pages in one go. */
    fun organize(src: File, password: String?, ops: List<PageOp>, out: File) {
        open(src, password).use { d ->
            val wasLocked = d.isEncrypted && password != null
            val all = (0 until d.numberOfPages).map { d.getPage(it) }
            // Copy values the page takes from its parent onto the page itself, so moving it keeps its look.
            for (p in all) {
                runCatching { p.mediaBox = p.mediaBox }
                runCatching { p.cropBox = p.cropBox }
                runCatching { p.resources?.let { r -> p.resources = r } }
                runCatching { p.rotation = p.rotation }
            }
            val chosen = ops.map { op -> all[op.index].also { p -> p.rotation = ((p.rotation + op.turn) % 360 + 360) % 360 } }
            for (p in all) d.pages.remove(p)
            for (p in chosen) d.addPage(p)
            if (wasLocked) protectOpen(d, password!!) else if (d.isEncrypted) d.isAllSecurityToBeRemoved = true
            saveAtomic(d, out)
        }
    }

    /** Parses "1-3, 5, 8-10" into page groups (0-based). Throws with a clear message when wrong. */
    fun parseRanges(text: String, pageCount: Int): List<List<Int>> {
        val parts = text.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) error("Type the pages, for example 1-3, 5")
        return parts.map { p ->
            val m = Regex("^(\\d+)\\s*[-–]\\s*(\\d+)$").find(p)
            val (a, b) = if (m != null) m.groupValues[1].toInt() to m.groupValues[2].toInt()
            else (p.toIntOrNull() ?: error("\"$p\" is not a page number")).let { it to it }
            if (a < 1 || b < 1 || a > pageCount || b > pageCount) error("Pages go from 1 to $pageCount")
            if (a <= b) (a - 1..b - 1).toList() else (a - 1 downTo b - 1).toList()
        }
    }

    // ---------------------------------------------------------------- compress

    data class Squeeze(val maxSide: Int, val quality: Int)
    val SQUEEZE = mapOf("Light" to Squeeze(2200, 82), "Balanced" to Squeeze(1600, 68), "Strong" to Squeeze(1100, 52))

    /** Re-saves pictures inside the PDF smaller. Returns how many pictures were made smaller. */
    fun compress(src: File, password: String?, level: String, out: File): Int {
        val sq = SQUEEZE[level] ?: SQUEEZE.getValue("Balanced")
        var changed = 0
        open(src, password).use { d ->
            val wasLocked = d.isEncrypted && password != null
            val seen = HashSet<Any>()
            fun walk(res: PDResources?, depth: Int) {
                if (res == null || depth > 3) return
                for (name in res.xObjectNames.toList()) {
                    val x = try { res.getXObject(name) } catch (e: Exception) { null } ?: continue
                    if (!seen.add(x.cosObject)) continue
                    when (x) {
                        is PDImageXObject -> {
                            val small = shrink(d, x, sq) ?: continue
                            res.put(name, small); changed++
                        }
                        is PDFormXObject -> walk(x.resources, depth + 1)
                    }
                }
            }
            for (p in d.pages) walk(p.resources, 0)
            if (wasLocked) protectOpen(d, password!!) else if (d.isEncrypted) d.isAllSecurityToBeRemoved = true
            saveAtomic(d, out)
        }
        return changed
    }

    private fun shrink(d: PDDocument, img: PDImageXObject, sq: Squeeze): PDImageXObject? {
        return try {
            if (img.cosObject.containsKey(COSName.SMASK) || img.isStencil) return null // see-through parts would turn black
            val w = img.width; val h = img.height
            if (w * h < 120 * 120) return null
            val bmp = img.image ?: return null
            val scale = minOf(1f, sq.maxSide.toFloat() / maxOf(w, h))
            val sw = maxOf(1, (w * scale).toInt()); val sh = maxOf(1, (h * scale).toInt())
            val flat = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888)
            Canvas(flat).apply {
                drawColor(Color.WHITE)
                drawBitmap(bmp, null, android.graphics.Rect(0, 0, sw, sh), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
            }
            bmp.recycle()
            val bytes = ByteArrayOutputStream().use { flat.compress(Bitmap.CompressFormat.JPEG, sq.quality, it); it.toByteArray() }
            flat.recycle()
            val oldLen = img.cosObject.length
            if (oldLen in 1..bytes.size.toLong()) return null // already smaller
            JPEGFactory.createFromByteArray(d, bytes)
        } catch (e: Throwable) {
            Log.w(TAG, "picture skipped", e); null
        }
    }

    // ---------------------------------------------------------------- password

    private fun protectOpen(d: PDDocument, password: String) {
        val policy = StandardProtectionPolicy(password, password, AccessPermission())
        policy.encryptionKeyLength = 256
        d.protect(policy)
    }

    fun protect(src: File, oldPassword: String?, newPassword: String, out: File) {
        open(src, oldPassword).use { d ->
            if (d.isEncrypted) d.isAllSecurityToBeRemoved = true
            protectOpen(d, newPassword)
            saveAtomic(d, out)
        }
    }

    fun unlock(src: File, password: String, out: File) {
        open(src, password).use { d ->
            d.isAllSecurityToBeRemoved = true
            saveAtomic(d, out)
        }
    }

    /** True when the password opens the file. */
    fun checkPassword(src: File, password: String): Boolean = try { open(src, password).close(); true } catch (e: WrongPasswordException) { false }

    // ---------------------------------------------------------------- signature or stamp

    /** Puts a picture (with see-through parts) on page [pageIndex] at [place]. */
    fun stamp(src: File, password: String?, pageIndex: Int, picture: Bitmap, place: Place, out: File) {
        open(src, password).use { d ->
            val wasLocked = d.isEncrypted && password != null
            if (d.isEncrypted) d.isAllSecurityToBeRemoved = true
            val page = d.getPage(pageIndex)
            val ximg = LosslessFactory.createFromImage(d, picture)
            val cb = page.cropBox
            val w = cb.width; val h = cb.height
            val rot = ((page.rotation % 360) + 360) % 360
            val dispW = if (rot == 90 || rot == 270) h else w
            val dispH = if (rot == 90 || rot == 270) w else h
            // Corners of the picture on the page as you see it (points, top-left origin).
            val left = place.x * dispW; val top = place.y * dispH
            val pw = place.w * dispW; val ph = place.h * dispH
            fun toUser(dx: Float, dy: Float): Pair<Float, Float> = when (rot) {
                90 -> dy to dx
                180 -> (w - dx) to dy
                270 -> (w - dy) to (h - dx)
                else -> dx to (h - dy)
            }
            val o = toUser(left, top + ph)            // bottom-left of the picture
            val xr = toUser(left + pw, top + ph)      // bottom-right
            val yt = toUser(left, top)                // top-left
            val m = Matrix(xr.first - o.first, xr.second - o.second, yt.first - o.first, yt.second - o.second,
                o.first + cb.lowerLeftX, o.second + cb.lowerLeftY)
            PDPageContentStream(d, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                cs.drawImage(ximg, m)
            }
            if (wasLocked) protectOpen(d, password!!)
            saveAtomic(d, out)
        }
    }

    // ---------------------------------------------------------------- pictures of pages

    /** Page as a picture with PDFBox (used for locked files and when the phone's own reader fails). */
    fun renderBox(src: File, password: String?, pageIndex: Int, widthPx: Int): Bitmap = open(src, password).use { d ->
        val page = d.getPage(pageIndex)
        val rot = page.rotation % 180 != 0
        val pts = if (rot) page.cropBox.height else page.cropBox.width
        val scale = (widthPx / pts).coerceIn(0.1f, 6f)
        PDFRenderer(d).renderImage(pageIndex, scale)
    }

    /** Copy of a locked file without the password, for showing it on screen (kept in cache only). */
    fun openCopy(src: File, password: String, out: File) = unlock(src, password, out)
}

/** Fast page pictures with Android's own PDF reader. One page at a time, as Android needs. */
class PageRenderer(private val file: File) : AutoCloseable {
    private val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val r = try { PdfRenderer(fd) } catch (e: Exception) { fd.close(); throw e }
    private val lock = Mutex()
    val count: Int get() = r.pageCount

    /** Width/height of each page in points. */
    fun sizes(): List<Pair<Int, Int>> = (0 until r.pageCount).map { i -> r.openPage(i).use { it.width to it.height } }

    suspend fun render(index: Int, widthPx: Int): Bitmap = lock.withLock {
        r.openPage(index).use { p ->
            val w = widthPx.coerceIn(64, 4096)
            val h = (w.toFloat() * p.height / p.width).toInt().coerceIn(64, 6000)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(Color.WHITE)
            p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bmp
        }
    }

    override fun close() { runCatching { r.close() }; runCatching { fd.close() } }
}
