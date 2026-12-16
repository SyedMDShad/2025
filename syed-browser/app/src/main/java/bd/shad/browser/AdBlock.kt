package bd.shad.browser

import android.content.Context
import android.util.Log
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Blocks ads and trackers by the address they load from, using two well-known open lists:
 * AdGuard DNS filter (ads + trackers) and Steven Black's unified hosts list.
 * The lists ship inside the app and refresh from the internet once a week (or on request in Settings).
 */
object AdBlock {
    val SOURCES = listOf(
        "adguard_dns.txt" to "https://adguardteam.github.io/AdGuardSDNSFilter/Filters/filter.txt",
        "hosts.txt" to "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts"
    )
    private const val WEEK = 7L * 24 * 3600 * 1000

    @Volatile private var block: Set<String> = emptySet()
    @Volatile private var allow: Set<String> = emptySet()
    @Volatile var sites: Set<String> = emptySet()   // sites where you turned blocking off
    @Volatile var rules = 0
        private set
    @Volatile var ready = false
        private set

    fun load(ctx: Context) {
        val b = HashSet<String>(200_000)
        val a = HashSet<String>()
        val dir = File(ctx.filesDir, "filters")
        for ((name, _) in SOURCES) {
            val f = File(dir, name)
            try {
                val input: InputStream = if (f.length() > 1000) f.inputStream() else ctx.assets.open("filters/$name")
                input.bufferedReader().useLines { lines -> lines.forEach { parse(it, b, a) } }
            } catch (e: Exception) {
                Log.w("SyedBrowser", "filter $name not read: $e")
            }
        }
        block = b; allow = a; rules = b.size; ready = true
        sites = Db.get(ctx).allowedSites()
        Log.i("SyedBrowser", "ad block ready rules=${b.size} allow=${a.size}")
    }

    private val SKIP = setOf("localhost", "localhost.localdomain", "local", "broadcasthost", "ip6-localhost", "ip6-loopback", "0.0.0.0")

    private fun parse(raw: String, b: HashSet<String>, a: HashSet<String>) {
        val line = raw.trim()
        if (line.isEmpty() || line[0] == '!' || line[0] == '#' || line[0] == '[') return
        if (line.startsWith("0.0.0.0 ") || line.startsWith("127.0.0.1 ")) {
            val host = line.substringAfter(' ').trim().substringBefore(' ').substringBefore('#').trim().lowercase()
            if (host.isNotEmpty() && host !in SKIP && '.' in host) b += host
            return
        }
        val exception = line.startsWith("@@||")
        if (!exception && !line.startsWith("||")) return
        val body = line.removePrefix("@@").removePrefix("||")
        val caret = body.indexOf('^')
        if (caret <= 0) return
        val host = body.substring(0, caret).lowercase()
        val rest = body.substring(caret + 1)
        if (rest.isNotEmpty() && !rest.startsWith("$")) return
        if (rest.startsWith("$")) {
            val opts = rest.substring(1).split(',')
            if (opts.any { it != "important" && it != "third-party" && it != "all" }) return
        }
        if (host.any { it == '*' || it == '/' } || '.' !in host) return
        if (exception) a += host else b += host
    }

    private fun inSet(set: Set<String>, host: String): Boolean {
        var h = host
        while (true) {
            if (h in set) return true
            val dot = h.indexOf('.')
            if (dot < 0 || h.indexOf('.', dot + 1) < 0) return false
            h = h.substring(dot + 1)
        }
    }

    /** True when a request to [host], made by a page on [pageHost], should be stopped. */
    fun blocks(host: String, pageHost: String): Boolean {
        if (!ready || host.isEmpty()) return false
        if (pageHost.isNotEmpty() && inSet(sites, pageHost)) return false
        val h = host.lowercase()
        if (!inSet(block, h)) return false
        return !inSet(allow, h)
    }

    fun siteAllowed(pageHost: String): Boolean = pageHost.isNotEmpty() && inSet(sites, pageHost)

    fun needsUpdate(prefs: Prefs) = System.currentTimeMillis() - prefs.filtersUpdated > WEEK

    /** Downloads fresh lists. Returns true when at least one list was updated. */
    fun update(ctx: Context): Boolean {
        val dir = File(ctx.filesDir, "filters").apply { mkdirs() }
        var any = false
        for ((name, url) in SOURCES) {
            try {
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 15000; c.readTimeout = 60000
                if (c.responseCode == 200) {
                    val tmp = File(dir, "$name.tmp")
                    c.inputStream.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
                    if (tmp.length() > 10_000) { tmp.renameTo(File(dir, name)); any = true } else tmp.delete()
                }
                c.disconnect()
            } catch (e: Exception) {
                Log.w("SyedBrowser", "filter update $name failed: $e")
            }
        }
        if (any) {
            load(ctx)
            Browser.handler.post { Browser.prefs.saveFiltersUpdated(System.currentTimeMillis()) }
        }
        return any
    }
}
