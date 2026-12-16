package bd.shad.fatwa

import android.util.Log
import java.net.HttpURLConnection
import java.net.URL

const val TAG = "SyedFatwa"

class HttpError(val code: Int, val body: String) : Exception("Server answered $code")

/** Plain web reading. Works the same with a VPN on (it goes through the phone's normal network). */
object Net {
    /** The phone's own browser name, so sites treat the app like Chrome. */
    @Volatile var webUa: String? = null
    private const val FALLBACK_UA =
        "Mozilla/5.0 (Linux; Android 14; SM-S938B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    fun ua(): String = webUa ?: FALLBACK_UA

    fun get(url: String, timeoutMs: Int = 20000): String {
        var u = url
        var hops = 0
        while (true) {
            val c = URL(u).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = timeoutMs; c.readTimeout = timeoutMs
            c.setRequestProperty("User-Agent", ua())
            c.setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            c.setRequestProperty("Accept-Language", "bn-BD,bn;q=0.9,en;q=0.7")
            runCatching { android.webkit.CookieManager.getInstance().getCookie(u) }.getOrNull()
                ?.takeIf { it.isNotBlank() }?.let { c.setRequestProperty("Cookie", it) }
            try {
                val code = c.responseCode
                if (code in 300..399 && hops < 6) {
                    val loc = c.getHeaderField("Location") ?: throw HttpError(code, "")
                    u = URL(URL(u), loc).toString(); hops++; continue
                }
                val stream = if (code in 200..299) c.inputStream else c.errorStream
                val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
                val cs = Regex("charset=([\\w-]+)", RegexOption.IGNORE_CASE).find(c.contentType ?: "")?.groupValues?.get(1)
                val text = String(bytes, runCatching { charset(cs ?: "UTF-8") }.getOrDefault(Charsets.UTF_8))
                if (code !in 200..299) throw HttpError(code, text.take(4000))
                return text
            } finally { c.disconnect() }
        }
    }

    fun enc(s: String): String = java.net.URLEncoder.encode(s, "UTF-8")

    fun log(msg: String) { Log.i(TAG, msg) }
}
