package bd.shad.steps

import android.graphics.*
import android.graphics.pdf.PdfDocument
import com.shad.syed.core.*
import java.io.OutputStream

/** One page with everything about a day, week, month, year or all time. The same drawing makes the picture and the PDF. */
class Report(private val s: Span) {
    companion object { const val W = 1240; private const val M = 70f }
    private val data = s.data; private val l = Style.of(Style.style, false)
    private class Entry(val name: String, val n: Double)
    /** the list at the end: hours of a day, days of a week or month, months of a year or of all time */
    private val list: List<Entry> = when (s.kind) { Span.DAY -> (0..23).filter { s.hours[it] >= 1 }.map { Entry(Draw.hour(it), s.hours[it]) }
        Span.WEEK -> s.days.map { Entry(Fmt.wd(it.key) + " ${it.key.dayOfMonth}", it.value) }; Span.MONTH -> s.days.map { Entry("${it.key.dayOfMonth}", it.value) }
        else -> data.months.subMap(s.from.withDayOfMonth(1), true, s.end, true).entries.toList().takeLast(60).map { Entry(if (s.kind == Span.YEAR) Fmt.mon(it.key) else Fmt.mon(it.key) + " ${it.key.year % 100}", it.value) } }
    private val rows = (list.size + 3) / 4; private val hoursToo = s.kind != Span.DAY && s.kept > 0
    private val top2 = if (hoursToo) 1048f else 780f; private val top3 = top2 + 280f
    val height = (top3 + (if (list.isEmpty()) 0f else 84f + rows * 33f + 25f) + 60f).toInt()

