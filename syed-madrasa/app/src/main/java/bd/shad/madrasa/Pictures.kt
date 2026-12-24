package bd.shad.madrasa

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.print.PrintHelper
import java.io.File
import java.io.OutputStream

/** Photos of people, and the posters and seals that are saved, shared or printed. */
object Pictures {
    fun dir(ctx: Context) = File(ctx.filesDir, "photos").apply { mkdirs() }

    /** Copies a picked photo into the app, made small, so it stays even when the original is deleted. */
    fun keep(ctx: Context, uri: Uri): String {
        val bmp = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { dec, info, _ ->
            val s = 800f / maxOf(info.size.width, info.size.height)
            if (s < 1f) dec.setTargetSize((info.size.width * s).toInt().coerceAtLeast(1), (info.size.height * s).toInt().coerceAtLeast(1))
            dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val name = "photo_${System.currentTimeMillis()}.jpg"; val tmp = File(dir(ctx), "$name.tmp")
        tmp.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        if (!tmp.renameTo(File(dir(ctx), name))) error("The photo could not be saved")
        return name
    }
    fun load(ctx: Context, name: String, px: Int): Bitmap? {
        val f = File(dir(ctx), name); if (!f.exists()) return null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, o)
        var s = 1; while (minOf(o.outWidth, o.outHeight) / (s * 2) >= px) s *= 2
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })
    }

    private fun safe(name: String) = name.replace(Regex("[\\\\/:*?\"<>|\\n]"), " ").trim().take(60).ifBlank { "Madrasa" }
    private fun pdf(bmp: Bitmap, a4: Boolean, out: OutputStream) {
        val doc = PdfDocument(); val (w, h) = if (a4) 595 to 842 else (bmp.width * 0.6f).toInt() to (bmp.height * 0.6f).toInt()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, 1).create()); page.canvas.drawBitmap(bmp, null, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG)); doc.finishPage(page)
        doc.writeTo(out); doc.close()
    }
    /** Puts a file into Pictures or Downloads; a half written one is taken away again. */
    private fun store(ctx: Context, name: String, mime: String, write: (OutputStream) -> Unit) {
        val pic = mime.startsWith("image"); val r = ctx.contentResolver
        val v = ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, name); put(MediaStore.MediaColumns.MIME_TYPE, mime); put(MediaStore.MediaColumns.RELATIVE_PATH, (if (pic) Environment.DIRECTORY_PICTURES else Environment.DIRECTORY_DOWNLOADS) + "/Madrasa"); put(MediaStore.MediaColumns.IS_PENDING, 1) }
        val uri = r.insert(if (pic) MediaStore.Images.Media.EXTERNAL_CONTENT_URI else MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: error("The phone gave no place for it")
        try { r.openOutputStream(uri)!!.use(write); r.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null) } catch (e: Throwable) { r.delete(uri, null, null); throw e }
    }
    /** Slow part, off the main thread. Gives back what to say, or an action to do on the main thread. */
    fun save(ctx: Context, bmp: Bitmap, name: String, what: String, a4: Boolean): String {
        val n = safe(name) + " " + System.currentTimeMillis() / 1000
        return if (what == "pdf") { store(ctx, "$n.pdf", "application/pdf") { pdf(bmp, a4, it) }; "Saved in Downloads, Madrasa" } else { store(ctx, "$n.png", "image/png") { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }; "Saved in Pictures, Madrasa" }
    }
    fun shareFile(ctx: Context, bmp: Bitmap, name: String): File { val d = File(ctx.cacheDir, "share").apply { mkdirs(); listFiles()?.forEach { it.delete() } }; return File(d, safe(name) + ".png").also { f -> f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } } }
    fun share(act: Activity, f: File) {
        val uri = FileProvider.getUriForFile(act, act.packageName + ".files", f)
        act.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = android.content.ClipData.newRawUri("", uri) }, "Share"))
    }
    fun print(act: Activity, bmp: Bitmap, name: String) = PrintHelper(act).apply { scaleMode = PrintHelper.SCALE_MODE_FIT; orientation = if (bmp.width > bmp.height) PrintHelper.ORIENTATION_LANDSCAPE else PrintHelper.ORIENTATION_PORTRAIT }.printBitmap("Madrasa - ${safe(name)}", bmp)
}
