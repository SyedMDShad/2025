package bd.shad.sports

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Small HTTP helper with a memory and disk cache. When the internet drops, the last copy is shown
 * instead of an empty screen. Plain HTTPS, so it works the same with a VPN on.
 */
object Net {
    private const val UA = "Mozilla/5.0 (Linux; Android 14; SM-S938B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"
    private val mem = HashMap<String, Pair<Long, String>>()
    @Volatile var appContext: Context? = null

    class Result(val body: String, val stale: Boolean)

    private fun key(url: String): String =
        MessageDigest.getInstance("SHA-1").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun diskFile(url: String): File? = appContext?.let { File(File(it.cacheDir, "http").apply { mkdirs() }, key(url)) }

    fun fetch(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 30000
        c.setRequestProperty("User-Agent", UA)
        c.setRequestProperty("Accept", "application/json")
        try {
            val code = c.responseCode
            if (code != 200) error("Server answered $code")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }

    /** Returns the page, from the cache when it is younger than [maxAgeMs]. */
    fun get(url: String, maxAgeMs: Long): Result {
        val now = System.currentTimeMillis()
        synchronized(mem) { mem[url]?.let { (t, b) -> if (now - t < maxAgeMs) return Result(b, false) } }
        val f = diskFile(url)
        if (f != null && f.exists() && now - f.lastModified() < maxAgeMs) {
            val b = runCatching { f.readText() }.getOrNull()
            if (b != null) { synchronized(mem) { mem[url] = f.lastModified() to b }; return Result(b, false) }
        }
        return try {
            // One quiet retry: a single dropped request on a slow or VPN connection should not mark the page offline.
            val b = try { fetch(url) } catch (e: Exception) {
                if (e.message?.startsWith("Server answered 4") == true) throw e
                Thread.sleep(700); fetch(url)
            }
            synchronized(mem) {
                if (mem.size > 80) mem.clear()
                mem[url] = now to b
            }
            if (f != null) runCatching { f.writeText(b) }
            Result(b, false)
        } catch (e: Exception) {
            val old = synchronized(mem) { mem[url]?.second } ?: f?.takeIf { it.exists() }?.let { runCatching { it.readText() }.getOrNull() }
            if (old != null) Result(old, true) else throw e
        }
    }

    /** Deletes cached pages older than two days, so the cache never grows big. */
    fun trim() {
        val dir = appContext?.let { File(it.cacheDir, "http") } ?: return
        val limit = System.currentTimeMillis() - 2L * 24 * 3600 * 1000
        dir.listFiles()?.forEach { if (it.lastModified() < limit) it.delete() }
    }
}
