package bd.shad.steps

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import bd.shad.map.tools.Move
import com.shad.syed.core.*
import java.time.LocalDate

/** One box of the Steps page. Each has its own file; this is all they share. */
abstract class StepBox(val page: StepsPage) {
    val a = page.a; val data get() = page.data
    /** half of the width; small = only the main numbers */
    var half = false; var small = false
    val view: LinearLayout = vbox(a).apply { background = Ui.cardBg(a); clipToPadding = false; clipChildren = false }
    fun show(p: Board.Place) { half = !p.wide; small = p.small; again() }
    fun again() { val x = Ui.dp(a, if (half) 14 else 16); view.setPadding(x, Ui.dp(a, 14), x, Ui.dp(a, 13)); view.removeAllViews(); view.setOnClickListener(null); view.isClickable = false; fill() }
    abstract fun fill()
}

/** Everything about steps on one page. Which boxes, their order and size: Board.kt. */
class StepsPage(val a: StepsActivity) : Screen {
    var data = Data(); private set
    private val box = vbox(a); override val view: View = scroll(a, box)
    private val top = vbox(a); private val board = vbox(a)
    private val today = TodayBox(this)
    private val boxes: Map<String, StepBox> = mapOf("today" to today, "chart" to ChartBox(this), "week" to TotalBox(this, Span.WEEK), "year" to TotalBox(this, Span.YEAR), "all" to AllBox(this),
        "best" to BestBox(this), "marks" to MarksBox(this), "days" to DaysBox(this), "months" to MonthsBox(this), "share" to ShareBox(this))
    private var built = 0L; private var put = -1
    init { for (v in listOf(top, board)) box.addView(v); for (v in listOf(box, top, board)) { v.clipChildren = false; v.clipToPadding = false }
        box.addView(Ui.label(a, "Distance and energy are estimates from your step length.", 12f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(Ui.dp(a, 10), Ui.dp(a, 4), Ui.dp(a, 10), Ui.dp(a, 8)); layoutParams = LinearLayout.LayoutParams(-1, -2) }) }

    /** new steps while the page is open: the numbers of today at once, the rest once a minute */
    private val live: () -> Unit = { if (LocalDate.now() != data.today) start() else if (System.currentTimeMillis() - built > 60_000) draw() else today.live(Count.today()) }
    /** the page always opens on today */
    override fun start() { today.reset(); cards(); draw(); Count.watchers += live }
    override fun stop() { Count.watchers -= live }
    override fun onBack(): Boolean = if (today.isToday) false else { today.reset(); today.again(); true }

    private fun draw() { built = System.currentTimeMillis(); data = Data(); if (put != Board.version) place(); for (p in Board.all()) if (p.on) boxes[p.key]?.show(p) }
    /** the boxes in two columns: a half one stands beside the next half one */
    private fun place() {
        put = Board.version; board.removeAllViews(); var open: LinearLayout? = null; val g = Ui.dp(a, 14)
        for (p in Board.all()) { val v = boxes[p.key]?.view ?: continue; (v.parent as? ViewGroup)?.removeView(v); if (!p.on) continue
            if (p.wide) { open?.addView(View(a), half(false)); open = null; board.addView(v, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = g }) }
            else { val o = open; if (o != null) { o.addView(v, half(false)); open = null } else open = LinearLayout(a).also { it.clipChildren = false; it.isBaselineAligned = false; it.addView(v, half(true)); board.addView(it, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = g }) } } }
        open?.addView(View(a), half(false)) }
    private fun half(left: Boolean) = LinearLayout.LayoutParams(0, -1, 1f).apply { if (left) rightMargin = Ui.dp(a, 6) else leftMargin = Ui.dp(a, 6) }
    /** shows a day, week, month or year in the first box, with all of its details */
    fun look(kind: Int, d: LocalDate) { today.go(kind, d); if (today.view.parent != null) view.post { (view as ScrollView).smoothScrollTo(0, board.top + today.view.top - Ui.dp(a, 6)) } }

    /** what has to be allowed first, and the data of the old app */
    private fun cards() {
        top.removeAllViews()
        Move.card(a, Move.STEPS) { cards() }?.let { top.addView(it) }
        fun note(t: String, s: String, vararg b: Pair<String, () -> Unit>) = top.addView(Ui.card(a).apply { addView(Ui.title(a, t)); addView(Ui.label(a, s, 13f, Ui.muted).apply { setLineSpacing(0f, 1.15f) }); if (b.isNotEmpty()) { addView(gap(a, 12)); addView(hbox(a).apply { clipChildren = false; b.forEachIndexed { i, (n, go) -> addView(Ui.button(a, n, i == 0) { go() }) } }) } })
        if (!Count.has()) { note("No step sensor", "This phone has no step sensor, so it cannot count. Steps from a backup still show here."); return }
        if (!Count.allowed()) { note("Allow counting", "Android asks for Physical activity before an app may read the step sensor. Nothing leaves this phone.", "Allow" to { a.askPermissions() }); return }
        if (CountService.wanted() && !Battery.free(a) && !Api.sp.getBoolean(Battery.ASKED, false)) note("Keep today's steps in the notifications", if (Battery.samsung) "The phone's battery saving can stop the counting and take the line away. Press Allow, and the phone leaves this app alone. The step sensor uses very little battery." else "Battery saving can stop the counting and take the line away. Press Allow, and the phone leaves this app alone. The step sensor uses very little battery.",
            "Allow" to { Battery.ask(a) }, "Not now" to { Api.sp.edit().putBoolean(Battery.ASKED, true).apply(); cards() })
        else if (CountService.wanted() && !CountNote.visible(a) && !Api.sp.getBoolean("st_line_no", false)) note("The line with today's steps is hidden", "Notifications of this app are turned off on the phone. Counting works, but the line cannot be shown.", "Turn on" to { CountNote.settings(a) }, "Not now" to { Api.sp.edit().putBoolean("st_line_no", true).apply(); cards() })
    }
}
