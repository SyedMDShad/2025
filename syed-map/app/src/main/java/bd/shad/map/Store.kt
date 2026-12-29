package bd.shad.map

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.shad.syed.core.Style
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** What kind of saved place it is. A kind of an older version that is gone shows as "Saved"; the place stays. */
enum class Kind(val key: String, val label: String, val letter: String) {
    HOME("home", "Home", "H"), WORK("work", "Work", "W"),
    PEOPLE("people", "Family, friends", "F"), SHOP("shop", "Shop", "S"), FOOD("food", "Food", "E"),
    MOSQUE("mosque", "Mosque", "M"), OTHER("other", "Saved", "★");

    companion object { fun of(k: String?) = entries.firstOrNull { it.key == k } ?: OTHER }
}

data class SavedPlace(
    val id: Long, val name: String, val kind: Kind, val lat: Double, val lon: Double,
    val note: String = "", val created: Long = System.currentTimeMillis(),
    /** a pin in one of the five colours (PINS), -1 = the colour of its kind */
    val color: Int = -1
) {
    fun json() = JSONObject().put("id", id).put("name", name).put("kind", kind.key).put("lat", lat).put("lon", lon)
        .put("note", note).put("created", created).also { if (color >= 0) it.put("color", color) }

    companion object {
        fun from(o: JSONObject) = SavedPlace(
            o.optLong("id", System.nanoTime()), o.optString("name"), Kind.of(o.optString("kind")),
            o.optDouble("lat"), o.optDouble("lon"), o.optString("note"), o.optLong("created", System.currentTimeMillis()), o.optInt("color", -1)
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
    /** goes up when the look was changed, here or in the tools (com.shad.syed.core.Style keeps the choice) */
    var lookNo by mutableIntStateOf(0); private set
    var labels by mutableIntStateOf(0); private set         // 0 English when there is one, 1 local (Bangla)
    var travelMode by mutableIntStateOf(0); private set     // 0 car, 1 motorbike, 2 walk, 3 bicycle, 4 bus and train
    var showSaved by mutableStateOf(true); private set
    /** the look of the map itself (MapLook.kt): its colours, large names of rivers, bridges and ferries */
    var mapColors by mutableIntStateOf(0); private set
    var rivers by mutableStateOf(true); private set
    var bridges by mutableStateOf(true); private set

    fun init(ctx: Context) {
        if (::prefs.isInitialized) return
        prefs = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
        dir = ctx.filesDir
        app = ctx.applicationContext
        Style.load(app)
        labels = prefs.getInt("labels", 0)
        travelMode = prefs.getInt("travel", 0)
        showSaved = prefs.getBoolean("showSaved", true)
        mapColors = prefs.getInt("mapColors", 0).coerceIn(0, 3)
        rivers = prefs.getBoolean("rivers", true)
        bridges = prefs.getBoolean("bridges", true)
        saved = load()
        speak = prefs.getBoolean("speak", true)
        speakBangla = prefs.getBoolean("speakBangla", true)
        runCatching {
            val a = JSONArray(prefs.getString("recent", "[]"))
            recent = List(a.length()) { i -> a.getJSONObject(i).run { Recent(getString("n"), optString("e"), optInt("k"), getDouble("la"), getDouble("lo"), optString("a")) } }
        }
    }

    private lateinit var app: Context
    fun chooseLook(style: Int, mode: Int) { Style.set(app, style, mode); lookNo++ }
    /** the look may have been changed in the settings of the tools */
    fun lookAgain() { if (Style.load(app)) lookNo++ }
    fun chooseLabels(v: Int) { labels = v; prefs.edit().putInt("labels", v).apply() }
    fun setTravel(v: Int) { travelMode = v; prefs.edit().putInt("travel", v).apply() }
    fun chooseColors(v: Int) { mapColors = v; prefs.edit().putInt("mapColors", v).apply() }
    fun chooseRivers(v: Boolean) { rivers = v; prefs.edit().putBoolean("rivers", v).apply() }
    fun chooseBridges(v: Boolean) { bridges = v; prefs.edit().putBoolean("bridges", v).apply() }
    fun chooseShowSaved(v: Boolean) { showSaved = v; prefs.edit().putBoolean("showSaved", v).apply() }

    /** Words of the guide: Bangla or English, and whether it speaks. */
    var speakBangla by mutableStateOf(true); private set
    var speak by mutableStateOf(true); private set
    fun chooseSpeakBangla(v: Boolean) { speakBangla = v; prefs.edit().putBoolean("speakBangla", v).apply() }
    fun chooseSpeak(v: Boolean) { speak = v; prefs.edit().putBoolean("speak", v).apply() }

    /** Places looked up lately, newest first: name, second name, kind, place, area. */
    data class Recent(val name: String, val en: String, val kind: Int, val lat: Double, val lon: Double, val area: String)
    var recent by mutableStateOf(listOf<Recent>()); private set

    fun remember(r: Recent) {
        recent = (listOf(r) + recent.filter { it.name != r.name || it.area != r.area }).take(25)
        keepRecent()
    }

    fun forget(r: Recent?) {
        recent = if (r == null) emptyList() else recent - r
        keepRecent()
    }

    private fun keepRecent() {
        val a = JSONArray()
        recent.forEach { a.put(JSONObject().put("n", it.name).put("e", it.en).put("k", it.kind).put("la", it.lat).put("lo", it.lon).put("a", it.area)) }
        prefs.edit().putString("recent", a.toString()).apply()
    }

    fun lastView(): Triple<Double, Double, Double>? {
        if (!prefs.contains("lat")) return null
        val lat = prefs.getFloat("lat", 0f).toDouble()
        val lon = prefs.getFloat("lon", 0f).toDouble()
        // An older version could keep a view of another country, where there is no map
        if (!Locator.onMap(lat, lon)) return null
        return Triple(lat, lon, if (prefs.contains("zoom2")) prefs.getFloat("zoom2", 12f).toDouble() else prefs.getInt("zoom", 12).toDouble())
    }

    fun saveView(lat: Double, lon: Double, zoom: Double) {
        prefs.edit().putFloat("lat", lat.toFloat()).putFloat("lon", lon.toFloat()).putFloat("zoom2", zoom.toFloat()).apply()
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

    /** Adds or replaces a place. There is one Home: setting it again moves it. */
    fun put(p: SavedPlace) {
        var list = saved.filter { it.id != p.id }
        if (p.kind == Kind.HOME) list = list.filter { it.kind != p.kind }
        saved = list + p
        persist()
    }

    fun remove(id: Long) { saved = saved.filter { it.id != id }; persist() }

    fun quick(kind: Kind) = saved.firstOrNull { it.kind == kind }

    // ---------------------------------------------------------------- backup
    fun exportJson(): String {
        val a = JSONArray(); saved.forEach { a.put(it.json()) }
        return JSONObject().put("app", "BD Map").put("version", 1).put("saved", a).toString(1)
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
        // Home from the backup only fills an empty slot
        val final = saved.toMutableList()
        for (p in add) {
            if (p.kind == Kind.HOME && final.any { it.kind == p.kind }) final += p.copy(kind = Kind.OTHER)
            else final += p
        }
        saved = final
        persist()
        return add.size
    }
}
