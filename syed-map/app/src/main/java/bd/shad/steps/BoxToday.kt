package bd.shad.steps

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.shad.syed.core.*
import java.time.LocalDate

/** The first box: today, and with its arrows and the word between them any other day, week, month or year. */
class TodayBox(page: StepsPage) : StepBox(page) {
    private var kind = Span.DAY; private var at: LocalDate = LocalDate.now()
    private var big: TextView? = null; private var far: TextView? = null; private var energy: TextView? = null
    val isToday get() = kind == Span.DAY && at == LocalDate.now()
    fun reset() { kind = Span.DAY; at = LocalDate.now() }
    fun go(k: Int, d: LocalDate) { kind = k; at = d; again() }
    /** only the numbers that a new step changes */
    fun live(n: Double) { if (!isToday) return; big?.let { count(it, n, !half) }; far?.text = Body.km(n); energy?.text = Body.kcal(n) }
    override fun fill() {
        val s = data.span(kind, at); val l = AppTheme.look!!; at = s.from; val before = s.step(-1); val next = s.step(1)
        view.addView(turner(a, if (half) s.short else s.title, half, before != null, next != null, { go(kind, before!!.from) }, { go(kind, next!!.from) }) { menu(a, it, Span.NAMES, kind) { k -> go(k, if (k == Span.DAY) LocalDate.now() else if (kind == Span.ALL) LocalDate.now() else s.end) } })
        val km = Ui.label(a, Body.km(s.total), if (half) 18f else 22f, Ui.accent, true).apply { maxLines = 1; letterSpacing = -0.01f }; far = km
        val n = count(fit(a, "", if (half) 25f else 30f, if (half) 34 else 40), s.total, !half); big = n
        if (half) { view.addView(n); view.addView(km) } else view.addView(hbox(a).apply { setPadding(0, Ui.dp(a, 5), 0, 0); addView(grow(n).apply { layoutParams.height = tall(a, 40) }); addView(km) })
        val side = fit(a, "", 12f, 20).apply { setTextColor(Ui.muted); gravity = Gravity.CENTER_VERTICAL or Gravity.END }
        fun fact(icon: String, col: Int, t: String) = hbox(a).apply { addView(IcoView(a, icon, col, 14, 6f, 1.5f)); addView(Ui.label(a, t, 12.5f, Ui.text, true).apply { maxLines = 1; setPadding(Ui.dp(a, 5), 0, Ui.dp(a, 11), 0); if (icon == "flame") energy = this }) }
        val words = if (kind != Span.DAY) "Average ${Fmt.n(s.average)} a day" else if (s.kept > 0) s.hours.indices.maxByOrNull { s.hours[it] }!!.let { "Most ${range(it)}" } else if (s.total < 1) "" else if (s.now) "" else "Hours not kept"
        side.text = words
        val facts = hbox(a).apply { minimumHeight = tall(a, 22); addView(fact("flame", l.red, Body.kcal(s.total))); if (!half && s.activeKnown && s.active > 0) addView(fact("clock", l.gold, Fmt.mins(s.active) + " active")) }
        if (half) { view.addView(facts); if (!small) view.addView(side.apply { gravity = Gravity.CENTER_VERTICAL }) } else view.addView(facts.apply { addView(grow(side).apply { layoutParams.height = tall(a, 20) }) })
        if (small) return
        if (kind == Span.DAY && s.kept == 0) { if (s.now || s.total < 1) view.addView(Ui.label(a, if (s.now) "The hours fill in as you walk." else "No steps on this day.", 12.5f, Ui.muted).apply { setPadding(0, Ui.dp(a, 8), 0, 0) }); return }
        val most = s.bits.maxOf { it.v }
        view.addView(Bars(a, if (half) 58 else 74).apply { few = true; thin = s.bits.size > 7 || half; (layoutParams as LinearLayout.LayoutParams).topMargin = Ui.dp(a, 6)
            set(s.bits.mapIndexed { i, b -> Bars.B(b.v, if (!half) b.label else if (s.bits.size > 12) (if (kind == Span.DAY) (if (i % 6 == 0) b.label else "") else if (i % 8 == 0) b.label else "") else if (s.bits.size > 4) b.label.take(1) else b.label, b.v >= most && b.v > 0, b.now, b.later) })
            onPick = { i -> val b = s.bits[i]; side.setTextColor(Ui.text); side.text = if (kind == Span.DAY) "${range(i)}: ${Fmt.n(b.v)}, ${Body.km(b.v)}" else "${b.label.ifEmpty { b.full }}: ${Fmt.n(b.v)}, ${Body.km(b.v)}" } })
    }
    private fun range(h: Int): String { val e = (h + 1) % 24; return if (h / 12 == e / 12) "${(h + 11) % 12 + 1} to ${Draw.hour(e)}" else "${Draw.hour(h)} to ${Draw.hour(e)}" }
}
