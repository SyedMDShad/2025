package bd.shad.steps

import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * The counting itself, with no Android in it, so every case can be tested.
 *
 * The phone's step sensor gives one number: all steps since the phone was started. This turns that number into steps per day and hour.
 * The file has the same three fields as in SyedPlus (days, counter, boot), so both apps can read it. "x" is only for this app:
 *   bc  which start of the phone the last reading is from      el  when it was read, in time since that start
 *   sl  per day: how many steps may be missing here (0 = none, -1 = not known); only that much is ever taken over from SyedPlus
 *   sb  per day: steps counted since the phone's last start    hi, ad  the number before the sensor jumped back, and steps since then
 */
object Engine {
    /** one look at the sensor. [wall] and [elapsed] are when the last of these steps was made; [boot] is the phone's own count of its starts */
    class Reading(val counter: Double, val wall: Long, val elapsed: Long, val boot: Int, /** this reading follows the one before it without a break in listening */ val stream: Boolean = false)
    /** [n] steps made between [from] and [to]; [event] is a word for the counting check page */
    class Add(val from: Long, val to: Long, val n: Int, val stream: Boolean)
    class Result(val adds: List<Add>, val events: List<String>)

    private const val MAX_PER_SEC = 5.0          // nobody makes more steps than this for long
    private const val MISS_PER_MIN = 130.0       // the most that can be missing for each minute that was not seen
    /** before this date the phone's clock is plainly wrong (flat battery, no network yet) */
    const val CLOCK_OK = 1_796_000_000_000L - 40L * 86_400_000L

    fun day(t: Long, z: ZoneId): LocalDate = Instant.ofEpochMilli(t).atZone(z).toLocalDate()
    private fun JSONObject.obj(k: String): JSONObject = optJSONObject(k) ?: JSONObject().also { put(k, it) }
    private fun JSONObject.plus(k: String, v: Double) = put(k, optDouble(k, 0.0) + v)

    fun read(o: JSONObject, r: Reading, z: ZoneId, hours: DoubleArray? = null): Result {
        if (r.wall < CLOCK_OK || r.counter < 0 || r.counter.isNaN()) return Result(emptyList(), emptyList())
        val ev = ArrayList<String>()
        val bootAt = r.wall - r.elapsed; val today = day(r.wall, z)
        val last = o.optDouble("counter", -1.0); val x = o.optJSONObject("x"); val known = x != null && x.has("bc")
        val s = x ?: JSONObject().also { o.put("x", it) }
        val sl = s.obj("sl"); val sb = s.obj("sb")
        var n = 0.0; var from = r.wall; var stream = r.stream
        if (last < 0) sl.put(today.toString(), -1)       // the very first look: count from here
        else {
            val lastWall = if (known) r.wall - (r.elapsed - s.optLong("el")) else o.optLong("seen", 0L)
            val same = if (known) s.optInt("bc") == r.boot else abs(bootAt - o.optLong("boot", 0)) <= 60_000
            if (same) {
                if (known && r.elapsed <= s.optLong("el") && r.counter <= last) return Result(emptyList(), ev)      // an old reading that came late
                val sec = if (known) max(0L, r.elapsed - s.optLong("el")) / 1000.0 else 0.0
                val cap = if (known) 200 + MAX_PER_SEC * sec else 100_000.0
                n = r.counter - last; from = if (known) min(lastWall, r.wall) else max(bootAt, today.atStartOfDay(z).toInstant().toEpochMilli())
                if (n < 0 && !known) n = 0.0
                else if (n < 0) {   // the sensor started again without the phone doing so
                    s.put("hi", last).put("ad", 0); n = min(r.counter, cap); if (r.counter > cap) n = 0.0; ev += "The step sensor started again at ${r.counter.toLong()}"
                } else if (n > cap) {   // a jump that no one can walk: the sensor came back from a wrong value
                    val hi = s.optDouble("hi", -1.0)
                    n = if (hi in 0.0..r.counter) (r.counter - hi - s.optDouble("ad", 0.0)).coerceIn(0.0, cap) else 0.0
                    s.remove("hi"); s.remove("ad"); ev += "A jump of the sensor was left out"
                } else if (s.has("hi")) s.plus("ad", n)
                if (!known) sl.put(today.toString(), -1)
            } else {
                // the phone was started again: the sensor counts from 0 since then
                val seen = if (known) s.optLong("w", 0L) else 0L
                for (k in sb.keys().asSequence().toList()) sb.remove(k)
                s.remove("hi"); s.remove("ad"); stream = false
                if (known && bootAt < seen - 5 * 60_000L) { sl.put(today.toString(), -1); ev += "New phone or changed clock: counting goes on from here" }
                else {
                    from = max(bootAt, seen); n = r.counter; if (n > 60 + MAX_PER_SEC * r.elapsed / 1000.0) n = 0.0
                    ev += "Phone started again"
                    if (known && seen > 0) { val may = min(60_000.0, max(0L, bootAt - seen) / 60_000.0 * MISS_PER_MIN + 20)
                        var d = day(seen, z); while (!d.isAfter(day(max(bootAt, seen), z))) { val k = d.toString(); if (sl.optDouble(k, 0.0) >= 0) sl.plus(k, may); d = d.plusDays(1) } }
                    else sl.put(today.toString(), -1)
                }
            }
            if (known) { var d = day(min(lastWall, r.wall), z); if (d.isBefore(today.minusDays(20))) d = today; while (!d.isAfter(today)) { if (!sl.has(d.toString())) sl.put(d.toString(), 0); d = d.plusDays(1) } }
        }
        o.put("counter", r.counter).put("boot", bootAt)
        s.put("bc", r.boot).put("el", r.elapsed).put("w", r.wall)
        val adds = if (n >= 1) listOf(Add(if (stream) max(from, r.wall - max(60_000L, (n * 1000).toLong())) else from, r.wall, n.toInt(), stream)) else emptyList()
        val days = o.obj("days")
        for (a in adds) for ((d, h) in split(a, z, hours)) { val t = h.sum(); days.plus(d.toString(), t); sb.plus(d.toString(), t) }
        val old = today.minusDays(20).toString(); for (m in listOf(sl, sb)) for (k in m.keys().asSequence().toList()) if (k < old) m.remove(k)
        return Result(adds, ev)
    }

