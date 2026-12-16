package bd.shad.madrasa

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/** Dates are saved as 2026-12-16, times as 20:30 and months as 2026-12. */
object Fmt {
    private val iso = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val monthsEn = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
    val monthsBn = listOf("জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন", "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর")
    val daysEn = listOf("Saturday", "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday")
    val daysBn = listOf("শনিবার", "রবিবার", "সোমবার", "মঙ্গলবার", "বুধবার", "বৃহস্পতিবার", "শুক্রবার")

    fun today(): String = iso.format(Date())
    fun thisMonth(): String = today().substring(0, 7)
    fun year(): Int = Calendar.getInstance().get(Calendar.YEAR)

    fun parse(d: String): Date? = try { if (d.length >= 10) iso.parse(d.substring(0, 10)) else null } catch (e: Exception) { null }
    fun millis(d: String): Long = parse(d)?.time ?: 0L
    fun fromMillis(ms: Long): String = iso.format(Date(ms))

    /** 16 Dec 2026 */
    fun date(d: String): String {
        val p = parse(d) ?: return d
        val c = Calendar.getInstance().apply { time = p }
        return "${c.get(Calendar.DAY_OF_MONTH)} ${monthsEn[c.get(Calendar.MONTH)].take(3)} ${c.get(Calendar.YEAR)}"
    }

    /** ১৬ ডিসেম্বর ২০২৬ */
    fun dateBn(d: String): String {
        val p = parse(d) ?: return bnDigits(d)
        val c = Calendar.getInstance().apply { time = p }
        return bnDigits("${c.get(Calendar.DAY_OF_MONTH)} ${monthsBn[c.get(Calendar.MONTH)]} ${c.get(Calendar.YEAR)}")
    }

    /** Index into daysEn/daysBn (Saturday first). */
    fun weekday(d: String): Int {
        val p = parse(d) ?: return -1
        val c = Calendar.getInstance().apply { time = p }
        return (c.get(Calendar.DAY_OF_WEEK) % 7) // Sat=7%7=0, Sun=1 ...
    }

    fun time(t: String): String {
        val parts = t.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: return t
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val h12 = if (h % 12 == 0) 12 else h % 12
        return "%d:%02d %s".format(h12, m, if (h < 12) "AM" else "PM")
    }

    fun timeBn(t: String): String {
        val parts = t.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: return bnDigits(t)
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val part = when (h) { in 4..11 -> "সকাল"; in 12..14 -> "দুপুর"; in 15..17 -> "বিকাল"; in 18..19 -> "সন্ধ্যা"; else -> "রাত" }
        val h12 = if (h % 12 == 0) 12 else h % 12
        return bnDigits("$part %d:%02d".format(h12, m)) + " টা"
    }

    fun month(m: String): String {
        val y = m.take(4); val mm = m.drop(5).take(2).toIntOrNull() ?: return m
        return "${monthsEn.getOrElse(mm - 1) { "" }} $y"
    }

    fun monthBn(m: String): String {
        val y = m.take(4); val mm = m.drop(5).take(2).toIntOrNull() ?: return bnDigits(m)
        return "${monthsBn.getOrElse(mm - 1) { "" }} ${bnDigits(y)}"
    }

    fun shiftMonth(m: String, by: Int): String {
        val y = m.take(4).toIntOrNull() ?: year(); val mm = m.drop(5).take(2).toIntOrNull() ?: 1
        val t = y * 12 + (mm - 1) + by
        return "%04d-%02d".format(t / 12, t % 12 + 1)
    }

