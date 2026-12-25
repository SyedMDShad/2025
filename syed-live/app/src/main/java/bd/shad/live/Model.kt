package bd.shad.live

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

const val TAG = "SYEDLIVE"

/** One way to watch a channel. ok: 1 worked, 0 failed, -1 not checked at the last list update. */
data class TvStream(val url: String, val referrer: String = "", val userAgent: String = "", val quality: String = "",
                    val geo: Boolean = false, val partTime: Boolean = false, val ok: Int = -1) {
    fun toJson(): JSONObject = JSONObject().put("u", url).apply {
        if (referrer.isNotEmpty()) put("r", referrer)
        if (userAgent.isNotEmpty()) put("a", userAgent)
        if (quality.isNotEmpty()) put("q", quality)
        if (geo) put("g", 1)
        if (partTime) put("p", 1)
        if (ok >= 0) put("ok", ok)
    }

    companion object {
        fun from(o: JSONObject) = TvStream(
            o.optString("u"), o.optString("r"), o.optString("a"), o.optString("q"),
            o.optInt("g") == 1, o.optInt("p") == 1, if (o.has("ok")) o.optInt("ok") else -1
        )
    }
}

data class Channel(val id: String, val name: String, val country: String, val categories: List<String>,
                   val logo: String, val streams: List<TvStream>) {
    /** Worked at the last check, or was never checked. */
    val working: Boolean get() = streams.any { it.ok != 0 }

    fun toJson(): JSONObject = JSONObject().put("id", id).put("n", name).put("c", country).put("l", logo)
        .put("k", JSONArray(categories)).put("s", JSONArray().apply { streams.forEach { put(it.toJson()) } })

    companion object {
        fun from(o: JSONObject): Channel {
            val k = o.optJSONArray("k") ?: JSONArray()
            val s = o.optJSONArray("s") ?: JSONArray()
            return Channel(
                o.optString("id"), o.optString("n"), o.optString("c"),
                List(k.length()) { k.optString(it) }, o.optString("l"),
                List(s.length()) { TvStream.from(s.getJSONObject(it)) }.filter { it.url.startsWith("http") }
            )
        }
    }
}

data class Country(val code: String, val name: String, val flag: String)
data class Category(val id: String, val name: String)

data class Station(val id: String, val name: String, val url: String, val favicon: String, val countryCode: String,
                   val country: String, val tags: String, val codec: String, val bitrate: Int) {
    fun toJson(): JSONObject = JSONObject().put("stationuuid", id).put("name", name).put("url_resolved", url)
        .put("favicon", favicon).put("countrycode", countryCode).put("country", country).put("tags", tags)
        .put("codec", codec).put("bitrate", bitrate)

    val subtitle: String
        get() = listOf(country.ifBlank { countryCode }, tags.split(',').firstOrNull { it.isNotBlank() }?.trim() ?: "",
            if (bitrate > 0) "$bitrate kbps" else "").filter { it.isNotBlank() }.joinToString(" · ")

    companion object {
        fun from(o: JSONObject) = Station(
            o.optString("stationuuid"), o.optString("name").trim(),
            o.optString("url_resolved").ifBlank { o.optString("url") }, o.optString("favicon"),
            o.optString("countrycode"), o.optString("country"), o.optString("tags"), o.optString("codec"),
            o.optInt("bitrate")
        )
    }
}

object Net {
    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(40, TimeUnit.SECONDS)
            .followRedirects(true).followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    fun get(url: String, ua: String = "SYEDLive/${BuildConfig.VERSION_NAME}"): String {
        val req = Request.Builder().url(url).header("User-Agent", ua).build()
        client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) error("HTTP ${r.code}")
            return r.body?.string() ?: error("empty")
        }
    }
}

/**
 * The TV channel list. A copy ships inside the app, so it works from the first start. A newer list is
 * downloaded once a day from the SYED Live data branch, and the Bangladesh list is refreshed straight
 * from iptv-org's public Bangladesh playlist.
 */
object Catalog {
    private val LIST_URLS = listOf(
        "https://raw.githubusercontent.com/SyedMDShad/2025/live-data/channels.json",
        "https://cdn.jsdelivr.net/gh/SyedMDShad/2025@live-data/channels.json"
    )
    private const val BD_PLAYLIST = "https://iptv-org.github.io/iptv/countries/bd.m3u"