    fun draw(c: Canvas) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG); val ink = 0xFF1C1F2B.toInt(); val soft = 0xFF585F70.toInt(); val w = W - 2 * M; val on = l.onFill; val hit = l.c1; val plain = Look.over(Look.alpha(l.c1, 0x78), 0xFFF3EDE8.toInt())
        fun t(x: String, at: Float, y: Float, size: Float, col: Int = ink, b: Boolean = false, al: Paint.Align = Paint.Align.LEFT, max: Float = 9999f) { p.shader = null; p.style = Paint.Style.FILL; p.color = col; p.typeface = if (b) Draw.bold else Draw.medium; p.textAlign = al; p.textSize = size; val m = p.measureText(x); if (m > max) p.textSize = size * max / m; c.drawText(x, at, y, p) }
        fun box(x: Float, y: Float, r: Float, b: Float, col: Int = 0xFFFFFFFF.toInt(), q: Float = 26f) { p.shader = null; p.color = col; p.style = Paint.Style.FILL; c.drawRoundRect(x, y, r, b, q, q, p) }
        fun bars(b: List<Bit>, title: String, y: Float, high: Float) { val bot = y + 82f + high; box(M, y, W - M, bot + 62f); t(title, M + 28f, y + 52f, 29f, ink, true); val best = b.maxByOrNull { it.v }; val mx = maxOf(1.0, best?.v ?: 0.0); val cw = (w - 56f) / b.size; val bw = minOf(cw * 0.66f, 64f); val every = if (b.size > 40) 12 else if (b.size > 16) 1 else 1
            if (best != null && best.v > 0) t("Most ${if (b.size == 24) "from ${best.full}" else if (b.size == 31 || b.size in 28..30 || b.size == 7) "on ${best.full}" else "in ${best.full}"}, ${Fmt.n(best.v)}", W - M - 28f, y + 52f, 24f, soft, al = Paint.Align.RIGHT, max = 640f)
            b.forEachIndexed { i, x -> val m = M + 28f + cw * (i + 0.5f); if (x.v > 0) box(m - bw / 2, bot - maxOf(8f, (high * x.v / mx).toFloat()), m + bw / 2, bot, if (x === best) hit else plain, minOf(9f, bw / 2)) else box(m - bw / 2, bot - 4f, m + bw / 2, bot, 0xFFE7E7EA.toInt(), 2f)
                if (x.label.isNotEmpty() && i % every == 0) t(x.label, m, bot + 38f, 22f, soft, al = Paint.Align.CENTER) } }
        fun table(x: Float, title: String, l: List<Pair<String, String>>) { val h = (w - 18f) / 2; box(x, top2, x + h, top2 + 255f); t(title, x + 28f, top2 + 52f, 29f, ink, true); l.take(4).forEachIndexed { i, (k, v) -> val y = top2 + 98f + i * 41f; t(k, x + 28f, y, 24f, soft, max = h * 0.42f); t(v, x + h - 28f, y, 24f, ink, true, Paint.Align.RIGHT, h * 0.48f) } }
        c.drawColor(0xFFFAF5F1.toInt()); p.shader = LinearGradient(0f, 0f, W.toFloat(), 240f, l.c1, l.c2, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, W.toFloat(), 240f, p)
        t("BD Map & Steps", M, 72f, 28f, on); t(if (s.kind == Span.WEEK) Span.two(s.from, s.to) else if (s.kind == Span.DAY) Fmt.full(s.from) else s.title, M, 145f, 56f, on, true, max = 610f)
        t(when (s.kind) { Span.DAY -> s.from.format(java.time.format.DateTimeFormatter.ofPattern("EEEE", java.util.Locale.ENGLISH)) + if (s.now) ", until ${Fmt.time(System.currentTimeMillis())}" else ""; Span.ALL -> Span.two(s.from, s.end); else -> if (s.now) Span.two(s.from, s.end) else if (s.kind == Span.WEEK) "Full week" else if (s.kind == Span.MONTH) "Full month" else "Full year" }, M, 200f, 26f, on)
        t("${Fmt.n(s.total)} steps", W - M, 110f, 56f, on, true, Paint.Align.RIGHT, 480f); t(Body.km(s.total), W - M, 166f, 41f, on, true, Paint.Align.RIGHT); t(s.compared(), W - M, 210f, 24f, on, al = Paint.Align.RIGHT, max = 520f)
        // four numbers
        val fours = listOf(Triple("Energy", Body.kcal(s.total), l.red), Triple("Active" + if (s.activeKnown || s.kept == 0) "" else ", ${s.kept} days", if (s.kept == 0) "Not kept" else Fmt.mins(s.active), l.gold)) +
            if (s.kind == Span.DAY) listOf(Triple("Most in one hour", if (s.kept == 0) "Not kept" else Fmt.n(s.mostInHour), l.blue), Triple("Step length", Body.feet(Body.step()), l.green))
            else listOf(Triple("Average a day", Fmt.n(s.average), l.blue), Triple("Days walked", "${Fmt.n(s.days.size.toDouble())} of ${Fmt.n(java.time.temporal.ChronoUnit.DAYS.between(s.from, s.end) + 1.0)}", l.green))
        val q = (w - 54f) / 4; fours.forEachIndexed { i, x -> val f = M + i * (q + 18f); box(f, 272f, f + q, 397f); p.color = x.third; c.drawCircle(f + 36f, 312f, 8.5f, p); t(x.first, f + 55f, 320f, 23f, soft, max = q - 75f); t(x.second, f + 27f, 372f, 34f, ink, true, max = q - 48f) }
        // charts
        bars(s.bits, when (s.kind) { Span.DAY -> "Hours of the day"; Span.WEEK, Span.MONTH -> "Each day"; else -> if (s.bits.any { it.full.length == 4 }) "Each year" else "Each month" }, 420f, 190f)
        if (hoursToo) bars(s.hours.mapIndexed { i, v -> Bit(if (i % 3 == 0) "${(i + 11) % 12 + 1}${if (i < 12) "a" else "p"}" else "", "${Draw.hour(i)} to ${Draw.hour((i + 1) % 24)}", v, s.from, s.from, false) }, "Hours of the day" + if (s.kept < s.days.size) ", ${s.kept} days" else "", 778f, 102f)
        table(M, "Best", best()); table(M + (w - 18f) / 2 + 18f, "Compared", compared())
        if (list.isNotEmpty()) { box(M, top3, W - M, top3 + 84f + rows * 33f + 25f); t(when (s.kind) { Span.DAY -> "All hours"; Span.WEEK, Span.MONTH -> "All days"; else -> "All months" }, M + 28f, top3 + 52f, 29f, ink, true); val cw = (w - 56f + 24f) / 4
            list.forEachIndexed { i, e -> val x = M + 28f + (i / rows) * cw; val y = top3 + 94f + (i % rows) * 33f; t(e.name, x, y, 21f, soft, max = 62f); t(Fmt.n(e.n), x + 154f, y, 21f, ink, true, Paint.Align.RIGHT, 78f); t(Body.km(e.n), x + cw - 24f, y, 21f, soft, al = Paint.Align.RIGHT, max = 88f) } }
    }
    private fun day(d: java.time.LocalDate) = Fmt.wd(d) + " " + if (s.kind == Span.WEEK || s.kind == Span.MONTH) "${d.dayOfMonth}" else if (s.kind == Span.YEAR) Fmt.short(d) else Fmt.full(d)
    private fun best(): List<Pair<String, String>> { val b = s.best ?: return listOf("No steps here" to ""); val hour = if (s.kept == 0) "Not kept" else "${Fmt.n(s.mostInHour)} steps"
        if (s.kind == Span.DAY) { val h = s.hours.indices.maxByOrNull { s.hours[it] } ?: 0; val on = s.hours.indices.filter { s.hours[it] >= 1 }; val rank = data.some.values.count { it > s.total } + 1
            return listOf("Best hour" to (if (s.kept == 0) "Not kept" else "${Draw.hour(h)}, ${Fmt.n(s.hours[h])}"), "First hour" to (if (on.isEmpty()) "Not kept" else Draw.hour(on.first())), "Last hour" to (if (on.isEmpty()) "Not kept" else Draw.hour(on.last())), "Place of all days" to "${Fmt.n(rank.toDouble())} of ${Fmt.n(data.some.size.toDouble())}") }
        val l = arrayListOf("Best day" to "${day(b.key)}, ${Fmt.n(b.value)}"); if (s.kind != Span.WEEK) s.bestWeek?.let { l += "Best week" to "${Fmt.short(it.key)} to ${Fmt.short(it.key.plusDays(6))}, ${Fmt.n(it.value)}" }
        if (s.kind == Span.YEAR || s.kind == Span.ALL) s.bestMonth?.let { l += "Best month" to "${Fmt.mon(it.key)} ${it.key.year}, ${Fmt.n(it.value)}" }
        l += "Most in one hour" to hour; if (l.size < 4) l += "Longest day" to Body.km(b.value); if (l.size < 4) l += "Quietest day" to s.days.filterKeys { it != data.today }.minByOrNull { it.value }.let { if (it == null) "None" else "${day(it.key)}, ${Fmt.n(it.value)}" }; return l }
    private fun compared(): List<Pair<String, String>> {
        fun n(v: Double): String = if (v < 1) "None" else Fmt.n(v)
        fun part(v: Double): String { if (v < 1) return "None"; val x = s.total / v * 100; return (if (x < 9.5) "%.1f%%" else "%.0f%%").format(x) }
        val d = s.from; val all = data.total
        fun avg(m: Map<*, Double>): Double = if (m.isEmpty()) 0.0 else m.values.sum() / m.size
        val y = data.months.filterKeys { it.year == d.year }
        return when (s.kind) { Span.DAY -> data.span(Span.MONTH, d).let { m -> listOf("The day before" to n(data.v(d.minusDays(1))), "A week before" to n(data.v(d.minusDays(7))), "Average day of ${Fmt.mon(d)}" to n(m.average), "Part of the month" to part(m.total)) }
            Span.WEEK -> listOf("The week before" to n(data.sum(d.minusDays(7), d.minusDays(1))), "Average week" to n(avg(data.weeks)), "Best week of all" to n(data.weeks.values.maxOrNull() ?: 0.0), "Part of all steps" to part(all))
            Span.MONTH -> listOf(Fmt.month(d.minusMonths(1)) to n(data.months[d.minusMonths(1)] ?: 0.0), "Average month in ${d.year}" to n(avg(y)), "Best month of ${d.year}" to (y.maxByOrNull { it.value }?.let { "${Fmt.mon(it.key)}, ${Fmt.n(it.value)}" } ?: "None"), "Part of the year" to part(y.values.sum()))
            Span.YEAR -> listOf("${d.year - 1}" to n(data.years[d.year - 1] ?: 0.0), "Average month" to n(avg(y)), "Best year" to (data.years.maxByOrNull { it.value }?.let { "${it.key}, ${Fmt.n(it.value)}" } ?: "None"), "Part of all steps" to part(all))
            else -> listOf("Average week" to n(avg(data.weeks)), "Average month" to n(avg(data.months)), "Average year" to n(avg(data.years)), "Best year" to (data.years.maxByOrNull { it.value }?.let { "${it.key}, ${Fmt.n(it.value)}" } ?: "None")) } }

    fun picture(scale: Float = 1f): Bitmap = Bitmap.createBitmap((W * scale).toInt(), (height * scale).toInt(), Bitmap.Config.ARGB_8888).also { val c = Canvas(it); c.scale(scale, scale); draw(c) }
    /** 595 points wide like A4, and as high as the page needs */
    fun pdf(o: OutputStream) { val d = PdfDocument(); try { val k = 595f / W; val g = d.startPage(PdfDocument.PageInfo.Builder(595, Math.ceil((height * k).toDouble()).toInt(), 1).create()); g.canvas.scale(k, k); draw(g.canvas); d.finishPage(g); d.writeTo(o) } finally { d.close() } }
}
