package bd.shad.launcher

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

const val TAG = "SyedLauncher"

/** All settings, kept in SharedPreferences (they stay across app updates). Every value is Compose state. */
class Prefs(ctx: Context) {
    private val sp: SharedPreferences = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var cols by mutableIntStateOf(sp.getInt("cols", 4)); private set
    var rows by mutableIntStateOf(sp.getInt("rows", 6)); private set
    fun setGrid(c: Int, r: Int) { cols = c; rows = r; sp.edit().putInt("cols", c).putInt("rows", r).apply() }

    var iconScale by mutableFloatStateOf(sp.getFloat("iconScale", 1f)); private set
    @JvmName("saveIconScale") fun setIconScale(v: Float) { iconScale = v; sp.edit().putFloat("iconScale", v).apply() }

    var showLabels by mutableStateOf(sp.getBoolean("labels", true)); private set
    @JvmName("saveShowLabels") fun setShowLabels(v: Boolean) { showLabels = v; sp.edit().putBoolean("labels", v).apply() }

    var dockSize by mutableIntStateOf(sp.getInt("dockSize", 4)); private set
    @JvmName("saveDockSize") fun setDockSize(v: Int) { dockSize = v; sp.edit().putInt("dockSize", v).apply() }

    /** 0 glass, 1 frosted, 2 clean, 3 original */
    var iconStyle by mutableIntStateOf(sp.getInt("iconStyle", 0)); private set
    @JvmName("saveIconStyle") fun setIconStyle(v: Int) { iconStyle = v; sp.edit().putInt("iconStyle", v).apply() }

    var iconPack by mutableStateOf(sp.getString("iconPack", "") ?: ""); private set
    @JvmName("saveIconPack") fun setIconPack(v: String) { iconPack = v; sp.edit().putString("iconPack", v).apply() }

    /** 0 = search, 1 = notifications */
    var swipeDown by mutableIntStateOf(sp.getInt("swipeDown", 0)); private set
    @JvmName("saveSwipeDown") fun setSwipeDown(v: Int) { swipeDown = v; sp.edit().putInt("swipeDown", v).apply() }

    var addNewApps by mutableStateOf(sp.getBoolean("addNewApps", true)); private set
    @JvmName("saveAddNewApps") fun setAddNewApps(v: Boolean) { addNewApps = v; sp.edit().putBoolean("addNewApps", v).apply() }

    var parallax by mutableStateOf(sp.getBoolean("parallax", true)); private set
    @JvmName("saveParallax") fun setParallax(v: Boolean) { parallax = v; sp.edit().putBoolean("parallax", v).apply() }

    var blurBehind by mutableStateOf(sp.getBoolean("blurBehind", true)); private set
    @JvmName("saveBlurBehind") fun setBlurBehind(v: Boolean) { blurBehind = v; sp.edit().putBoolean("blurBehind", v).apply() }

    /** 0 follow phone, 1 light, 2 dark (for menus, folders and settings) */
    var themeMode by mutableIntStateOf(sp.getInt("themeMode", 0)); private set
    @JvmName("saveThemeMode") fun setThemeMode(v: Int) { themeMode = v; sp.edit().putInt("themeMode", v).apply() }

    var hijriAdjust by mutableIntStateOf(sp.getInt("hijriAdjust", -1)); private set
    @JvmName("saveHijriAdjust") fun setHijriAdjust(v: Int) { hijriAdjust = v; sp.edit().putInt("hijriAdjust", v).apply() }

    var hidden by mutableStateOf(sp.getStringSet("hidden", emptySet())!!.toSet()); private set
    fun setHidden(key: String, hide: Boolean) {
        hidden = if (hide) hidden + key else hidden - key
        sp.edit().putStringSet("hidden", hidden).apply()
    }

    /** How often each app was opened (for Suggestions in the App Library). */
    var launches by mutableStateOf(readLaunches()); private set
    private fun readLaunches(): Map<String, Int> = runCatching {
        val o = JSONObject(sp.getString("launches", "{}") ?: "{}")
        o.keys().asSequence().associateWith { o.optInt(it) }
    }.getOrDefault(emptyMap())
    fun countLaunch(key: String) {
        launches = launches + (key to ((launches[key] ?: 0) + 1))
        sp.edit().putString("launches", JSONObject(launches as Map<*, *>).toString()).apply()
    }