    var channels by mutableStateOf<List<Channel>>(emptyList()); private set
    /** Sports channels that their own broadcaster gives away (list and rule: FREE_SPORTS in tools/make_data.py). */
    var sports by mutableStateOf<List<Channel>>(emptyList()); private set
    var countries by mutableStateOf<List<Country>>(emptyList()); private set
    var categories by mutableStateOf<List<Category>>(emptyList()); private set
    var version by mutableStateOf(0L); private set
    var checked by mutableStateOf(false); private set
    var loaded by mutableStateOf(false); private set
    var refreshing by mutableStateOf(false)

    private var byId: Map<String, Channel> = emptyMap()

    fun channel(id: String): Channel? = byId[id]
    fun country(code: String): Country? = countries.firstOrNull { it.code == code }
    fun countryName(code: String): String = country(code)?.name ?: code
    fun categoryName(id: String): String = categories.firstOrNull { it.id == id }?.name ?: id.replaceFirstChar { it.uppercase() }

    private fun file(ctx: Context) = File(ctx.filesDir, "channels.json")
    private fun bdFile(ctx: Context) = File(ctx.filesDir, "bd-extra.json")

    suspend fun load(ctx: Context) = withContext(Dispatchers.IO) {
        if (loaded) return@withContext
        val assetText = runCatching { ctx.assets.open("channels.json").bufferedReader().use { it.readText() } }.getOrNull()
        val fileText = runCatching { file(ctx).takeIf { it.exists() }?.readText() }.getOrNull()
        val asset = assetText?.let { runCatching { JSONObject(it) }.getOrNull() }
        val saved = fileText?.let { runCatching { JSONObject(it) }.getOrNull() }
        val best = listOfNotNull(asset, saved).maxByOrNull { it.optLong("version") }
        if (best != null) apply(best)
        mergeBdExtra(ctx)
        loaded = true
        Log.i(TAG, "catalog loaded channels=${channels.size} countries=${countries.size}")
    }

    private fun apply(o: JSONObject) {
        val ch = o.optJSONArray("channels") ?: JSONArray()
        val list = ArrayList<Channel>(ch.length())
        for (i in 0 until ch.length()) {
            val c = runCatching { Channel.from(ch.getJSONObject(i)) }.getOrNull() ?: continue
            if (c.streams.isNotEmpty() && c.id.isNotBlank()) list.add(c)
        }
        val co = o.optJSONArray("countries") ?: JSONArray()
        val ca = o.optJSONArray("categories") ?: JSONArray()
        countries = List(co.length()) { co.getJSONObject(it).let { x -> Country(x.optString("code"), x.optString("name"), x.optString("flag")) } }
            .sortedBy { it.name }
        categories = List(ca.length()) { ca.getJSONObject(it).let { x -> Category(x.optString("id"), x.optString("name")) } }
            .sortedBy { it.name }
        sports = o.optJSONArray("sports").objects().mapNotNull { runCatching { Channel.from(it) }.getOrNull() }
            .filter { it.id.isNotBlank() && it.streams.isNotEmpty() }
        checked = o.optInt("checked") == 1
        version = o.optLong("version")
        putChannels(list)
    }

    private fun putChannels(list: List<Channel>) {
        val sorted = list.sortedWith(compareBy<Channel>({ it.country != "BD" }, { !it.working }, { it.name.lowercase() }))
        channels = sorted
        byId = sorted.associateBy { it.id }
    }

