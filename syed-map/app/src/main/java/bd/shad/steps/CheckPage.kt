package bd.shad.steps

import android.view.View
import android.widget.LinearLayout
import com.shad.syed.core.*

class CheckPage(private val a: StepsActivity) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box)
    private fun row(c: LinearLayout, ok: Boolean, t: String, s: String, button: String? = null, act: (() -> Unit)? = null) = c.addView(hbox(a).apply { setPadding(0, Ui.dp(a, 9), 0, Ui.dp(a, 9)); addView(Glyph(a, if (ok) "tick" else "warn", if (ok) Ui.good else Ui.warn, 22)); addView(grow(vbox(a).apply { setPadding(Ui.dp(a, 12), 0, Ui.dp(a, 8), 0); addView(Ui.label(a, t, 14.5f)); addView(Ui.label(a, s, 12.5f, Ui.muted).apply { setPadding(0, Ui.dp(a, 3), 0, 0); setLineSpacing(0f, 1.12f) }) })); if (button != null && !ok) addView(Ui.button(a, button) { act!!() }.apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = 0 }) })
    private fun draw() {
        box.removeAllViews(); val run = CountService.running
        box.addView(Ui.card(a).apply { addView(line(a, "Count all day", "Keeps counting while the app is closed. A quiet line with today's steps stays in the notifications; Android asks for that.", Toggle(a, CountService.wanted()) { Api.sp.edit().putBoolean("st_always", it).apply(); if (it) CountService.start(a) else CountService.stop(a); view.postDelayed({ draw() }, 700) })) })
        val c = Ui.card(a); box.addView(c); c.addView(Ui.title(a, "How it stands"))
        row(c, Count.has(), "Step sensor", if (Count.has()) "This phone has one" else "This phone has none, so it cannot count by itself")
        row(c, Count.allowed(), "Physical activity", if (Count.allowed()) "Allowed" else "Not allowed yet", "Allow") { a.askPermissions() }
        row(c, run, "Counting in the background", if (run) "On" else if (!CountService.wanted()) "Turned off above" else "Not running now", if (CountService.wanted()) "Start" else null) { CountService.start(a); view.postDelayed({ draw() }, 700) }
        row(c, Battery.free(a), "Battery saving", if (Battery.free(a)) "Does not touch this app" else "May stop the counting", "Allow") { Battery.ask(a) }
        if (Battery.samsung) c.addView(Ui.label(a, "Samsung: in Settings, Battery, Background usage limits, this app must not be under Sleeping apps.", 12.5f, Ui.muted).apply { setPadding(Ui.dp(a, 34), 0, 0, Ui.dp(a, 8)); setLineSpacing(0f, 1.12f) })
        if (Battery.xiaomi) c.addView(line(a, "Autostart", "Xiaomi, Redmi and POCO also need Autostart on for this app", Ui.button(a, "Open", false) { Battery.autostart(a) }))
        val see = CountNote.visible(a); row(c, see, "Line in the notifications", if (see) "Comes back by itself when it is cleared" else "Turned off on the phone. Counting works, but the line cannot be shown", "Turn on") { if (!Ask.notes(a) && Api.sp.getInt("st_asked", 0) < 2) a.askPermissions() else CountNote.settings(a) }
        val l = Count.lastReading(); c.addView(Ui.row(a, "Last reading", if (l == 0L) "None yet" else ago(l)))
        val log = Store.list(a, "steps_log"); if (log.length() > 0) box.addView(Ui.card(a).apply { addView(Ui.title(a, "What happened")); for (i in log.length() - 1 downTo maxOf(0, log.length() - 15)) { val x = log.getJSONObject(i); addView(line(a, x.optString("s"), ago(x.optLong("t")), null)) } })
    }
    override fun start() { draw() }
}
