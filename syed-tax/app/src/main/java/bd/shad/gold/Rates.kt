package bd.shad.gold

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

const val TAG = "SyedGold"

object Net {
    private const val UA = "GoldUpdate/2 (Android)"
    private const val MAX = 4_000_000
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** One download with one time limit for everything: looking up the address, connecting and reading. */
    suspend fun text(url: String, limitMs: Long = 8000): String {
        val open = AtomicReference<HttpURLConnection?>()
        val job = io.async { read(url, open) }
        try {
            return withTimeoutOrNull(limitMs) { job.await() } ?: throw IOException("No answer in ${limitMs / 1000} seconds")
        } finally {
            if (!job.isCompleted) { job.cancel(); open.get()?.let { c -> io.launch { runCatching { c.disconnect() } } } }
        }
    }

    private fun read(url: String, open: AtomicReference<HttpURLConnection?>): String {
        val c = URL(url).openConnection() as HttpURLConnection
        open.set(c)
        c.connectTimeout = 6000; c.readTimeout = 7000
        c.setRequestProperty("User-Agent", UA)
        try {
            if (c.responseCode != 200) throw IOException("Server answered ${c.responseCode}")
            return c.inputStream.use { s ->
                val out = ByteArrayOutputStream(); val buf = ByteArray(16 * 1024)
                while (true) { val n = s.read(buf); if (n < 0) break; out.write(buf, 0, n); if (out.size() > MAX) throw IOException("Answer too large") }
                out.toString("UTF-8")
            }
        } finally { c.disconnect() }
    }
}

/** The BAJUS gold rate of one past day, in Taka per vori. */
data class DayRate(val day: String, val gold: Map<Grade, Double>)

/**
 * The BAJUS rate through the public price widget of GoldR.org, which anyone may put in a website or an app.
 * GoldR.org is named, with its link, on the page that shows the rates. Not for commercial use without their permission.
 */
object GoldR {
    const val HOME = "https://www.goldr.org/"
    private const val TABLE = "https://www.goldr.org/price.js"
    private const val DAYS = "https://www.goldr.org/chart2.json"

    /** Two tries at most, each with its own time limit. */
    suspend fun latest(hint: Spot?): RateSet? {
        for (n in 0..1) {
            if (n > 0) delay(1000)
            val js = try { Net.text(TABLE) } catch (e: IOException) { Log.i(TAG, "rate: ${e.message}"); continue }
            val r = parse(js, hint)
            if (r != null) return r
            Log.i(TAG, "rate: answer without a usable rate"); return null
        }
        return null
    }

    suspend fun days(): List<DayRate> = try { parseDays(Net.text(DAYS, 15000)) } catch (e: IOException) { Log.i(TAG, "days: ${e.message}"); emptyList() }

    /** Reads the two price lists out of the widget. Gives nothing at all when something does not fit, never a guess. */
    fun parse(js: String, hint: Spot? = null, now: Long = System.currentTimeMillis()): RateSet? {
        val gold = list(js, "goldData") ?: return null
        if (Grade.entries.any { it !in gold }) return null
        val g22 = gold.getValue(Grade.K22)
        if (g22 !in 40_000.0..3_000_000.0 || !ordered(gold)) return null
        // A rate far from the world price (more than 45%) was read wrong.
        if (hint != null && hint.xauBdt > 0 && abs(g22 / hint.localVori(Metal.GOLD, Grade.K22) - 1) > 0.45) return null
        val silver = list(js, "silverData")?.takeIf { m -> Grade.entries.all { it in m } && m.getValue(Grade.K22) in 300.0..60_000.0 && ordered(m) }
        return RateSet(RateSet.SOURCE_BAJUS, "", madeAt(js, now), gold, silver ?: emptyMap())
    }

