package bd.shad.gold

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import kotlin.coroutines.resume

/**
 * Second way to read the BAJUS page: loads it in a hidden browser (like Chrome would), so pages that
 * check for a real browser still open. Only used from the open app, never in the background.
 */
object WebGrab {
    @SuppressLint("SetJavaScriptEnabled")
    suspend fun bajusText(ctx: Context, timeoutMs: Long = 40_000): String? = withContext(Dispatchers.Main) {
        withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                val wv = WebView(ctx.applicationContext)
                val h = Handler(Looper.getMainLooper())
                var done = false
                fun finish(t: String?) {
                    if (done) return; done = true
                    h.removeCallbacksAndMessages(null)
                    runCatching { android.webkit.CookieManager.getInstance().flush() }
                    runCatching { wv.stopLoading(); wv.destroy() }
                    if (cont.isActive) cont.resume(t)
                }
                cont.invokeOnCancellation { h.post { if (!done) { done = true; h.removeCallbacksAndMessages(null); runCatching { wv.destroy() } } } }
                wv.settings.javaScriptEnabled = true
                wv.settings.domStorageEnabled = true
                wv.settings.blockNetworkImage = true
                runCatching { android.webkit.CookieManager.getInstance().setAcceptCookie(true) }
                var tries = 0
                val poll = object : Runnable {
                    override fun run() {
                        if (done) return
                        wv.evaluateJavascript("(function(){return document.body?document.body.innerText:''})()") { raw ->
                            val txt = runCatching { JSONArray("[$raw]").getString(0) }.getOrDefault("")
                            val low = txt.lowercase()
                            if (low.contains("karat") || low.contains("ক্যারেট") || low.contains("traditional")) finish(txt)
                            else {
                                // The site may first check that this is a real browser; that takes a few seconds.
                                val checking = low.contains("verif") || low.contains("just a moment") || low.contains("checking your browser") || txt.isBlank()
                                if (++tries > (if (checking) 22 else 12)) finish(txt.ifBlank { null }) else h.postDelayed(this, 1500)
                            }
                        }
                    }
                }
                wv.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) { h.removeCallbacks(poll); h.postDelayed(poll, 1200) }

                    // If the hidden page's browser part stops, close it quietly instead of letting it take the app down.
                    override fun onRenderProcessGone(view: WebView?, detail: android.webkit.RenderProcessGoneDetail?): Boolean {
                        android.util.Log.i(TAG, "web view page stopped (crash=${detail?.didCrash()})")
                        if (!done) { done = true; h.removeCallbacksAndMessages(null); runCatching { wv.destroy() }; if (cont.isActive) cont.resume(null) }
                        return true
                    }
                }
                wv.loadUrl(Bajus.PAGES.first())
            }
        }
    }
}