    /**
     * Shares steps out over the hours they were made in. Seconds or minutes: evenly. A long time without a look (the phone kept the total,
     * not the times): by the hours this person usually walks in ([hours], 24 numbers), so a night gets few.
     */
    fun split(a: Add, z: ZoneId, hours: DoubleArray?): Map<LocalDate, DoubleArray> {
        val out = LinkedHashMap<LocalDate, DoubleArray>(); val from = min(a.from, a.to)
        fun put(t: Long, n: Int) { val x = Instant.ofEpochMilli(t).atZone(z); out.getOrPut(x.toLocalDate()) { DoubleArray(24) }[x.hour] += n.toDouble() }
        val parts = ArrayList<Pair<Long, Double>>(); var t = from; val long = a.to - from > 20 * 60_000
        while (t < a.to && parts.size < 24 * 400) {
            val x = Instant.ofEpochMilli(t).atZone(z); val next = min(a.to, x.withMinute(0).withSecond(0).withNano(0).plusHours(1).toInstant().toEpochMilli().let { if (it <= t) t + 3_600_000 else it })
            parts += t to (next - t).toDouble() * (if (long) weight(hours, x.hour) else 1.0); t = next
        }
        val sum = parts.sumOf { it.second }
        if (parts.size < 2 || sum <= 0) { put(a.to, a.n); return out }
        var acc = 0.0; var done = 0
        for ((p, w) in parts) { acc += w; val upto = Math.round(a.n * acc / sum).toInt(); if (upto > done) put(p, upto - done); done = max(done, upto) }
        return out
    }
    private fun weight(hours: DoubleArray?, h: Int): Double {
        val total = hours?.sum() ?: 0.0
        if (hours == null || total < 2000) return if (h in 5..22) 1.0 else 0.08
        return hours[h] / total * 24 + 0.03
    }

