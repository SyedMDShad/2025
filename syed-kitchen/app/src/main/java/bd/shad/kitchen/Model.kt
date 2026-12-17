package bd.shad.kitchen

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

const val TAG = "SyedKitchen"

fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(16)

val Categories = listOf("Rice & Biryani", "Curry", "Fish", "Meat", "Vegetables & Dal", "Bhorta", "Snacks", "Sweets", "Drinks", "Breakfast", "World")
val Cuisines = listOf("Bangladeshi", "Indian", "World")

data class Recipe(
    val id: String,
    val title: String,
    val category: String,
    val cuisine: String = "Bangladeshi",
    val servings: Int = 4,
    val prepMin: Int = 0,
    val cookMin: Int = 0,
    val about: String = "",
    val ingredients: List<String> = emptyList(),
    val steps: List<String> = emptyList(),
    val notes: String = "",
    val photo: String? = null,
    val builtIn: Boolean = false,
    /** For a recipe that is an edited copy of a built-in one: the built-in recipe's id. */
    val baseId: String? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
) {
    val totalMin get() = prepMin + cookMin

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("title", title).put("category", category).put("cuisine", cuisine)
        .put("servings", servings).put("prepMin", prepMin).put("cookMin", cookMin).put("about", about)
        .put("ingredients", JSONArray(ingredients)).put("steps", JSONArray(steps)).put("notes", notes)
        .put("photo", photo ?: JSONObject.NULL).put("baseId", baseId ?: JSONObject.NULL)
        .put("createdAt", createdAt).put("updatedAt", updatedAt)

    /** Plain text to share with someone. */
    fun asText(scale: Double = 1.0, people: Int = servings): String = buildString {
        append(title).append('\n')
        if (about.isNotBlank()) append(about).append('\n')
        append("Serves $people")
        if (totalMin > 0) append(" · ${Fmt.minutes(totalMin)}")
        append("\n\nIngredients\n")
        ingredients.forEach { l ->
            if (Ingredients.isHeader(l)) append("\n").append(Ingredients.parse(l).rest).append(":\n")
            else append("• ").append(Ingredients.scale(l, scale)).append('\n')
        }
        append("\nSteps\n")
        steps.forEachIndexed { i, s -> append(i + 1).append(". ").append(s).append('\n') }
        if (notes.isNotBlank()) append("\nNotes\n").append(notes).append('\n')
        append("\nFrom SYED Kitchen")
    }

    companion object {
        fun fromJson(o: JSONObject): Recipe = Recipe(
            id = o.optString("id").ifBlank { newId() },
            title = o.optString("title"),
            category = o.optString("category", "Curry"),
            cuisine = o.optString("cuisine", "Bangladeshi"),
            servings = o.optInt("servings", 4).coerceIn(1, 99),
            prepMin = o.optInt("prepMin"), cookMin = o.optInt("cookMin"),
            about = o.optString("about"),
            ingredients = o.optJSONArray("ingredients").strings(),
            steps = o.optJSONArray("steps").strings(),
            notes = o.optString("notes"),
            photo = o.optStringOrNull("photo"),
            baseId = o.optStringOrNull("baseId"),
            createdAt = o.optLong("createdAt"), updatedAt = o.optLong("updatedAt")
        )
    }
}

data class ShopItem(val id: String, val text: String, val done: Boolean = false, val from: String = "", val addedAt: Long = 0L) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("text", text).put("done", done).put("from", from).put("addedAt", addedAt)
    companion object {
        fun fromJson(o: JSONObject) = ShopItem(o.optString("id").ifBlank { newId() }, o.optString("text"), o.optBoolean("done"),
            o.optString("from"), o.optLong("addedAt"))
    }
}

/** One past halal check. The text is kept so the check can be shown again (and re-checked with a newer list). */
data class HalalRecord(
    val id: String, val at: Long, val title: String, val barcode: String, val text: String,
    val additives: List<String>, val labels: List<String>, val status: HalalStatus
) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("at", at).put("title", title).put("barcode", barcode)
        .put("text", text).put("additives", JSONArray(additives)).put("labels", JSONArray(labels)).put("status", status.name)
    companion object {
        fun fromJson(o: JSONObject) = HalalRecord(
            o.optString("id").ifBlank { newId() }, o.optLong("at"), o.optString("title"), o.optString("barcode"), o.optString("text"),
            o.optJSONArray("additives").strings(), o.optJSONArray("labels").strings(),
            runCatching { HalalStatus.valueOf(o.optString("status")) }.getOrDefault(HalalStatus.UNKNOWN)
        )
    }
}

/** A running (or paused) kitchen timer. */
data class KTimer(val id: Int, val label: String, val totalMs: Long, val endAt: Long, val pausedLeft: Long = -1L) {
    val paused get() = pausedLeft >= 0
    fun leftMs(now: Long): Long = if (paused) pausedLeft else (endAt - now).coerceAtLeast(0)
    fun toJson(): JSONObject = JSONObject().put("id", id).put("label", label).put("totalMs", totalMs).put("endAt", endAt).put("pausedLeft", pausedLeft)
    companion object {
        fun fromJson(o: JSONObject) = KTimer(o.optInt("id"), o.optString("label"), o.optLong("totalMs"), o.optLong("endAt"), o.optLong("pausedLeft", -1L))
    }
}

fun JSONArray?.strings(): List<String> {
    if (this == null) return emptyList()
    return (0 until length()).map { optString(it) }.filter { it.isNotBlank() }
}

fun JSONArray?.objects(): List<JSONObject> {
    if (this == null) return emptyList()
    return (0 until length()).mapNotNull { optJSONObject(it) }
}

fun JSONObject.optStringOrNull(k: String): String? = if (isNull(k) || !has(k)) null else optString(k).ifBlank { null }

object Fmt {
    fun minutes(m: Int): String = when {
        m <= 0 -> ""
        m < 60 -> L.t("$m min", L.digits("$m মিনিট"))
        m % 60 == 0 -> L.t("${m / 60} h", L.digits("${m / 60} ঘণ্টা"))
        else -> L.t("${m / 60} h ${m % 60} min", L.digits("${m / 60} ঘণ্টা ${m % 60} মিনিট"))
    }

    fun clock(ms: Long): String {
        val s = (ms + 999) / 1000
        val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
        return if (h > 0) String.format(java.util.Locale.ENGLISH, "%d:%02d:%02d", h, m, sec) else String.format(java.util.Locale.ENGLISH, "%02d:%02d", m, sec)
    }

    fun ago(at: Long, now: Long = System.currentTimeMillis()): String {
        val d = (now - at) / 1000
        return when {
            d < 60 -> L.t("just now", "এইমাত্র")
            d < 3600 -> L.t("${d / 60} min ago", L.digits("${d / 60} মিনিট আগে"))
            d < 86400 -> L.t("${d / 3600} h ago", L.digits("${d / 3600} ঘণ্টা আগে"))
            d < 86400 * 7 -> L.t("${d / 86400} days ago", L.digits("${d / 86400} দিন আগে"))
            else -> java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.ENGLISH).format(java.util.Date(at))
        }
    }
}
