package bd.shad.steps

import android.text.SpannableString
import android.view.Gravity
import android.widget.LinearLayout
import com.shad.syed.core.*

/** Marks to reach, in one day and in all, each with its km. */
class MarksBox(page: StepsPage) : StepBox(page) {
    override fun fill() {
        val t = data.total; view.addView(head(a, "flag", AppTheme.look!!.blue, "Marks"))
        marks("Steps in one day", data.span(Span.ALL).best?.value ?: 0.0, listOf(5_000, 10_000, 15_000, 20_000, 30_000)); view.addView(gap(a, 13))
        marks("All your steps", t, if (t < 1_000_000) listOf(100_000, 250_000, 500_000, 750_000, 1_000_000) else if (t < 5_000_000) listOf(100_000, 500_000, 1_000_000, 2_500_000, 5_000_000) else listOf(1_000_000, 5_000_000, 10_000_000, 25_000_000, 50_000_000))
    }
    private fun s(n: Int) = if (n >= 1_000_000) "${"%.1f".format(n / 1e6).removeSuffix(".0")}M" else "${n / 1000}k"
    private fun km(n: Double) = Body.kmOf(n).let { if (it >= 100) "%,.0f km".format(it) else "%.1f km".format(it) }
    private fun marks(name: String, have: Double, l: List<Int>) {
        val next = l.firstOrNull { have < it }; val left = next?.let { Math.ceil(it - have) } ?: 0.0
        val more = if (next == null) "All reached" else if (half) "${Fmt.n(left)} to ${s(next)}" else "${Fmt.n(left)} steps (${Body.km(left)}) to ${s(next)}"
        if (half) { view.addView(Ui.label(a, name, 12.5f, Ui.muted)); view.addView(fit(a, more, 12.5f, 20)) }
        else view.addView(hbox(a).apply { setPadding(0, 0, 0, Ui.dp(a, 6)); addView(Ui.label(a, name, 12.5f, Ui.muted).apply { setPadding(0, 0, Ui.dp(a, 10), 0) }); addView(grow(fit(a, more, 11.5f, 20)).apply { layoutParams.height = tall(a, 20); (this as android.widget.TextView).setTextColor(Ui.muted); gravity = Gravity.CENTER_VERTICAL or Gravity.END }) })
        if (!half && !small) view.addView(hbox(a).apply { clipChildren = false; for ((i, n) in l.withIndex()) { val got = have >= n; val w = SpannableString(s(n) + "\n" + km(n.toDouble())).apply { setSpan(android.text.style.RelativeSizeSpan(0.76f), s(n).length, length, 0) }
            addView(one(Ui.label(a, "", 14f, if (got) Ui.onFill else Ui.text, true), 14f).apply { maxLines = 2; text = w; gravity = Gravity.CENTER; setPadding(Ui.dp(a, 3), 0, Ui.dp(a, 3), 0); background = if (got) Ui.fillBg(a, 17) else Ui.holdBg(a, 17); contentDescription = "${Fmt.n(n.toDouble())} steps, ${km(n.toDouble())}, ${if (got) "reached" else "not yet"}"
                layoutParams = LinearLayout.LayoutParams(0, tall(a, 46), 1f).apply { if (i > 0) leftMargin = Ui.dp(a, 7) } }) } })
        if (next != null) view.addView(Part(a, (have / next).toFloat(), false).apply { (layoutParams as LinearLayout.LayoutParams).topMargin = Ui.dp(a, if (half || small) 3 else 9) })
    }
}
