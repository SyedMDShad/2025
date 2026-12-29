package bd.shad.steps

import android.widget.LinearLayout
import com.shad.syed.core.*

/** This week and This year: steps, km and small bars. A touch opens it in the first box. */
class TotalBox(page: StepsPage, private val kind: Int) : StepBox(page) {
    override fun fill() {
        val s = data.span(kind); val most = s.bits.maxOf { it.v }
        view.addView(Ui.label(a, if (kind == Span.WEEK) "This week" else "This year", 13.5f, Ui.muted, true)); amounts(this, s.total)
        if (!small) view.addView(Bars(a, 54).apply { few = true; thin = true; (layoutParams as LinearLayout.LayoutParams).topMargin = Ui.dp(a, 6); set(s.bits.map { Bars.B(it.v, if (half) it.label.take(1) else it.label, it.v >= most && it.v > 0, it.now, it.later) }) })
        view.setOnClickListener { page.look(kind, data.today) }; Ui.pressable(view)
    }
}

/** All time. */
class AllBox(page: StepsPage) : StepBox(page) {
    override fun fill() {
        val s = data.span(Span.ALL); val since = if (data.some.isEmpty()) "Your first steps come here" else "Since ${Fmt.full(data.first)}"
        view.addView(hbox(a).apply { addView(grow(Ui.label(a, "All time", 13.5f, Ui.muted, true))); if (!half) addView(Ui.label(a, since, 12f, Ui.muted)) }); amounts(this, s.total)
        fun fact(k: String, v: String) = hbox(a).apply { addView(Ui.label(a, k, 12.5f, Ui.muted).apply { setPadding(0, 0, Ui.dp(a, 7), 0) }); addView(Ui.label(a, v, 12.5f, Ui.text, true)) }
        val f = listOf(fact("Days walked", Fmt.n(s.days.size.toDouble())), fact("Average a day", Fmt.n(s.average)))
        if (!small) { if (half) for (x in f) view.addView(x.apply { setPadding(0, Ui.dp(a, 5), 0, 0); (getChildAt(0) as android.widget.TextView).let { grow(it) } }) else view.addView(hbox(a).apply { setPadding(0, Ui.dp(a, 5), 0, 0); addView(f[0]); addView(grow(android.view.View(a)).apply { layoutParams.height = 1 }); addView(f[1]) }) }
        view.setOnClickListener { page.look(Span.ALL, data.today) }; Ui.pressable(view)
    }
}

/** steps and km: under each other in a half box, side by side in a full one */
fun amounts(b: StepBox, n: Double) { val a = b.a; val num = count(fit(a, "", if (b.half) 23f else 27f, if (b.half) 32 else 36), n, !b.half); val km = Ui.label(a, Body.km(n), if (b.half) 16.5f else 19f, Ui.accent, true).apply { maxLines = 1 }
    if (b.half) { b.view.addView(num); b.view.addView(km) } else b.view.addView(hbox(a).apply { addView(grow(num).apply { layoutParams.height = tall(a, 36) }); addView(km) }) }
