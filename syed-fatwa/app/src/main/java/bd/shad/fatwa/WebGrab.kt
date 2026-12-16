package bd.shad.fatwa

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import kotlin.coroutines.resume

/**
 * Second way to read a page: opens it in a hidden browser (like Chrome would), so pages that first check
 * for a real browser still open. Gives back the page's HTML. Only used while the app is open.
 */
object WebGrab {
    @Volatile var appCtx: Context? = null

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun html(url: String, timeoutMs: Long = 35_000): String? {
        val ctx = appCtx ?: return null
        return withContext(Dispatchers.Main) {
            withTimeoutOrNull(timeoutMs) {
                suspendCancellableCoroutine { cont ->
                    val wv = runCatching { WebView(ctx) }.getOrNull()
                    if (wv == null) { cont.resume(null); return@suspendCancellableCoroutine }
                    val h = Handler(Looper.getMainLooper())
                    var done = false
                    fun finish(t: String?) {
                        if (done) return; done = true
                        h.removeCallbacksAndMessages(null)
                        runCatching { CookieManager.getInstance().flush() }
                        runCatching { wv.stopLoading(); wv.destroy() }
                        if (cont.isActive) cont.resume(t)
                    }
                    cont.invokeOnCancellation { h.post { if (!done) { done = true; h.removeCallbacksAndMessages(null); runCatching { wv.destroy() } } } }
                    wv.settings.javaScriptEnabled = true
                    wv.settings.domStorageEnabled = true
                    wv.settings.blockNetworkImage = true
                    runCatching { CookieManager.getInstance().setAcceptCookie(true) }
                    var tries = 0
                    val poll = object : Runnable {
                        override fun run() {
                            if (done) return
                            wv.evaluateJavascript("(function(){return document.documentElement?document.documentElement.outerHTML:''})()") { raw ->
                                val html = runCatching { JSONArray("[$raw]").getString(0) }.getOrDefault("")
                                val wall = html.isBlank() || Parse.isWall(html)
                                if (!wall && html.length > 2000) finish(html)
                                else if (++tries > (if (wall) 18 else 8)) finish(html.takeIf { !wall && it.isNotBlank() })
                                else h.postDelayed(this, 1500)
                            }
                        }
                    }
                    wv.webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, u: String?) { if (!done) { h.removeCallbacks(poll); h.postDelayed(poll, 1000) } }
                        // No internet or the site is down: give up at once, never read the browser's error page.
                        override fun onReceivedError(view: WebView?, req: android.webkit.WebResourceRequest?, err: android.webkit.WebResourceError?) {
                            if (req?.isForMainFrame == true) { Net.log("web view error: ${err?.description}"); finish(null) }
                        }
                        override fun onRenderProcessGone(view: WebView?, detail: android.webkit.RenderProcessGoneDetail?): Boolean {
                            Net.log("web view page stopped (crash=${detail?.didCrash()})")
                            if (!done) { done = true; h.removeCallbacksAndMessages(null); runCatching { wv.destroy() }; if (cont.isActive) cont.resume(null) }
                            return true
                        }
                    }
                    wv.loadUrl(url)
                }
            }
        }
    }
}