    /** When the source wrote this list. An older copy then never looks like a fresh one. */
    private fun madeAt(js: String, now: Long): Long {
        val m = Regex("""datetime\W{1,8}(\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2})""").find(js) ?: return now
        val t = runCatching { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("Asia/Dhaka") }.parse(m.groupValues[1])!!.time }.getOrNull() ?: return now
        return minOf(t, now)
    }

    private fun list(js: String, name: String): Map<Grade, Double>? {
        val at = Regex("""\w*$name\s*=\s*\[""").find(js) ?: return null
        val arr = runCatching { JSONArray(cut(js, at.range.last) ?: return null) }.getOrNull() ?: return null
        val out = LinkedHashMap<Grade, Double>()
        for (o in arr.objects()) {
            val n = Bangla.digits(o.optString("n"))
            val g = when { "22" in n -> Grade.K22; "21" in n -> Grade.K21; "18" in n -> Grade.K18; "সনাতন" in n -> Grade.TRAD; else -> continue }
            val vori = o.optDouble("bv_raw"); val gram = o.optDouble("bg_raw")
            if (vori.isNaN() || vori <= 0 || g in out) return null
            // Both numbers must tell the same rate.
            if (!gram.isNaN() && abs(gram * Units.GRAM_PER_VORI / vori - 1) > 0.005) return null
            out[g] = vori
        }
        return out
    }

    /** The JSON list that starts at [from], up to its own closing bracket. */
    private fun cut(s: String, from: Int): String? {
        var depth = 0; var text = false; var i = from
        while (i < s.length) {
            val c = s[i]
            if (text) { if (c == '\\') i++ else if (c == '"') text = false }
            else when (c) { '"' -> text = true; '[' -> depth++; ']' -> if (--depth == 0) return s.substring(from, i + 1) }
            i++
        }
        return null
    }

    private fun ordered(m: Map<Grade, Double>) = Grade.entries.mapNotNull { m[it] }.zipWithNext().all { (a, b) -> a >= b }

    /** Past days: Taka per gram in the file, Taka per vori here. */
    fun parseDays(json: String): List<DayRate> {
        val arr = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
        return arr.objects().mapNotNull { o ->
            val day = o.optString("date"); if (Day.parse(day) == null) return@mapNotNull null
            val m = listOf(Grade.K22 to "k22", Grade.K21 to "k21", Grade.K18 to "k18", Grade.TRAD to "traditional")
                .associate { (g, k) -> g to o.optDouble(k, 0.0) * Units.GRAM_PER_VORI }
            if (m.values.any { it.isNaN() || it <= 0 }) null else DayRate(day, m)
        }.distinctBy { it.day }.sortedBy { it.day }
    }
}

/** World price: Taka per ounce, from the free currency-api (gold XAU and silver XAG) with two backups. */
object Intl {
    private fun hosts(date: String, cur: String) = listOf(
        "https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@$date/v1/currencies/$cur.min.json",
        "https://$date.currency-api.pages.dev/v1/currencies/$cur.min.json"
    )

    private suspend fun one(date: String, cur: String): JSONObject? {
        for (u in hosts(date, cur)) try { return JSONObject(Net.text(u)) } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.i(TAG, "world $cur $date: ${e.message}")
        }
        return null
    }

    suspend fun latest(): Spot? = coroutineScope {
        val a = async { one("latest", "xau") }; val b = async { one("latest", "xag") }
        val ja = a.await(); val jb = b.await()
        val au = ja?.optJSONObject("xau"); val ag = jb?.optJSONObject("xag")
        val auBdt = au?.optDouble("bdt", 0.0) ?: 0.0; val agBdt = ag?.optDouble("bdt", 0.0) ?: 0.0
        val auUsd = au?.optDouble("usd", 0.0) ?: 0.0; val agUsd = ag?.optDouble("usd", 0.0) ?: 0.0
        if (auBdt > 0 && agBdt > 0) return@coroutineScope Spot(ja!!.optString("date", Day.today()), auBdt, agBdt, auUsd, agUsd, if (auUsd > 0) auBdt / auUsd else 0.0, System.currentTimeMillis())
        // Backup: dollar price per ounce and the dollar rate from two other free services.
        try {
            val x = JSONObject(Net.text("https://api.gold-api.com/price/XAU")).getDouble("price")
            val y = JSONObject(Net.text("https://api.gold-api.com/price/XAG")).getDouble("price")
            val bdt = JSONObject(Net.text("https://open.er-api.com/v6/latest/USD")).getJSONObject("rates").getDouble("BDT")
            Spot(Day.today(), x * bdt, y * bdt, x, y, bdt, System.currentTimeMillis())
        } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; Log.i(TAG, "world backup: ${e.message}"); null }
    }

    /** World silver price on a past day, Taka per ounce; 0 when it could not be read. */
    suspend fun silverOn(day: String): Double = one(day, "xag")?.optJSONObject("xag")?.optDouble("bdt", 0.0) ?: 0.0
}
