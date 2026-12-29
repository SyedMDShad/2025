package com.shad.photosearch

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.view.View
import androidx.print.PrintHelper
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File
import java.io.FileOutputStream

/** Paper: pictures and PDFs to any printer the phone can see. The page with printers, copies and sizes is the one of Android. */
object Paperwork {
    fun pdf(a: Context, name: String, page: PrintAttributes? = null, open: () -> java.io.InputStream?) { a.getSystemService(PrintManager::class.java).print(name, object : PrintDocumentAdapter() {
        override fun onLayout(o: PrintAttributes?, n: PrintAttributes?, s: CancellationSignal?, r: LayoutResultCallback, x: Bundle?) { if (s?.isCanceled == true) r.onLayoutCancelled() else r.onLayoutFinished(PrintDocumentInfo.Builder(name).setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build(), true) }
        override fun onWrite(p: Array<out PageRange>?, to: ParcelFileDescriptor, s: CancellationSignal?, r: WriteResultCallback) { bg { try { (open() ?: error("gone")).use { i -> FileOutputStream(to.fileDescriptor).use { i.copyTo(it) } }; r.onWriteFinished(arrayOf(PageRange.ALL_PAGES)) } catch (e: Exception) { r.onWriteFailed("The file could not be read") } } } }, page) }
    fun picture(a: Host, u: Uri) { bg { val b = try { Tools.load(a.applicationContext, u, 3600) } catch (_: Throwable) { null }; ui { if (a.isDestroyed) return@ui; if (b == null) a.toast("This picture cannot be opened") else PrintHelper(a).apply { scaleMode = PrintHelper.SCALE_MODE_FIT }.printBitmap("Picture", b) } } }
    fun file(a: Host, f: File) = pdf(a, f.name) { f.inputStream() }
}

class PaperPage(private val a: MainActivity) : Screen {
    override val title = "Paper printer"; override val tag = "paper"; private val box = vbox(a); override val view: View = scroll(a, box)
    override fun start() { box.removeAllViews(); box.addView(Ui.card(a).apply { addView(Ui.title(a, "What goes on paper?")); addView(tiles(a, tile(a, "image", "A picture", true) { Pick.one(a) { u -> Paperwork.picture(a, u) } }, tile(a, "print", "A PDF", false) { a.ask(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/pdf")) { r -> r.data?.data?.let { u -> val app = a.applicationContext; Paperwork.pdf(a, "PDF") { app.contentResolver.openInputStream(u) } } } }, tile(a, "apps", "Many pictures", false) { a.open("New PDF", BuildPage(a, first = "pictures")) }))
        addView(Ui.label(a, "Any Wi-Fi printer near the phone shows up on the next page. Many pictures become a PDF first; print it from its page.", 13f, Ui.muted).apply { setLineSpacing(0f, 1.15f) }) }) }
}
