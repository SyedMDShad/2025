package bd.shad.gold

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * All saved data lives in one JSON file inside the app's private storage (files/data/gold.json).
 * Android keeps this folder when the app is updated, so prices, history and jewellery stay forever.
 * Each save writes a new file first and then swaps it in, and keeps the previous file as a spare.
 */
object Repo {
    private var loaded = false
    private val lock = Any()
    private val refreshMutex = Mutex()
    private lateinit var dir: File

    var bajus by mutableStateOf<RateSet?>(null); private set
    var bajusPrev by mutableStateOf<RateSet?>(null); private set
    var spot by mutableStateOf<Spot?>(null); private set
    var lastCheck by mutableStateOf(0L); private set
    var lastBajusOk by mutableStateOf(0L); private set
    val history = mutableStateListOf<HistPoint>()
    val jewels = mutableStateListOf<Jewel>()
    val intlDays = LinkedHashMap<String, Spot>()
    var intlVersion by mutableStateOf(0); private set

    var refreshing by mutableStateOf(false); private set
    var status by mutableStateOf(""); private set

    lateinit var prefs: SharedPreferences; private set

    fun init(ctx: Context) {
        synchronized(lock) {
            if (loaded) return
            prefs = ctx.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
            dir = File(ctx.applicationContext.filesDir, "data").apply { mkdirs() }
            val main = File(dir, "gold.json"); val spare = File(dir, "gold.json.bak")
            val o = readJson(main) ?: readJson(spare)
            if (o != null) apply(o)
            loaded = true
        }
    }

    private fun readJson(f: File): JSONObject? = runCatching { if (f.exists()) JSONObject(f.readText()) else null }
        .onFailure { Log.w(TAG, "could not read ${f.name}: ${it.message}") }.getOrNull()

    private fun apply(o: JSONObject) {
        bajus = RateSet.fromJson(o.optJSONObject("bajus"))
        bajusPrev = RateSet.fromJson(o.optJSONObject("bajusPrev"))
        spot = Spot.fromJson(o.optJSONObject("spot"))
        Premium.restore(o.optJSONObject("premium"))
        lastCheck = o.optLong("lastCheck"); lastBajusOk = o.optLong("lastBajusOk")
        history.clear(); o.optJSONArray("history")?.objects()?.mapNotNull { HistPoint.fromJson(it) }?.let { history.addAll(it) }
        jewels.clear(); o.optJSONArray("jewels")?.objects()?.map { Jewel.fromJson(it) }?.let { jewels.addAll(it) }
        intlDays.clear()
        o.optJSONObject("intl")?.let { m -> m.keys().forEach { k -> Spot.fromJson(m.optJSONObject(k))?.let { intlDays[k] = it } } }
        intlVersion++
    }

    fun toJson(): JSONObject = JSONObject().put("version", 1)
        .put("bajus", bajus?.toJson()).put("bajusPrev", bajusPrev?.toJson()).put("spot", spot?.toJson()).put("premium", Premium.toJson())
        .put("lastCheck", lastCheck).put("lastBajusOk", lastBajusOk)
        .put("history", JSONArray().apply { history.forEach { put(it.toJson()) } })
        .put("jewels", JSONArray().apply { jewels.forEach { put(it.toJson()) } })
        .put("intl", JSONObject().apply { intlDays.toSortedMap().forEach { (k, v) -> put(k, JSONObject().put("day", k).put("xauBdt", v.xauBdt).put("xagBdt", v.xagBdt)) } })

    fun save() {
        synchronized(lock) {
            val text = toJson().toString()
            val main = File(dir, "gold.json"); val tmp = File(dir, "gold.json.tmp"); val spare = File(dir, "gold.json.bak")
            tmp.writeText(text)
            if (main.exists()) main.copyTo(spare, overwrite = true)
            if (!tmp.renameTo(main)) { main.writeText(text); tmp.delete() }
        }
    }

    /** Restores from a backup file made by Export. Returns false if the file is not a SYED Gold backup. */
    fun restore(text: String): Boolean {
        val o = runCatching { JSONObject(text) }.getOrNull() ?: return false
        if (!o.has("jewels") && !o.has("history")) return false
        synchronized(lock) { apply(o) }
        save(); return true
    }

    /** Prices to show: BAJUS when we have read it at least once, else the estimate from the world price. */
    val active: RateSet? get() = bajus ?: spot?.toRateSet()

    fun upsertJewel(j: Jewel) {
        val i = jewels.indexOfFirst { it.id == j.id }
        if (i >= 0) jewels[i] = j else jewels.add(0, j)
        save()
    }

    fun deleteJewel(id: String) { jewels.removeAll { it.id == id }; save() }

    data class Outcome(val local: RateSet?, val changed: Boolean, val previous: RateSet?)

