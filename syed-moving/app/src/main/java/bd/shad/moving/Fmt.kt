package bd.shad.moving

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/** Money is kept in poisha (1 Taka = 100 poisha) as Long, so sums never drift. */
object Fmt {
    /** "1,23,456" in the Bangladeshi lakh style, with ".50" only when there are poisha. */
    fun amount(poisha: Long): String {
        val neg = poisha < 0
        val p = abs(poisha)
        val taka = p / 100
        val rest = p % 100
        val s = group(taka.toString()) + if (rest != 0L) "." + rest.toString().padStart(2, '0') else ""
        return if (neg) "-$s" else s
    }

    fun tk(poisha: Long): String = "Tk " + amount(poisha)

    fun group(digits: String): String {
        if (digits.length <= 3) return digits
        val last3 = digits.takeLast(3)
        var head = digits.dropLast(3)
        val parts = ArrayList<String>()
        while (head.length > 2) { parts.add(0, head.takeLast(2)); head = head.dropLast(2) }
        if (head.isNotEmpty()) parts.add(0, head)
        return parts.joinToString(",") + "," + last3
    }

    /** Reads what the person typed: "5,000", "5000.5", "৫০০০" (Bangla digits) all work. Null if not a number. */
    fun parse(text: String): Long? {
        val bn = "০১২৩৪৫৬৭৮৯"
        val t = text.trim().map { c -> val i = bn.indexOf(c); if (i >= 0) ('0' + i) else c }
            .joinToString("").replace(",", "").replace(" ", "").removePrefix("Tk").removePrefix("৳")
        if (t.isEmpty()) return null
        val d = t.toDoubleOrNull() ?: return null
        if (d.isNaN() || d.isInfinite() || d < 0 || d > 1e12) return null
        return (d * 100).roundToLong()
    }

    /** For an edit box: 500000 poisha -> "5000". */
    fun plain(poisha: Long): String = if (poisha % 100 == 0L) (poisha / 100).toString() else "%.2f".format(Locale.US, poisha / 100.0)

    private val dayFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
    private val weekdayFmt = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH)
    private val shortFmt = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
    private val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

    fun date(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).format(dayFmt)
    fun longDate(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).format(weekdayFmt)
    fun shortDate(epochDay: Long, today: Long): String {
        val d = LocalDate.ofEpochDay(epochDay)
        return if (d.year == LocalDate.ofEpochDay(today).year) d.format(shortFmt) else d.format(dayFmt)
    }
    fun iso(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).toString()

    fun dateTime(millis: Long): String {
        val z = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
        return z.toLocalDate().format(dayFmt) + ", " + z.toLocalTime().format(timeFmt)
    }

    fun hour(h: Int): String = when { h == 0 -> "12 AM"; h < 12 -> "$h AM"; h == 12 -> "12 PM"; else -> "${h - 12} PM" }

    /** "Today", "Tomorrow", "In 3 days", "2 days late". */
    fun dueText(due: Long, today: Long): String {
        val d = due - today
        return when {
            d == 0L -> "Today"
            d == 1L -> "Tomorrow"
            d > 1 -> "In $d days"
            d == -1L -> "1 day late"
            else -> "${-d} days late"
        }
    }

    /** For the countdown on the home screen. */
    fun countdown(daysLeft: Long): String = when {
        daysLeft > 1 -> "$daysLeft days to go"
        daysLeft == 1L -> "Tomorrow"
        daysLeft == 0L -> "Moving day is today"
        daysLeft == -1L -> "Moved yesterday"
        else -> "Moved ${-daysLeft} days ago"
    }
}
