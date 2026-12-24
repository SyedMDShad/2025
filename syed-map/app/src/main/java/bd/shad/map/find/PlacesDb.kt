package bd.shad.map.find

import bd.shad.map.route.LL
import bd.shad.map.route.distance
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max

class Extra(val phone: String?, val web: String?, val hours: String?, val address: String?)

/** A place that was found. [name] is as people there write it (mostly Bangla), [en] English when there is one. */
class Found(
    val id: Long, val name: String, val en: String, val kind: Int, val at: LL, val area: String, val areaEn: String,
    val weight: Int, val extra: Extra?
)

/** The little that is needed of a database, so the search can be tested without a phone. */
interface Sql {
    fun <T> rows(sql: String, args: Array<String>, read: (Row) -> T): List<T>
    fun close()

    interface Row {
        fun text(i: Int): String?
        fun long(i: Int): Long
    }
}

/** Offline search over the places of the whole country. */
class PlacesDb(private val db: Sql) {
    private val areas = HashMap<Long, Pair<String, String>>()

    init {
        db.rows("SELECT id, name, en FROM a", emptyArray()) { r -> areas[r.long(0)] = (r.text(1) ?: "") to (r.text(2) ?: "") }
    }

    fun close() = db.close()

    private fun found(r: Sql.Row): Found {
        val ids = longArrayOf(r.long(7), r.long(8), r.long(9))
        val a = ids.toList().mapNotNull { areas[it] }
        val x = Extra(r.text(10), r.text(11), r.text(12), r.text(13))
        val name = r.text(1) ?: ""
        val en = r.text(2) ?: ""
        val kind = r.long(3).toInt()
        fun line(pick: (Pair<String, String>) -> String) =
            a.map(pick).filter { it.isNotEmpty() && it != name && it != en }.distinct().takeLast(2).joinToString(", ")
        return Found(
            r.long(0), name.ifEmpty { Kinds.label(kind) }, en, kind, LL(r.long(4) / 1e6, r.long(5) / 1e6),
            line { it.first }, line { it.second.ifEmpty { it.first } }, r.long(6).toInt(),
            x.takeIf { it.phone != null || it.web != null || it.hours != null || it.address != null }
        )
    }

    /** The best matches for what was typed so far. [near] is where the person is or looks. */
    fun search(text: String, near: LL?, limit: Int = 40): List<Found> {
        val q = TextKey.norm(text)
        if (q.isEmpty()) return emptyList()
        coordinates(text)?.let { return listOf(Found(-1, "%.5f, %.5f".format(java.util.Locale.US, it.lat, it.lon), "", 199, it, areaOf(it), areaOf(it), 0, null)) }

        // "pharmacy", "atm uttara", "ঔষধ": a kind of place, close by or in the area named
        val (group, rest) = groupIn(q)
        val out = LinkedHashMap<Long, Pair<Found, Double>>()
        if (group != null) {
            val centre = if (rest.isEmpty()) near else match(rest, near, 220).firstOrNull { Kinds.isArea(it.first.kind) || it.first.kind in 100..105 }?.first?.at
            if (centre != null) {
                var l = nearby(group, centre, 4000.0, 25)
                if (l.size < 10) l = nearby(group, centre, 30000.0, 25)
                l.forEachIndexed { i, f -> out[f.id] = f to 140.0 - i }
            }
        }
        var words = match(q, near, 220)
        if (words.isEmpty() && out.isEmpty() && ' ' in q) {
            // Nothing has all the words: try with one word less
            val w = q.split(' ')
            words = w.indices.map { i -> match(w.filterIndexed { j, _ -> j != i }.joinToString(" "), near, 60) }.flatten()
        }
        for ((f, s) in words) {
            val old = out[f.id]
            if (old == null || old.second < s) out[f.id] = f to s
        }
        val list = out.values.sortedByDescending { it.second }
        val res = ArrayList<Found>()
        for ((f, _) in list) {
            val twice = res.any { o ->
                (o.name == f.name || o.en.isNotEmpty() && o.en == f.en) &&
                    (Kinds.isArea(o.kind) && Kinds.isArea(f.kind) || o.kind == f.kind) && distance(o.at, f.at) < (if (Kinds.isArea(f.kind)) 3500 else if (f.kind == ROAD) 9000 else 250)
            }
            if (!twice) res.add(f)
            if (res.size >= limit) break
        }
        return res
    }

    private fun match(q: String, near: LL?, limit: Int): List<Pair<Found, Double>> {
        val words = q.split(' ').take(8)
        val keys = words.map { TextKey.key(it) }
        // Words as typed first, then as they sound
        val spelled = words.joinToString(" ") { "$it*" }
        val sound = words.indices.joinToString(" ") { i ->
            val k = keys[i]
            if (k == words[i] || k.isEmpty()) "${words[i]}*" else "z$k" + if (k.length > 2 && i == words.lastIndex) "*" else ""
        }
        val got = LinkedHashMap<Long, Found>()
        fun ask(m: String, n: Int) {
            db.rows("$SELECT WHERE p.id IN (SELECT docid FROM f WHERE f MATCH ? LIMIT $n)", arrayOf(m)) { r -> found(r).also { got[it.id] = it } }
        }
        if (near != null) {
            val c = cells(near, 0.15).joinToString(" OR ") { "c:c$it" }
            for (m in listOf(spelled, sound)) for (one in c.split(" OR ")) if (got.size < 400) ask("$m $one", 40)
        }
        ask(spelled, limit)
        if (sound != spelled) ask(sound, limit)
        return got.values.map { it to score(it, words, keys, near) }.sortedByDescending { it.second }
    }

