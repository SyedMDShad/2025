package bd.shad.madrasa.data

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** Dates are saved as 2026-12-16, times as 20:30, months as 2026-12, money as whole poisha. */
object Fmt {
    val monthsEn = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
    val monthsBn = listOf("জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন", "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর")
    val daysEn = listOf("Saturday", "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday")
    val daysBn = listOf("শনিবার", "রবিবার", "সোমবার", "মঙ্গলবার", "বুধবার", "বৃহস্পতিবার", "শুক্রবার")

    /** Tests and page pictures set this, so they always show the same day. */
    var fixedToday: LocalDate? = null
    fun now(): LocalDate = fixedToday ?: LocalDate.now()
    fun today(): String = now().toString()
    fun thisMonth(): String = today().take(7)
    fun year(): Int = now().year
    fun parse(d: String): LocalDate? = if (d.length < 10) null else runCatching { LocalDate.parse(d.take(10)) }.getOrNull()
    fun plusDays(d: String, n: Long): String = (parse(d) ?: now()).plusDays(n).toString()

    /** 16 Dec 2026 */
    fun date(d: String): String { val p = parse(d) ?: return d; return "${p.dayOfMonth} ${monthsEn[p.monthValue - 1].take(3)} ${p.year}" }
    /** 16 Dec, or 16 Dec 2025 when it is not this year */
    fun dateShort(d: String): String { val p = parse(d) ?: return d; return "${p.dayOfMonth} ${monthsEn[p.monthValue - 1].take(3)}" + if (p.year != year()) " ${p.year}" else "" }
    fun dateBn(d: String): String { val p = parse(d) ?: return bnDigits(d); return bnDigits("${p.dayOfMonth} ${monthsBn[p.monthValue - 1]} ${p.year}") }
    /** Place in daysEn / daysBn, Saturday first. */
    fun weekday(d: String): Int { val p = parse(d) ?: return -1; return (p.dayOfWeek.value + 1) % 7 }
    fun dayName(d: String): String = daysEn.getOrElse(weekday(d)) { "" }

    private fun hm(t: String): Pair<Int, Int>? { val p = t.split(":"); val h = p.getOrNull(0)?.trim()?.toIntOrNull() ?: return null; return h to (p.getOrNull(1)?.toIntOrNull() ?: 0) }
    private fun h12(h: Int) = if (h % 12 == 0) 12 else h % 12
    fun time(t: String): String { val (h, m) = hm(t) ?: return t; return "%d:%02d %s".format(java.util.Locale.US, h12(h), m, if (h < 12) "AM" else "PM") }
    fun timeBn(t: String): String {
        val (h, m) = hm(t) ?: return bnDigits(t)
        val part = when (h) { in 4..5 -> "ভোর"; in 6..11 -> "সকাল"; in 12..14 -> "দুপুর"; in 15..17 -> "বিকাল"; in 18..19 -> "সন্ধ্যা"; else -> "রাত" }
        return part + " " + bnDigits("%d:%02d".format(java.util.Locale.US, h12(h), m))
    }

    fun month(m: String): String { val mm = m.drop(5).take(2).toIntOrNull() ?: return m; return "${monthsEn.getOrElse(mm - 1) { "" }} ${m.take(4)}" }
    fun monthShort(m: String): String { val mm = m.drop(5).take(2).toIntOrNull() ?: return m; return "${monthsEn.getOrElse(mm - 1) { "" }.take(3)} ${m.take(4)}" }
    fun monthBn(m: String): String { val mm = m.drop(5).take(2).toIntOrNull() ?: return bnDigits(m); return "${monthsBn.getOrElse(mm - 1) { "" }} ${bnDigits(m.take(4))}" }
    fun shiftMonth(m: String, by: Int): String = (runCatching { YearMonth.parse(m) }.getOrNull() ?: YearMonth.from(now())).plusMonths(by.toLong()).toString()
    fun daysIn(m: String): Int = (runCatching { YearMonth.parse(m) }.getOrNull() ?: YearMonth.from(now())).lengthOfMonth()
    fun months(from: String, to: String): List<String> { val out = ArrayList<String>(); var x = from.take(7); while (x <= to.take(7) && out.size < 240) { out.add(x); x = shiftMonth(x, 1) }; return out }
    /** Days from today; null when there is no date. */
    fun daysUntil(d: String): Long? = parse(d)?.let { ChronoUnit.DAYS.between(now(), it) }

