package bd.shad.steps

import android.view.View
import com.shad.syed.core.*

/** The best day, week and month. A touch opens it in the first box. */
class BestBox(page: StepsPage) : StepBox(page) {
    override fun fill() {
        val s = data.span(Span.ALL); view.addView(head(a, "cup", AppTheme.look!!.gold, "Your best")); val d = s.best; val w = s.bestWeek; val m = s.bestMonth
        if (d == null || w == null || m == null) { view.addView(Ui.label(a, "Your best days come here.", 12.5f, Ui.muted)); return }
        val rows = listOf(Triple("Day", Fmt.wd(d.key) + ", " + Fmt.full(d.key), d.value to { page.look(Span.DAY, d.key) }), Triple("Week", Span.two(w.key, w.key.plusDays(6)), w.value to { page.look(Span.WEEK, w.key) }), Triple("Month", Fmt.month(m.key), m.value to { page.look(Span.MONTH, m.key) }))
        for ((i, r) in rows.withIndex()) { if (i > 0) view.addView(rule(a)); view.addView(best(r.first, if (small) "" else r.second, r.third.first, r.third.second)) }
    }
    private fun best(t: String, sub: String, n: Double, go: () -> Unit): View = hbox(a).apply { minimumHeight = Ui.dp(a, if (small) 40 else 50); setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 6))
        addView(grow(vbox(a).apply { addView(Ui.label(a, t, 14f, Ui.text, true)); if (sub.isNotEmpty()) addView(fit(a, sub, 12f, 19).apply { setTextColor(Ui.muted) }) }))
        addView(vbox(a).apply { gravity = android.view.Gravity.END; setPadding(Ui.dp(a, 6), 0, 0, 0); for (t in listOf(Ui.label(a, Fmt.n(n), 15.5f, Ui.text, true), Ui.label(a, Body.km(n), if (half) 12f else 13f, Ui.accent, true))) addView(t.apply { gravity = android.view.Gravity.END }) })
        setOnClickListener { go() }; Ui.pressable(this) }
}
