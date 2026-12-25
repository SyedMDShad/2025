package bd.shad.gold

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.abs

/**
 * All saved data lives in one JSON file inside the app's private storage (files/data/gold.json).
 * Android keeps this folder when the app is updated, so prices, history and jewellery stay forever.
 * Each save writes a new file first and then swaps it in, and keeps the previous file as a spare.
 */
object Repo {
    private var loaded = false
    private val lock = Any()
    private val scope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }
    private var running: Deferred<Outcome>? = null
    private var worldJob: Job? = null
    private var daysJob: Job? = null
    private var mainGood = false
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
    /** BAJUS gold rate of past days, oldest first. In its own file, so it never touches the person's own data. */
    var days by mutableStateOf<List<DayRate>>(emptyList()); private set
    /** The last try found no rate. */
    var failed by mutableStateOf(false); private set

    var refreshing by mutableStateOf(false); private set
    var status by mutableStateOf(""); private set

    lateinit var prefs: SharedPreferences; private set

    /** Reads the file again after the old app's records came over. */
    fun reload(ctx: Context) { synchronized(lock) { loaded = false; init(ctx) } }

    fun init(ctx: Context) {
        synchronized(lock) {
            if (loaded) return
            prefs = ctx.applicationContext.getSharedPreferences("gold_settings", Context.MODE_PRIVATE)
            dir = File(ctx.applicationContext.filesDir, "gold/data").apply { mkdirs() }
            val main = File(dir, "gold.json"); val spare = File(dir, "gold.json.bak")
            val first = readJson(main); mainGood = first != null
            val o = first ?: readJson(spare)
            if (o != null) apply(o)
            days = runCatching { File(dir, "days.json").takeIf { it.exists() }?.let { GoldR.parseDays(it.readText()) } }.getOrNull() ?: emptyList()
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
            // A damaged file must never replace the good spare.
            if (main.exists() && mainGood) main.copyTo(spare, overwrite = true)
            mainGood = true
            if (!tmp.renameTo(main)) { main.writeText(text); tmp.delete() }
        }
    }

    /** Restores from a backup file made by Export. Returns false if the file is not a Gold Update backup. */
    fun restore(text: String): Boolean {
        val o = runCatching { JSONObject(text) }.getOrNull() ?: return false
        if (!o.has("jewels") && !o.has("history")) return false
        // What is here now is kept as a copy first, so a wrong restore can be undone.
        runCatching { File(dir, "before-restore-${System.currentTimeMillis()}.json").writeText(toJson().toString()) }
        synchronized(lock) { apply(o) }
        save(); return true
    }

    /** Prices to show: the last BAJUS rate, or only when there has never been one, the estimate from the world price. */
    val active: RateSet? get() = bajus ?: spot?.toRateSet()

    fun upsertJewel(j: Jewel) {
        val i = jewels.indexOfFirst { it.id == j.id }
        if (i >= 0) jewels[i] = j else jewels.add(0, j)
        save()
    }

    fun deleteJewel(id: String) { jewels.removeAll { it.id == id }; save() }

    data class Outcome(val local: RateSet?, val changed: Boolean, val previous: RateSet?)

    /** The world price, only when the saved one is older than 6 hours. It never holds the BAJUS rate back. */
    private fun world() {
        if (worldJob?.isActive == true || System.currentTimeMillis() - (spot?.fetchedAt ?: 0L) < 6 * 3600_000L) return
        worldJob = scope.launch {
            val s = withContext(Dispatchers.IO) { Intl.latest() } ?: return@launch
            spot = s; intlDays[s.day.ifBlank { Day.today() }] = s; intlVersion++
            bajus?.let { if (it.fresh() && s.day == Day.of(it.fetchedAt)) Premium.learn(it, s) }
            save()
        }
    }

    /** Past days, at most once in 6 hours and only while the app is open. */
    fun loadDays() {
        val now = System.currentTimeMillis()
        if (daysJob?.isActive == true || (days.isNotEmpty() && now - Prefs.daysAt < 6 * 3600_000L) || now - daysTry < 60_000L) return
        daysTry = now
        daysJob = scope.launch {
            val l = withContext(Dispatchers.IO) { GoldR.days() }
            // A shorter list than the saved one is a broken answer.
            if (l.size < 30 || l.size < days.size * 0.9) return@launch
            days = l; Prefs.daysAt = System.currentTimeMillis()
            withContext(Dispatchers.IO) { writeDays(l) }
        }
    }
    private var daysTry = 0L

    private fun writeDays(l: List<DayRate>) = runCatching {
        val a = JSONArray(); val g = Units.GRAM_PER_VORI
        l.forEach { d -> a.put(JSONObject().put("date", d.day).put("k22", d.gold.getValue(Grade.K22) / g).put("k21", d.gold.getValue(Grade.K21) / g)
            .put("k18", d.gold.getValue(Grade.K18) / g).put("traditional", d.gold.getValue(Grade.TRAD) / g)) }
        val tmp = File(dir, "days.json.tmp"); tmp.writeText(a.toString()); tmp.renameTo(File(dir, "days.json"))
    }

    /** True when it is worth asking again: no fresh rate yet, or the last good answer is 15 minutes old. */
    fun due(): Boolean {
        val age = System.currentTimeMillis() - lastCheck
        return running?.isActive != true && (age < 0 || age > 15 * 60_000L || (failed && age > 30_000L) || (bajus == null && age > 30_000L))
    }

    /** Gets the rate. The saved one stays on the screen meanwhile. Whoever asks while it runs gets the same answer. */
    suspend fun refresh(background: Boolean = false): Outcome = withContext(Dispatchers.Main.immediate) {
        if (!background) world()
        val r = running?.takeIf { it.isActive } ?: scope.async { ask() }.also { running = it }
        r.await()
    }

    private suspend fun ask(): Outcome {
        refreshing = true
        try {
            val hint = spot?.takeIf { System.currentTimeMillis() - it.fetchedAt < 14 * 86400_000L }
            val got = withContext(Dispatchers.IO) { GoldR.latest(hint) }
            lastCheck = System.currentTimeMillis(); failed = got == null
            val old = bajus
            var changed = false
            val local = got?.takeIf { old == null || it.fetchedAt >= old.fetchedAt }
            if (local != null) {
                lastBajusOk = lastCheck
                // Silver missing in one answer does not wipe the saved silver rate.
                val full = if (local.silver.isEmpty() && old != null) local.copy(silver = old.silver) else local
                if (!full.sameAs(old)) {
                    changed = old != null
                    if (old != null) bajusPrev = old
                    history.add(HistPoint(Day.of(full.fetchedAt), full.fetchedAt, full.gold, full.silver))
                }
                bajus = full
            }
            status = if (got != null) "" else if (bajus != null) "No new rate could be read just now. The last one stays below, with its date." else "The rate could not be read. Check the internet and try again."
            save()
            return Outcome(if (got != null) bajus else null, changed, old)
        } finally { refreshing = false }
    }

    private val noSuchDay = HashSet<String>()
    /** World silver prices of past days for the silver chart. A past day never changes, so each is read once. */
    suspend fun loadSilverDays(list: List<String>) {
        val missing = list.filter { (intlDays[it]?.xagBdt ?: 0.0) <= 0.0 && it !in noSuchDay }.reversed()
        for (part in missing.chunked(8)) {
            val sem = Semaphore(4)
            val got = withContext(Dispatchers.IO) { coroutineScope { part.map { d -> async { sem.withPermit { d to Intl.silverOn(d) } } }.awaitAll() } }
            if (got.all { it.second <= 0 } && part.size > 2) { return }
            got.forEach { (d, v) -> if (v > 0) intlDays[d] = Spot(d, intlDays[d]?.xauBdt ?: 0.0, v) else noSuchDay += d }
            intlVersion++; save()
        }
    }

    /** The first day of the gold rate that holds now, and how much it moved then. */
    fun since(grade: Grade): Pair<Double, String>? {
        val now = bajus?.gold?.get(grade) ?: return null
        val i = days.indexOfLast { abs((it.gold[grade] ?: 0.0) - now) > 1.0 }
        if (i < 0 || i == days.lastIndex) return null
        return (now - days[i].gold.getValue(grade)) to days[i + 1].day
    }

    /** Change of the rate against the one before it. */
    fun change(metal: Metal, grade: Grade): Double? {
        if (metal == Metal.GOLD) since(grade)?.let { return it.first }
        val now = bajus?.price(metal, grade) ?: return null
        val before = bajusPrev?.price(metal, grade) ?: return null
        return now - before
    }
}

