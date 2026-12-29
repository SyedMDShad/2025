package bd.shad.steps

import android.view.View
import com.shad.syed.core.*

class RemindPage(private val a: StepsActivity) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box)
    private fun set(k: String, on: Boolean) { Api.sp.edit().putBoolean(k, on).apply(); Clock.set(a); if (on && !Ask.notes(a)) a.askPermissions(); view.post { draw() } }
    private fun hour(t: String, k: String, d: Int) = android.app.TimePickerDialog(a, dialogs(), { _, h, _ -> Api.sp.edit().putInt(k, h).apply(); Clock.set(a); draw() }, Api.sp.getInt(k, d), 0, false).apply { setTitle(t) }.show()
    private fun draw() {
        box.removeAllViews()
        box.addView(Ui.card(a).apply { addView(line(a, "After a long sit", "Once an hour, only when the last hour had few steps", Toggle(a, Api.sp.getBoolean("st_move", false)) { set("st_move", it) }))
            if (Api.sp.getBoolean("st_move", false)) addView(line(a, "Between", "", hbox(a).apply { addView(Ui.chip(a, Draw.hour(Api.sp.getInt("st_move_a", 9)), false) { hour("From", "st_move_a", 9) }); addView(Ui.chip(a, Draw.hour(Api.sp.getInt("st_move_b", 21)), false) { hour("Until", "st_move_b", 21) }) })) })
        box.addView(Ui.label(a, "The phone may hold a reminder back for some minutes to save battery.", 12f, Ui.muted).apply { setPadding(Ui.dp(a, 6), 0, Ui.dp(a, 6), 0) })
    }
    override fun start() { draw() }
}
