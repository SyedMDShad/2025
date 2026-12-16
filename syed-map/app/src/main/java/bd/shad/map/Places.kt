package bd.shad.map

import java.util.Locale
import kotlin.math.ln
import kotlin.math.max

class Place(
    val name: String, val nameEn: String, val type: String, val lat: Double, val lon: Double,
    val region: String = "", val saved: SavedPlace? = null
) {
    val title get() = if (Store.labels == 0 && nameEn.isNotEmpty()) nameEn else name
    val subtitle get() = if (Store.labels == 0 && nameEn.isNotEmpty() && nameEn != name) name else ""
}

/** Offline place search over the names in the installed map packs. */
object Places {
    private class Entry(val p: Place, val key: String)
    private var loadedVersion = -1
    private var entries: List<Entry> = emptyList()

    private fun norm(s: String) = s.lowercase(Locale.ROOT)
        .replace(Regex("[\\p{Punct}’‘“”।]"), " ")
        .replace(Regex("\\s+"), " ").trim()

    @Synchronized
    private fun ensure() {
        if (loadedVersion == Packs.dataVersion) return
        val list = ArrayList<Entry>()
        for (id in Packs.installedInOrder()) {
            val f = Packs.placesFile(id)
            if (!f.exists()) continue
            f.bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    val c = line.split('\t')
                    if (c.size >= 5) {
                        val lat = c[3].toDoubleOrNull() ?: return@forEach
                        val lon = c[4].toDoubleOrNull() ?: return@forEach
                        val p = Place(c[0], c[1], c[2], lat, lon, id)
                        list.add(Entry(p, norm(c[0] + " " + c[1])))
                    }
                }
            }
        }
        entries = list
        loadedVersion = Packs.dataVersion
    }

    fun count(): Int { ensure(); return entries.size }

    private val typeWeight = mapOf(
        "City" to 60.0, "Town" to 45.0, "District" to 40.0, "Division" to 40.0, "Upazila" to 35.0,
        "Area" to 25.0, "Village" to 22.0, "Island" to 15.0
    )

    /** Best matches for [q], nearest first among equally good ones. */
    fun search(q: String, nearLat: Double?, nearLon: Double?, limit: Int = 40): List<Place> {
        val query = norm(q)
        if (query.isEmpty()) return emptyList()
        val words = query.split(' ')
        val out = ArrayList<Pair<Place, Double>>()
        // saved places first
        for (s in Store.saved) {
            val k = norm(s.name + " " + s.note + " " + s.kind.label)
            if (words.all { k.contains(it) }) out.add(Place(s.name, "", s.kind.label, s.lat, s.lon, saved = s) to 1000.0)
        }
        ensure()
        for (e in entries) {
            val k = e.key
            if (!words.all { k.contains(it) }) continue
            var score = 0.0
            if (k == query || norm(e.p.name) == query || norm(e.p.nameEn) == query) score += 100
            else if (k.startsWith(query) || norm(e.p.nameEn).startsWith(query)) score += 60
            else if (words.all { w -> k.split(' ').any { it.startsWith(w) } }) score += 35
            score += typeWeight[e.p.type] ?: 8.0
            if (nearLat != null && nearLon != null) {
                val d = haversine(nearLat, nearLon, e.p.lat, e.p.lon)
                score -= ln(1 + d / 1000) * 6
            }
            out.add(e.p to score)
        }
        out.sortByDescending { it.second }
        // drop the same name repeated close together (different packs)
        val res = ArrayList<Place>()
        for ((p, _) in out) {
            if (res.any { it.name == p.name && it.type == p.type && haversine(it.lat, it.lon, p.lat, p.lon) < 300 }) continue
            res.add(p)
            if (res.size >= limit) break
        }
        return res
    }

    /** The nearest named place, used to describe a point that was tapped. */
    fun nearest(lat: Double, lon: Double, maxM: Double = 120.0): Place? {
        ensure()
        var best: Place? = null; var bd = maxM
        for (e in entries) {
            if (kotlin.math.abs(e.p.lat - lat) > 0.002 || kotlin.math.abs(e.p.lon - lon) > 0.002) continue
            val d = haversine(lat, lon, e.p.lat, e.p.lon)
            if (d < bd && e.p.type != "Road") { bd = d; best = e.p }
        }
        return best
    }

    fun nearestArea(lat: Double, lon: Double): Place? {
        ensure()
        var best: Place? = null; var bd = Double.MAX_VALUE
        for (e in entries) {
            if (e.p.type !in typeWeight) continue
            val d = haversine(lat, lon, e.p.lat, e.p.lon) / max(1.0, (typeWeight[e.p.type] ?: 8.0) / 20)
            if (d < bd) { bd = d; best = e.p }
        }
        return best
    }
}