    /** 1,25,000 (lakh and crore commas). Poisha show only when there are some. */
    fun num(poisha: Long): String {
        val neg = poisha < 0; val a = abs(poisha); val p = a % 100
        return (if (neg) "−" else "") + group(a / 100) + if (p > 0) "." + p.toString().padStart(2, '0') else ""
    }
    fun group(n: Long): String {
        val s = n.toString(); if (s.length <= 3) return s
        var rest = s.dropLast(3); val g = ArrayList<String>()
        while (rest.length > 2) { g.add(0, rest.takeLast(2)); rest = rest.dropLast(2) }
        if (rest.isNotEmpty()) g.add(0, rest)
        return g.joinToString(",") + "," + s.takeLast(3)
    }
    fun tk(poisha: Long): String = (if (poisha < 0) "−" else "") + "৳" + num(abs(poisha))
    fun tkBn(poisha: Long): String = bnDigits(num(poisha)) + " টাকা"
    /** What somebody typed ("1,200", "৫০০", "12.5") as poisha; null when it is not a number. */
    fun poisha(typed: String): Long? {
        val t = enDigits(typed).replace(",", "").replace("৳", "").trim(); if (t.isEmpty()) return null
        return runCatching { java.math.BigDecimal(t).movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).longValueExact() }.getOrNull()
    }
    /** Poisha as somebody would type it: 1200 or 12.5 */
    fun typed(poisha: Long): String = if (poisha % 100 == 0L) (poisha / 100).toString() else java.math.BigDecimal(poisha).movePointLeft(2).stripTrailingZeros().toPlainString()
    /** 12 or 12.5, for marks and kilos. */
    fun plain(v: Double): String = if (v == Math.floor(v) && abs(v) < 1e12) v.toLong().toString() else java.math.BigDecimal(v).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

    fun bnDigits(s: String): String = buildString { for (c in s) append(if (c in '0'..'9') '০' + (c - '0') else c) }
    fun enDigits(s: String): String = buildString { for (c in s) append(if (c in '০'..'৯') '0' + (c - '০') else c) }

    // ---------- amount in words ----------
    private val ones = listOf("", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten", "Eleven", "Twelve",
        "Thirteen", "Fourteen", "Fifteen", "Sixteen", "Seventeen", "Eighteen", "Nineteen")
    private val tens = listOf("", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety")
    private fun en99(n: Int) = if (n < 20) ones[n] else tens[n / 10] + (if (n % 10 > 0) " " + ones[n % 10] else "")
    private fun en999(n: Int) = listOf(if (n >= 100) ones[n / 100] + " Hundred" else "", if (n % 100 > 0) en99(n % 100) else "").filter { it.isNotEmpty() }.joinToString(" ")
    private fun wholeEn(v: Long): String {
        val out = ArrayList<String>(); var n = v
        if (n >= 10_000_000) { out.add(wholeEn(n / 10_000_000) + " Crore"); n %= 10_000_000 }
        if (n >= 100_000) { out.add(en99((n / 100_000).toInt()) + " Lakh"); n %= 100_000 }
        if (n >= 1000) { out.add(en99((n / 1000).toInt()) + " Thousand"); n %= 1000 }
        if (n > 0) out.add(en999(n.toInt()))
        return out.joinToString(" ")
    }
    /** One Lakh Twenty Five Thousand Taka Only */
    fun wordsEn(poisha: Long): String {
        val t = abs(poisha) / 100; val p = (abs(poisha) % 100).toInt()
        return (if (t == 0L) "Zero" else wholeEn(t)) + " Taka" + (if (p > 0) " and " + en99(p) + " Poisha" else "") + " Only"
    }

    private val bn = listOf("", "এক", "দুই", "তিন", "চার", "পাঁচ", "ছয়", "সাত", "আট", "নয়", "দশ",
        "এগারো", "বারো", "তেরো", "চৌদ্দ", "পনেরো", "ষোলো", "সতেরো", "আঠারো", "উনিশ", "বিশ",
        "একুশ", "বাইশ", "তেইশ", "চব্বিশ", "পঁচিশ", "ছাব্বিশ", "সাতাশ", "আটাশ", "উনত্রিশ", "ত্রিশ",
        "একত্রিশ", "বত্রিশ", "তেত্রিশ", "চৌত্রিশ", "পঁয়ত্রিশ", "ছত্রিশ", "সাঁইত্রিশ", "আটত্রিশ", "উনচল্লিশ", "চল্লিশ",
        "একচল্লিশ", "বিয়াল্লিশ", "তেতাল্লিশ", "চুয়াল্লিশ", "পঁয়তাল্লিশ", "ছেচল্লিশ", "সাতচল্লিশ", "আটচল্লিশ", "উনপঞ্চাশ", "পঞ্চাশ",
        "একান্ন", "বাহান্ন", "তিপ্পান্ন", "চুয়ান্ন", "পঞ্চান্ন", "ছাপ্পান্ন", "সাতান্ন", "আটান্ন", "উনষাট", "ষাট",
        "একষট্টি", "বাষট্টি", "তেষট্টি", "চৌষট্টি", "পঁয়ষট্টি", "ছেষট্টি", "সাতষট্টি", "আটষট্টি", "উনসত্তর", "সত্তর",
        "একাত্তর", "বাহাত্তর", "তিয়াত্তর", "চুয়াত্তর", "পঁচাত্তর", "ছিয়াত্তর", "সাতাত্তর", "আটাত্তর", "উনআশি", "আশি",
        "একাশি", "বিরাশি", "তিরাশি", "চুরাশি", "পঁচাশি", "ছিয়াশি", "সাতাশি", "আটাশি", "উননব্বই", "নব্বই",
        "একানব্বই", "বিরানব্বই", "তিরানব্বই", "চুরানব্বই", "পঁচানব্বই", "ছিয়ানব্বই", "সাতানব্বই", "আটানব্বই", "নিরানব্বই")
    private fun bn999(n: Int) = listOf(if (n >= 100) bn[n / 100] + "শত" else "", bn[n % 100]).filter { it.isNotEmpty() }.joinToString(" ")
    private fun wholeBn(v: Long): String {
        val out = ArrayList<String>(); var n = v
        if (n >= 10_000_000) { out.add(wholeBn(n / 10_000_000) + " কোটি"); n %= 10_000_000 }
        if (n >= 100_000) { out.add(bn[(n / 100_000).toInt()] + " লক্ষ"); n %= 100_000 }
        if (n >= 1000) { out.add(bn[(n / 1000).toInt()] + " হাজার"); n %= 1000 }
        if (n > 0) out.add(bn999(n.toInt()))
        return out.joinToString(" ")
    }
    /** এক লক্ষ পঁচিশ হাজার টাকা মাত্র */
    fun wordsBn(poisha: Long): String {
        val t = abs(poisha) / 100; val p = (abs(poisha) % 100).toInt()
        return (if (t == 0L) "শূন্য" else wholeBn(t)) + " টাকা" + (if (p > 0) " " + bn[p] + " পয়সা" else "") + " মাত্র"
    }
}
