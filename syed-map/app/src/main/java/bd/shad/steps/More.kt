package bd.shad.steps

import android.content.Context
import android.content.Intent
import android.graphics.*
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import androidx.core.content.FileProvider
import com.shad.syed.core.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

/** What Settings holds. */
object SettingsPages {
    fun into(a: StepsActivity, box: LinearLayout) {
        box.addView(Ui.card(a).apply { addView(Ui.title(a, "Your steps"))
            addView(line(a, "Theme", (Themes.ALL.firstOrNull { it.id == Themes.id() } ?: Themes.ALL[0]).name, arrow(a)) { a.open("Theme", ThemePage(a)) })
            addView(line(a, "Goal and body", "Goal ${Body.goalName()}, step ${"%.0f".format(Body.step() * 100)} cm", arrow(a)) { a.open("Goal and body", BodyPage(a)) })
            addView(line(a, "Measure my step", "Walk a known distance and get your own step length", arrow(a)) { a.open("Measure my step", MeasurePage(a)) })
            addView(line(a, "Counting check", "See that nothing stops the counting", arrow(a)) { a.open("Counting check", CheckPage(a)) })
            addView(line(a, "Reminders", if (Api.sp.getBoolean("st_eve", false) || Api.sp.getBoolean("st_move", false)) "On" else "Off", arrow(a)) { a.open("Reminders", RemindPage(a)) })
            addView(line(a, "Backup and table", "Save, bring back, or open in a spreadsheet", arrow(a)) { a.open("Backup and table", BackupPage(a)) })
            addView(line(a, "Week starts on", "", Ui.chip(a, Week.first().getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH), false) { val o = listOf(6, 7, 1); val i = o.indexOf(Week.first().value); Api.sp.edit().putInt("st_week", o[(i + 1) % 3]).apply(); a.page?.start() })) })
    }
}

