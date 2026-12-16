package bd.shad.gold

import kotlin.math.abs
import kotlin.math.roundToLong

/** Number formatting the Bangladesh way: 2,21,441 (lakh groups). */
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

    fun tk(v: Double?): String = if (v == null || v.isNaN()) "—" else "Tk " + group(v.roundToLong())

    fun signedTk(v: Double): String = (if (v > 0) "+" else if (v < 0) "−" else "") + "Tk " + group(abs(v).roundToLong())

    fun num(v: Double, decimals: Int = 2): String {
        if (v.isNaN()) return "—"
        val s = String.format(java.util.Locale.US, "%.${decimals}f", v)
        return if (s.contains('.')) s.trimEnd('0').trimEnd('.') else s
    }

    fun usd(v: Double): String = "$" + String.format(java.util.Locale.US, "%,.2f", v)

    fun pct(v: Double): String = (if (v > 0) "+" else "") + String.format(java.util.Locale.US, "%.2f", v) + "%"

    /** Reads what a person typed: allows commas, spaces and Bangla digits. */
    fun parse(s: String): Double? {
        val t = Bangla.digits(s).replace(",", "").replace(" ", "").trim()
        if (t.isEmpty() || t == ".") return null
        return t.toDoubleOrNull()
    }
}

object Bangla {
    private const val BN = "০১২৩৪৫৬৭৮৯"
    fun digits(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) { val i = BN.indexOf(c); sb.append(if (i >= 0) ('0' + i) else c) }
        return sb.toString()
    }
}
