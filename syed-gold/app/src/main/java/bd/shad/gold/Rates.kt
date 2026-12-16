package bd.shad.gold

import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

const val TAG = "SyedGold"

object Net {
    const val UA = "Mozilla/5.0 (Linux; Android 15; SM-S938B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    /** The phone's own browser name; set at start. Used with the browser's cookies so a page that the hidden browser opened also opens here. */
    @Volatile var webUa: String? = null

    fun get(url: String, accept: String = "*/*", timeout: Int = 15000, cookie: String? = null): String {
        var u = url
        var hops = 0
        while (true) {
            val c = URL(u).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = timeout; c.readTimeout = timeout + 5000
            c.setRequestProperty("User-Agent", if (cookie != null) webUa ?: UA else UA)
            if (cookie != null) c.setRequestProperty("Cookie", cookie)
            c.setRequestProperty("Accept", accept)
            c.setRequestProperty("Accept-Language", "en-US,en;q=0.9,bn;q=0.8")
            try {
                val code = c.responseCode
                if (code in 300..399 && hops < 5) {
                    val loc = c.getHeaderField("Location") ?: error("Redirect without address")
                    u = URL(URL(u), loc).toString(); hops++; continue
                }
                if (code != 200) error("Server answered $code")
                return c.inputStream.use { it.readBytes() }.toString(Charsets.UTF_8)
            } finally { c.disconnect() }
        }
    }
}

/** Reads the BAJUS price page. The layout is not fixed, so it works on the page text, not on exact HTML tags. */
object BajusParser {
    private data class Entry(val pos: Int, val grade: Grade, val value: Double, val unit: Int) // unit: 0 unknown, 1 gram, 2 vori

    private val gradeRx = listOf(
        Grade.K22 to Regex("""(?<![0-9])22\s*-?\s*(?:k\b|kt\b|karat|carat|ক্যারেট|ক্যা\.?|কে)"""),
        Grade.K21 to Regex("""(?<![0-9])21\s*-?\s*(?:k\b|kt\b|karat|carat|ক্যারেট|ক্যা\.?|কে)"""),
        Grade.K18 to Regex("""(?<![0-9])18\s*-?\s*(?:k\b|kt\b|karat|carat|ক্যারেট|ক্যা\.?|কে)"""),
        Grade.TRAD to Regex("""traditional|tradition|সনাতন""")
    )
    private val silverRx = Regex("""silver|রুপা|রূপা|রৌপ্য""")
    private val goldRx = Regex("""\bgold\b|স্বর্ণ|সোনা""")
    private val priceRx = Regex("""(?<![0-9.,])([0-9]{1,3}(?:,[0-9]{2,3})+|[0-9]{3,7})(?:\.[0-9]{1,2})?(?![0-9])""")
    private val gramRx = Regex("""^\s*(?:tk\.?|bdt|taka|টাকা|৳)?\s*(?:/|per|প্রতি|\(|-)?\s*(?:gram|gm\b|grm|গ্রাম)""")
    private val voriRx = Regex("""^\s*(?:tk\.?|bdt|taka|টাকা|৳)?\s*(?:/|per|প্রতি|\(|-)?\s*(?:vori|bhori|bori|ভরি|tola)""")

    fun htmlToText(html: String): String {
        var s = html
        s = s.replace(Regex("""(?is)<(script|style|noscript|svg|head)[^>]*>.*?</\1>"""), " ")
        s = s.replace(Regex("""(?is)<!--.*?-->"""), " ")
        s = s.replace(Regex("""(?i)<br\s*/?>|</(tr|td|th|div|p|li|h[1-6]|table|section|article|ul|ol)>"""), "\n")
        s = s.replace(Regex("""(?s)<[^>]+>"""), " ")
        s = s.replace("&nbsp;", " ").replace("&amp;", "&").replace("&#2547;", "৳").replace("&#x9f3;", "৳")
            .replace(Regex("""&#(\d+);""")) { m -> m.groupValues[1].toIntOrNull()?.let { String(Character.toChars(it)) } ?: " " }
            .replace(Regex("""&[a-z]+;"""), " ")
        s = Bangla.digits(s)
        return s.lines().map { it.replace(Regex("""[ \t ]+"""), " ").trim() }.filter { it.isNotEmpty() }.joinToString("\n")
    }