class BodyPage(private val a: StepsActivity) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box)
    private fun num(title: String, hint: String, v: Int, min: Int, max: Int, save: (Int) -> Unit) { val e = field(a, hint, if (v > 0) "$v" else "", true)
        android.app.AlertDialog.Builder(a, dialogs()).setTitle(title).setView(vbox(a).apply { val p = Ui.dp(a, 22); setPadding(p, Ui.dp(a, 8), p, 0); addView(e) }).setPositiveButton("Save") { _, _ -> val n = e.text.toString().trim().toIntOrNull(); if (e.text.isBlank()) save(0) else if (n == null || n !in min..max) a.toast("Enter a number from ${Fmt.n(min.toDouble())} to ${Fmt.n(max.toDouble())}") else save(n); draw(); Widgets.now(a); CountService.show(true) }.setNegativeButton("Cancel", null).show(); e.requestFocus() }
    private fun after() { draw(); Widgets.now(a); CountService.show(true) }
    private fun own(km: Double?, g: Int) { if (km == null) num("Daily goal in steps", "Steps", g, 500, 100_000) { if (it > 0) Body.setGoal(it) } else { val e = field(a, "Kilometres, like 3.5", Body.kmText(km).removeSuffix(" km")).apply { inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL }
        android.app.AlertDialog.Builder(a, dialogs()).setTitle("Daily goal in kilometres").setView(vbox(a).apply { val p = Ui.dp(a, 22); setPadding(p, Ui.dp(a, 8), p, 0); addView(e) }).setPositiveButton("Save") { _, _ -> val k = e.text.toString().trim().replace(',', '.').toDoubleOrNull(); if (k == null || k !in 0.2..100.0) a.toast("Enter 0.2 to 100 kilometres") else { Body.setGoalKm(Math.round(k * 1000).toInt()); after() } }.setNegativeButton("Cancel", null).show() } }
    private fun put(k: String, v: Int) = Api.sp.edit().apply { if (v == 0) remove(k) else putInt(k, v) }.apply()
    private fun draw() {
        box.removeAllViews(); val km = Body.goalKm(); val g = Body.goal(); fun steps(n: Int) { Body.setGoal(n); after() }; fun metres(m: Int) { Body.setGoalKm(m); after() }
        box.addView(Ui.card(a).apply { addView(Ui.title(a, "Daily goal"))
            addView(Pick4(a, listOf("Steps", "Kilometres"), if (km == null) 0 else 1) { if (it == 1 && km == null) metres((Math.round(Body.kmOf(g) * 2) * 500).toInt().coerceAtLeast(500)) else if (it == 0 && km != null) steps((Math.round(g / 500) * 500).toInt().coerceAtLeast(500)) })
            val m = ((km ?: 0.0) * 1000).toInt()
            addView(hbox(a).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 16), 0, Ui.dp(a, 14))
                addView(Ui.button(a, "−", false) { if (km == null) steps(g.toInt() - 500) else metres(m - 500) }.apply { textSize = 20f; contentDescription = "Lower" })
                addView(grow(one(Ui.bigNum(a, if (km == null) Fmt.n(g) else Body.kmText(km), 36f), 36f).apply { gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(0, Ui.dp(a, 52), 1f); setOnClickListener { own(km, g.toInt()) } }).apply { layoutParams = LinearLayout.LayoutParams(0, Ui.dp(a, 52), 1f) })
                addView(Ui.button(a, "+", false) { if (km == null) steps(g.toInt() + 500) else metres(m + 500) }.apply { textSize = 20f; (layoutParams as LinearLayout.LayoutParams).marginEnd = 0; contentDescription = "Higher" }) })
            addView(flow(a).apply { if (km == null) for (n in listOf(3000, 5000, 6000, 8000, 10000, 12000)) addView(Ui.chip(a, Fmt.n(n.toDouble()), g.toInt() == n) { steps(n) }) else for (n in listOf(2000, 3000, 4000, 5000, 7000, 10000)) addView(Ui.chip(a, "${n / 1000} km", m == n) { metres(n) }); addView(Ui.chip(a, "My own", false) { own(km, g.toInt()) }) })
            addView(Ui.label(a, if (km == null) "About ${Body.km(g)}, ${Fmt.mins(Body.mins(g))} of walking." else "About ${Fmt.n(g)} steps, ${Fmt.mins(Body.mins(g))} of walking. The kilometres come from your step length below.", 13f, Ui.muted).apply { setPadding(0, Ui.dp(a, 12), 0, 0); setLineSpacing(0f, 1.15f) })
            addView(Ui.label(a, "A new goal counts from today. Earlier days keep the goal they had.", 13f, Ui.muted).apply { setPadding(0, Ui.dp(a, 6), 0, 0); setLineSpacing(0f, 1.15f) }) })
        box.addView(Ui.card(a).apply { addView(Ui.title(a, "For the estimates"))
            fun v(s: String) = Ui.label(a, s, 15f, Ui.accent, true)
            addView(line(a, "Height", "Gives the step length", v(if (Body.height > 0) "${Body.height} cm" else "Add")) { num("Height", "Centimetres", Body.height, 90, 230) { put("st_height", it) } })
            addView(line(a, "Weight", "Gives the energy", v(if (Body.weight > 0) "${Body.weight} kg" else "Add")) { num("Weight", "Kilograms", Body.weight, 20, 250) { put("st_weight", it) } })
            addView(line(a, "Step length", if (Body.length > 0) "Set by you" else if (Body.height > 0) "From your height" else "The usual 75 cm", v("%.0f cm".format(Body.step() * 100))) { num("Step length", "Centimetres, empty = from height", Body.length, 30, 130) { put("st_len", it) } })
            addView(Ui.label(a, "Distance is steps × step length. Energy is a rough estimate for walking, from distance and weight. Neither is a measurement. These numbers stay on this phone.", 12.5f, Ui.muted).apply { setPadding(0, Ui.dp(a, 10), 0, 0); setLineSpacing(0f, 1.15f) }) })
    }
    override fun start() { draw() }
}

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
            else { addView(Ui.title(a, "${Fmt.n(got)} steps")); val e = field(a, "How many metres was it?", "", true); addView(e); addView(gap(a, 8)); addView(hbox(a).apply { addView(Ui.button(a, "Save my step") { val m = e.text.toString().toIntOrNull() ?: 0; val cm = Math.round(m * 100 / got).toInt(); if (cm !in 30..130) a.toast("That gives ${cm} cm a step. Check the metres.") else { Api.sp.edit().putInt("st_len", cm).apply(); a.toast("Step length: $cm cm"); from = -1.0; got = -1.0; a.pop() } }); addView(Ui.button(a, "Again", false) { from = -1.0; got = -1.0; draw() }) }) }
        })
    }
    override fun start() { draw(); Count.watchers += live }
    override fun stop() { Count.watchers -= live }
}

