package bd.shad.store

import org.json.JSONArray
import org.json.JSONObject

/** One box of the first page. */
class Tilebox(val key: String, val name: String, val wide: Boolean, val note: String)

data class Place(val box: Tilebox, val wide: Boolean, val tall: Int, val on: Boolean) {
    val size get() = (if (wide) "Full width" else "Half width") + listOf("", ", tall", ", extra tall")[tall]
}

/** Where the boxes stand. Kept on the phone, so an update never changes it; a new box joins at its own first place. */
object Board {
    val ALL = listOf(
        Tilebox("updates", "Updates", true, "What is ready and what is going on"),
        Tilebox("phone", "On this phone", false, "How many of the apps you have"),
        Tilebox("fresh", "New this week", false, "Apps with a new version"),
        Tilebox("latest", "Newest versions", true, "The last ones that came out"),
        Tilebox("kinds", "Kinds of apps", true, "Find an app by what it is for"),
        Tilebox("missing", "Not on this phone", false, "What you can still install"),
        Tilebox("done", "Last installed", false, "What the Store did last")
    )
    private fun first(b: Tilebox) = Place(b, b.wide, 0, true)

    fun read(text: String): List<Place> {
        val out = ArrayList<Place>()
        val a = runCatching { JSONArray(text) }.getOrNull() ?: return ALL.map(::first)
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val b = ALL.firstOrNull { it.key == o.optString("k") } ?: continue
            if (out.none { it.box === b }) out += Place(b, o.optBoolean("w", b.wide), o.optInt("t").coerceIn(0, 2), o.optBoolean("on", true))
        }
        ALL.forEachIndexed { i, b -> if (out.none { it.box === b }) {
            val before = (i - 1 downTo 0).firstNotNullOfOrNull { k -> out.indexOfFirst { it.box === ALL[k] }.takeIf { it >= 0 } }
            out.add(if (before == null) 0 else before + 1, first(b))
        } }
        return out
    }

    fun write(l: List<Place>): String = JSONArray().apply {
        l.forEach { put(JSONObject().put("k", it.box.key).put("w", it.wide).put("t", it.tall).put("on", it.on)) }
    }.toString()

    /** Boxes in rows: a wide one alone, half ones in pairs. A half box left alone keeps its half. */
    fun rows(l: List<Place>): List<List<Place>> {
        val out = ArrayList<List<Place>>(); var open: Place? = null
        for (p in l.filter { it.on }) {
            if (p.wide) { open?.let { out += listOf(it) }; open = null; out += listOf(p) }
            else { val o = open; if (o == null) open = p else { out += listOf(o, p); open = null } }
        }
        open?.let { out += listOf(it) }
        return out
    }
}
