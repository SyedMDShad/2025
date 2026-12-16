package bd.shad.pdf

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Log
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

/**
 * Test build only. The emulator check starts the app with these extras:
 *  test_doc       a made-up photo of a paper goes into the scan editor
 *  test_selftest  every PDF tool is run on made-up files and each result is logged as PASS or FAIL
 */
object TestHooks {
    private const val T = "SyedPdfTest"

    fun handle(a: Activity, s: AppState, i: Intent) {
        if (i.getBooleanExtra("test_doc", false)) {
            s.scope.launch {
                val f = withContext(Dispatchers.IO) { File(a.cacheDir, "test_photo.jpg").also { save(paperPhoto(), it) } }
                s.addFiles(listOf(f), true)
            }
        }
        if (i.getBooleanExtra("test_selftest", false)) {
            s.scope.launch(Dispatchers.IO) { selfTest(a, s) }
        }
    }

    private fun save(b: Bitmap, f: File) { FileOutputStream(f).use { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }; b.recycle() }

    /** A tilted white paper with printed lines on a dark wooden-looking table. */
    fun paperPhoto(): Bitmap {
        val w = 1500; val h = 2000
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(Color.rgb(78, 52, 38))
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        // paper corners (clockwise from top-left)
        val pts = floatArrayOf(260f, 230f, 1270f, 300f, 1210f, 1760f, 190f, 1690f)
        val path = Path().apply { moveTo(pts[0], pts[1]); lineTo(pts[2], pts[3]); lineTo(pts[4], pts[5]); lineTo(pts[6], pts[7]); close() }
        p.color = Color.rgb(246, 244, 238); c.drawPath(path, p)
        // text on the paper, mapped onto the tilted sheet
        val sheet = Bitmap.createBitmap(1000, 1414, Bitmap.Config.ARGB_8888)
        Canvas(sheet).apply {
            drawColor(Color.rgb(246, 244, 238))
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 64f; typeface = Typeface.DEFAULT_BOLD }
            drawText("INVOICE 2026", 80f, 160f, tp)
            tp.textSize = 40f; tp.typeface = Typeface.DEFAULT
            listOf("SYED PDF TEST PAGE", "Total amount 1250 Taka", "Thank you for shopping", "Dhaka Bangladesh").forEachIndexed { k, t ->
                drawText(t, 80f, 300f + k * 90f, tp)
            }
        }
        val m = Matrix()
        m.setPolyToPoly(floatArrayOf(0f, 0f, 1000f, 0f, 1000f, 1414f, 0f, 1414f), 0, pts, 0, 4)
        c.drawBitmap(sheet, m, Paint(Paint.FILTER_BITMAP_FLAG))
        sheet.recycle()
        return b
    }

    private fun textPage(lines: List<String>, size: Float): Bitmap {
        val b = Bitmap.createBitmap(1240, 1754, Bitmap.Config.ARGB_8888)
        val c = Canvas(b); c.drawColor(Color.WHITE)
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = size }
        val text = lines.joinToString("\n")
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, tp, 1080).setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
        c.save(); c.translate(80f, 120f); layout.draw(c); c.restore()
        return b
    }

    /** A real typed-text PDF made with PDFBox. */
    private fun typedPdf(out: File, pages: Int) {
        PDDocument().use { d ->
            for (n in 1..pages) {
                val page = PDPage(PDRectangle.A4); d.addPage(page)
                PDPageContentStream(d, page).use { cs ->
                    cs.beginText(); cs.setFont(PDType1Font.HELVETICA_BOLD, 28f); cs.newLineAtOffset(60f, 760f)
                    cs.showText("HELLO SYED PDF PAGE $n"); cs.endText()
                }
            }
            d.save(out)
        }
    }

    private suspend fun selfTest(a: Activity, s: AppState) {
        var pass = 0; var fail = 0
        val dir = File(a.cacheDir, "selftest").apply { deleteRecursively(); mkdirs() }
        suspend fun t(name: String, block: suspend () -> String?) {
            try {
                val problem = block()
                if (problem == null) { pass++; Log.i(T, "SELFTEST PASS $name") } else { fail++; Log.e(T, "SELFTEST FAIL $name: $problem") }
            } catch (e: Throwable) { fail++; Log.e(T, "SELFTEST FAIL $name: ${e.javaClass.simpleName} ${e.message}", e) }
        }
        val typed = File(dir, "typed.pdf")
        t("make typed pdf") { typedPdf(typed, 3); if (Pdf.pageCountSafe(typed) == 3) null else "pages ${Pdf.pageCountSafe(typed)}" }

        t("find paper corners") {
            val photo = paperPhoto()
            val small = Bitmap.createScaledBitmap(photo, 675, 900, true); photo.recycle()
            val q = Scan.findPaper(small); small.recycle()
            if (q == null) return@t "no paper found"
            val want = listOf(260f to 230f, 1270f to 300f, 1210f to 1760f, 190f to 1690f).map { (x, y) -> x / 1500f to y / 2000f }
            val err = q.pts.zip(want).maxOf { (p, w) -> maxOf(abs(p.x - w.first), abs(p.y - w.second)) }
            Log.i(T, "paper corners ${q.pts.joinToString { "%.3f,%.3f".format(it.x, it.y) }} err=$err")
            if (err < 0.04f) null else "corners off by $err"
        }

        val scanned = File(dir, "scan.pdf")
        t("photos to pdf with filters") {
            val src = File(dir, "photo.jpg"); save(paperPhoto(), src)
            val small = Scan.decodeMax(src, 900); val q = Scan.findPaper(small) ?: Quad.FULL; small.recycle()
            val imgs = Filter.entries.mapIndexed { k, f ->
                File(dir, "p$k.jpg").also { Scan.render(ScanPage(k.toLong(), src, q, if (k == 1) 90 else 0, f, true), it, 85) }
            }
            Pdf.fromImages(imgs, scanned, "A4", 85)
            val n = Pdf.pageCountSafe(scanned)
            if (n == Filter.entries.size) null else "pages $n"
        }

        t("ocr english (on-device)") {
            val bmp = textPage(listOf("HELLO FROM SYED PDF", "The quick brown fox jumps"), 64f)
            val text = Ocr.read(a, bmp, "eng"); bmp.recycle()
            Log.i(T, "ocr eng: ${text.replace('\n', ' ')}")
            if (text.uppercase().contains("SYED PDF")) null else "read: $text"
        }

        t("ocr bangla + english (tesseract)") {
            val bmp = textPage(listOf("আমার সোনার বাংলা", "ঢাকা বাংলাদেশ", "SYED PDF 2026"), 72f)
            val text = Ocr.read(a, bmp, "ben+eng"); bmp.recycle()
            Log.i(T, "ocr ben: ${text.replace('\n', ' ')}")
            val bangla = text.count { it in 'ঀ'..'৿' }
            if (bangla >= 8 && text.uppercase().contains("SYED")) null else "read ($bangla bangla letters): $text"
        }

        t("typed text read") {
            val txt = Pdf.open(typed).use { d -> com.tom_roush.pdfbox.text.PDFTextStripper().getText(d) }
            if (txt.contains("HELLO SYED PDF PAGE 2")) null else "got: $txt"
        }

        val merged = File(dir, "merged.pdf")
        t("merge") { Pdf.merge(listOf(typed to null, scanned to null), merged); val n = Pdf.pageCountSafe(merged); if (n == 3 + Filter.entries.size) null else "pages $n" }

        t("split ranges") {
            val groups = Pdf.parseRanges("1, 2-3", 3)
            val outs = listOf(File(dir, "s1.pdf"), File(dir, "s2.pdf"))
            Pdf.split(typed, null, groups, outs)
            val n = outs.map { Pdf.pageCountSafe(it) }
            if (n == listOf(1, 2)) null else "pages $n"
        }
        t("bad range message") {
            try { Pdf.parseRanges("1-9", 3); "no error" } catch (e: IllegalStateException) { if (e.message == "Pages go from 1 to 3") null else e.message }
        }

        t("organize pages") {
            val out = File(dir, "org.pdf")
            Pdf.organize(typed, null, listOf(PageOp(2, 90), PageOp(0)), out)
            Pdf.open(out).use { d ->
                val rot = d.getPage(0).rotation
                d.getPage(0).rotation = 0 // read the words in their normal direction
                val first = com.tom_roush.pdfbox.text.PDFTextStripper().apply { startPage = 1; endPage = 1 }.getText(d)
                if (d.numberOfPages == 2 && rot == 90 && first.contains("PAGE 3")) null
                else "pages ${d.numberOfPages} rot $rot text ${first.replace("\n", " ").take(60)}"
            }
        }

        t("compress") {
            val big = File(dir, "big.pdf")
            val photo = File(dir, "bigphoto.jpg")
            val bb = Bitmap.createBitmap(3000, 4000, Bitmap.Config.ARGB_8888)
            Canvas(bb).apply {
                val p = Paint()
                for (y in 0 until 40) for (x in 0 until 30) { p.color = Color.rgb((x * 37 + y * 11) % 255, (y * 23) % 255, (x * 7) % 255); drawRect(x * 100f, y * 100f, x * 100f + 100, y * 100f + 100, p) }
            }
            FileOutputStream(photo).use { bb.compress(Bitmap.CompressFormat.JPEG, 97, it) }; bb.recycle()
            Pdf.fromImages(listOf(photo), big, "A4", 97)
            val out = File(dir, "small.pdf")
            val changed = Pdf.compress(big, null, "Balanced", out)
            Log.i(T, "compress ${big.length()} -> ${out.length()} changed=$changed")
            if (changed > 0 && out.length() < big.length() / 2 && Pdf.pageCountSafe(out) == 1) null else "changed=$changed ${big.length()} -> ${out.length()}"
        }

        val locked = File(dir, "locked.pdf")
        t("add password") {
            Pdf.protect(typed, null, "abc123", locked)
            if (!Pdf.isEncrypted(locked)) return@t "not encrypted"
            if (Pdf.checkPassword(locked, "wrong")) return@t "wrong password opened it"
            if (!Pdf.checkPassword(locked, "abc123")) return@t "right password failed"
            null
        }
        t("view locked file") {
            val v = openViewable(locked, "abc123")
            try { val b = v.render(0, 400); if (v.count == 3 && b.width in 395..405) null else "count ${v.count} width ${b.width}" } finally { v.close() }
        }
        t("sign locked file") {
            val sig = Bitmap.createBitmap(300, 100, Bitmap.Config.ARGB_8888)
            Canvas(sig).drawLine(10f, 80f, 290f, 20f, Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 8f; color = Color.BLUE })
            val out = File(dir, "signed.pdf")
            Pdf.stamp(locked, "abc123", 0, sig, Place(0.5f, 0.8f, 0.3f, 0.07f), out)
            if (Pdf.isEncrypted(out) && Pdf.checkPassword(out, "abc123")) null else "signed file lost its password"
        }
        t("remove password") {
            val out = File(dir, "unlocked.pdf")
            Pdf.unlock(locked, "abc123", out)
            if (!Pdf.isEncrypted(out) && Pdf.pageCountSafe(out) == 3) null else "still locked"
        }
        t("fast page pictures") {
            PageRenderer(scanned).use { r -> val b = r.render(0, 500); if (b.width in 495..505 && r.count == Filter.entries.size) null else "width ${b.width}" }
        }

        // Sample files in the library, so the screens have something to show.
        t("library add, trash, restore") {
            val (id1, f1) = s.store.newFile(); typed.copyTo(f1, true)
            val d1 = s.store.add(id1, "Test typed PDF")
            val (id2, f2) = s.store.newFile(); scanned.copyTo(f2, true)
            s.store.add(id2, "Test scanned PDF")
            val (id3, f3) = s.store.newFile(); locked.copyTo(f3, true)
            val d3 = s.store.add(id3, "Test locked PDF")
            s.store.trash(d1.id)
            val inTrash = s.store.trashed().any { it.id == d1.id }
            s.store.restore(d1.id)
            when {
                !inTrash -> "not in trash"
                s.store.active().none { it.id == d1.id } -> "not restored"
                !d3.locked -> "locked file not marked"
                d1.pages != 3 -> "pages ${d1.pages}"
                else -> null
            }
        }
        Log.i(T, "SELFTEST DONE pass=$pass fail=$fail")
    }

    @Suppress("unused") private fun decode(f: File): Bitmap? = BitmapFactory.decodeFile(f.absolutePath)
}