    /** hint: today's world price, used only to tell per-gram numbers from per-vori numbers. */
    fun parse(htmlOrText: String, hint: Spot? = null, now: Long = System.currentTimeMillis()): RateSet? {
        val text = htmlToText(htmlOrText)
        val low = text.lowercase()
        val labels = ArrayList<Pair<Int, Pair<Grade, Int>>>() // pos -> (grade, endPos)
        gradeRx.forEach { (g, rx) -> rx.findAll(low).forEach { labels.add(it.range.first to (g to it.range.last + 1)) } }
        labels.sortBy { it.first }
        if (labels.isEmpty()) return null
        val entries = ArrayList<Entry>()
        for ((i, l) in labels.withIndex()) {
            val (grade, end) = l.second
            val stop = minOf(low.length, end + 220, if (i + 1 < labels.size) labels[i + 1].first else low.length)
            if (stop <= end) continue
            val window = low.substring(end, stop)
            // Find the best number in this window: prefer one with a vori unit, then one with a gram unit, then the first.
            var pick: Entry? = null
            for (m in priceRx.findAll(window)) {
                val raw = m.value.replace(",", "")
                val v = raw.toDoubleOrNull() ?: continue
                if (v < 100) continue
                val after = window.substring(m.range.last + 1).take(30)
                val before = window.substring(0, m.range.first).takeLast(14)
                val unit = when {
                    voriRx.containsMatchIn(after) || Regex("""(vori|bhori|ভরি)\s*$""").containsMatchIn(before) -> 2
                    gramRx.containsMatchIn(after) || Regex("""(gram|গ্রাম)\s*$""").containsMatchIn(before) -> 1
                    else -> 0
                }
                if (unit == 0 && !m.value.contains(',') && v in 1990.0..2100.0) continue // a year, not a price
                val e = Entry(end + m.range.first, grade, v, unit)
                if (pick == null || (unit == 2 && pick.unit != 2)) pick = e
                if (unit == 2) break
            }
            if (pick != null) entries.add(pick)
        }
        if (entries.isEmpty()) return null

        val silverAt = silverRx.findAll(low).map { it.range.first }.toList()
        val goldAt = goldRx.findAll(low).map { it.range.first }.toList()
        fun metalAt(pos: Int): Metal? {
            val s = silverAt.lastOrNull { it < pos } ?: -1
            val g = goldAt.lastOrNull { it < pos } ?: -1
            return when { s < 0 && g < 0 -> null; s > g -> Metal.SILVER; else -> Metal.GOLD }
        }
        val gold = LinkedHashMap<Grade, Double>()
        val silver = LinkedHashMap<Grade, Double>()
        var seqSilver = false
        for (e in entries) {
            val m = metalAt(e.pos) ?: run {
                if (!seqSilver && gold.containsKey(e.grade)) seqSilver = true
                if (seqSilver) Metal.SILVER else Metal.GOLD
            }
            val target = if (m == Metal.GOLD) gold else silver
            if (target.containsKey(e.grade)) continue
            target[e.grade] = toVori(e, m, hint)
        }
        val g22 = gold[Grade.K22] ?: return null
        if (g22 !in 40_000.0..3_000_000.0) return null
        if (!ordered(gold)) return null
        // A local price far away from the world price (more than 45%) is read wrong.
        if (hint != null && hint.xauBdt > 0) {
            val est = hint.localVori(Metal.GOLD, Grade.K22)
            if (abs(g22 / est - 1) > 0.45) return null
        }
        val s22 = silver[Grade.K22]
        // Silver in Bangladesh sells far above the world price, so only a wide range check is used.
        val silverOk = s22 != null && s22 in 300.0..60_000.0 && ordered(silver)
        return RateSet(RateSet.SOURCE_BAJUS, findDate(low, now), now, gold, if (silverOk) silver else emptyMap())
    }