class CheckPage(private val a: StepsActivity) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box)
    private fun row(c: LinearLayout, ok: Boolean, t: String, s: String, button: String? = null, act: (() -> Unit)? = null) = c.addView(hbox(a).apply { setPadding(0, Ui.dp(a, 9), 0, Ui.dp(a, 9)); addView(Glyph(a, if (ok) "tick" else "warn", if (ok) Ui.good else Ui.warn, 22)); addView(grow(vbox(a).apply { setPadding(Ui.dp(a, 12), 0, Ui.dp(a, 8), 0); addView(Ui.label(a, t, 14.5f)); addView(Ui.label(a, s, 12.5f, Ui.muted).apply { setPadding(0, Ui.dp(a, 3), 0, 0); setLineSpacing(0f, 1.12f) }) })); if (button != null && !ok) addView(Ui.button(a, button) { act!!() }.apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = 0 }) })
    private fun draw() {
        box.removeAllViews(); val run = CountService.running
        box.addView(Ui.card(a).apply { addView(line(a, "Count all day", "Keeps counting while the app is closed. A quiet line with today's steps stays in the notifications; Android asks for that.", Toggle(a, CountService.wanted()) { Api.sp.edit().putBoolean("st_always", it).apply(); if (it) CountService.start(a) else CountService.stop(a); view.postDelayed({ draw() }, 700) }))
            addView(line(a, "Tell me when the goal is reached", "", Toggle(a, Api.sp.getBoolean("st_cheer", true)) { Api.sp.edit().putBoolean("st_cheer", it).apply() })) })
        val c = Ui.card(a); box.addView(c); c.addView(Ui.title(a, "How it stands"))
        row(c, Count.has(), "Step sensor", if (Count.has()) "This phone has one" else "This phone has none, so it cannot count by itself")
        row(c, Count.allowed(), "Physical activity", if (Count.allowed()) "Allowed" else "Not allowed yet", "Allow") { a.askPermissions() }
        row(c, run, "Counting in the background", if (run) "On" else if (!CountService.wanted()) "Turned off above" else "Not running now", if (CountService.wanted()) "Start" else null) { CountService.start(a); view.postDelayed({ draw() }, 700) }
        row(c, Battery.free(a), "Battery saving", if (Battery.free(a)) "Does not touch this app" else "May stop the counting", "Allow") { Battery.ask(a) }
        if (Battery.samsung) c.addView(Ui.label(a, "Samsung: in Settings, Battery, Background usage limits, this app must not be under Sleeping apps.", 12.5f, Ui.muted).apply { setPadding(Ui.dp(a, 34), 0, 0, Ui.dp(a, 8)); setLineSpacing(0f, 1.12f) })
        if (Battery.xiaomi) c.addView(line(a, "Autostart", "Xiaomi, Redmi and POCO also need Autostart on for this app", Ui.button(a, "Open", false) { Battery.autostart(a) }))
        row(c, Ask.notes(a), "Notifications", if (Ask.notes(a)) "Allowed" else "Not allowed. Counting works, but the line with today's steps is hidden", "Allow") { a.askPermissions() }
        val l = Count.lastReading(); c.addView(Ui.row(a, "Last reading", if (l == 0L) "None yet" else ago(l)))
        val log = Store.list(a, "steps_log"); if (log.length() > 0) box.addView(Ui.card(a).apply { addView(Ui.title(a, "What happened")); for (i in log.length() - 1 downTo maxOf(0, log.length() - 15)) { val x = log.getJSONObject(i); addView(line(a, x.optString("s"), ago(x.optLong("t")), null)) } })
    }
    override fun start() { draw() }
}

class RemindPage(private val a: StepsActivity) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box)
    private fun hm(m: Int) = java.time.LocalTime.of(m / 60, m % 60).format(java.time.format.DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.ENGLISH))
    private fun set(k: String, on: Boolean) { Api.sp.edit().putBoolean(k, on).apply(); Clock.set(a); if (on && !Ask.notes(a)) a.askPermissions(); view.post { draw() } }
    private fun hour(t: String, k: String, d: Int) = android.app.TimePickerDialog(a, dialogs(), { _, h, _ -> Api.sp.edit().putInt(k, h).apply(); draw() }, Api.sp.getInt(k, d), 0, false).apply { setTitle(t) }.show()
    private fun draw() {
        box.removeAllViews(); val e = Api.sp.getInt("st_eve_at", 1200)
        box.addView(Ui.card(a).apply { addView(line(a, "In the evening", "Tells how many steps are left, only when the goal is not reached yet", Toggle(a, Api.sp.getBoolean("st_eve", false)) { set("st_eve", it) }))
            if (Api.sp.getBoolean("st_eve", false)) addView(line(a, "Time", "", Ui.chip(a, hm(e), false) { android.app.TimePickerDialog(a, dialogs(), { _, h, m -> Api.sp.edit().putInt("st_eve_at", h * 60 + m).apply(); Clock.set(a); draw() }, e / 60, e % 60, false).show() })) })
        box.addView(Ui.card(a).apply { addView(line(a, "After a long sit", "Once an hour, only when the last hour had few steps", Toggle(a, Api.sp.getBoolean("st_move", false)) { set("st_move", it) }))
            if (Api.sp.getBoolean("st_move", false)) addView(line(a, "Between", "", hbox(a).apply { addView(Ui.chip(a, Draw.hour(Api.sp.getInt("st_move_a", 9)), false) { hour("From", "st_move_a", 9) }); addView(Ui.chip(a, Draw.hour(Api.sp.getInt("st_move_b", 21)), false) { hour("Until", "st_move_b", 21) }) })) })
        box.addView(Ui.label(a, "The phone may hold a reminder back for some minutes to save battery.", 12f, Ui.muted).apply { setPadding(Ui.dp(a, 6), 0, Ui.dp(a, 6), 0) })
    }
    override fun start() { draw() }
}

