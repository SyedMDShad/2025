package bd.shad.steps

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import com.shad.syed.core.*

/** Count steps over a known distance: gives the step length, and shows how well the phone counts. */
class MeasurePage(private val a: StepsActivity) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box); private var from = -1.0; private var got = -1.0; private var kind = 0
    private val big = Ui.bigNum(a, "0", 46f).apply { gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(-1, -2) }
    private val live: () -> Unit = { if (from >= 0 && got < 0) big.text = Fmt.n(Count.total() - from) }
    private fun draw() {
        box.removeAllViews(); box.addView(Ui.card(a).apply {
            if (from < 0) { addView(hbox(a).apply { setPadding(0, 0, 0, Ui.dp(a, 10)); addView(Ui.chip(a, "Step length", kind == 0) { kind = 0; draw() }); addView(Ui.chip(a, "100 step test", kind == 1) { kind = 1; draw() }) })
                addView(Ui.label(a, if (kind == 0) "Find a stretch you know the length of, like 50 or 100 metres. Press Start, walk it at your normal speed, press Stop and enter the metres." else "Press Start, count 100 steps in your head while you walk, then press Stop. You see how many the phone counted.", 13.5f, Ui.muted).apply { setLineSpacing(0f, 1.18f); setPadding(0, 0, 0, Ui.dp(a, 14)) })
                addView(hbox(a).apply { addView(grow(Ui.button(a, "Start") { if (!Count.allowed()) a.askPermissions() else if (!Count.has()) a.toast("This phone has no step sensor") else { from = Count.total(); got = -1.0; big.text = "0"; draw() } })) }) }
            else if (got < 0) { addView(big.apply { (parent as? android.view.ViewGroup)?.removeView(this); setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 6)) }); addView(Ui.label(a, "steps. The phone tells some of them a few seconds late, so stand still a moment before you press Stop.", 13f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(0, 0, 0, Ui.dp(a, 16)); layoutParams = LinearLayout.LayoutParams(-1, -2) }); addView(hbox(a).apply { addView(grow(Ui.button(a, "Stop") { Count.flush(); mainHandler.postDelayed({ got = Count.total() - from; draw() }, 400) })) }) }
            else if (got < 20) { addView(Ui.label(a, "Only ${Fmt.n(got)} steps were counted. Try again with a longer walk.", 14f)); addView(gap(a, 12)); addView(hbox(a).apply { addView(Ui.button(a, "Try again") { from = -1.0; got = -1.0; draw() }) }) }
            else if (kind == 1) { val off = Math.abs(got - 100); addView(Ui.title(a, "The phone counted ${Fmt.n(got)}")); addView(Ui.label(a, if (off <= 5) "That is as good as phones get." else if (off <= 12) "Close. A few steps more or less are normal, most of all at the start and the end." else "That is far from 100. Carry the phone in a pocket or bag on your body, not loose in the hand, and try again.", 13.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, 0, 0, Ui.dp(a, 12)) }); addView(hbox(a).apply { addView(Ui.button(a, "Again", false) { from = -1.0; got = -1.0; draw() }) }) }
            else { addView(Ui.title(a, "${Fmt.n(got)} steps")); val e = field(a, "How many metres was it?", "", true); addView(e); addView(gap(a, 8)); addView(hbox(a).apply { addView(Ui.button(a, "Save my step") { val m = e.text.toString().toIntOrNull() ?: 0; val cm = Math.round(m * 100 / got).toInt(); if (cm !in 30..130) a.toast("That gives a step of ${Body.feet(cm / 100.0)}. Check the metres.") else { Body.setOwn(Math.round(m * 1000 / got).toInt()); Widgets.now(a); a.toast("Step length: ${Body.feet(Body.step())}"); from = -1.0; got = -1.0; a.pop() } }); addView(Ui.button(a, "Again", false) { from = -1.0; got = -1.0; draw() }) }) }
        })
    }
    override fun start() { draw(); Count.watchers += live }
    override fun stop() { Count.watchers -= live }
}
