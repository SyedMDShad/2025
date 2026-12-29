package bd.shad.steps

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import com.shad.syed.core.*
import java.time.LocalDate

/** Bars of days, weeks, months or years. A touch on one shows it in one line below them. The bars are short on purpose, in every size. */
class ChartBox(page: StepsPage) : StepBox(page) {
    private val names = listOf("Days", "Weeks", "Months", "Years", "All"); private var period = 0; private var offset = 0; private var chosen: LocalDate? = null
    private fun go(p: Int, o: Int) { period = p; offset = o; chosen = null; again() }
    override fun fill() {
        val day = data.today; val l = ArrayList<Bit>(); val title: String
        when (period) {
            0 -> { val f = day.withDayOfMonth(1).plusMonths(offset.toLong()); title = Fmt.month(f); l += data.span(Span.MONTH, f).bits }
            1 -> { val e = Week.start(day).plusWeeks(offset * 12L); var w = e.minusWeeks(11); title = "${Fmt.short(w)} to ${Fmt.full(e.plusDays(6))}"; while (!w.isAfter(e)) { l += Bit(Fmt.short(w), Span.two(w, w.plusDays(6)), data.sum(w, w.plusDays(6)), w, w.plusDays(6), w == Week.start(day)); w = w.plusWeeks(1) } }
            2 -> { title = "${day.year + offset}"; l += data.span(Span.YEAR, LocalDate.of(day.year + offset, 1, 1)).bits }
            3 -> { title = "Every year"; for (y in data.first.year..day.year) l += data.yearBit(y) }
            else -> { title = "All time"; var f = maxOf(data.first.withDayOfMonth(1), day.withDayOfMonth(1).minusMonths(119)); while (!f.isAfter(day)) { l += data.monthBit(f, true); f = f.plusMonths(1) } }
        }
        val most = l.maxOfOrNull { it.v } ?: 0.0; val total = l.sumOf { it.v }; val nav = period < 3; val older = nav && l[0].from.isAfter(data.first)
        if (!half) view.addView(Pick4(a, names, period) { go(it, 0) }.apply { layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(a, 42)).apply { bottomMargin = Ui.dp(a, 10) } })
        val short = when (period) { 0 -> Fmt.mon(l[0].from) + " ${l[0].from.year}"; 1 -> "12 weeks"; else -> title }
        view.addView(turner(a, if (half) short else title, half, older, nav && offset < 0, { go(period, offset - 1) }, { go(period, offset + 1) }, big = !half, pick = if (half) { v -> menu(a, v, names, period) { p -> go(p, 0) } } else null))
        view.addView(fit(a, "${Fmt.n(total)} steps, ${Body.km(total)}", 12.5f, 20).apply { setTextColor(Ui.muted); gravity = Gravity.CENTER })
        val n = data.some.subMap(l[0].from, true, minOf(l.last().to, day).let { if (it.isBefore(l[0].from)) l[0].from else it }, true).size
        val plain = if (n == 0) "No steps here" else "Average ${Fmt.n(total / n)} a day"
        val low = fit(a, plain, 12.5f, 22).apply { setTextColor(Ui.muted); gravity = Gravity.CENTER }
        fun say(b: Bit) { low.text = if (half) "${b.label.ifEmpty { b.full }}: ${Fmt.n(b.v)}" else "${b.full}: ${Fmt.n(b.v)} steps, ${Body.km(b.v)}"; low.setTextColor(Ui.text); low.typeface = Draw.bold }
        val sel = if (chosen == null) -1 else l.indexOfFirst { it.from == chosen }
        view.addView(Bars(a, if (small || half) 84 else 104).apply { few = l.size <= 12 || period == 0; thin = half; (layoutParams as LinearLayout.LayoutParams).topMargin = Ui.dp(a, 6)
            set(l.mapIndexed { i, b -> Bars.B(b.v, if (period == 0) (if (i % (if (half) 8 else 4) == 0) "${i + 1}" else "") else if (period == 1) (if (i % (if (half) 5 else 3) == 0) b.label else "") else if (half && period == 2) b.label.take(1) else b.label, b.v >= most && b.v > 0, b.now, b.later) }, sel); onPick = { i -> chosen = l[i].from; say(l[i]) } })
        if (sel >= 0) say(l[sel]); if (!small || sel >= 0) view.addView(low) else { low.visibility = View.GONE; view.addView(low); low.addTextChangedListener(object : android.text.TextWatcher { override fun beforeTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}; override fun onTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) { low.visibility = View.VISIBLE }; override fun afterTextChanged(s: android.text.Editable?) {} }) }
    }
}
