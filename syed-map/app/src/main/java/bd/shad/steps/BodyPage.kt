package bd.shad.steps

import android.view.View
import android.widget.LinearLayout
import com.shad.syed.core.*
import java.time.LocalDate

/** The body and the estimates made from it. (Versions before 1.2 had a daily goal; its old setting "st_goals" stays unread.) */
object Body {
    private val sp get() = Api.sp
    /** height in inches; before 1.5 it was kept in cm (st_height) */
    val inches get() = sp.getInt("st_in", 0).takeIf { it > 0 } ?: Math.round(sp.getInt("st_height", 0) / 2.54).toInt()
    val weight get() = sp.getInt("st_weight", 0); val born get() = sp.getInt("st_born", 0)
    /** the step length set by the owner in millimetres, 0 = automatic; before 1.5 in cm (st_len) */
    val own get() = sp.getInt("st_len_mm", 0).takeIf { it > 0 } ?: (sp.getInt("st_len", 0) * 10)
    private val age get() = if (born > 0) (LocalDate.now().year - born).coerceAtLeast(0) else 0
    /** from the height; steps get a little shorter after 50 */
    fun auto(inches: Int = this.inches, age: Int = this.age) = if (inches <= 0) 0.75 else inches * 0.0254 * 0.414 * (1 - 0.003 * (age - 50).coerceIn(0, 40))
    /** length of one step in metres: set by the owner, or from the body, or the 75 cm the app always used */
    fun step(): Double = if (own > 0) own / 1000.0 else auto()
    fun kmOf(steps: Double) = steps * step() / 1000
    fun km(steps: Double): String = kmOf(steps).let { if (it >= 99.95) "%,.0f km".format(it) else if (it >= 9.995) "%.1f km".format(it) else "%.2f km".format(it) }
    fun kcalOf(steps: Double) = if (weight > 0) kmOf(steps) * weight * 0.762 * (1 - 0.002 * (age - 30).coerceIn(0, 60)) else steps * 0.04
    fun kcal(steps: Double) = "%,.0f kcal".format(kcalOf(steps))
    /** "2 ft 2.5 in" */
    fun feet(m: Double): String { val h = Math.round(m / 0.0254 * 2).toInt(); return "${h / 24} ft ${(h % 24 / 2.0).toString().removeSuffix(".0")} in" }
    fun setOwn(mm: Int) { sp.edit().remove("st_len").apply { if (mm > 0) putInt("st_len_mm", mm) else remove("st_len_mm") }.apply() }
}

class BodyPage(private val a: StepsActivity) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box)
    private fun put(k: String, v: Int) { Api.sp.edit().putInt(k, v).apply(); done() }
    private fun done() { draw(); Widgets.now(a); CountService.show(true) }
    private fun fact(t: String, sub: String, v: String, go: () -> Unit) = line(a, t, sub, hbox(a).apply { addView(Ui.label(a, v, 15f, Ui.accent, true)); addView(IcoView(a, "right", Ui.muted, 16, 4.6f, 1.8f)) }, go)
    fun height() = wheels(a, "Height", (3..7).map { "$it ft" } to (if (Body.inches > 0) Body.inches / 12 - 3 else 2), (0..11).map { "$it in" } to (if (Body.inches > 0) Body.inches % 12 else 6)) { (f, i) -> put("st_in", (f + 3) * 12 + i) }
    fun weight() = wheels(a, "Weight", (25..200).map { "$it kg" } to ((if (Body.weight > 0) Body.weight else 60) - 25)) { (w) -> put("st_weight", w + 25) }
    fun born(): android.app.Dialog { val y = LocalDate.now().year; return wheels(a, "Birth year", (y - 100..y - 5).map { "$it" } to ((if (Body.born > 0) Body.born else y - 30) - (y - 100))) { (i) -> put("st_born", y - 100 + i) } }
    fun length(): android.app.Dialog { val h = Math.round(Body.step() / 0.0254 * 2).toInt().coerceIn(24, 95); return wheels(a, "Step length", (1..3).map { "$it ft" } to (h / 24 - 1), (0..23).map { "${(it / 2.0).toString().removeSuffix(".0")} in" } to h % 24) { (f, i) -> Body.setOwn(Math.round(((f + 1) * 24 + i) * 12.7).toInt()); done() } }
    private fun draw() {
        box.removeAllViews()
        box.addView(Ui.card(a).apply { addView(Ui.title(a, "About you"))
            addView(fact("Height", "Gives the step length", if (Body.inches > 0) "${Body.inches / 12} ft ${Body.inches % 12} in" else "Choose") { height() }); addView(rule(a))
            addView(fact("Weight", "Gives the energy", if (Body.weight > 0) "${Body.weight} kg" else "Choose") { weight() }); addView(rule(a))
            addView(fact("Birth year", "Age changes both a little", if (Body.born > 0) "${Body.born}" else "Choose") { born() }) })
        box.addView(Ui.card(a).apply { clipChildren = false; addView(Ui.title(a, "Step length")); val own = Body.own > 0
            addView(Pick4(a, listOf("Automatic", "My own"), if (own) 1 else 0) { if (it == 0) { Body.setOwn(0); done() } else length() }.apply { layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(a, 44)) })
            addView(hbox(a).apply { clipChildren = false; setPadding(0, Ui.dp(a, 14), 0, Ui.dp(a, 10)); addView(grow(vbox(a).apply { addView(Ui.label(a, Body.feet(Body.step()), 24f, Ui.text, true)); addView(Ui.label(a, if (own) "Set by you" else if (Body.inches == 0) "The usual step. Choose your height for your own." else if (Body.born > 0) "From your height and age" else "From your height", 12.5f, Ui.muted).apply { setPadding(0, Ui.dp(a, 3), 0, 0) }) }))
                if (own) addView(Ui.button(a, "Change", false) { length() }) })
            addView(rule(a, 2)); for (n in listOf(1000.0, 10_000.0)) addView(hbox(a).apply { setPadding(0, Ui.dp(a, 7), 0, 0); addView(grow(Ui.label(a, "${Fmt.n(n)} steps are", 13f, Ui.muted))); addView(Ui.label(a, Body.km(n), 13.5f, Ui.text, true)) }) })
        box.addView(Ui.label(a, "Estimates, not measurements. They stay on this phone.", 12f, Ui.muted).apply { gravity = android.view.Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(-1, -2) })
    }
    override fun start() { draw() }
}
