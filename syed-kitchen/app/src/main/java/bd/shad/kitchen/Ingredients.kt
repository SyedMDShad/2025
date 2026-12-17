package bd.shad.kitchen

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Reads ingredient lines like "1 1/2 cups rice", "500 g chicken" or "2-3 green chillies",
 * so the amounts can be scaled when the servings change. A line it cannot read stays as written.
 */
object Ingredients {
    data class Line(
        val qty: Double?,
        val qtyTo: Double?,
        val unit: String,
        val rest: String,
        val header: Boolean = false
    )

    private val unicodeFractions = mapOf(
        '½' to "1/2", '⅓' to "1/3", '⅔' to "2/3", '¼' to "1/4", '¾' to "3/4", '⅛' to "1/8", '⅕' to "1/5"
    )

    private val units = listOf(
        "kg", "kgs", "g", "gm", "gms", "gram", "grams", "mg", "ml", "l", "litre", "litres", "liter", "liters",
        "cup", "cups", "tbsp", "tbsps", "tablespoon", "tablespoons", "tsp", "tsps", "teaspoon", "teaspoons",
        "pinch", "pinches", "piece", "pieces", "pcs", "pc", "clove", "cloves", "cm", "inch", "inches",
        "handful", "handfuls", "oz", "lb", "lbs", "can", "cans", "packet", "packets", "slice", "slices",
        "bunch", "bunches", "sprig", "sprigs", "stick", "sticks", "pod", "pods", "leaf", "leaves", "drop", "drops",
        "dozen", "glass", "glasses", "bowl", "bowls", "কেজি", "গ্রাম", "লিটার", "মিলি"
    )
    private val unitSet = units.toSet()
    private val metric = setOf("কেজি", "গ্রাম", "লিটার", "মিলি", "g", "gm", "gms", "gram", "grams", "mg", "ml", "kg", "kgs", "l", "litre", "litres", "liter", "liters")

    private const val NUM = """\d+\s+\d+/\d+|\d+/\d+|\d+(?:\.\d+)?"""
    private val lead = Regex("""^($NUM)(?:\s*(?:-|–|to)\s*($NUM))?\s*""")

    fun normalize(raw: String): String {
        var s = buildString { raw.trim().forEach { c -> append(if (c in '০'..'৯') '0' + (c - '০') else c) } }
        unicodeFractions.forEach { (c, r) ->
            // "1½" -> "1 1/2", "½" -> "1/2"
            s = s.replace(Regex("""(\d)$c"""), "$1 $r").replace(c.toString(), r)
        }
        return s
    }

    fun num(t: String): Double? {
        val s = t.trim()
        return when {
            s.contains(' ') -> {
                val (w, f) = s.split(Regex("""\s+"""), limit = 2)
                val whole = w.toDoubleOrNull() ?: return null
                val frac = num(f) ?: return null
                whole + frac
            }
            s.contains('/') -> {
                val (a, b) = s.split('/', limit = 2)
                val x = a.toDoubleOrNull() ?: return null
                val y = b.toDoubleOrNull() ?: return null
                if (y == 0.0) null else x / y
            }
            else -> s.toDoubleOrNull()
        }
    }

    fun isHeader(raw: String): Boolean {
        val s = raw.trim()
        return s.startsWith("#") || (s.endsWith(":") && s.length < 50)
    }

    fun parse(raw: String): Line {
        if (isHeader(raw)) return Line(null, null, "", raw.trim().trimStart('#').trim().trimEnd(':').trim(), header = true)
        val s = normalize(raw)
        val m = lead.find(s) ?: return Line(null, null, "", s)
        val q = num(m.groupValues[1]) ?: return Line(null, null, "", s)
        val q2 = m.groupValues[2].takeIf { it.isNotBlank() }?.let { num(it) }
        var rest = s.substring(m.range.last + 1).trim()
        var unit = ""
        val w = Regex("""^([A-Za-z\u0980-\u09FF]+)\.?(?=\s|$)""").find(rest)
        if (w != null && w.groupValues[1].lowercase() in unitSet) {
            unit = w.groupValues[1]
            rest = rest.substring(w.range.last + 1).trim()
        }
        return Line(q, q2, unit, rest)
    }

    /** The line with its amount multiplied by factor. */
    fun scale(raw: String, factor: Double): String {
        if (abs(factor - 1.0) < 1e-9) return raw.trim()
        val l = parse(raw)
        if (l.header || l.qty == null) return raw.trim()
        val u = l.unit.lowercase()
        val a = fmt(l.qty * factor, u)
        val b = l.qtyTo?.let { fmt(it * factor, u) }
        val amount = if (b != null && b != a) "$a-$b" else a
        if (l.unit.isEmpty() && (l.rest.startsWith("টি") || l.rest.startsWith("টা"))) return amount + l.rest
        return listOf(amount, l.unit, l.rest).filter { it.isNotBlank() }.joinToString(" ")
    }

    /** A friendly number: kitchen fractions for spoons and cups, round numbers for grams. */
    fun fmt(x: Double, unit: String = ""): String {
        if (x <= 0.0) return "0"
        val u = unit.lowercase()
        if (u in metric) {
            return when {
                x >= 100 -> ((x / 5).roundToInt() * 5).toString()
                x >= 10 -> x.roundToInt().toString()
                else -> trim1(x)
            }
        }
        if (x >= 10) return x.roundToInt().toString()
        val whole = floor(x).toInt()
        val frac = x - whole
        val options = listOf(0.0 to "", 0.25 to "¼", 1.0 / 3 to "⅓", 0.5 to "½", 2.0 / 3 to "⅔", 0.75 to "¾", 1.0 to "")
        val best = options.minBy { abs(it.first - frac) }
        val w = if (best.first == 1.0) whole + 1 else whole
        // Very small amounts (a pinch scaled down) keep one decimal instead of turning into 0.
        if (w == 0 && best.first == 0.0) return trim1(x).ifBlank { "0" }
        return when {
            best.second.isEmpty() -> w.toString()
            w == 0 -> best.second
            else -> "$w${best.second}"
        }
    }

    private fun trim1(x: Double): String {
        val r = (x * 10).roundToInt() / 10.0
        return if (r == floor(r)) r.toInt().toString() else r.toString()
    }

    /** Minutes mentioned in a step ("cook for 10-12 minutes" gives 12, "1 hour" gives 60). */
    fun minutesIn(stepRaw: String): Int? {
        val step = normalize(stepRaw).replace("ঘণ্টা", " hours ").replace("মিনিট", " minutes ")
        val m = Regex("""(\d+(?:\.\d+)?)(?:\s*(?:-|–|to)\s*(\d+(?:\.\d+)?))?\s*(minutes|minute|mins|min|hours|hour|hrs|hr)\b""", RegexOption.IGNORE_CASE)
            .find(step) ?: return null
        val n = (m.groupValues[2].ifBlank { m.groupValues[1] }).toDoubleOrNull() ?: return null
        val unit = m.groupValues[3].lowercase()
        val mins = if (unit.startsWith("h")) n * 60 else n
        return mins.roundToInt().takeIf { it in 1..600 }
    }
}
