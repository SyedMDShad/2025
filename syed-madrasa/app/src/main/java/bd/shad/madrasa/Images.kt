package bd.shad.madrasa

import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.print.PrintHelper
import java.io.File

/** Saves, shares and prints pictures made in the app (posters, seals). */
object Images {
    private fun safe(name: String) = name.replace(Regex("[\\\\/:*?\"<>|]"), " ").trim().take(60).ifBlank { "SYED Madrasa" }

    fun savePng(bmp: Bitmap, name: String): Boolean = runCatching {
        val cv = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, safe(name) + " " + System.currentTimeMillis() / 1000 + ".png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/SYED Madrasa")
        }
        val r = Ui.act.contentResolver
        val uri = r.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv) ?: error("no uri")
        r.openOutputStream(uri)!!.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        true
    }.getOrDefault(false)

    /** One-page PDF. A4 pictures go on an A4 page; others keep their own shape. */
    fun pdfFile(bmp: Bitmap, a4: Boolean): File {
        val doc = PdfDocument()
        val (pw, ph) = if (a4) 595 to 842 else (bmp.width * 0.6f).toInt() to (bmp.height * 0.6f).toInt()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(pw, ph, 1).create())
        page.canvas.drawBitmap(bmp, null, Rect(0, 0, pw, ph), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
        doc.finishPage(page)
        val f = File(File(Ui.act.cacheDir, "share").apply { mkdirs() }, "poster.pdf")
        f.outputStream().use { doc.writeTo(it) }
        doc.close()
        return f
    }

    fun savePdf(bmp: Bitmap, name: String, a4: Boolean): Boolean = runCatching {
        val src = pdfFile(bmp, a4)
        val cv = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, safe(name) + " " + System.currentTimeMillis() / 1000 + ".pdf")
            put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/SYED Madrasa")
        }
        val r = Ui.act.contentResolver
        val uri = r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv) ?: error("no uri")
        r.openOutputStream(uri)!!.use { o -> src.inputStream().use { it.copyTo(o) } }
        true
    }.getOrDefault(false)

    fun share(bmp: Bitmap, name: String) {
        runCatching {
            val f = File(File(Ui.act.cacheDir, "share").apply { mkdirs() }, safe(name) + ".png")
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val uri = FileProvider.getUriForFile(Ui.act, Ui.act.packageName + ".files", f)
            val i = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            Ui.act.startActivity(Intent.createChooser(i, "Share"))
        }.onFailure { Ui.toast("Could not share the picture") }
    }

    fun sharePdf(bmp: Bitmap, a4: Boolean) {
        runCatching {
            val f = pdfFile(bmp, a4)
            val uri = FileProvider.getUriForFile(Ui.act, Ui.act.packageName + ".files", f)
            val i = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            Ui.act.startActivity(Intent.createChooser(i, "Share PDF"))
        }.onFailure { Ui.toast("Could not make the PDF") }
    }

    fun print(bmp: Bitmap, name: String) {
        runCatching {
            PrintHelper(Ui.act).apply { scaleMode = PrintHelper.SCALE_MODE_FIT }.printBitmap("SYED Madrasa - $name", bmp)
        }.onFailure { Ui.toast("Printing is not available on this phone") }
    }
}