object Backup {
    fun make(c: Context): String { Count.save(); val f = JSONObject(); c.filesDir.listFiles()?.map { it.name.removeSuffix(".json") }?.filter { it == "steps" || it == "walks" || it.matches(Regex("hours-\\d{4}-\\d{2}")) }?.forEach { f.put(it, Store.read(c, it)) }
        val p = JSONObject(); for ((k, v) in Api.sp.all) if (k in KEYS && v != null) p.put(k, v); return JSONObject().put("app", "bd.shad.steps").put("v", 2).put("made", System.currentTimeMillis()).put("files", f).put("settings", p).toString() }
    private val KEYS = setOf("st_goals", "st_theme", "st_height", "st_weight", "st_len", "st_week", "st_cheer", "st_eve", "st_eve_at", "st_move", "st_move_a", "st_move_b")
    /** nothing here is ever lowered or removed: a day keeps the higher number, walks are joined */
    fun bring(c: Context, s: String): Int { val o = JSONObject(s); if (o.optString("app") != "bd.shad.steps") error("not a backup"); val f = o.getJSONObject("files"); val had = Count.days().size
        val hrs = HashMap<String, JSONObject>(); for (k in f.keys()) if (k.matches(Regex("hours-\\d{4}-\\d{2}"))) hrs[k.removePrefix("hours-")] = f.getJSONObject(k); Count.restore(f.optJSONObject("steps") ?: JSONObject(), hrs)
        val w = f.optJSONObject("walks")?.optJSONArray("items") ?: JSONArray(); for (i in 0 until w.length()) { val x = w.getJSONObject(i); if (Walks.all(c).none { it.s == x.optLong("s") }) Walks.add(c, x.optLong("s"), x.optLong("e"), x.optInt("n"), x.optBoolean("m")) }
        val p = o.optJSONObject("settings") ?: JSONObject(); val e = Api.sp.edit(); for (k in p.keys()) if (k in KEYS && !Api.sp.contains(k)) when (val v = p.get(k)) { is Boolean -> e.putBoolean(k, v); is Int -> e.putInt(k, v); is String -> e.putString(k, v) }; e.commit(); Body.forget(); Clock.set(c); return Count.days().size - had }
    /** everything of the old Steps app on the same phone: its reading of the sensor is moved to the same moment as ours, so nothing counts twice */
    fun take(c: Context, s: String): Int { val st = JSONObject(s).getJSONObject("files").optJSONObject("steps") ?: JSONObject(); val had = Count.days().size; Count.merge(c, JSONObject().put("steps", st.toString())); bring(c, s); return Count.days().size - had }
    fun table(): String = buildString { append("Date,Steps,Goal,Distance km (estimate),Energy kcal (estimate),Active minutes," + (0..23).joinToString(",") { "%02d:00".format(it) } + "\r\n"); val m = Count.days(); for (k in m.keys.sorted()) { val d = try { LocalDate.parse(k) } catch (_: Exception) { continue }; val x = Count.day(d); val v = m[k]!!; append(String.format(java.util.Locale.US, "%s,%.0f,%.0f,%.2f,%.0f,%d,", k, v, Body.goal(d), Body.kmOf(v), Body.kcalOf(v), x.active)); append(x.hours.joinToString(",") { "%d".format(java.util.Locale.US, it.toInt()) }); append("\r\n") } }
}

