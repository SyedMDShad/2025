package bd.shad.live

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class RadioCountry(val code: String, val name: String, val count: Int)

/** Online radio from the free, public Radio Browser directory (radio-browser.info). */
object RadioApi {
    private val servers = mutableListOf(
        "de1.api.radio-browser.info", "de2.api.radio-browser.info", "fi1.api.radio-browser.info",
        "nl1.api.radio-browser.info", "at1.api.radio-browser.info"
    )
    private var countriesCache: List<RadioCountry>? = null
    private val cache = HashMap<String, Pair<Long, List<Station>>>()

    private fun call(path: String): String {
        var last: Throwable? = null
        for (i in servers.indices) {
            val host = servers[0]
            try {
                return Net.get("https://$host/json/$path", "SYEDLive/${BuildConfig.VERSION_NAME}")
            } catch (e: Throwable) {
                last = e
                Log.w(TAG, "radio server $host failed: ${e.message}")
                synchronized(servers) { servers.add(servers.removeAt(0)) } // try the next server first next time
            }
        }
        throw last ?: IllegalStateException("no server")
    }

    private fun stations(path: String): List<Station> {
        val now = System.currentTimeMillis()
        cache[path]?.let { if (now - it.first < 10 * 60_000) return it.second }
        val arr = JSONArray(call(path))
        val list = arr.objects().map { Station.from(it) }
            .filter { it.url.startsWith("http") && it.name.isNotBlank() }
            .distinctBy { it.name.lowercase() + "|" + it.url }
        cache[path] = now to list
        return list
    }

    /** Stations bundled with the app (Bangladesh and world favourites), for when the directory can't be reached. */
    fun bundled(ctx: Context, key: String): List<Station> = runCatching {
        val o = JSONObject(ctx.assets.open("radio.json").bufferedReader().use { it.readText() })
        o.optJSONArray(key).objects().map { Station.from(it) }.filter { it.url.startsWith("http") }
    }.getOrDefault(emptyList())

    suspend fun byCountry(ctx: Context, code: String): List<Station> = withContext(Dispatchers.IO) {
        runCatching {
            stations("stations/bycountrycodeexact/${Uri.encode(code)}?hidebroken=true&order=clickcount&reverse=true&limit=500")
        }.getOrElse { if (code == "BD") bundled(ctx, "bd").ifEmpty { throw it } else throw it }
    }

    suspend fun top(ctx: Context): List<Station> = withContext(Dispatchers.IO) {
        runCatching { stations("stations/topclick/200?hidebroken=true") }
            .getOrElse { bundled(ctx, "top").ifEmpty { throw it } }
    }

    suspend fun search(text: String): List<Station> = withContext(Dispatchers.IO) {
        stations("stations/search?name=${Uri.encode(text)}&hidebroken=true&order=clickcount&reverse=true&limit=150")
    }

    suspend fun byTag(tag: String): List<Station> = withContext(Dispatchers.IO) {
        stations("stations/bytagexact/${Uri.encode(tag)}?hidebroken=true&order=clickcount&reverse=true&limit=150")
    }

    suspend fun countries(): List<RadioCountry> = withContext(Dispatchers.IO) {
        countriesCache?.let { return@withContext it }
        val arr = JSONArray(call("countries?hidebroken=true&order=stationcount&reverse=true"))
        val list = arr.objects().map { RadioCountry(it.optString("iso_3166_1").uppercase(), it.optString("name"), it.optInt("stationcount")) }
            .filter { it.code.length == 2 && it.count > 0 }
            .sortedBy { it.name }
        countriesCache = list
        list
    }

    /** Tells the directory a station was played (the directory asks apps to do this; it keeps the popular lists right). */
    fun click(s: Station) {
        if (s.id.isBlank()) return
        Thread { runCatching { call("url/${Uri.encode(s.id)}") } }.start()
    }
}

fun flagOf(code: String): String {
    if (code.length != 2) return "🌐"
    val a = Character.codePointAt(code.uppercase(), 0) - 'A'.code + 0x1F1E6
    val b = Character.codePointAt(code.uppercase(), 1) - 'A'.code + 0x1F1E6
    return String(Character.toChars(a)) + String(Character.toChars(b))
}
