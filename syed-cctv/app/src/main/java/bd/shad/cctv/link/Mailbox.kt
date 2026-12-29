package bd.shad.cctv

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONObject

internal const val TAG = "SyedCctv"

/**
 * Mailbox for the short, sealed hello/offer/answer notes between the two phones (ntfy.sh, free, no account).
 * Video never goes through it.
 */
object Mailbox {
    private const val BASE = "https://ntfy.sh/"

    fun post(topic: String, text: String) {
        val c = URL(BASE + topic).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"; c.doOutput = true
            c.connectTimeout = 15000; c.readTimeout = 20000
            c.setRequestProperty("Content-Type", "text/plain")
            c.outputStream.use { it.write(text.toByteArray()) }
            if (c.responseCode !in 200..299) throw IOException("Message server answered ${c.responseCode}")
        } finally { c.disconnect() }
    }

    /**
     * Listens to the mailbox until [stop] is set. Calls [onOpen] once the server is listening, then [onText] for each note.
     * Returns normally when the connection ends; callers loop.
     */
    fun listen(topic: String, sinceSec: Long?, stop: AtomicBoolean, onOpen: () -> Unit, onText: (String) -> Unit) {
        val q = if (sinceSec != null) "?since=$sinceSec" else ""
        val c = URL("$BASE$topic/json$q").openConnection() as HttpURLConnection
        current[topic + stop.hashCode()] = c
        try {
            c.connectTimeout = 15000; c.readTimeout = 100_000
            if (c.responseCode !in 200..299) throw IOException("Message server answered ${c.responseCode}")
            onOpen()
            c.inputStream.bufferedReader().use { r ->
                while (!stop.get()) {
                    val line = r.readLine() ?: break
                    val o = runCatching { JSONObject(line) }.getOrNull() ?: continue
                    if (o.optString("event") != "message") continue
                    val att = o.optJSONObject("attachment")?.optString("url")
                    val text = if (!att.isNullOrEmpty()) runCatching { fetch(att) }.getOrNull() else o.optString("message")
                    if (!text.isNullOrEmpty()) onText(text)
                }
            }
        } finally {
            current.remove(topic + stop.hashCode())
            runCatching { c.disconnect() }
        }
    }

    private val current = ConcurrentHashMap<String, HttpURLConnection>()

    fun cut(topic: String, stop: AtomicBoolean) { current[topic + stop.hashCode()]?.let { runCatching { it.disconnect() } } }

    private fun fetch(url: String): String {
        if (!url.startsWith("https://ntfy.sh/")) return ""
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 20000
        try { return c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
    }
}
