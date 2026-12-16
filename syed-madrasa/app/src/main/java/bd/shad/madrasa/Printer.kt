package bd.shad.madrasa

import android.annotation.SuppressLint
import android.print.PrintAttributes
import android.print.PrintManager
import android.util.Base64
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.File

/**
 * Prints a page made in HTML. Android's print screen also has "Save as PDF", so every
 * printout can be kept or sent as a PDF too. Bangla text uses the phone's own Bangla font.
 */
object Printer {
    private var web: WebView? = null

    @SuppressLint("SetJavaScriptEnabled")
    fun print(job: String, html: String, landscape: Boolean = false) {
        val act = Ui.act
        val w = WebView(act)
        web = w
        var done = false
        w.settings.javaScriptEnabled = false
        w.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String?) {
                if (done) return
                done = true
                val pm = act.getSystemService(PrintManager::class.java)
                val adapter = view.createPrintDocumentAdapter(job)
                val attrs = PrintAttributes.Builder()
                    .setMediaSize(if (landscape) PrintAttributes.MediaSize.ISO_A4.asLandscape() else PrintAttributes.MediaSize.ISO_A4)
                    .build()
                runCatching { pm.print("SYED Madrasa - $job", adapter, attrs) }.onFailure { Ui.toast("Printing is not available on this phone") }
            }
        }
        w.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
    }

    fun photoData(file: String): String {
        if (file.isBlank()) return ""
        val f = File(Db.photoDir, file)
        if (!f.exists()) return ""
        return "data:image/jpeg;base64," + Base64.encodeToString(f.readBytes(), Base64.NO_WRAP)
    }
}

/** Escapes text for HTML and keeps line breaks. */
fun esc(s: String): String = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("\n", "<br>")