/** Small settings, kept in SharedPreferences (also kept across updates). */
object Prefs {
    private val p get() = Repo.prefs
    var theme: Int get() = p.getInt("theme", 0); set(v) = p.edit().putInt("theme", v).apply()
    var daysAt: Long get() = p.getLong("daysAt", 0); set(v) = p.edit().putLong("daysAt", v).apply()
    var updateAt: Long get() = p.getLong("updateAt", 0); set(v) = p.edit().putLong("updateAt", v).apply()
    var unitGram: Boolean get() = p.getBoolean("unitGram", false); set(v) = p.edit().putBoolean("unitGram", v).apply()
    var making: Double get() = p.getFloat("making", 6f).toDouble(); set(v) = p.edit().putFloat("making", v.toFloat()).apply()
    var vat: Double get() = p.getFloat("vat", 5f).toDouble(); set(v) = p.edit().putFloat("vat", v.toFloat()).apply()
    var alertChange: Boolean get() = p.getBoolean("alertChange", true); set(v) = p.edit().putBoolean("alertChange", v).apply()
    var alertBelow: Double get() = p.getFloat("alertBelow", 0f).toDouble(); set(v) = p.edit().putFloat("alertBelow", v.toFloat()).apply()
    var alertAbove: Double get() = p.getFloat("alertAbove", 0f).toDouble(); set(v) = p.edit().putFloat("alertAbove", v.toFloat()).apply()
    var alertGrade: String get() = p.getString("alertGrade", "22") ?: "22"; set(v) = p.edit().putString("alertGrade", v).apply()
    var checkHours: Int get() = p.getInt("checkHours", 3); set(v) = p.edit().putInt("checkHours", v).apply()
    var belowSent: Boolean get() = p.getBoolean("belowSent", false); set(v) = p.edit().putBoolean("belowSent", v).apply()
    var aboveSent: Boolean get() = p.getBoolean("aboveSent", false); set(v) = p.edit().putBoolean("aboveSent", v).apply()
    var askedNotify: Boolean get() = p.getBoolean("askedNotify", false); set(v) = p.edit().putBoolean("askedNotify", v).apply()
}