    /**
     * Joins SyedPlus's copy into ours. Both apps read the same sensor, so its numbers are moved to the same moment first and then compared:
     * nothing is counted twice. Its number is taken only where it is higher and steps can really be missing here.
     * Returns true when our copy differs from theirs afterwards, so ours has to go back.
     */
    fun merge(o: JSONObject, p: JSONObject, now: Reading, z: ZoneId, adds: MutableList<Add>): Boolean {
        val their = p.optJSONObject("days") ?: JSONObject(); val cp = p.optDouble("counter", -1.0); val bp = p.optLong("boot", 0)
        val days = o.obj("days"); val today = day(now.wall, z).toString()
        if (o.optDouble("counter", -1.0) < 0) {   // we have not counted yet: theirs is the start
            for (k in their.keys()) if (k <= today) days.put(k, max(days.optDouble(k, 0.0), their.optDouble(k, 0.0)))
            if (cp >= 0) { o.put("counter", cp).put("boot", bp); o.optJSONObject("x")?.remove("bc") }
            return differs(days, their)
        }
        val cur = abs(bp - (now.wall - now.elapsed)) <= 90_000        // their reading is from this start of the phone
        val x = o.optJSONObject("x"); val known = x != null && x.has("bc")
        var mine = if (known) x!!.optInt("bc") == now.boot else abs(o.optLong("boot", 0) - (now.wall - now.elapsed)) <= 90_000
        if (cur && cp >= 0 && (!mine || cp >= o.optDouble("counter"))) { adds += read(o, Reading(cp, now.wall, now.elapsed, now.boot), z).adds; mine = true }
        val s = o.optJSONObject("x") ?: JSONObject(); val sl = s.optJSONObject("sl") ?: JSONObject(); val sb = s.optJSONObject("sb") ?: JSONObject()
        val c = o.optDouble("counter")
        for (k in their.keys().asSequence().toList()) {
            if (k > today) continue
            var t = their.optDouble(k, 0.0)
            if (cur && mine) { if (k == today && cp >= 0 && cp < c) t += c - cp } else if (mine) t += sb.optDouble(k, 0.0)
            val e = t - days.optDouble(k, 0.0); if (e < 1) continue
            val may = if (sl.has(k)) sl.optDouble(k) else -1.0
            if (may < 0) days.put(k, t) else if (e <= may) { days.put(k, t); sl.put(k, may - e) }
        }
        return differs(days, their)
    }
    private fun differs(a: JSONObject, b: JSONObject): Boolean {
        for (k in a.keys()) if (abs(a.optDouble(k, 0.0) - b.optDouble(k, 0.0)) >= 1) return true
        for (k in b.keys()) if (!a.has(k) && b.optDouble(k, 0.0) >= 1) return true
        return false
    }
}

/** Finds active minutes and walks in the stream of steps. A minute with 60 steps or more is active, with 100 or more brisk. */
class Minutes(private val active: (minute: Long, steps: Int) -> Unit, private val walk: (start: Long, end: Long, steps: Int) -> Unit) {
    private val open = java.util.TreeMap<Long, Double>()
    private var runStart = -1L; private var runEnd = -1L; private var runSteps = 0.0; private var good = 0
    fun add(a: Engine.Add) {
        if (!a.stream) return
        // steps that came within one minute belong to it; a bigger packet is spread over its own time
        val span = (a.to - a.from).coerceAtLeast(1); val ms = min(span, max(1000L, a.n * 600L)); val from = a.to - ms; var m = from / 60_000; val end = (a.to - 1).coerceAtLeast(from) / 60_000
        while (m <= end) { val part = (min(a.to, (m + 1) * 60_000) - max(from, m * 60_000)).toDouble() / ms; open[m] = (open[m] ?: 0.0) + a.n * part.coerceIn(0.0, 1.0); m++ }
    }
    /** everything before [t] is complete */
    fun settle(t: Long) {
        val lim = t / 60_000
        while (open.isNotEmpty() && open.firstKey() < lim) { val (m, v) = open.pollFirstEntry()!!
            if (v < 40) { if (runStart >= 0 && m - runEnd <= 3) runSteps += v; continue }
            if (v >= 60) active(m, Math.round(v).toInt())
            if (runStart >= 0 && m - runEnd > 3) close()
            if (runStart < 0) { runStart = m; runSteps = 0.0; good = 0 }
            runEnd = m; runSteps += v; good++ }
        if (runStart >= 0 && lim - runEnd > 4) close()
    }
    private fun close() { if (good >= 10) walk(runStart * 60_000, (runEnd + 1) * 60_000, Math.round(runSteps).toInt()); runStart = -1 }
}
