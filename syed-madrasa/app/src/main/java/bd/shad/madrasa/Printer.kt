package bd.shad.madrasa

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.print.PrintAttributes
import android.print.PrintManager
import android.util.Log
import android.view.View
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.ByteArrayInputStream
import java.io.File

/**
 * Opens a paper in Android's print window, where it can also be saved as a PDF. The fonts and photos come from this phone,
 * so papers look the same everywhere and nothing goes over the internet.
 */
object Printer {
    /** Kept while the print window needs it. */
    private var web: WebView? = null
    private const val HOME = "https://madrasa.app/"
    private const val LOAD = "(function(){window.ok=0;var i=Array.from(document.images).map(function(x){return x.decode().catch(function(){})});Promise.all(Array.from(document.fonts).map(function(f){return f.load().catch(function(){})}).concat(i)).then(function(){window.ok=1})})()"

    @SuppressLint("SetJavaScriptEnabled")
    fun print(act: Activity, name: String, html: String, landscape: Boolean, again: Boolean = true, failed: () -> Unit) {
        val w = WebView(act); web = w; val photos = File(act.filesDir, "photos"); val main = Handler(Looper.getMainLooper())
        w.settings.javaScriptEnabled = true // only for the line above; the papers hold no script and every word in them is escaped
        w.settings.allowFileAccess = false; w.settings.allowContentAccess = false; w.settings.safeBrowsingEnabled = false // nothing here comes from the internet
        // a hidden page may be put to sleep by the phone when memory is short; this one is needed
        w.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
        var began = false; var over = false; val page = html.toByteArray()
        fun say(x: String) = Log.i("MadrasaPrint", "$name: $x")
        fun giveUp(why: String) { if (over) return; over = true; say(why); if (web === w) web = null; runCatching { w.destroy() }
            if (again && !act.isFinishing && !act.isDestroyed) print(act, name, html, landscape, false, failed) else failed() }
        fun open() { if (over) return; over = true; say("opens"); runCatching {
            val at = PrintAttributes.Builder().setMediaSize(if (landscape) PrintAttributes.MediaSize.ISO_A4.asLandscape() else PrintAttributes.MediaSize.ISO_A4.asPortrait()).setColorMode(PrintAttributes.COLOR_MODE_COLOR).setMinMargins(PrintAttributes.Margins.NO_MARGINS).build()
            act.getSystemService(PrintManager::class.java).print("Madrasa - $name", w.createPrintDocumentAdapter(name), at)
        }.onFailure { say("$it"); failed() } }
        fun wait(left: Int) { w.evaluateJavascript("window.ok") { r -> if (over) return@evaluateJavascript; if (r == "1" || left == 0) { if (!act.isFinishing && !act.isDestroyed) open() } else main.postDelayed({ wait(left - 1) }, 60) } }
        w.webViewClient = object : WebViewClient() {
            // The paper itself is answered here too. Handed over as data, newer WebViews ask for it by a data: address, which
            // was refused below, and the print window then showed an error page.
            override fun shouldInterceptRequest(view: WebView, req: WebResourceRequest): WebResourceResponse {
                if (req.isForMainFrame) return WebResourceResponse("text/html", "utf-8", 200, "OK", emptyMap(), ByteArrayInputStream(page))
                val path = req.url.path.orEmpty().removePrefix("/"); val file = path.substringAfter('/')
                val found = if (!req.url.toString().startsWith(HOME) || file.contains("..") || file.contains('/')) null else runCatching {
                    when (path.substringBefore('/')) { "fonts" -> "font/woff2" to act.assets.open("fonts/$file"); "photos" -> "image/jpeg" to File(photos, file).inputStream(); else -> null } }.getOrNull()
                return if (found == null) WebResourceResponse("text/plain", "utf-8", 404, "Not here", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                else WebResourceResponse(found.first, null, 200, "OK", mapOf("Access-Control-Allow-Origin" to "*"), found.second)
            }
            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest) = true
            override fun onReceivedError(view: WebView, req: WebResourceRequest, error: WebResourceError) { if (req.isForMainFrame) giveUp("page error ${error.errorCode}") }
            override fun onReceivedHttpError(view: WebView, req: WebResourceRequest, answer: WebResourceResponse) { if (req.isForMainFrame) giveUp("page answer ${answer.statusCode}") }
            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean { giveUp("page process gone"); return true }
            override fun onPageFinished(view: WebView, url: String?) { if (!began && !over) { began = true; say("page ready"); w.evaluateJavascript(LOAD) { wait(80) } } }
        }
        w.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1400, View.MeasureSpec.EXACTLY)); w.layout(0, 0, 1000, 1400)
        w.loadUrl(HOME + "paper"); main.postDelayed({ giveUp("no answer in time") }, 12000)
    }
}
