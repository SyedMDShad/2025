package bd.shad.steps

import com.shad.syed.core.*
import org.json.JSONArray
import org.json.JSONObject

/**
 * Which boxes stand on the Steps page, in which order, and how big. Kept on the phone (key st_board), so an update never changes it.
 * A new box: one line in [ALL] here, one line in StepsPage.boxes, and its own file Box….kt.
 */
object Board {
    class Place(val key: String, val name: String, var wide: Boolean, var small: Boolean = false, var on: Boolean = true)
    private fun first() = listOf(
        Place("today", "Today", true), Place("chart", "Chart", true), Place("week", "This week", false), Place("year", "This year", false), Place("all", "All time", true),
        Place("best", "Your best", true), Place("marks", "Marks", true), Place("days", "By day", true), Place("months", "By month", true), Place("share", "Share or save", true))
    /** goes up with every change, so the page knows when to put its boxes anew */
    var version = 0; private set
    private var kept: ArrayList<Place>? = null
    val changed get() = Api.sp.contains("st_board")
    /** every box in order, the ones turned off too */
    fun all(): ArrayList<Place> = kept ?: read(Api.sp.getString("st_board", null)).also { kept = it }
    fun read(s: String?): ArrayList<Place> { val all = first(); val out = ArrayList<Place>(); val a = try { JSONArray(s ?: "[]") } catch (_: Exception) { JSONArray() }
        for (i in 0 until a.length()) { val o = a.optJSONObject(i) ?: continue; val b = all.firstOrNull { it.key == o.optString("k") } ?: continue; if (b in out) continue
            b.wide = o.optBoolean("w", b.wide); b.small = o.optBoolean("s"); b.on = o.optBoolean("on", true); out += b }
        // a box that is new with an update joins behind the one it follows in our own order
        all.forEachIndexed { i, b -> if (b !in out) { val at = (i - 1 downTo 0).firstNotNullOfOrNull { k -> out.indexOf(all[k]).takeIf { it >= 0 } } ?: -1; out.add(at + 1, b) } }
        return out }
    fun save() { val a = JSONArray(); for (p in all()) a.put(JSONObject().put("k", p.key).put("w", p.wide).put("s", p.small).put("on", p.on)); Api.sp.edit().putString("st_board", a.toString()).apply(); version++ }
    fun move(from: Int, to: Int) { val l = all(); l.add(to, l.removeAt(from)); save() }
    fun reset() { Api.sp.edit().remove("st_board").apply(); kept = null; version++ }
    /** read again, after a backup was brought back */
    fun again() { kept = null; version++ }
}