    fun daysIn(m: String): Int {
        val c = Calendar.getInstance()
        c.set(m.take(4).toIntOrNull() ?: year(), (m.drop(5).take(2).toIntOrNull() ?: 1) - 1, 1)
        return c.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    fun daysUntil(d: String): Long {
        val p = parse(d) ?: return Long.MIN_VALUE
        return ((p.time - (parse(today())?.time ?: 0L)) / 86_400_000L)
    }

    /** 12,500 (Bangladeshi grouping: 1,25,000) */
    fun num(v: Double): String {
        val neg = v < 0
        val whole = abs(v).roundToLong()
        val s = whole.toString()
        val out = if (s.length <= 3) s else {
            val last3 = s.takeLast(3); var rest = s.dropLast(3)
            val groups = ArrayList<String>()
            while (rest.length > 2) { groups.add(0, rest.takeLast(2)); rest = rest.dropLast(2) }
            if (rest.isNotEmpty()) groups.add(0, rest)
            groups.joinToString(",") + "," + last3
        }
        return (if (neg) "-" else "") + out
    }

    fun tk(v: Double): String = "Tk " + num(v)
    fun tkBn(v: Double): String = bnDigits(num(v)) + " টাকা"

    fun bnDigits(s: String): String {
        val sb = StringBuilder()
        for (ch in s) sb.append(if (ch in '0'..'9') ('০' + (ch - '0')) else ch)
        return sb.toString()
    }

    // ---------- amount in words ----------
    private val ones = listOf("", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten", "Eleven", "Twelve",
        "Thirteen", "Fourteen", "Fifteen", "Sixteen", "Seventeen", "Eighteen", "Nineteen")
    private val tens = listOf("", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety")

    private fun en99(n: Int): String = if (n < 20) ones[n] else tens[n / 10] + (if (n % 10 > 0) " " + ones[n % 10] else "")
    private fun en999(n: Int): String {
        val h = n / 100; val r = n % 100
        return listOf(if (h > 0) ones[h] + " Hundred" else "", if (r > 0) en99(r) else "").filter { it.isNotEmpty() }.joinToString(" ")
    }

    /** "One Lakh Twenty Five Thousand Taka Only" (South Asian style). */
    fun wordsEn(amount: Double): String {
        var n = abs(amount).roundToLong()
        if (n == 0L) return "Zero Taka Only"
        val parts = ArrayList<String>()
        val crore = n / 10_000_000; n %= 10_000_000
        val lakh = n / 100_000; n %= 100_000
        val thousand = n / 1000; n %= 1000
        if (crore > 0) parts.add((if (crore > 999) wordsEn(crore.toDouble()).removeSuffix(" Taka Only") else en999(crore.toInt())) + " Crore")
        if (lakh > 0) parts.add(en99(lakh.toInt()) + " Lakh")
        if (thousand > 0) parts.add(en99(thousand.toInt()) + " Thousand")
        if (n > 0) parts.add(en999(n.toInt()))
        return parts.joinToString(" ") + " Taka Only"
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

    private fun bn999(n: Int): String {
        val h = n / 100; val r = n % 100
        return listOf(if (h > 0) bn[h] + "শত" else "", bn[r]).filter { it.isNotEmpty() }.joinToString(" ")
    }

    /** "এক লক্ষ পঁচিশ হাজার টাকা মাত্র" */
    fun wordsBn(amount: Double): String {
        var n = abs(amount).roundToLong()
        if (n == 0L) return "শূন্য টাকা মাত্র"
        val parts = ArrayList<String>()
        val crore = n / 10_000_000; n %= 10_000_000
        val lakh = n / 100_000; n %= 100_000
        val thousand = n / 1000; n %= 1000
        if (crore > 0) parts.add((if (crore > 999) wordsBn(crore.toDouble()).removeSuffix(" টাকা মাত্র") else bn999(crore.toInt())) + " কোটি")
        if (lakh > 0) parts.add(bn[lakh.toInt()] + " লক্ষ")
        if (thousand > 0) parts.add(bn[thousand.toInt()] + " হাজার")
        if (n > 0) parts.add(bn999(n.toInt()))
        return parts.joinToString(" ") + " টাকা মাত্র"
    }

    /** Bangladesh board grade for a percentage. */
    fun grade(pct: Double): Pair<String, Double> = when {
        pct >= 80 -> "A+" to 5.0
        pct >= 70 -> "A" to 4.0
        pct >= 60 -> "A-" to 3.5
        pct >= 50 -> "B" to 3.0
        pct >= 40 -> "C" to 2.0
        pct >= 33 -> "D" to 1.0
        else -> "F" to 0.0
    }
}
