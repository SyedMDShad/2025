package bd.shad.gold

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToLong

/** Bangladesh weights: 1 vori (bhori) = 16 ana, 1 ana = 6 rati, 1 rati = 10 point. 1 vori = 11.664 gram. */
object Units {
    const val GRAM_PER_VORI = 11.664
    const val GRAM_PER_TROY_OZ = 31.1034768
    const val POINTS_PER_VORI = 960.0

    fun toVori(vori: Double, ana: Double, rati: Double, point: Double): Double =
        vori + ana / 16.0 + rati / 96.0 + point / 960.0

    fun gramToVori(g: Double) = g / GRAM_PER_VORI
    fun voriToGram(v: Double) = v * GRAM_PER_VORI

    /** Splits a weight in vori into whole vori, ana, rati and point (point keeps one decimal). */
    fun split(voriTotal: Double): DoubleArray {
        var p = (voriTotal * POINTS_PER_VORI * 10).roundToLong() / 10.0
        val v = (p / 960.0).toLong(); p -= v * 960.0
        val a = (p / 60.0).toLong(); p -= a * 60.0
        val r = (p / 10.0).toLong(); p -= r * 10.0
        return doubleArrayOf(v.toDouble(), a.toDouble(), r.toDouble(), (p * 10).roundToLong() / 10.0)
    }

    fun describe(voriTotal: Double): String {
        if (voriTotal <= 0.0) return "0"
        val s = split(voriTotal)
        val parts = mutableListOf<String>()
        if (s[0] > 0) parts += "${s[0].toLong()} vori"
        if (s[1] > 0) parts += "${s[1].toLong()} ana"
        if (s[2] > 0) parts += "${s[2].toLong()} rati"
        if (s[3] > 0) parts += "${Fmt.num(s[3], 1)} point"
        return parts.joinToString(" ").ifBlank { "0" }
    }
}

/** A shop bill: metal, making charge on the metal, VAT on both. Weight in vori, rate in Taka per vori. */
class Bill(val vori: Double, val rate: Double, val makingPct: Double, val vatPct: Double) {
    val metal = vori * rate
    val making = metal * makingPct / 100
    val vat = (metal + making) * vatPct / 100
    val total = metal + making + vat
    val perGram get() = if (vori > 0) total / Units.voriToGram(vori) else 0.0
}

enum class Metal { GOLD, SILVER }

/** The four BAJUS grades, used for both gold and silver. */
enum class Grade(val key: String, val label: String, val purity: Double) {
    K22("22", "22 Karat", 0.916),
    K21("21", "21 Karat", 0.875),
    K18("18", "18 Karat", 0.75),
    TRAD("trad", "Traditional", 0.614);

    companion object { fun of(k: String) = entries.firstOrNull { it.key == k } ?: K22 }
}

/** One full set of prices, all in Taka per vori. */
data class RateSet(
    val source: String,          // "BAJUS" or "International"
    val effective: String,       // date text the source gives, or ""
    val fetchedAt: Long,
    val gold: Map<Grade, Double>,
    val silver: Map<Grade, Double>,
) {
    fun price(metal: Metal, grade: Grade): Double? = (if (metal == Metal.GOLD) gold else silver)[grade]
    val isLocal get() = source == SOURCE_BAJUS
    /** Not older than a day. Anything older is shown as an old rate with its date. */
    fun fresh(now: Long = System.currentTimeMillis()) = isLocal && now - fetchedAt < 24 * 3600_000L

    fun sameAs(o: RateSet?): Boolean {
        if (o == null) return false
        fun eq(a: Map<Grade, Double>, b: Map<Grade, Double>) =
            Grade.entries.all { g -> val x = a[g]; val y = b[g]; (x == null && y == null) || (x != null && y != null && abs(x - y) < 0.5) }
        return eq(gold, o.gold) && eq(silver, o.silver)
    }

    fun toJson(): JSONObject = JSONObject().put("source", source).put("effective", effective).put("fetchedAt", fetchedAt)
        .put("gold", mapJson(gold)).put("silver", mapJson(silver))

    companion object {
        const val SOURCE_BAJUS = "BAJUS"
        const val SOURCE_INTL = "International"
        private fun mapJson(m: Map<Grade, Double>) = JSONObject().apply { m.forEach { (g, v) -> put(g.key, v) } }
        private fun jsonMap(o: JSONObject?): Map<Grade, Double> {
            if (o == null) return emptyMap()
            val m = LinkedHashMap<Grade, Double>()
            Grade.entries.forEach { g -> if (o.has(g.key)) m[g] = o.optDouble(g.key) }
            return m
        }
        fun fromJson(o: JSONObject?): RateSet? = o?.let {
            RateSet(it.optString("source"), it.optString("effective"), it.optLong("fetchedAt"), jsonMap(it.optJSONObject("gold")), jsonMap(it.optJSONObject("silver")))
        }
    }
}

