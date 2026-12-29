package bd.shad.map.tools

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import bd.shad.map.MapFiles
import bd.shad.map.PlaceDb
import bd.shad.map.find.PlacesDb
import bd.shad.map.route.LL
import bd.shad.map.route.distance
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

/** One of the 64 districts: its borders, and how large it is (as a part of the country). */
class District(val no: Int, val name: String, val division: Int, val rings: List<FloatArray>) {
    private val box = floatArrayOf(rings.minOf { r -> lons(r).min() }, rings.minOf { r -> lats(r).min() }, rings.maxOf { r -> lons(r).max() }, rings.maxOf { r -> lats(r).max() })
    private fun lons(r: FloatArray) = List(r.size / 2) { r[it * 2] }
    private fun lats(r: FloatArray) = List(r.size / 2) { r[it * 2 + 1] }
    val area = rings.sumOf { r -> var s = 0.0; var j = r.size / 2 - 1; for (i in 0 until r.size / 2) { s += (r[j * 2].toDouble() * r[i * 2 + 1] - r[i * 2].toDouble() * r[j * 2 + 1]); j = i }; abs(s) / 2 * cos(r[1] * PI / 180) }
    /** a place inside it for its name */
    val middle: LL by lazy { val r = rings.maxByOrNull { it.size }!!; LL(lats(r).average(), lons(r).average()) }

    fun has(p: LL): Boolean {
        val x = p.lon.toFloat(); val y = p.lat.toFloat()
        if (x < box[0] || y < box[1] || x > box[2] || y > box[3]) return false
        var on = false
        for (r in rings) { var j = r.size / 2 - 1
            for (i in 0 until r.size / 2) { if (r[i * 2 + 1] > y != r[j * 2 + 1] > y && x < (r[j * 2] - r[i * 2]) * (y - r[i * 2 + 1]) / (r[j * 2 + 1] - r[i * 2 + 1]) + r[i * 2]) on = !on; j = i } }
        return on
    }

    companion object {
        val DIVISIONS = listOf("Dhaka", "Chattogram", "Rajshahi", "Khulna", "Barishal", "Sylhet", "Rangpur", "Mymensingh")

        fun parse(s: String): List<District> { val a = JSONArray(s)
            return (0 until a.length()).map { n -> val d = a.getJSONArray(n); val rr = d.getJSONArray(2)
                District(n, d.getString(0), d.getInt(1), (0 until rr.length()).map { k -> val q = rr.getJSONArray(k); val out = FloatArray(q.length()); var x = 0; var y = 0
                    for (i in 0 until q.length() step 2) { x += q.getInt(i); y += q.getInt(i + 1); out[i] = x / 1000f; out[i + 1] = y / 1000f }; out }) } }

        private var kept: List<District>? = null
        @Synchronized fun all(c: Context): List<District> = kept ?: parse(c.assets.open("districts.json").use { it.readBytes().decodeToString() }).also { kept = it }
        private var last: District? = null
        fun at(c: Context, p: LL): District? = last?.takeIf { it.has(p) } ?: all(c).firstOrNull { it.has(p) }?.also { last = it }
    }
}

/**
 * Which districts he has been in, and since when. The map writes what it sees into a file of its own (seen-map.txt), the tools keep the list
 * (land.json): two processes never write the same file.
 */
object Visits {
    private fun seenFile(c: Context) = File(c.filesDir, "seen-map.txt")
    private var last = 0L
    private var known: HashSet<String>? = null

    /** From the map, with every position: looks once a minute, and writes only a district that is new. */
    fun seen(c: Context, p: LL) {
        val now = System.currentTimeMillis()
        if (now - last < 60_000) return
        last = now
        val d = District.at(c, p) ?: return
        val k = known ?: runCatching { seenFile(c).readLines().map { it.substringBefore('\t') }.toHashSet() }.getOrDefault(HashSet()).also { known = it }
        if (k.add(d.name)) runCatching { seenFile(c).appendText("${d.name}\t${LocalDate.now()}\n") }
    }

    class Visit(val day: String, /** ticked by hand */ val hand: Boolean)

    /** Everything known now, by the name of the district. Runs in the tools. */
    fun all(c: Context): Map<String, Visit> {
        val o = com.shad.syed.core.Store.read(c, "land").optJSONObject("seen") ?: JSONObject()
        val out = HashMap<String, Visit>()
        for (k in o.keys()) o.getJSONObject(k).let { out[k] = Visit(it.optString("day"), it.optBoolean("hand")) }
        runCatching { seenFile(c).readLines() }.getOrDefault(emptyList()).forEach { l -> val p = l.split('\t'); if (p.size == 2) add(out, p[0], p[1]) }
        return out
    }
    private fun add(m: HashMap<String, Visit>, name: String, day: String) { val v = m[name]; if (v == null || v.hand && v.day.isEmpty() || v.day > day) m[name] = Visit(day, false) }