    private fun score(f: Found, words: List<String>, keys: List<String>, near: LL?): Double {
        val names = listOf(f.name, f.en).filter { it.isNotEmpty() }.map { TextKey.norm(it).split(' ') }
        var best = 0.0
        for (n in names) {
            val nk = n.map { TextKey.key(it) }
            var s = 0.0
            var inName = 0
            for (i in words.indices) {
                val w = words[i]
                val k = keys[i]
                val v = when {
                    w in n -> 10.0
                    n.any { it.startsWith(w) } -> 8.0
                    k.isNotEmpty() && k in nk -> 7.0
                    k.length > 1 && nk.any { it.startsWith(k) } -> 4.0
                    else -> 0.0
                }
                if (v > 0) inName++
                s += v
            }
            s = s / words.size * 5 // up to 50
            // The whole name typed, and nothing more
            if (inName == words.size) s += 30.0 * words.size / max(n.size, words.size)
            val plain = words.joinToString("")
            val joined = n.joinToString("")
            if (joined == plain) s += 18 else if (joined.startsWith(plain)) s += 8
            else if (nk.joinToString("") == keys.joinToString("")) s += 10
            if (s > best) best = s
        }
        best += f.weight * 0.42
        if (near != null) best -= ln(1 + distance(near, f.at) / 1500) * (if (Kinds.isArea(f.kind) || f.weight >= 70) 2.2 else 4.6)
        return best
    }

    private fun groupIn(q: String): Pair<Group?, String> {
        var g: Group? = null
        var hit = ""
        for (x in Group.entries) for (w in x.words) {
            val n = TextKey.norm(w)
            if (n.length > hit.length && (q == n || q.startsWith("$n ") || q.endsWith(" $n"))) {
                g = x
                hit = n
            }
        }
        if (g == null) return null to q
        val rest = (" $q ").replace(" $hit ", " ").trim().split(' ').filter { it !in FILL }.joinToString(" ")
        return g to rest
    }

    fun nearby(group: Group, at: LL, radius: Double, limit: Int): List<Found> = nearby(group.kinds, at, radius, limit)

    fun nearby(kinds: List<Int>, at: LL, radius: Double, limit: Int): List<Found> {
        val c = cells(at, radius / 111000).joinToString(",")
        return db.rows("$SELECT WHERE p.cell IN ($c) AND p.kind IN (${kinds.joinToString(",")})", emptyArray(), ::found)
            .map { it to distance(at, it.at) }.filter { it.second <= radius }.sortedBy { it.second }.take(limit).map { it.first }
    }

    /** What is at a point that was touched: the closest place with a name within [metres]. */
    fun at(p: LL, metres: Double): Found? {
        val dy = metres / 111000
        val dx = dy / cos(Math.toRadians(p.lat))
        val c = cells(p, dy).joinToString(",")
        return db.rows(
            "$SELECT WHERE p.cell IN ($c) AND p.kind NOT IN (10,150,161) AND p.lat BETWEEN ? AND ? AND p.lon BETWEEN ? AND ?",
            arrayOf(e6(p.lat - dy), e6(p.lat + dy), e6(p.lon - dx), e6(p.lon + dx)), ::found
        ).minByOrNull { distance(p, it.at) - it.weight * metres / 400 }
    }

    /** "Domar, Nilphamari": the area of a point, from the places around it. */
    fun areaOf(p: LL, english: Boolean = true): String {
        val c = cells(p, 0.02).joinToString(",")
        val r = db.rows(
            "SELECT u, z, d, lat, lon FROM p WHERE cell IN ($c) AND lat BETWEEN ? AND ? AND lon BETWEEN ? AND ? LIMIT 400",
            arrayOf(e6(p.lat - 0.03), e6(p.lat + 0.03), e6(p.lon - 0.03), e6(p.lon + 0.03))
        ) { r -> longArrayOf(r.long(0), r.long(1), r.long(2), r.long(3), r.long(4)) }
            .minByOrNull { abs(it[3] - p.lat * 1e6) + abs(it[4] - p.lon * 1e6) } ?: return ""
        return r.take(3).mapNotNull { areas[it] }.map { if (english) it.second.ifEmpty { it.first } else it.first }
            .filter { it.isNotEmpty() }.distinct().takeLast(2).joinToString(", ")
    }

    private fun e6(v: Double) = Math.round(v * 1e6).toString()

    private fun cells(p: LL, deg: Double): List<Int> {
        val out = ArrayList<Int>()
        for (y in ((p.lat - deg - 20) / CELL).toInt()..((p.lat + deg - 20) / CELL).toInt())
            for (x in ((p.lon - deg - 88) / CELL).toInt()..((p.lon + deg - 88) / CELL).toInt()) out.add(y * 1000 + x)
        return out
    }

    companion object {
        private const val CELL = 0.1
        private const val ROAD = 10
        private const val SELECT =
            "SELECT p.id, p.name, p.en, p.kind, p.lat, p.lon, p.w, p.u, p.z, p.d, p.phone, p.web, p.hours, p.address FROM p"
        private val FILL = setOf("near", "nearby", "in", "at", "me", "around", "close", "to", "কাছে", "কাছের", "আশেপাশে", "এর", "er", "kache")

        /** "23.81, 90.41" in any usual form. */
        fun coordinates(s: String): LL? {
            val m = Regex("""^\s*(-?\d{1,2}\.\d+)[°\s]*[,\s]\s*(-?\d{1,3}\.\d+)°?\s*$""").find(s) ?: return null
            val a = m.groupValues[1].toDouble()
            val b = m.groupValues[2].toDouble()
            return if (a in 20.0..27.0 && b in 87.0..93.5) LL(a, b) else null
        }
    }
}
