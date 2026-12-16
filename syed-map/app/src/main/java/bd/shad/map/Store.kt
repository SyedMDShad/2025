package bd.shad.map

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** What kind of saved place it is. The first three are his quick places. */
enum class Kind(val key: String, val label: String, val letter: String) {
    HOME("home", "Home", "H"), INLAWS("inlaws", "In-laws", "I"), MADRASA("madrasa", "Madrasa", "M"),
    WORK("work", "Work", "W"), OTHER("other", "Saved", "★");

    companion object { fun of(k: String?) = entries.firstOrNull { it.key == k } ?: OTHER }
}

data class SavedPlace(
    val id: Long, val name: String, val kind: Kind, val lat: Double, val lon: Double,
    val note: String = "", val created: Long = System.currentTimeMillis()
) {
    fun json() = JSONObject().put("id", id).put("name", name).put("kind", kind.key).put("lat", lat).put("lon", lon)
        .put("note", note).put("created", created)

    companion object {
        fun from(o: JSONObject) = SavedPlace(
            o.optLong("id", System.nanoTime()), o.optString("name"), Kind.of(o.optString("kind")),
            o.optDouble("lat"), o.optDouble("lon"), o.optString("note"), o.optLong("created", System.currentTimeMillis())
        )
    }
}

/**
 * Everything the app keeps. It all lives in the app's own storage, which Android keeps when the app
 * is updated, so saved places and maps are never lost. Files are written safely (new copy first).
 */
object Store {
    private lateinit var prefs: SharedPreferences
    private lateinit var dir: File

    var saved by mutableStateOf(listOf<SavedPlace>()); private set
    var themeMode by mutableIntStateOf(0); private set      // 0 system, 1 light, 2 dark
    var labels by mutableIntStateOf(0); private set         // 0 English when there is one, 1 local (Bangla)
    var travelMode by mutableIntStateOf(0); private set     // 0 car, 1 bike/motorbike, 2 walk
    var showSaved by mutableStateOf(true); private set

    fun init(ctx: Context) {
        if (::prefs.isInitialized) return
        prefs = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
        dir = ctx.filesDir
        themeMode = prefs.getInt("theme", 0)
        labels = prefs.getInt("labels", 0)
        travelMode = prefs.getInt("travel", 0)
        showSaved = prefs.getBoolean("showSaved", true)
        saved = load()
    }

    fun setTheme(v: Int) { themeMode = v; prefs.edit().putInt("theme", v).apply() }
    fun chooseLabels(v: Int) { labels = v; prefs.edit().putInt("labels", v).apply() }
    fun setTravel(v: Int) { travelMode = v; prefs.edit().putInt("travel", v).apply() }
    fun chooseShowSaved(v: Boolean) { showSaved = v; prefs.edit().putBoolean("showSaved", v).apply() }

    fun lastView(): Triple<Double, Double, Int>? {
        if (!prefs.contains("lat")) return null
        return Triple(prefs.getFloat("lat", 0f).toDouble(), prefs.getFloat("lon", 0f).toDouble(), prefs.getInt("zoom", 12))
    }

    fun saveView(lat: Double, lon: Double, zoom: Int) {
        prefs.edit().putFloat("lat", lat.toFloat()).putFloat("lon", lon.toFloat()).putInt("zoom", zoom).apply()
    }

    // ---------------------------------------------------------------- saved places
    private fun file() = File(dir, "saved.json")

    private fun load(): List<SavedPlace> {
        for (f in listOf(file(), File(dir, "saved.json.bak"))) {
            runCatching {
                if (f.exists()) {
                    val a = JSONArray(f.readText())
                    return List(a.length()) { SavedPlace.from(a.getJSONObject(it)) }
                }
            }
        }
        return emptyList()
    }

    private fun persist() {
        val a = JSONArray(); saved.forEach { a.put(it.json()) }
        val tmp = File(dir, "saved.json.tmp")
        tmp.writeText(a.toString())
        if (file().exists()) file().copyTo(File(dir, "saved.json.bak"), overwrite = true)
        tmp.renameTo(file())
    }

    /** Adds or replaces a place. Home, In-laws and Madrasa each hold one place: setting it again moves it. */
    fun put(p: SavedPlace) {
        var list = saved.filter { it.id != p.id }
        if (p.kind in listOf(Kind.HOME, Kind.INLAWS, Kind.MADRASA)) list = list.filter { it.kind != p.kind }
        saved = list + p
        persist()
    }

    fun remove(id: Long) { saved = saved.filter { it.id != id }; persist() }

    fun quick(kind: Kind) = saved.firstOrNull { it.kind == kind }

    // ---------------------------------------------------------------- backup
    fun exportJson(): String {
        val a = JSONArray(); saved.forEach { a.put(it.json()) }
        return JSONObject().put("app", "SYED Map").put("version", 1).put("saved", a).toString(1)
    }

    /** Adds the places from a backup. Places already here (same id) are kept, not doubled. */
    fun importJson(text: String): Int {
        val a = JSONObject(text).getJSONArray("saved")
        val ids = saved.map { it.id }.toMutableSet()
        val add = mutableListOf<SavedPlace>()
        for (i in 0 until a.length()) {
            val p = SavedPlace.from(a.getJSONObject(i))
            if (p.id !in ids && p.name.isNotBlank()) { add += p; ids += p.id }
        }
        // quick places from the backup only fill empty slots
        val final = saved.toMutableList()
        for (p in add) {
            if (p.kind in listOf(Kind.HOME, Kind.INLAWS, Kind.MADRASA) && final.any { it.kind == p.kind }) final += p.copy(kind = Kind.OTHER)
            else final += p
        }
        saved = final
        persist()
        return add.size
    }
}