    var lastSnapshot by mutableStateOf(sp.getString("lastSnapshot", "") ?: ""); private set
    @JvmName("saveLastSnapshot") fun setLastSnapshot(v: String) { lastSnapshot = v; sp.edit().putString("lastSnapshot", v).apply() }

    fun toJson(): JSONObject = JSONObject().apply {
        put("cols", cols); put("rows", rows); put("iconScale", iconScale.toDouble()); put("labels", showLabels)
        put("dockSize", dockSize); put("iconStyle", iconStyle); put("iconPack", iconPack); put("swipeDown", swipeDown)
        put("addNewApps", addNewApps); put("parallax", parallax); put("blurBehind", blurBehind); put("themeMode", themeMode)
        put("hijriAdjust", hijriAdjust); put("hidden", org.json.JSONArray(hidden.toList()))
    }

    fun fromJson(o: JSONObject) {
        setGrid(o.optInt("cols", cols).coerceIn(3, 6), o.optInt("rows", rows).coerceIn(4, 8))
        setIconScale(o.optDouble("iconScale", iconScale.toDouble()).toFloat().coerceIn(0.7f, 1.3f))
        setShowLabels(o.optBoolean("labels", showLabels)); setDockSize(o.optInt("dockSize", dockSize).coerceIn(3, 6))
        setIconStyle(o.optInt("iconStyle", iconStyle).coerceIn(0, 3)); setIconPack(o.optString("iconPack", iconPack))
        setSwipeDown(o.optInt("swipeDown", swipeDown)); setAddNewApps(o.optBoolean("addNewApps", addNewApps))
        setParallax(o.optBoolean("parallax", parallax)); setBlurBehind(o.optBoolean("blurBehind", blurBehind))
        setThemeMode(o.optInt("themeMode", themeMode)); setHijriAdjust(o.optInt("hijriAdjust", hijriAdjust).coerceIn(-2, 2))
        o.optJSONArray("hidden")?.let { a ->
            hidden = (0 until a.length()).map { a.getString(it) }.toSet()
            sp.edit().putStringSet("hidden", hidden).apply()
        }
    }
}

/**
 * The Home Screen layout lives in files/layout.json, with the previous copy in layout.json.bak.
 * Writes go to a temp file first and then replace the old one, so a crash never leaves a broken file.
 * A copy is also kept once a day in files/backups (last 14 days).
 */
class LayoutStore(private val ctx: Context) {
    private val file = File(ctx.filesDir, "layout.json")
    private val bak = File(ctx.filesDir, "layout.json.bak")
    val backupDir = File(ctx.filesDir, "backups")

    fun load(): HomeLayout? {
        for (f in listOf(file, bak)) {
            if (!f.exists()) continue
            val l = runCatching { LayoutJson.fromJson(JSONObject(f.readText())) }
                .onFailure { Log.w(TAG, "layout read failed: ${f.name}", it) }.getOrNull()
            if (l != null) return l
        }
        return null
    }

    @Synchronized
    fun save(l: HomeLayout) {
        runCatching {
            val text = LayoutJson.toJson(l).toString()
            val tmp = File(ctx.filesDir, "layout.json.tmp")
            tmp.writeText(text)
            if (file.exists()) file.copyTo(bak, overwrite = true)
            if (!tmp.renameTo(file)) { file.writeText(text); tmp.delete() }
        }.onFailure { Log.e(TAG, "layout save failed", it) }
    }

    /** Once a day: keep a dated copy of the layout and settings. */
    fun dailySnapshot(l: HomeLayout, prefs: Prefs) {
        val today = LocalDate.now().toString()
        if (prefs.lastSnapshot == today) return
        runCatching {
            backupDir.mkdirs()
            File(backupDir, "layout-$today.json").writeText(fullBackup(l, prefs).toString())
            backupDir.listFiles()?.sortedByDescending { it.name }?.drop(14)?.forEach { it.delete() }
            prefs.setLastSnapshot(today)
        }
    }

    fun snapshots(): List<File> = backupDir.listFiles()?.filter { it.name.endsWith(".json") }?.sortedByDescending { it.name } ?: emptyList()

    companion object {
        fun fullBackup(l: HomeLayout, prefs: Prefs): JSONObject = JSONObject().apply {
            put("app", "SYED Launcher"); put("backupVersion", 1); put("made", System.currentTimeMillis())
            put("layout", LayoutJson.toJson(l)); put("settings", prefs.toJson())
        }
    }
}