class BackupPage(private val a: StepsActivity) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box)
    private fun draw() { box.removeAllViews(); val d = LocalDate.now()
        box.addView(Ui.card(a).apply { addView(Ui.title(a, "Backup")); addView(Ui.label(a, "One file with every day, hour, walk and setting. Your steps stay through every update by themselves; this is for a new phone. A backup made in the SYED Steps app works here too.", 13f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, 0, 0, Ui.dp(a, 14)) }); addView(flow(a).apply { addView(Ui.button(a, "Save a backup") { a.saveAs("Steps-backup-$d.json", "application/json") { it.write(Backup.make(a).toByteArray()) } }); addView(Ui.button(a, "Bring back", false) { Pick.files(a, "*/*", false) { l -> val u = l.firstOrNull() ?: return@files; bg { val n = try { Backup.bring(a, a.contentResolver.openInputStream(u)!!.use { it.readBytes().toString(Charsets.UTF_8) }) } catch (_: Exception) { -1 }; ui { a.toast(if (n < 0) "This file is not a Steps backup" else if (n == 0) "Done. No day was missing." else "Done. $n days came back.") } } } }) }); addView(Ui.label(a, "Bringing back never lowers a number that is already here.", 12f, Ui.muted).apply { setPadding(0, Ui.dp(a, 10), 0, 0) }) })
        box.addView(Ui.card(a).apply { addView(Ui.title(a, "Table")); addView(Ui.label(a, "A CSV file with one line per day, for Excel or Google Sheets.", 13f, Ui.muted).apply { setPadding(0, 0, 0, Ui.dp(a, 14)) }); addView(hbox(a).apply { addView(Ui.button(a, "Save the table", false) { a.saveAs("Steps-$d.csv", "text/csv") { it.write(Backup.table().toByteArray()) } }) }) }) }
    override fun start() { draw() }
}

/** A picture of one day to send to someone. Only steps, distance and the week are on it. */
object Share {
    fun picture(d: LocalDate): Bitmap { val b = Bitmap.createBitmap(1080, 1080, Bitmap.Config.ARGB_8888); val c = Canvas(b); val p = Draw.paint(); val v = Count.of(d); val g = Body.goal(d); val l = AppTheme.look!!; val L = Paint.Align.LEFT; val R = Paint.Align.RIGHT
        c.drawColor(l.bg1); p.color = l.solid; c.drawRoundRect(50f, 50f, 1030f, 1030f, 56f, 56f, p)
        Draw.text(c, Fmt.full(d), 110f, 150f, 44f, l.muted, al = L); Draw.text(c, Fmt.n(v), 104f, 330f, 170f, l.text, 560f, Draw.bold, L); Draw.text(c, Body.km(v), 970f, 330f, 78f, l.accent, 330f, Draw.bold, R); Draw.text(c, "steps", 110f, 395f, 44f, l.muted, al = L)
        Draw.meter(c, 110f, 450f, 970f, 496f, (v / g).toFloat()); Draw.text(c, if (v >= g) "Goal reached: ${Body.goalName(d)}" else "Goal ${Body.goalName(d)}", 110f, 560f, 40f, if (v >= g) l.good else l.muted, al = L)
        val w = Week.start(d); val mx = maxOf(1.0, (0..6).maxOf { Count.of(w.plusDays(it.toLong())) }); for (i in 0..6) { val x = 175f + i * 122f; val q = w.plusDays(i.toLong()); val s = Count.of(q); val r = Draw.paint(); r.color = l.track; c.drawRoundRect(x - 36, 660f, x + 36, 930f, 20f, 20f, r); val k = if (s >= Body.goal(q)) Themes.hit else Themes.plain; if (s > 0) { Draw.bar(c, x - 36, 930f - maxOf(16f, (270 * s / mx).toFloat()), x + 36, 930f, 20f, k.first, k.second); Draw.text(c, Draw.k(s), x, 644f, 30f, if (q == d) l.text else l.muted, f = Draw.bold) }; Draw.text(c, Fmt.wd(q), x, 980f, 34f, if (q == d) l.accent else l.muted, f = if (q == d) Draw.bold else Draw.medium) }
        return b }
    fun day(a: StepsActivity, d: LocalDate) = bg { val f = File(File(a.cacheDir, "apk/share").apply { mkdirs() }, "steps-$d.png"); f.outputStream().use { picture(d).compress(Bitmap.CompressFormat.PNG, 100, it) }; val u = FileProvider.getUriForFile(a, a.packageName + ".files", f)
        ui { a.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = android.content.ClipData.newRawUri("", u) }, "Share")) } }
}
