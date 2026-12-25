package bd.shad.bazar

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(16)

/** A place where he shops. kind: city, town or village. */
data class Area(val id: String, val bn: String, val en: String, val note: String = "", val kind: String = "village") {
    val name: String get() = t(bn, en)
    val kindName: String get() = when (kind) { "city" -> t("শহর", "City"); "town" -> t("জেলা শহর", "Town"); else -> t("গ্রাম/উপজেলা", "Village") }
    fun toJson(): JSONObject = JSONObject().put("id", id).put("bn", bn).put("en", en).put("note", note).put("kind", kind)
    companion object {
        fun fromJson(o: JSONObject) = Area(o.getString("id"), o.optString("bn"), o.optString("en"), o.optString("note"), o.optString("kind", "village"))
    }
}

/** Who a bazar is for: home, madrasa, another person. */
data class Profile(val id: String, val name: String, val icon: String = "🏠") {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("icon", icon)
    companion object { fun fromJson(o: JSONObject) = Profile(o.getString("id"), o.optString("name"), o.optString("icon", "🏠")) }
}

/** One line on a bazar list. itemId is null for something typed by hand. paid is the money paid for the whole quantity. */
data class ListItem(
    val id: String = newId(),
    val itemId: String? = null,
    val text: String = "",
    val unit: String = "pc",
    val qty: Double = 1.0,
    val bought: Boolean = false,
    val paid: Double? = null,
) {
    val item: Item? get() = Catalog.item(itemId)
    val name: String get() = item?.name ?: text
    val cat: String get() = item?.cat ?: "other"
    fun toJson(): JSONObject = JSONObject().put("id", id).put("item", itemId ?: JSONObject.NULL).put("text", text).put("unit", unit)
        .put("qty", qty).put("bought", bought).put("paid", paid ?: JSONObject.NULL)
    companion object {
        fun fromJson(o: JSONObject) = ListItem(
            o.optString("id", newId()), if (o.isNull("item")) null else o.optString("item"), o.optString("text"), o.optString("unit", "pc"),
            o.optDouble("qty", 1.0), o.optBoolean("bought"), if (o.isNull("paid") || !o.has("paid")) null else o.optDouble("paid")
        )
    }
}

/** A bazar list. status: draft (the cart), planned (saved for a date), done (shopping finished). */
data class ShopList(
    val id: String = newId(),
    val profileId: String,
    val areaId: String,
    val date: LocalDate,
    val title: String = "",
    val items: List<ListItem> = emptyList(),
    val status: String = "draft",
    val created: Long = System.currentTimeMillis(),
    val done: Long = 0,
) {
    val spent: Double get() = items.sumOf { it.paid ?: 0.0 }
    fun toJson(): JSONObject = JSONObject().put("id", id).put("profile", profileId).put("area", areaId).put("date", date.toString())
        .put("title", title).put("status", status).put("created", created).put("done", done)
        .put("items", JSONArray().apply { items.forEach { put(it.toJson()) } })
    companion object {
        fun fromJson(o: JSONObject): ShopList {
            val a = o.optJSONArray("items") ?: JSONArray()
            return ShopList(
                o.getString("id"), o.optString("profile"), o.optString("area"),
                runCatching { LocalDate.parse(o.optString("date")) }.getOrDefault(Clock.today()), o.optString("title"),
                (0 until a.length()).map { ListItem.fromJson(a.getJSONObject(it)) }, o.optString("status", "draft"),
                o.optLong("created"), o.optLong("done")
            )
        }
    }
}

/** A price he saw or paid himself, per unit, in one of his areas. */
data class PriceEntry(val id: String = newId(), val itemId: String, val areaId: String, val price: Double, val date: LocalDate, val fromList: Boolean = false) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("item", itemId).put("area", areaId).put("price", price).put("date", date.toString()).put("list", fromList)
    companion object {
        fun fromJson(o: JSONObject) = PriceEntry(o.getString("id"), o.getString("item"), o.getString("area"), o.getDouble("price"),
            runCatching { LocalDate.parse(o.optString("date")) }.getOrDefault(Clock.today()), o.optBoolean("list"))
    }
}

val DEFAULT_AREAS = listOf(
    Area("chilahati", "চিলাহাটি", "Chilahati", "চিলাহাটি, ডোমার, নীলফামারী, ভাউলাগঞ্জ", "village"),
    Area("barishal", "বরিশাল", "Barishal", "সানুহার, গৌরনদী, বাটাজোর, বরিশাল শহর", "town"),
    Area("dhaka", "ঢাকা", "Dhaka", "এয়ারপোর্ট, মিরপুর, পুরো ঢাকা", "city"),
)

val DEFAULT_PROFILES = listOf(
    Profile("home", "বাসা", "🏠"),
    Profile("madrasa", "মাদ্রাসা", "🕌"),
)