    /** the districts along a trip */
    fun trip(c: Context, points: List<Pt>, day: LocalDate) {
        val names = LinkedHashSet<String>(); var p: LL? = null
        for (q in points) if (p == null || distance(p, q.at) > 1500) { p = q.at; District.at(c, q.at)?.let { names += it.name } }
        if (names.isEmpty()) return
        com.shad.syed.core.Store.update(c, "land") { o -> val s = o.optJSONObject("seen") ?: JSONObject().also { o.put("seen", it) }; var new = false
            for (n in names) { val v = s.optJSONObject(n); if (v == null || v.optBoolean("hand") || v.optString("day") > "$day") { s.put(n, JSONObject().put("day", "$day")); new = true } }; new }
    }
    /** ticked or unticked by hand; one that the phone has seen itself stays */
    fun hand(c: Context, name: String, on: Boolean) = com.shad.syed.core.Store.update(c, "land") { o -> val s = o.optJSONObject("seen") ?: JSONObject().also { o.put("seen", it) }
        if (on) { if (!s.has(name)) s.put(name, JSONObject().put("day", "").put("hand", true)) } else s.remove(name); true }
}

/** Kilometres and minutes by road between the main towns of the 64 districts, worked out once with the app's own road network (data/distances). */
class Distances(s: String) {
    private val o = JSONObject(s)
    val towns: List<Pair<String, LL>> = o.getJSONArray("towns").let { a -> (0 until a.length()).map { i -> a.getJSONArray(i).let { it.getString(0) to LL(it.getDouble(1), it.getDouble(2)) } } }
    private val km = ints("km"); private val min = ints("min"); private val ferry = ints("ferry").toHashSet()
    private fun ints(k: String) = o.getJSONArray(k).let { a -> IntArray(a.length()) { a.getInt(it) } }
    private fun no(a: Int, b: Int): Int { val i = minOf(a, b); val j = maxOf(a, b); return i * towns.size - i * (i + 1) / 2 + j - i - 1 }
    fun km(a: Int, b: Int) = if (a == b) 0.0 else km[no(a, b)] / 10.0
    fun minutes(a: Int, b: Int) = if (a == b) 0 else min[no(a, b)]
    fun ferry(a: Int, b: Int) = a != b && no(a, b) in ferry
    fun nearest(p: LL) = towns.indices.minByOrNull { distance(towns[it].second, p) }!!

    companion object {
        private var kept: Distances? = null
        @Synchronized fun get(c: Context) = kept ?: Distances(c.assets.open("distances.json").use { it.readBytes().decodeToString() }).also { kept = it }
    }
}

/** A name for a place of a trip: his saved place, a stop close by, else the area, else the closest town. Used in the tools' process, which only reads the map's files. */
object Spots {
    class Saved(val name: String, val home: Boolean, val at: LL)

    fun saved(c: Context): List<Saved> = runCatching { val a = JSONArray(File(c.filesDir, "saved.json").readText())
        (0 until a.length()).map { a.getJSONObject(it) }.map { Saved(it.optString("name").ifBlank { "Saved place" }, it.optString("kind") in listOf("home", "work"), LL(it.getDouble("lat"), it.getDouble("lon"))) } }.getOrDefault(emptyList())

    private var stops: List<Pair<String, LL>>? = null
    /** bus stops, metro and railway stations */
    @Synchronized fun stops(c: Context): List<Pair<String, LL>> = stops ?: runCatching { val a = JSONObject(c.assets.open("transit.json").use { it.readBytes().decodeToString() }).getJSONArray("stops")
        (0 until a.length()).map { a.getJSONArray(it) }.filter { it.length() > 4 }.map { it.getString(0) to LL(it.getDouble(3), it.getDouble(4)) } }.getOrDefault(emptyList()).also { stops = it }

    fun <T> places(c: Context, use: (PlacesDb) -> T): T? { val f = MapFiles.file(c, "bd.places") ?: return null
        val db = runCatching { PlacesDb(PlaceDb(f)) }.getOrNull() ?: return null
        return try { use(db) } catch (_: Exception) { null } finally { runCatching { db.close() } } }

    fun name(c: Context, p: LL, short: Boolean = true): String {
        saved(c).minByOrNull { distance(it.at, p) }?.let { if (distance(it.at, p) < 200) return it.name }
        stops(c).minByOrNull { distance(it.second, p) }?.let { if (distance(it.second, p) < 700) return it.first }
        places(c) { it.areaOf(p, true) }?.takeIf { it.isNotBlank() }?.let { return if (short) it.substringBefore(',').trim() else it }
        return Distances.get(c).let { it.towns[it.nearest(p)].first }
    }
}
