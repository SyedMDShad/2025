package bd.shad.bazar

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate

/** One product a shop sells for an item. unitPrice is per the item's unit when the pack size could be read. */
data class ShopPrice(val shop: String, val name: String, val price: Double, val unitPrice: Double?, val time: Long, val old: Boolean)

/** Official retail price range for an item in one area (DAM daily market report). */
data class AreaPrice(val lo: Double, val hi: Double, val date: String)

data class SourceInfo(val key: String, val name: String, val ok: Boolean, val count: Int, val time: Long)

enum class RangeFrom { MINE, OFFICIAL, AREA, ONLINE, NATIONAL }
data class PriceRange(val lo: Double, val hi: Double, val from: RangeFrom)

val SHOP_NAMES = mapOf("shwapno" to "Shwapno · স্বপ্ন", "agora" to "Agora · আগোরা", "daraz" to "Daraz · দারাজ", "dam" to "DAM · কৃষি বিপণন অধিদপ্তর",
    "chaldal" to "Chaldal · চালডাল", "meena" to "Meena Bazar · মীনা বাজার", "aarong" to "Aarong · আড়ং", "arogga" to "Arogga · আরোগ্য", "foodpanda" to "Foodpanda · ফুডপান্ডা")

/**
 * Market prices made on GitHub twice a day (1 AM and 1 PM Bangladesh time) from shop websites and the
 * Department of Agricultural Marketing. The app downloads them and keeps the last copy for offline use.
 */
object Prices {
    private const val URL_FEED = "https://raw.githubusercontent.com/SyedMDShad/2025/bazar-data/prices.json"
    private lateinit var file: File
    var updated by mutableLongStateOf(0L); private set
    var checked by mutableLongStateOf(0L); private set
    var busy by mutableStateOf(false)
    /** What the last manual refresh found, shown to him after he taps refresh. */
    var lastResult = ""
    var sources by mutableStateOf<List<SourceInfo>>(emptyList()); private set
    private var shop: Map<String, List<ShopPrice>> = emptyMap()
    private var areas: Map<String, Map<String, AreaPrice>> = emptyMap()
    private var national: Map<String, AreaPrice> = emptyMap()
    private var pictures: Map<String, String> = emptyMap()
    var version by mutableLongStateOf(0L); private set

    fun init(ctx: Context) {
        file = File(ctx.filesDir, "bazar/prices.json")
        runCatching { if (file.exists()) parse(file.readText()) }
        checked = ctx.getSharedPreferences("bazar_prices", 0).getLong("checked", 0)
    }

    fun needsRefresh(): Boolean = System.currentTimeMillis() - checked > 3 * 3600_000L

