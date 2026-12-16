package bd.shad.tax

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/** Numbers in the Bangladesh style: 12,34,567 (lakh and crore grouping). */
object Fmt {
    fun group(n: Long): String {
        val neg = n < 0
        val s = abs(n).toString()
        if (s.length <= 3) return (if (neg) "-" else "") + s
        val last3 = s.takeLast(3)
        var rest = s.dropLast(3)
        val parts = ArrayList<String>()
        while (rest.length > 2) { parts.add(0, rest.takeLast(2)); rest = rest.dropLast(2) }
        if (rest.isNotEmpty()) parts.add(0, rest)
        return (if (neg) "-" else "") + parts.joinToString(",") + "," + last3
    }

    fun tk(n: Long): String = "Tk " + group(n)
    fun tk(d: Double): String = tk(d.roundToLong())

    /** 0.1 -> "10%", 0.025 -> "2.5%" */
    fun pct(rate: Double): String {
        val p = rate * 100
        val r = (p * 100).roundToLong() / 100.0
        return (if (r == r.toLong().toDouble()) r.toLong().toString() else r.toString()) + "%"
    }

    /** Short form for big amounts: 4,00,00,000 -> "4 crore", 7,50,000 -> "7.5 lakh". */
    fun words(n: Long): String = when {
        n >= 10_000_000 -> trim(n / 10_000_000.0) + " crore"
        n >= 100_000 -> trim(n / 100_000.0) + " lakh"
        else -> group(n)
    }

    private fun trim(d: Double): String {
        val r = (d * 100).roundToLong() / 100.0
        return if (r == r.toLong().toDouble()) r.toLong().toString() else r.toString()
    }

    fun date(ms: Long): String = SimpleDateFormat("d MMM yyyy, h:mm a", Locale.ENGLISH).format(Date(ms))
    fun day(ms: Long): String = SimpleDateFormat("d MMM yyyy", Locale.ENGLISH).format(Date(ms))

    /** Keeps only digits, so pasted "12,00,000" or "Tk 5000" still works. */
    fun parse(s: String): Long = s.filter { it.isDigit() }.take(13).toLongOrNull() ?: 0L

    /** Percent text like "10" or "2.5" to a rate (0.1, 0.025). */
    fun parseRate(s: String): Double? = s.replace(",", ".").trim().removeSuffix("%").trim().toDoubleOrNull()?.div(100.0)
}