    private fun ordered(m: Map<Grade, Double>): Boolean {
        val vals = Grade.entries.mapNotNull { m[it] }
        return vals.zipWithNext().all { (a, b) -> a >= b }
    }

    private fun toVori(e: Entry, metal: Metal, hint: Spot?): Double {
        when (e.unit) { 1 -> return e.value * Units.GRAM_PER_VORI; 2 -> return e.value }
        if (metal == Metal.GOLD && hint != null && hint.xauBdt > 0) {
            val est = hint.localVori(metal, e.grade)
            val asVori = abs(e.value / est - 1)
            val asGram = abs(e.value * Units.GRAM_PER_VORI / est - 1)
            return if (asGram < asVori) e.value * Units.GRAM_PER_VORI else e.value
        }
        val gramLimit = if (metal == Metal.GOLD) 50_000.0 else 1_500.0
        return if (e.value < gramLimit) e.value * Units.GRAM_PER_VORI else e.value
    }

    private val months = listOf(
        listOf("jan", "জানু"), listOf("feb", "ফেব্রু"), listOf("mar", "মার্চ"), listOf("apr", "এপ্রি"), listOf("may", "মে"),
        listOf("jun", "জুন"), listOf("jul", "জুলা"), listOf("aug", "আগ"), listOf("sep", "সেপ্"), listOf("oct", "অক্টো"),
        listOf("nov", "নভে"), listOf("dec", "ডিসে")
    )

    fun findDate(low: String, now: Long): String {
        val found = ArrayList<Triple<Int, Int, Int>>() // y m d
        Regex("""(?<![0-9])(\d{1,2})(?:st|nd|rd|th)?[\s\-/.,]*([a-zঀ-৿]{3,12})[\s\-/.,]*(\d{4})""").findAll(low).forEach { m ->
            val mi = monthIndex(m.groupValues[2]); if (mi >= 0) found += Triple(m.groupValues[3].toInt(), mi + 1, m.groupValues[1].toInt())
        }
        Regex("""([a-zঀ-৿]{3,12})\s+(\d{1,2})(?:st|nd|rd|th)?,?\s+(\d{4})""").findAll(low).forEach { m ->
            val mi = monthIndex(m.groupValues[1]); if (mi >= 0) found += Triple(m.groupValues[3].toInt(), mi + 1, m.groupValues[2].toInt())
        }
        Regex("""(?<![0-9])(\d{4})-(\d{1,2})-(\d{1,2})(?![0-9])""").findAll(low).forEach { m ->
            found += Triple(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
        }
        Regex("""(?<![0-9])(\d{1,2})[-/.](\d{1,2})[-/.](\d{4})(?![0-9])""").findAll(low).forEach { m ->
            found += Triple(m.groupValues[3].toInt(), m.groupValues[2].toInt(), m.groupValues[1].toInt())
        }
        val tz = TimeZone.getTimeZone("Asia/Dhaka")
        var best: Long = -1; var bestTxt = ""
        for ((y, mo, d) in found) {
            if (mo !in 1..12 || d !in 1..31 || y < 2015) continue
            val c = Calendar.getInstance(tz); c.clear(); c.set(y, mo - 1, d)
            val t = c.timeInMillis
            if (t > now + 36L * 3600_000 || t < now - 400L * 86400_000) continue
            if (t > best) { best = t; bestTxt = String.format(java.util.Locale.US, "%04d-%02d-%02d", y, mo, d) }
        }
        return bestTxt
    }

    private fun monthIndex(w: String): Int = months.indexOfFirst { names -> names.any { w.startsWith(it) } }
}

object Bajus {
    val PAGES = listOf("https://www.bajus.org/gold-price", "https://bajus.org/gold-price", "https://www.bajus.org/index.php/gold-price")