    /** Downloads the newest prices. Returns null on success, or a message. */
    fun refresh(ctx: Context): String? {
        return try {
            val c = URL("$URL_FEED?t=${System.currentTimeMillis() / 600_000}").openConnection() as HttpURLConnection
            c.connectTimeout = 15000; c.readTimeout = 60000
            val text = try {
                if (c.responseCode != 200) error("server ${c.responseCode}")
                c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally { c.disconnect() }
            val before = updated
            parse(text)
            val tmp = File(file.path + ".tmp"); tmp.writeText(text); if (!tmp.renameTo(file)) file.writeText(text)
            checked = System.currentTimeMillis()
            ctx.getSharedPreferences("bazar_prices", 0).edit().putLong("checked", checked).apply()
            lastResult = if (updated > before) t("নতুন দাম এসেছে", "New prices arrived") + " (" + t("তোলা হয়েছে ", "collected ") + Fmt.whenAgo(updated) + ")"
                         else t("এর চেয়ে নতুন দাম এখনো তোলা হয়নি। পরের বার তোলা হবে রাত ১টা বা দুপুর ১টায়।", "No newer prices yet. The next collection is at 1 AM or 1 PM.")
            null
        } catch (e: Exception) {
            t("দাম আনা গেল না। ইন্টারনেট দেখে আবার চেষ্টা করুন।", "Could not get prices. Check the internet and try again.")
        }
    }

    private fun ts(s: String?): Long = runCatching { if (s.isNullOrEmpty()) 0 else Instant.parse(s).toEpochMilli() }.getOrDefault(0)

    fun parse(text: String) {
        val o = JSONObject(text)
        updated = ts(o.optString("updated"))
        val so = o.optJSONObject("sources")
        sources = so?.keys()?.asSequence()?.map { k ->
            val s = so.getJSONObject(k); SourceInfo(k, s.optString("name", k), s.optBoolean("ok"), s.optInt("count"), ts(s.optString("t")))
        }?.toList() ?: emptyList()
        val io = o.optJSONObject("items")
        val m = HashMap<String, List<ShopPrice>>()
        io?.keys()?.forEach { id ->
            val a = io.getJSONArray(id)
            m[id] = (0 until a.length()).map { i ->
                val r = a.getJSONObject(i)
                ShopPrice(r.optString("s"), r.optString("n"), r.optDouble("p"), if (r.isNull("up") || !r.has("up")) null else r.optDouble("up"),
                    ts(r.optString("t")), r.optBoolean("old"))
            }
        }
        shop = m
        val ao = o.optJSONObject("areas")
        val am = HashMap<String, Map<String, AreaPrice>>()
        ao?.keys()?.forEach { area ->
            val x = ao.getJSONObject(area)
            am[area] = x.keys().asSequence().associateWith { id -> x.getJSONObject(id).let { AreaPrice(it.optDouble("lo"), it.optDouble("hi"), it.optString("d")) } }
        }
        areas = am
        val no = o.optJSONObject("national")
        national = no?.keys()?.asSequence()?.associateWith { id -> no.getJSONObject(id).let { AreaPrice(it.optDouble("lo"), it.optDouble("hi"), "") } } ?: emptyMap()
        val po = o.optJSONObject("img")
        pictures = po?.keys()?.asSequence()?.associateWith { po.getString(it) }?.filterValues { it.startsWith("https://") } ?: emptyMap()
        version++
    }

    fun picture(itemId: String): String? = pictures[itemId]
    fun shops(itemId: String): List<ShopPrice> = shop[itemId] ?: emptyList()
    fun official(itemId: String, areaId: String): AreaPrice? = areas[areaId]?.get(itemId)
    /** Department of Agricultural Marketing's national average retail price. */
    fun nationalAvg(itemId: String): AreaPrice? = national[itemId]

    /** Online prices per unit (cheapest few per shop), outliers dropped. */
    fun onlineUnitPrices(itemId: String): List<Double> {
        val v = shops(itemId).filter { !it.old }.mapNotNull { it.unitPrice }.ifEmpty { shops(itemId).mapNotNull { it.unitPrice } }
        if (v.size < 3) return v
        val med = v.sorted()[v.size / 2]
        return v.filter { it in med * 0.5..med * 2.0 }
    }

    /**
     * The price range shown in the list for one area. His own prices from the last 45 days come first,
     * then the official price for that area. Without either, the online shop range is shown and marked online.
     */
    fun range(itemId: String, areaId: String): PriceRange? {
        @Suppress("UNUSED_VARIABLE") val v = version
        val since = Clock.today().minusDays(45)
        val mine = Repo.prices.filter { it.itemId == itemId && it.areaId == areaId && !it.date.isBefore(since) }.map { it.price }
        val off = official(itemId, areaId)
        if (mine.isNotEmpty() && off != null) {
            val all = mine + listOf(off.lo, off.hi)
            return PriceRange(all.min(), all.max(), RangeFrom.AREA)
        }
        if (mine.isNotEmpty()) return PriceRange(mine.min(), mine.max(), RangeFrom.MINE)
        if (off != null) return PriceRange(off.lo, off.hi, RangeFrom.OFFICIAL)
        val on = onlineUnitPrices(itemId)
        val nat = nationalAvg(itemId)
        val online = if (on.isNotEmpty()) PriceRange(on.min(), on.max(), RangeFrom.ONLINE) else null
        val national = nat?.let { PriceRange(it.lo, it.hi, RangeFrom.NATIONAL) }
        // The online shops sell in Dhaka, so a city area shows them first; elsewhere the government's national average comes first.
        return if (Repo.area(areaId)?.kind == "city") online ?: national else national ?: online
    }

    /** A middle price for planning a list's total. */
    fun estimate(itemId: String?, areaId: String): Double? {
        if (itemId == null) return null
        val last = Repo.pricesFor(itemId, areaId).firstOrNull()
        if (last != null && !last.date.isBefore(Clock.today().minusDays(45))) return last.price
        val r = range(itemId, areaId) ?: return null
        return (r.lo + r.hi) / 2
    }

    fun fromLabel(f: RangeFrom): String = when (f) {
        RangeFrom.MINE -> t("আপনার দাম", "Your price")
        RangeFrom.OFFICIAL -> t("সরকারি বাজারদর", "Official rate")
        RangeFrom.AREA -> t("এলাকার দাম", "Area price")
        RangeFrom.ONLINE -> t("স্বপ্ন", "Shwapno")
        RangeFrom.NATIONAL -> t("সরকারি গড়", "Govt. average")
    }

    fun lastDate(): LocalDate? = if (updated == 0L) null else Instant.ofEpochMilli(updated).atZone(Clock.ZONE).toLocalDate()
}
