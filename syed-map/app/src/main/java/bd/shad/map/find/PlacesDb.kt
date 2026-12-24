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
                // "madrasa" is one kind of the group "Education": that kind first
                val exact = q.split(' ').firstNotNullOfOrNull { w -> common(w)?.filter { it in group.kinds }?.takeIf { it.isNotEmpty() } }
                if (exact != null) l = (nearby(exact, centre, 8000.0, 15) + l).distinctBy { it.id }.sortedBy { if (it.kind in exact) 0 else 1 }
                l.forEachIndexed { i, f -> out[f.id] = f to 140.0 - i }
            }
        }
        var words = match(q, near, 220)
        // Several words, and no place has them all in its name and area: put the place together from its parts
        if (words.isEmpty() || ' ' in q && words.maxOf { it.second } < 62) words = words + parts(q, near)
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

    // ---------------------------------------------------------------- long and misspelled searches
    private class Hit(val f: Found, val mask: Int, val s: Double)

    /**
     * "savar bazar rail gate", "dhaka mirpur kazi para senpara road": no place has all these words. The words are
     * looked up in groups, and a place near the area that other words name comes first.
     */
    private fun parts(q: String, near: LL?): List<Pair<Found, Double>> {
        val w = q.split(' ').filter { it !in FILL }.take(8)
        if (w.isEmpty()) return emptyList()
        val kinds = w.map { common(it) }
        val hits = ArrayList<Hit>()
        val worth = DoubleArray(w.size) { if (kinds[it] != null || w[it].length < 2 || w[it].all { c -> c.isDigit() }) 0.7 else 2.0 }
        for (len in minOf(3, w.size) downTo 1) for (i in 0..w.size - len) {
            if ((i until i + len).all { kinds[it] != null }) continue
            val some = w.subList(i, i + len)
            var mask = 0
            for (k in i until i + len) mask = mask or (1 shl k)
            var l = named(some, some.map { TextKey.key(it) }, near, 16)
            if (len == 1 && (l.isEmpty() || l[0].second < 76)) for (k in alike(some[0])) l = l + named(listOf(k), listOf(k), near, 60).map { it.first to it.second - 14 }
            for ((f, s) in l) {
                hits += Hit(f, mask, s)
                // A town or village with just this name says where to look
                if (Kinds.isArea(f.kind) && s > 70) for (k in i until i + len) if (kinds[k] == null) worth[k] = 3.2
            }
        }
        val all = worth.sum()
        fun part(m: Int) = w.indices.sumOf { if (m and (1 shl it) != 0) worth[it] else 0.0 } / all
        val anchors = hits.filter { Kinds.isArea(it.f.kind) || it.f.kind in 100..105 }.sortedByDescending { it.s * part(it.mask) }.take(24)
        // "madrasa" beside the name of a village: those that are there
        val near2 = ArrayList<Hit>()
        for (k in w.indices) for (a in anchors.take(6)) {
            val l = kinds[k] ?: continue
            if (l.isEmpty() || 10 in l) continue
            for (f in nearby(l, a.f.at, 6000.0, 10)) near2 += Hit(f, 1 shl k, 62 - distance(f.at, a.f.at) / 1000 * 2)
        }
        val out = HashMap<Long, Pair<Found, Double>>()
        for (h in hits + near2) {
            var best = 0.0
            for (a in anchors) {
                val more = a.mask and h.mask.inv()
                if (more == 0) continue
                val d = distance(a.f.at, h.f.at)
                if (d > 14_000) continue
                val v = part(more) * (1 - d / 16_000)
                if (v > best) best = v
            }
            // "road", "school": the kind of place that was asked for
            var fits = 0
            for (k in w.indices) if (h.mask and (1 shl k) == 0 && kinds[k]?.contains(h.f.kind) == true) fits = fits or (1 shl k)
            val s = h.s * part(h.mask) + (80 * best + 100 * part(fits)) + (if (fits != 0) 25 else 0)
            val old = out[h.f.id]
            if (old == null || old.second < s) out[h.f.id] = h.f to s
        }
        return out.values.sortedByDescending { it.second }.take(40)
    }

    /** Places with all of [words] in the name itself. */
    private fun named(words: List<String>, keys: List<String>, near: LL?, limit: Int): List<Pair<Found, Double>> {
        val got = LinkedHashMap<Long, Found>()
        for (m in listOf(words.joinToString(" ") { "n:$it*" }, words.indices.joinToString(" ") { i -> if (keys[i].isEmpty()) "n:${words[i]}" else "n:z${keys[i]}" }).distinct())
            db.rows("$SELECT WHERE p.id IN (SELECT docid FROM f WHERE f MATCH ? LIMIT 60)", arrayOf(m)) { r -> found(r).also { got[it.id] = it } }
        if (near != null && got.size >= 60) {
            val c = cells(near, 0.1)
            val sound = words.indices.joinToString(" ") { i -> if (keys[i].isEmpty()) "n:${words[i]}" else "n:z${keys[i]}" }
            for (one in c) for (m in listOf(words.joinToString(" ") { "n:$it*" }, sound))
                db.rows("$SELECT WHERE p.id IN (SELECT docid FROM f WHERE f MATCH ? LIMIT 20)", arrayOf("$m c:c$one")) { r -> found(r).also { got[it.id] = it } }
        }
        return got.values.map { it to score(it, words, keys, near) }.sortedByDescending { it.second }.take(limit)
    }

    /** All the sound keys that names have, with how often, for words that are written a little wrong. */
    private val keysKnown: List<String> by lazy {
        runCatching { db.rows("SELECT k FROM v ORDER BY n DESC", emptyArray()) { it.text(0) ?: "" } }.getOrDefault(emptyList())
    }

    /** Keys one sound away from that of [w]: "holand" also finds "Hollan". */
    private fun alike(w: String): List<String> {
        val k = TextKey.key(w)
        if (k.length < 3) return emptyList()
        if (keysKnown.isEmpty()) return if (k.length > 3) listOf(k.dropLast(1)) else emptyList()
        return keysKnown.asSequence().filter { it.isNotEmpty() && it != k && it[0] == k[0] && abs(it.length - k.length) <= 1 && oneOff(it, k) }
            .take(40).sortedByDescending { it.commonPrefixWith(k).length }.take(6).toList()
    }

    private fun oneOff(a: String, b: String): Boolean {
        var i = 0
        while (i < a.length && i < b.length && a[i] == b[i]) i++
        var x = a.length - 1
        var y = b.length - 1
        while (x >= i && y >= i && a[x] == b[y]) {
            x--
            y--
        }
        return x - i < 1 && y - i < 1
    }

    /** Words that many names share. They say what kind of place it is, not which one. */
    private fun common(w: String): List<Int>? = COMMON[w] ?: COMMON[TextKey.key(w)]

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
        if (f.weight == 97) best += 12 // the international airports before the small ones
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

    /** "Savar, Dhaka": the area of a point, from the places around it. */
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
        private val COMMON = HashMap<String, List<Int>>().apply {
            fun all(words: String, vararg k: Int) = words.split(' ').forEach {
                put(it, k.toList())
                if (it.length > 3) put(TextKey.key(TextKey.norm(it)), k.toList())
            }
            all("madrasa madrasah মাদ্রাসা মাদরাসা hafizia", 24)
            all("masjid mosque মসজিদ jame", 20)
            all("khanka khanqa খানকা darbar দরবার mazar মাজার sharif shorif শরীফ শরিফ", 20, 24, 27)
            all("school স্কুল বিদ্যালয় primary", 30)
            all("college কলেজ", 31)
            all("hospital হাসপাতাল clinic", 40)
            all("bazar bazaar বাজার market", 71)
            all("road rd সড়ক রোড rasta lane goli", 10)
            all("para পাড়া gram village গ্রাম house bari বাড়ি basha dhaka bangladesh ঢাকা")
        }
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