    /** Plain download (also used in the background). Returns null when the page could not be read. */
    fun fetch(hint: Spot?): RateSet? {
        for (u in PAGES) {
            val cookie = runCatching { android.webkit.CookieManager.getInstance().getCookie(u) }.getOrNull()?.takeIf { it.isNotBlank() }
            val html = runCatching { Net.get(u, "text/html,application/xhtml+xml", cookie = cookie) }
                .onFailure { Log.i(TAG, "BAJUS $u failed: ${it.message}") }.getOrNull() ?: continue
            val r = BajusParser.parse(html, hint)
            if (r != null) { Log.i(TAG, "BAJUS ok from $u: ${r.toJson()}"); return r }
            Log.i(TAG, "BAJUS page read but no prices found ($u). Text start: " + BajusParser.htmlToText(html).take(1500).replace('\n', '|'))
        }
        return null
    }
}

/** World price: Taka per ounce, from the free currency-api (gold XAU and silver XAG) with two backups. */
object Intl {
    private fun fawaz(date: String, cur: String): List<String> = listOf(
        "https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@$date/v1/currencies/$cur.min.json",
        "https://$date.currency-api.pages.dev/v1/currencies/$cur.min.json"
    )

    private fun fawazPair(date: String): Pair<JSONObject, JSONObject>? {
        val urls = fawaz(date, "xau").zip(fawaz(date, "xag"))
        for ((a, b) in urls) {
            val r = runCatching { JSONObject(Net.get(a, "application/json")) to JSONObject(Net.get(b, "application/json")) }
                .onFailure { Log.i(TAG, "spot $a: ${it.message}") }.getOrNull()
            if (r != null) return r
        }
        return null
    }

    fun latest(): Spot? {
        val p = fawazPair("latest")
        if (p != null) {
            val xau = p.first.optJSONObject("xau"); val xag = p.second.optJSONObject("xag")
            val xauBdt = xau?.optDouble("bdt", 0.0) ?: 0.0
            val xagBdt = xag?.optDouble("bdt", 0.0) ?: 0.0
            val xauUsd = xau?.optDouble("usd", 0.0) ?: 0.0
            val xagUsd = xag?.optDouble("usd", 0.0) ?: 0.0
            if (xauBdt > 0 && xagBdt > 0) {
                val s = Spot(p.first.optString("date", Day.today()), xauBdt, xagBdt, xauUsd, xagUsd, if (xauUsd > 0) xauBdt / xauUsd else 0.0, System.currentTimeMillis())
                Log.i(TAG, "spot ok: ${s.toJson()}")
                return s
            }
        }
        // Backup: dollar price per ounce and the dollar rate from two other free services.
        return runCatching {
            val au = JSONObject(Net.get("https://api.gold-api.com/price/XAU", "application/json")).getDouble("price")
            val ag = JSONObject(Net.get("https://api.gold-api.com/price/XAG", "application/json")).getDouble("price")
            val bdt = JSONObject(Net.get("https://open.er-api.com/v6/latest/USD", "application/json")).getJSONObject("rates").getDouble("BDT")
            Spot(Day.today(), au * bdt, ag * bdt, au, ag, bdt, System.currentTimeMillis()).also { Log.i(TAG, "spot backup ok: ${it.toJson()}") }
        }.onFailure { Log.i(TAG, "spot backup failed: ${it.message}") }.getOrNull()
    }

    /** World price on a past day (Taka per ounce). */
    fun onDay(day: String): Spot? {
        val p = fawazPair(day) ?: return null
        val au = p.first.optJSONObject("xau")?.optDouble("bdt", 0.0) ?: 0.0
        val ag = p.second.optJSONObject("xag")?.optDouble("bdt", 0.0) ?: 0.0
        return if (au > 0) Spot(day, au, ag) else null
    }
}
