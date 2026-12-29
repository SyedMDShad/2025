package bd.shad.steps

import android.view.Gravity
import android.view.View
import com.shad.syed.core.*

/** A list that opens and closes: name, steps, km. */
abstract class ListBox(page: StepsPage, private var open: Boolean, private val few: Int) : StepBox(page) {
    private var many = few
    protected class Row(val name: String, val short: String, val n: Double, val go: () -> Unit)
    protected fun list(icon: String, col: Int, title: String, unit: String, rows: List<Row>) {
        view.addView(opener(a, icon, col, title, if (half) "" else "${Fmt.n(rows.size.toDouble())} $unit" + if (rows.size == 1) "" else "s", if (open) "up" else "down") { open = !open; many = few; again() }); if (!open) return; view.addView(gap(a, 6))
        for ((i, r) in rows.take(many).withIndex()) { if (i > 0) view.addView(rule(a)); view.addView(line(r)) }
        if (rows.size > few) view.addView(Ui.label(a, if (rows.size > many) "Show more" else "Show fewer", 13.5f, Ui.accent, true).apply { gravity = Gravity.CENTER; minHeight = Ui.dp(a, 44); layoutParams = android.widget.LinearLayout.LayoutParams(-1, -2); setOnClickListener { many = if (rows.size > many) many + 31 else few; again() } })
    }
    private fun line(r: Row): View = hbox(a).apply { minimumHeight = Ui.dp(a, if (small) 34 else 41)
        if (half) { addView(grow(Ui.label(a, r.short, 13f))); addView(vbox(a).apply { gravity = Gravity.END; setPadding(0, Ui.dp(a, 5), 0, Ui.dp(a, 5)); for (t in listOf(Ui.label(a, Fmt.n(r.n), 13f, Ui.text, true), Ui.label(a, Body.km(r.n), 12f, Ui.accent, true))) addView(t.apply { gravity = Gravity.END }) }) }
        else { addView(grow(Ui.label(a, r.name, 14f)).apply { (this as android.widget.TextView).maxLines = 1 }); addView(Ui.label(a, Fmt.n(r.n), 14f, Ui.text, true)); addView(Ui.label(a, Body.km(r.n), 14f, Ui.accent, true).apply { gravity = Gravity.END; minWidth = Ui.dp(a, 84); maxLines = 1 }) }
        setOnClickListener { r.go() }; Ui.pressable(this) }
}

/** Every day, the newest first. Closed until it is wanted. */
class DaysBox(page: StepsPage) : ListBox(page, false, 31) {
    override fun fill() = list("cal", AppTheme.look!!.gold, "By day", "day", data.some.descendingMap().map { (d, n) -> Row(Fmt.day(d), Fmt.short(d) + if (d.year == data.today.year) "" else " ${d.year % 100}", n) { page.look(Span.DAY, d) } })
}

/** Every month, the newest first. Open from the start. */
class MonthsBox(page: StepsPage) : ListBox(page, true, 6) {
    override fun fill() = list("bars", AppTheme.look!!.green, "By month", "month", data.months.descendingMap().map { (d, n) -> Row(Fmt.month(d), Fmt.mon(d) + " ${d.year % 100}", n) { page.look(Span.MONTH, d) } })
}