    /** Downloads the newest lists. Returns a short message for the user. */
    suspend fun refresh(ctx: Context, force: Boolean): String = withContext(Dispatchers.IO) {
        if (refreshing) return@withContext ""
        val last = Store.settings.lastListCheck
        if (!force && System.currentTimeMillis() - last < 20 * 3600_000L) return@withContext ""
        refreshing = true
        try {
            var msg = "The channel list is up to date."
            var got = false
            for (u in LIST_URLS) {
                val text = runCatching { Net.get(u) }.getOrNull() ?: continue
                val o = runCatching { JSONObject(text) }.getOrNull() ?: continue
                if ((o.optJSONArray("channels")?.length() ?: 0) < 100) continue
                got = true
                if (o.optLong("version") > version) {
                    val tmp = File(ctx.filesDir, "channels.json.tmp")
                    tmp.writeText(text); tmp.renameTo(file(ctx))
                    apply(o)
                    msg = "Channel list updated: ${channels.size} channels."
                }
                break
            }
            val bd = runCatching { refreshBd(ctx) }.onFailure { Log.w(TAG, "bd playlist", it) }.getOrDefault(0)
            if (bd > 0) mergeBdExtra(ctx)
            if (!got && bd == 0) msg = "Could not reach the channel list. Check the internet and try again."
            else Store.update { it.copy(lastListCheck = System.currentTimeMillis()) }
            msg
        } finally {
            refreshing = false
        }
    }

    /** Reads iptv-org's public Bangladesh playlist and keeps it, so new Bangladesh streams show up quickly. */
    private fun refreshBd(ctx: Context): Int {
        val text = Net.get(BD_PLAYLIST)
        val parsed = M3u.parse(text)
        if (parsed.isEmpty()) return 0
        val arr = JSONArray()
        parsed.forEach { arr.put(it.toJson()) }
        val tmp = File(ctx.filesDir, "bd-extra.json.tmp")
        tmp.writeText(JSONObject().put("time", System.currentTimeMillis()).put("channels", arr).toString())
        tmp.renameTo(bdFile(ctx))
        return parsed.size
    }

    private fun mergeBdExtra(ctx: Context) {
        val o = runCatching { JSONObject(bdFile(ctx).readText()) }.getOrNull() ?: return
        val arr = o.optJSONArray("channels") ?: return
        val extra = List(arr.length()) { Channel.from(arr.getJSONObject(it)) }
        if (extra.isEmpty()) return
        val map = LinkedHashMap<String, Channel>()
        channels.forEach { map[it.id] = it }
        for (e in extra) {
            val old = map[e.id]
            if (old == null) {
                map[e.id] = e
            } else {
                val urls = old.streams.map { it.url }.toSet()
                val add = e.streams.filter { it.url !in urls }
                if (add.isNotEmpty()) map[e.id] = old.copy(streams = old.streams + add,
                    logo = old.logo.ifBlank { e.logo })
            }
        }
        putChannels(map.values.toList())
    }
}

/** Reads M3U playlists (the format iptv-org uses). */
object M3u {
    private val attr = Regex("""([a-zA-Z0-9-]+)="([^"]*)"""")

    fun parse(text: String): List<Channel> {
        val out = LinkedHashMap<String, Channel>()
        var info: Map<String, String> = emptyMap()
        var title = ""
        var ref = ""
        var ua = ""
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            when {
                line.startsWith("#EXTINF") -> {
                    info = attr.findAll(line).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                    title = line.substringAfterLast(',').trim()
                    ref = ""; ua = ""
                }
                line.startsWith("#EXTVLCOPT:http-referrer=") -> ref = line.substringAfter('=')
                line.startsWith("#EXTVLCOPT:http-user-agent=") -> ua = line.substringAfter('=')
                line.startsWith("http") && title.isNotEmpty() -> {
                    val rawId = info["tvg-id"].orEmpty()
                    val id = rawId.substringBefore('@').ifBlank { "m3u:" + title.lowercase().replace(Regex("[^a-z0-9]+"), "") }
                    val quality = Regex("""\((\d{3,4}p)\)""").find(title)?.groupValues?.get(1).orEmpty()
                    val name = title.replace(Regex("""\s*\([^)]*\)"""), "").replace(Regex("""\s*\[[^]]*]"""), "").trim()
                        .ifBlank { title }
                    val cats = info["group-title"].orEmpty().split(';').map { it.trim().lowercase() }
                        .filter { it.isNotBlank() && it != "undefined" }
                    if ("xxx" !in cats) {
                        val st = TvStream(line, ref, ua, quality, title.contains("Geo-blocked", true), title.contains("Not 24/7", true))
                        val old = out[id]
                        out[id] = if (old == null) Channel(id, name, "BD", cats, info["tvg-logo"].orEmpty(), listOf(st))
                        else old.copy(streams = old.streams + st)
                    }
                    title = ""
                }
            }
        }
        return out.values.toList()
    }
}