    /**
     * Gets fresh prices. webGrab is a second try that opens the BAJUS page in a hidden browser
     * (only from the open app), for when the plain download is refused.
     */
    suspend fun refresh(webGrab: (suspend () -> String?)? = null): Outcome = refreshMutex.withLock {
        refreshing = true; status = "Getting today's prices…"
        try {
            val sp = withContext(Dispatchers.IO) { Intl.latest() }
            if (sp != null) { spot = sp; intlDays[sp.day.ifBlank { Day.today() }] = sp; intlVersion++ }
            var local = withContext(Dispatchers.IO) { Bajus.fetch(sp ?: spot) }
            if (local == null && webGrab != null) {
                status = "Opening the BAJUS page…"
                val txt = runCatching { webGrab() }.getOrNull()
                if (txt != null) {
                    local = BajusParser.parse(txt, sp ?: spot)
                    Log.i(TAG, if (local != null) "BAJUS ok from web view: ${local.toJson()}" else "web view text had no prices: " + txt.take(1500).replace('\n', '|'))
                }
            }
            lastCheck = System.currentTimeMillis()
            var changed = false; var previous: RateSet? = null
            if (local != null) {
                lastBajusOk = lastCheck
                if (sp != null) Premium.learn(local, sp)
                val old = bajus
                if (!local.sameAs(old)) {
                    changed = old != null; previous = old
                    if (old != null) bajusPrev = old
                    bajus = local
                    history.add(HistPoint(local.effective.ifBlank { Day.today() }, local.fetchedAt, local.gold, local.silver))
                } else {
                    bajus = local.copy(effective = local.effective.ifBlank { old?.effective ?: "" })
                }
            }
            status = when {
                local != null -> ""
                sp != null && bajus != null -> "Could not reach BAJUS. Showing the last BAJUS prices."
                sp != null -> "Could not reach BAJUS. Showing an estimate from the world price."
                bajus != null -> "No internet. Showing saved prices."
                else -> "No internet. Pull down to try again."
            }
            save()
            Outcome(local, changed, previous)
        } finally { refreshing = false }
    }

    /** Fills in world prices for past days (for the chart). Past days never change, so each is fetched only once. */
    suspend fun loadIntlDays(days: List<String>) {
        val missing = days.filter { !intlDays.containsKey(it) }
        if (missing.isEmpty()) return
        val sem = Semaphore(6)
        val got = withContext(Dispatchers.IO) {
            coroutineScope { missing.map { d -> async { sem.withPermit { d to runCatching { Intl.onDay(d) }.getOrNull() } } }.awaitAll() }
        }
        var any = false
        got.forEach { (d, s) -> if (s != null) { intlDays[d] = s; any = true } }
        if (any) { intlVersion++; save() }
    }

    /** Change of the shown price since the previous BAJUS price set. */
    fun change(metal: Metal, grade: Grade): Double? {
        val now = bajus?.price(metal, grade) ?: return null
        val before = bajusPrev?.price(metal, grade) ?: return null
        return now - before
    }
}

/** Small settings, kept in SharedPreferences (also kept across updates). */
object Prefs {
    private val p get() = Repo.prefs
    var theme: Int get() = p.getInt("theme", 0); set(v) = p.edit().putInt("theme", v).apply()
    var unitGram: Boolean get() = p.getBoolean("unitGram", false); set(v) = p.edit().putBoolean("unitGram", v).apply()
    var making: Double get() = p.getFloat("making", 6f).toDouble(); set(v) = p.edit().putFloat("making", v.toFloat()).apply()
    var vat: Double get() = p.getFloat("vat", 5f).toDouble(); set(v) = p.edit().putFloat("vat", v.toFloat()).apply()
    var alertChange: Boolean get() = p.getBoolean("alertChange", true); set(v) = p.edit().putBoolean("alertChange", v).apply()
    var alertBelow: Double get() = p.getFloat("alertBelow", 0f).toDouble(); set(v) = p.edit().putFloat("alertBelow", v.toFloat()).apply()
    var alertAbove: Double get() = p.getFloat("alertAbove", 0f).toDouble(); set(v) = p.edit().putFloat("alertAbove", v.toFloat()).apply()
    var alertGrade: String get() = p.getString("alertGrade", "22") ?: "22"; set(v) = p.edit().putString("alertGrade", v).apply()
    var checkHours: Int get() = p.getInt("checkHours", 1); set(v) = p.edit().putInt("checkHours", v).apply()
    var belowSent: Boolean get() = p.getBoolean("belowSent", false); set(v) = p.edit().putBoolean("belowSent", v).apply()
    var aboveSent: Boolean get() = p.getBoolean("aboveSent", false); set(v) = p.edit().putBoolean("aboveSent", v).apply()
    var askedNotify: Boolean get() = p.getBoolean("askedNotify", false); set(v) = p.edit().putBoolean("askedNotify", v).apply()
}
