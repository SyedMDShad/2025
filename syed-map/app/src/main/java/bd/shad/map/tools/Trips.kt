package bd.shad.map.tools

import android.content.Context
import bd.shad.map.route.LL
import com.shad.syed.core.Store
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.ZoneId

/**
 * The saved trips: files/trips.json (as before) and, since version 1.4, the way of each trip in files/paths/<id>.txt. Only the tools write them.
 * A trip with directions runs in the map's process: it leaves its way in files/guided/, and it is taken in here when a page needs the trips.
 */
object Trips {
    val zone: ZoneId get() = ZoneId.systemDefault()
    fun pathFile(c: Context, id: Long) = File(File(c.filesDir, "paths"), "$id.txt")
    fun path(c: Context, id: Long): List<Pt> = Paths.read(pathFile(c, id))?.points ?: emptyList()

    private fun ll(o: JSONObject, k: String): LL? = o.optJSONArray(k)?.let { LL(it.getDouble(0), it.getDouble(1)) }
    private fun arr(p: LL) = JSONArray().put(Math.round(p.lat * 1e6) / 1e6).put(Math.round(p.lon * 1e6) / 1e6)

    fun of(c: Context, o: JSONObject) = Journey(o.optLong("id"), o.optLong("start"), o.optLong("end"), o.optString("mode"), o.optDouble("dist", 0.0), o.optDouble("top", 0.0), o.optLong("moving"),
        ll(o, "a"), ll(o, "b"), o.optString("na"), o.optString("nb"), o.optString("notes"), o.has("a") && pathFile(c, o.optLong("id")).exists(), o.optBoolean("guided"),
        o.optJSONObject("cost")?.let { x -> TripMath.COSTS.map { it.first }.filter { x.optInt(it) > 0 }.associateWith { x.optInt(it) } } ?: emptyMap())

    /** All trips, the oldest first. Slow the first time after a trip (names of its two ends): not on the main thread. */
    @Synchronized fun all(c: Context): List<Journey> {
        guided(c)
        Store.update(c, "trips") { d -> ends(c, d) }
        val a = Store.list(c, "trips")
        return (0 until a.length()).map { of(c, a.getJSONObject(it)) }.sortedBy { it.start }
    }

    /** where a new trip began and ended, and the districts it went through */
    private fun ends(c: Context, d: JSONObject): Boolean {
        val a = d.optJSONArray("items") ?: return false
        var any = false
        for (i in 0 until a.length()) { val o = a.getJSONObject(i)
            if (o.optBoolean("seen")) continue
            val p = path(c, o.optLong("id"))
            if (p.size > 1) { o.put("a", arr(p.first().at)).put("b", arr(p.last().at)).put("na", Spots.name(c, p.first().at)).put("nb", Spots.name(c, p.last().at))
                Visits.trip(c, p, Instant.ofEpochMilli(o.optLong("start")).atZone(zone).toLocalDate()) }
            o.put("seen", true); any = true }
        return any
    }

    private fun guided(c: Context) {
        val dir = File(c.filesDir, "guided"); val files = dir.listFiles().orEmpty()
        // ".part" is still being written, unless the phone ended the app on the way
        for (f in files.filter { it.name.endsWith(".txt") || it.name.endsWith(".part") && System.currentTimeMillis() - it.lastModified() > 30 * 60_000L }) {
            val r = Paths.read(f); val p = r?.points ?: emptyList(); val far = Paths.length(p)
            if (r == null || p.size < 10 || far < 500) { f.delete(); continue }
            val end = r.start + p.last().t * 1000L
            Store.update(c, "trips") { d -> val a = d.optJSONArray("items") ?: JSONArray().also { d.put("items", it) }
                val twice = (0 until a.length()).any { i -> val o = a.getJSONObject(i); o.optLong("id") == r.start || minOf(end, o.optLong("end")) - maxOf(r.start, o.optLong("start")) > (end - r.start) / 2 }
                if (!twice) { val to = pathFile(c, r.start); to.parentFile?.mkdirs(); f.copyTo(to, true); val m = Paths.moving(p)
                    a.put(JSONObject().put("id", r.start).put("mode", r.kind).put("start", r.start).put("end", end).put("dist", far).put("top", p.maxOf { it.v }.toDouble()).put("avg", if (m > 0) far / m * 3.6 else 0.0).put("moving", m).put("notes", "").put("guided", true)) }
                !twice }
            f.delete()
        }
    }

    /** changes one trip and saves */
    fun change(c: Context, id: Long, f: (JSONObject) -> Unit) = Store.update(c, "trips") { d -> val a = d.optJSONArray("items") ?: return@update false
        var hit = false; for (i in 0 until a.length()) if (a.getJSONObject(i).optLong("id") == id) { f(a.getJSONObject(i)); hit = true }; hit }
    fun remove(c: Context, id: Long) { Store.update(c, "trips") { d -> val a = d.optJSONArray("items") ?: return@update false; val b = JSONArray(); for (i in 0 until a.length()) if (a.getJSONObject(i).optLong("id") != id) b.put(a.getJSONObject(i)); d.put("items", b); true }; pathFile(c, id).delete() }
    fun setCost(c: Context, id: Long, m: Map<String, Int>) = change(c, id) { o -> val x = JSONObject(); m.forEach { (k, v) -> if (v > 0) x.put(k, v) }; o.put("cost", x) }
}
