package bd.shad.floorplan

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

const val TAG = "SyedFloorPlan"

/**
 * All plans live in one JSON file in the app's private storage (files/data/floorplan.json).
 * Android keeps this folder when the app is updated, so every plan stays for life.
 * Each save writes a new file first and swaps it in, keeping the last good file as a spare.
 * Once a day a copy is kept in files/backups (last 14 days).
 */
object Repo {
    private val lock = Any()
    private var loaded = false
    private val writer = Executors.newSingleThreadExecutor()
    lateinit var dir: File; private set
    lateinit var backupDir: File; private set
    lateinit var prefs: SharedPreferences; private set

    val plans = mutableStateListOf<Plan>()

    /** Reads the file again after the old app's records came over. */
    fun reload(ctx: Context) { synchronized(lock) { loaded = false; init(ctx) } }

    fun init(ctx: Context) {
        synchronized(lock) {
            if (loaded) return
            val app = ctx.applicationContext
            prefs = app.getSharedPreferences("floorplan_settings", Context.MODE_PRIVATE)
            dir = File(app.filesDir, "floorplan/data").apply { mkdirs() }
            backupDir = File(app.filesDir, "floorplan/backups").apply { mkdirs() }
            val o = readJson(File(dir, "floorplan.json")) ?: readJson(File(dir, "floorplan.json.bak"))
            if (o != null) { plans.clear(); plans.addAll(Json.plans(o)) }
            loaded = true
            dailyCopy()
        }
    }

    private fun readJson(f: File): JSONObject? = runCatching { if (f.exists()) JSONObject(f.readText()) else null }
        .onFailure { Log.w(TAG, "could not read ${f.name}: ${it.message}") }.getOrNull()

    fun get(id: String): Plan? = plans.firstOrNull { it.id == id }

    /** Saves in the background, in order. */
    fun save() {
        val copy = plans.toList()
        writer.execute { synchronized(lock) { write(copy) } }
    }

    /** Saves straight away, for when the app is about to stop. */
    fun saveNow() { val copy = plans.toList(); synchronized(lock) { write(copy) } }

    private fun write(list: List<Plan>) {
        val text = Json.all(list).toString()
        val main = File(dir, "floorplan.json"); val tmp = File(dir, "floorplan.json.tmp"); val spare = File(dir, "floorplan.json.bak")
        runCatching {
            tmp.writeText(text)
            if (main.exists()) main.copyTo(spare, overwrite = true)
            if (!tmp.renameTo(main)) { main.writeText(text); tmp.delete() }
        }.onFailure { Log.e(TAG, "save failed", it) }
    }

    fun upsert(p: Plan) {
        val q = p.copy(updated = System.currentTimeMillis())
        val i = plans.indexOfFirst { it.id == q.id }
        if (i >= 0) plans[i] = q else plans.add(0, q)
        save()
    }

    fun delete(id: String) { plans.removeAll { it.id == id }; save() }

    fun duplicate(id: String): Plan? {
        val p = get(id) ?: return null
        val c = Json.plan(Json.plan(p)).copy(id = newId(), name = p.name + " copy", created = System.currentTimeMillis())
        upsert(c); return c
    }

    private fun dailyCopy() {
        runCatching {
            if (plans.isEmpty()) return
            val f = File(backupDir, "floorplan-${Day.today()}.json")
            if (!f.exists()) {
                f.writeText(Json.all(plans.toList()).toString())
                dailyCopies().drop(14).forEach { it.delete() }
            }
        }
    }

    fun dailyCopies(): List<File> = backupDir.listFiles { x -> x.name.startsWith("floorplan-") && x.name.endsWith(".json") }
        ?.sortedByDescending { it.name } ?: emptyList()

    fun backupText(): String = Json.all(plans.toList()).toString(1)

    /**
     * Brings plans back from a backup. Plans with the same id are replaced by the backup's copy,
     * new ones are added, and nothing else is removed. Returns how many plans were read, or -1 if it is not our file.
     */
    fun restore(text: String): Int {
        val o = runCatching { JSONObject(text) }.getOrNull() ?: return -1
        if (!Json.isOurs(o)) return -1
        val list = Json.plans(o)
        list.forEach { p ->
            val i = plans.indexOfFirst { it.id == p.id }
            if (i >= 0) plans[i] = p else plans.add(p)
        }
        save()
        return list.size
    }
}

object Prefs {
    private val p get() = Repo.prefs
    var theme: Int
        get() = p.getInt("theme", 0)
        set(v) { p.edit().putInt("theme", v).apply() }
    var units: Units
        get() = if (p.getInt("units", 0) == 1) Units.METRES else Units.FEET
        set(v) { p.edit().putInt("units", if (v == Units.METRES) 1 else 0).apply() }
    /** Grid snap: 0 off, 1 fine, 2 normal, 3 coarse. */
    var snap: Int
        get() = p.getInt("snap", 2)
        set(v) { p.edit().putInt("snap", v).apply() }
    var wall: Double
        get() = p.getFloat("wall", 5f).toDouble()
        set(v) { p.edit().putFloat("wall", v.toFloat()).apply() }
    var showDims: Boolean
        get() = p.getBoolean("dims", true)
        set(v) { p.edit().putBoolean("dims", v).apply() }
    var showFurniture: Boolean
        get() = p.getBoolean("furn", true)
        set(v) { p.edit().putBoolean("furn", v).apply() }
    var showElec: Boolean
        get() = p.getBoolean("elec", true)
        set(v) { p.edit().putBoolean("elec", v).apply() }
}