/**
 * How much higher BAJUS prices are than the plain world price, per metal and grade. Bangladesh prices carry
 * a local premium (about 32% for gold and 78% for silver in December 2026). Starts from those figures and
 * is updated every time the app reads BAJUS, so the estimate follows the real gap.
 */
object Premium {
    private val DEFAULT_GOLD = mapOf(Grade.K22 to 1.3188, Grade.K21 to 1.3183, Grade.K18 to 1.3214, Grade.TRAD to 1.315)
    private val DEFAULT_SILVER = mapOf(Grade.K22 to 1.7785, Grade.K21 to 1.794, Grade.K18 to 1.7767, Grade.TRAD to 1.6401)
    private val gold = HashMap(DEFAULT_GOLD)
    private val silver = HashMap(DEFAULT_SILVER)
    var learnedDay = ""; private set

    fun of(metal: Metal, grade: Grade): Double = (if (metal == Metal.GOLD) gold else silver)[grade] ?: 1.0

    /** Takes the gap from a BAJUS price set read today and the world price of today. */
    fun learn(r: RateSet, s: Spot) {
        var any = false
        r.gold.forEach { (g, p) -> val w = s.perVori(Metal.GOLD, g); if (w > 0) { val k = p / w; if (k in 0.9..2.0) { gold[g] = k; any = true } } }
        r.silver.forEach { (g, p) -> val w = s.perVori(Metal.SILVER, g); if (w > 0) { val k = p / w; if (k in 0.9..4.0) { silver[g] = k; any = true } } }
        if (any) learnedDay = s.day
    }

    fun toJson(): JSONObject = JSONObject().put("day", learnedDay)
        .put("gold", JSONObject().apply { gold.forEach { (g, v) -> put(g.key, v) } })
        .put("silver", JSONObject().apply { silver.forEach { (g, v) -> put(g.key, v) } })

    fun restore(o: JSONObject?) {
        gold.clear(); gold.putAll(DEFAULT_GOLD); silver.clear(); silver.putAll(DEFAULT_SILVER); learnedDay = ""
        if (o == null) return
        learnedDay = o.optString("day")
        fun read(src: JSONObject?, into: HashMap<Grade, Double>, max: Double) = src?.let { m ->
            Grade.entries.forEach { g -> val v = m.optDouble(g.key, 0.0); if (v in 0.9..max) into[g] = v }
        }
        read(o.optJSONObject("gold"), gold, 2.0); read(o.optJSONObject("silver"), silver, 4.0)
    }
}

/** World market: Taka per troy ounce of pure gold and pure silver, plus dollars per ounce and the dollar rate. */
data class Spot(val day: String, val xauBdt: Double, val xagBdt: Double, val xauUsd: Double = 0.0, val xagUsd: Double = 0.0, val usdBdt: Double = 0.0, val fetchedAt: Long = 0) {
    /** Estimated price in Taka per vori for a grade, without local premium, making charge or VAT. */
    fun perVori(metal: Metal, grade: Grade): Double {
        val oz = if (metal == Metal.GOLD) xauBdt else xagBdt
        return oz / Units.GRAM_PER_TROY_OZ * Units.GRAM_PER_VORI * grade.purity
    }

    /** Estimated Bangladesh price per vori: world price times the usual BAJUS difference (see [Premium]). */
    fun localVori(metal: Metal, grade: Grade): Double = perVori(metal, grade) * Premium.of(metal, grade)

