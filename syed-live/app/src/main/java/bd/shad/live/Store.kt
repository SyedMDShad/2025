package bd.shad.live

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Settings(
    val theme: Int = 0,               // 0 phone setting, 1 light, 2 dark
    val showOffline: Boolean = false, // show channels that failed the last check
    val tvInBackground: Boolean = false,
    val autoPip: Boolean = true,
    val lastListCheck: Long = 0,
    val tvCountry: String = "BD",     // last country picked on the TV tab ("" = all)
    val radioCountry: String = "BD"
)

/** A recently played item: "tv:<channel id>" or "radio:<station id>". */
data class Recent(val key: String, val time: Long)

/**
 * Everything SYED Live remembers: favourites, last watched and settings. Kept in the app's own storage, so an
 * in-app update never removes it. Every save writes a new file first and keeps the previous one as a backup.
 */
object Store {
    private lateinit var dir: File
    private val lock = Any()

    var settings by mutableStateOf(Settings()); private set
    /** Favourite TV channels, newest first. The channel itself is kept too, so it still plays if a list update drops it. */
    var favTv by mutableStateOf<List<Channel>>(emptyList()); private set
    var favRadio by mutableStateOf<List<Station>>(emptyList()); private set
    var recents by mutableStateOf<List<Recent>>(emptyList()); private set
    /** Stations played recently, so "Last played" works without the internet. */
    var recentStations by mutableStateOf<List<Station>>(emptyList()); private set

    fun init(ctx: Context) {
        dir = ctx.filesDir
        val main = File(dir, "live-data.json")
        val bak = File(dir, "live-data.bak.json")
        val o = listOf(main, bak).firstNotNullOfOrNull { f ->
            runCatching { if (f.exists()) JSONObject(f.readText()) else null }.getOrNull()
        } ?: return
        load(o)
    }

    private fun load(o: JSONObject) {
        val s = o.optJSONObject("settings") ?: JSONObject()
        settings = Settings(
            theme = s.optInt("theme"), showOffline = s.optBoolean("showOffline"),
            tvInBackground = s.optBoolean("tvInBackground"), autoPip = s.optBoolean("autoPip", true),
            lastListCheck = s.optLong("lastListCheck"), tvCountry = s.optString("tvCountry", "BD"),
            radioCountry = s.optString("radioCountry", "BD")
        )
        favTv = o.optJSONArray("favTv").objects().mapNotNull { runCatching { Channel.from(it) }.getOrNull() }
        favRadio = o.optJSONArray("favRadio").objects().map { Station.from(it) }
        recents = o.optJSONArray("recents").objects().map { Recent(it.optString("k"), it.optLong("t")) }
        recentStations = o.optJSONArray("recentStations").objects().map { Station.from(it) }
    }

    fun toJson(): JSONObject = JSONObject()
        .put("format", 1)
        .put("settings", JSONObject().put("theme", settings.theme).put("showOffline", settings.showOffline)
            .put("tvInBackground", settings.tvInBackground).put("autoPip", settings.autoPip)
            .put("lastListCheck", settings.lastListCheck).put("tvCountry", settings.tvCountry)
            .put("radioCountry", settings.radioCountry))
        .put("favTv", JSONArray().apply { favTv.forEach { put(it.toJson()) } })
        .put("favRadio", JSONArray().apply { favRadio.forEach { put(it.toJson()) } })
        .put("recents", JSONArray().apply { recents.forEach { put(JSONObject().put("k", it.key).put("t", it.time)) } })
        .put("recentStations", JSONArray().apply { recentStations.forEach { put(it.toJson()) } })

    private fun save() {
        if (!::dir.isInitialized) return
        val text = toJson().toString()
        synchronized(lock) {
            runCatching {
                val main = File(dir, "live-data.json")
                val tmp = File(dir, "live-data.json.tmp")
                tmp.writeText(text)
                if (main.exists()) main.copyTo(File(dir, "live-data.bak.json"), overwrite = true)
                if (!tmp.renameTo(main)) { main.writeText(text); tmp.delete() }
            }.onFailure { Log.e(TAG, "save failed", it) }
        }
    }

    fun update(change: (Settings) -> Settings) { settings = change(settings); save() }

    fun isFav(c: Channel) = favTv.any { it.id == c.id }
    fun isFav(s: Station) = favRadio.any { it.id == s.id }

    fun toggleFav(c: Channel) {
        favTv = if (isFav(c)) favTv.filterNot { it.id == c.id } else listOf(c) + favTv
        save()
    }

    fun toggleFav(s: Station) {
        favRadio = if (isFav(s)) favRadio.filterNot { it.id == s.id } else listOf(s) + favRadio
        save()
    }

    fun moveFavTv(from: Int, to: Int) {
        if (from !in favTv.indices || to !in favTv.indices) return
        favTv = favTv.toMutableList().apply { add(to, removeAt(from)) }; save()
    }

    fun moveFavRadio(from: Int, to: Int) {
        if (from !in favRadio.indices || to !in favRadio.indices) return
        favRadio = favRadio.toMutableList().apply { add(to, removeAt(from)) }; save()
    }

    fun played(c: Channel) {
        recents = (listOf(Recent("tv:" + c.id, System.currentTimeMillis())) + recents.filterNot { it.key == "tv:" + c.id }).take(40)
        // Keep the favourite's saved copy fresh with the newest streams.
        if (isFav(c)) favTv = favTv.map { if (it.id == c.id) c else it }
        save()
    }

    fun played(s: Station) {
        recents = (listOf(Recent("radio:" + s.id, System.currentTimeMillis())) + recents.filterNot { it.key == "radio:" + s.id }).take(40)
        recentStations = (listOf(s) + recentStations.filterNot { it.id == s.id }).take(30)
        save()
    }

    fun clearRecents() { recents = emptyList(); recentStations = emptyList(); save() }

    fun recentChannels(): List<Channel> = recents.filter { it.key.startsWith("tv:") }.mapNotNull { r ->
        val id = r.key.removePrefix("tv:")
        Catalog.channel(id) ?: favTv.firstOrNull { it.id == id }
    }

    /** Backup file text (favourites, last watched, settings). */
    fun exportText(): String = toJson().put("app", "SYED Live").put("time", System.currentTimeMillis()).toString(2)

    /** Adds favourites from a backup file without removing the ones already here. Returns how many were added. */
    fun importText(text: String): Int {
        val o = JSONObject(text)
        val tv = o.optJSONArray("favTv").objects().mapNotNull { runCatching { Channel.from(it) }.getOrNull() }
            .filter { it.id.isNotBlank() }
        val radio = o.optJSONArray("favRadio").objects().map { Station.from(it) }.filter { it.id.isNotBlank() && it.url.isNotBlank() }
        val newTv = tv.filter { t -> favTv.none { it.id == t.id } }
        val newRadio = radio.filter { r -> favRadio.none { it.id == r.id } }
        favTv = favTv + newTv
        favRadio = favRadio + newRadio
        save()
        return newTv.size + newRadio.size
    }
}

fun JSONArray?.objects(): List<JSONObject> {
    if (this == null) return emptyList()
    return (0 until length()).mapNotNull { optJSONObject(it) }
}
