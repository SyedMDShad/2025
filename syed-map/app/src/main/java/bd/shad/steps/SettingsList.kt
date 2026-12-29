package bd.shad.steps

import android.widget.LinearLayout
import com.shad.syed.core.*

/** What Settings holds. */
object SettingsPages {
    fun into(a: StepsActivity, box: LinearLayout) {
        box.addView(updateCard(a))
        box.addView(Ui.card(a).apply { addView(Ui.title(a, "Your steps"))
            addView(line(a, "Arrange boxes", "Order, size, on or off", arrow(a)) { a.open("Arrange boxes", ArrangePage(a)) })
            addView(line(a, "Theme", Style.look().name, arrow(a)) { a.open("Theme", ThemePage(a)) })
            addView(line(a, "Body and step length", "A step is ${Body.feet(Body.step())}", arrow(a)) { a.open("Body and step length", BodyPage(a)) })
            addView(line(a, "Measure my step", "Walk a known distance and get your own step length", arrow(a)) { a.open("Measure my step", MeasurePage(a)) })
            addView(line(a, "Counting check", "See that nothing stops the counting", arrow(a)) { a.open("Counting check", CheckPage(a)) })
            addView(line(a, "Reminder", if (Api.sp.getBoolean("st_move", false)) "On" else "Off", arrow(a)) { a.open("Reminder", RemindPage(a)) })
            addView(line(a, "Backup and table", "Save, bring back, or open in a spreadsheet", arrow(a)) { a.open("Backup and table", BackupPage(a)) })
            addView(line(a, "Week starts on", "", Ui.chip(a, Week.first().getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH), false) { val o = listOf(6, 7, 1); val i = o.indexOf(Week.first().value); Api.sp.edit().putInt("st_week", o[(i + 1) % 3]).apply(); a.page?.start() })) })
    }
}
