package bd.shad.bazar

import android.content.Context
import org.json.JSONObject

data class Category(val id: String, val bn: String, val en: String) {
    val name: String get() = t(bn, en)
    val icon: String get() = CAT_ICONS[id] ?: "🛒"
}

data class Item(val id: String, val cat: String, val bn: String, val en: String, val unit: String, val words: String) {
    val name: String get() = t(bn, en)
    val other: String get() = t(en, bn)
    /** Lower-case text the search looks in: both names and every other name people use. */
    val hay: String = (bn + " " + en + " " + words).lowercase()
}

val CAT_ICONS = mapOf(
    "veg" to "🥦", "leafy" to "🥬", "fruit" to "🍎", "fish" to "🐟", "meat" to "🍗", "egg" to "🥚", "rice" to "🍚",
    "dal" to "🫘", "oil" to "🫒", "spice" to "🌶️", "sugar" to "🧂", "drink" to "☕", "snack" to "🍪", "ready" to "🍜",
    "baby" to "🍼", "clean" to "🧴", "personal" to "🧼", "health" to "💊", "kitchen" to "🍳", "home" to "🏠",
    "electric" to "💡", "stationery" to "✏️"
)

/** The built-in list of everyday Bangladesh market items (assets/items.json). */
object Catalog {
    var categories: List<Category> = emptyList(); private set
    var items: List<Item> = emptyList(); private set
    private var byId: Map<String, Item> = emptyMap()

    fun init(ctx: Context) {
        if (items.isNotEmpty()) return
        val text = ctx.assets.open("items.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        loadJson(text)
    }

    fun loadJson(text: String) {
        val o = JSONObject(text)
        val ca = o.getJSONArray("categories")
        categories = (0 until ca.length()).map { ca.getJSONObject(it).let { c -> Category(c.getString("id"), c.getString("bn"), c.getString("en")) } }
        val ia = o.getJSONArray("items")
        items = (0 until ia.length()).map {
            ia.getJSONObject(it).let { j -> Item(j.getString("id"), j.getString("c"), j.getString("bn"), j.getString("en"), j.getString("u"), j.optString("k")) }
        }
        byId = items.associateBy { it.id }
    }

    fun item(id: String?): Item? = id?.let { byId[it] }
    fun category(id: String): Category? = categories.firstOrNull { it.id == id }

    /**
     * Search in Bangla, English or Banglish: every word typed or spoken must appear somewhere in the item's names.
     * "ডিম" or "egg" brings every kind of egg; "তেল" or "oil" brings every oil.
     */
    fun search(query: String, cat: String? = null): List<Item> {
        val words = tokens(query)
        val pool = if (cat == null) items else items.filter { it.cat == cat }
        if (words.isEmpty()) return pool
        return pool.mapNotNull { it ->
            var score = 0
            for (w in words) {
                val i = find(it.hay, w)
                if (i < 0) return@mapNotNull null
                if (i == 0) score += 3 else if (it.hay[i - 1] == ' ' || it.hay[i - 1] == '(') score += 2 else score += 1
            }
            if (it.bn.startsWith(query.trim()) || it.en.lowercase().startsWith(query.trim().lowercase())) score += 5
            it to score
        }.sortedWith(compareByDescending<Pair<Item, Int>> { it.second }.thenBy { categories.indexOfFirst { c -> c.id == it.first.cat } })
            .map { it.first }
    }

    /** English words must start a word ("oil" doesn't find "foil"); Bangla may sit anywhere ("ডিম" finds "ডিমের"). */
    private fun find(hay: String, w: String): Int {
        if (w.any { it in 'a'..'z' }) {
            var from = 0
            while (true) {
                val i = hay.indexOf(w, from)
                if (i < 0) return -1
                if (i == 0 || !hay[i - 1].isLetterOrDigit()) return i
                from = i + 1
            }
        }
        return hay.indexOf(w)
    }

    fun tokens(query: String): List<String> = query.lowercase()
        .replace(Regex("[,.;!?।]"), " ")
        .split(' ').map { it.trim() }.filter { it.isNotEmpty() }
        .map { w -> plainWord(w) }

    /** English plurals to the plain word, so "eggs", "potatoes" and "glasses" find their items. */
    fun plainWord(w: String): String {
        if (w.length <= 3 || !w.all { it in 'a'..'z' }) return w
        return when {
            w.endsWith("sses") || w.endsWith("oes") || w.endsWith("xes") || w.endsWith("ches") -> w.dropLast(2)
            w.endsWith("ies") -> w.dropLast(3) + "y"
            w.endsWith("ss") -> w
            w.endsWith("s") -> w.dropLast(1)
            else -> w
        }
    }
}