    /** Estimated Bangladesh prices, used only when BAJUS could not be read yet. */
    fun toRateSet(): RateSet = RateSet(RateSet.SOURCE_INTL, day, fetchedAt,
        Grade.entries.associateWith { localVori(Metal.GOLD, it) }, Grade.entries.associateWith { localVori(Metal.SILVER, it) })

    fun toJson(): JSONObject = JSONObject().put("day", day).put("xauBdt", xauBdt).put("xagBdt", xagBdt).put("xauUsd", xauUsd)
        .put("xagUsd", xagUsd).put("usdBdt", usdBdt).put("fetchedAt", fetchedAt)

    companion object {
        fun fromJson(o: JSONObject?): Spot? = o?.let {
            Spot(it.optString("day"), it.optDouble("xauBdt", 0.0), it.optDouble("xagBdt", 0.0), it.optDouble("xauUsd", 0.0),
                it.optDouble("xagUsd", 0.0), it.optDouble("usdBdt", 0.0), it.optLong("fetchedAt"))
        }
    }
}

data class Jewel(
    val id: String,
    val name: String,
    val type: String,
    val metal: Metal,
    val grade: Grade,
    val vori: Double,               // weight in vori
    val boughtPrice: Double = 0.0,  // what was paid in total, 0 = not known
    val boughtDay: String = "",     // yyyy-MM-dd
    val note: String = "",
    val created: Long = System.currentTimeMillis(),
) {
    fun value(r: RateSet?): Double? = r?.price(metal, grade)?.let { it * vori }

    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("type", type).put("metal", metal.name)
        .put("grade", grade.key).put("vori", vori).put("boughtPrice", boughtPrice).put("boughtDay", boughtDay)
        .put("note", note).put("created", created)

    companion object {
        val TYPES = listOf("Necklace", "Chain", "Bangle", "Ring", "Earring", "Nose pin", "Bracelet", "Anklet", "Coin or bar", "Other")
        fun fromJson(o: JSONObject) = Jewel(
            o.optString("id"), o.optString("name"), o.optString("type", "Other"),
            runCatching { Metal.valueOf(o.optString("metal", "GOLD")) }.getOrDefault(Metal.GOLD),
            Grade.of(o.optString("grade", "22")), o.optDouble("vori", 0.0), o.optDouble("boughtPrice", 0.0),
            o.optString("boughtDay"), o.optString("note"), o.optLong("created", System.currentTimeMillis())
        )
        fun newId(): String = java.util.UUID.randomUUID().toString().replace("-", "").take(16)
    }
}

/** A saved BAJUS price change. */
data class HistPoint(val day: String, val at: Long, val gold: Map<Grade, Double>, val silver: Map<Grade, Double>) {
    fun toJson(): JSONObject = RateSet(RateSet.SOURCE_BAJUS, day, at, gold, silver).toJson()
    companion object {
        fun of(r: RateSet): HistPoint = HistPoint(Day.today(), r.fetchedAt, r.gold, r.silver)
        fun fromJson(o: JSONObject): HistPoint? = RateSet.fromJson(o)?.let { HistPoint(it.effective.ifBlank { Day.of(it.fetchedAt) }, it.fetchedAt, it.gold, it.silver) }
    }
}

object Day {
    private val tz: TimeZone get() = TimeZone.getTimeZone("Asia/Dhaka")
    private fun f() = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }
    fun today(): String = f().format(Date())
    fun of(ms: Long): String = f().format(Date(ms))
    fun parse(d: String): Long? = runCatching { f().parse(d)?.time }.getOrNull()
    fun minus(days: Int): String {
        val c = Calendar.getInstance(tz); c.add(Calendar.DAY_OF_YEAR, -days); return f().format(c.time)
    }
    fun pretty(d: String): String {
        val t = parse(d) ?: return d
        return SimpleDateFormat("d MMM yyyy", Locale.US).apply { timeZone = tz }.format(Date(t))
    }
    fun short(d: String): String {
        val t = parse(d) ?: return d
        return SimpleDateFormat("d MMM", Locale.US).apply { timeZone = tz }.format(Date(t))
    }
    fun time(ms: Long): String = SimpleDateFormat("d MMM, h:mm a", Locale.US).apply { timeZone = tz }.format(Date(ms))
}

fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }
