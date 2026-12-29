package bd.shad.steps

import android.content.Context
import android.view.View
import com.shad.syed.core.*
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject

object Backup {
    fun make(c: Context): String { Count.save(); val f = JSONObject(); c.filesDir.listFiles()?.map { it.name.removeSuffix(".json") }?.filter { it == "steps" || it == "walks" || it.matches(Regex("hours-\\d{4}-\\d{2}")) }?.forEach { f.put(it, Store.read(c, it)) }
        val p = JSONObject(); for ((k, v) in Api.sp.all) if (k in KEYS && v != null) p.put(k, v); return JSONObject().put("app", "bd.shad.steps").put("v", 2).put("made", System.currentTimeMillis()).put("files", f).put("settings", p).toString() }
    private val KEYS = setOf("st_goals", "st_height", "st_weight", "st_len", "st_in", "st_born", "st_len_mm", "st_board", "st_week", "st_cheer", "st_eve", "st_eve_at", "st_move", "st_move_a", "st_move_b")
    /** nothing here is ever lowered or removed: a day keeps the higher number, walks are joined */
    fun bring(c: Context, s: String): Int { val o = JSONObject(s); if (o.optString("app") != "bd.shad.steps") error("not a backup"); val f = o.getJSONObject("files"); val had = Count.days().size
        val hrs = HashMap<String, JSONObject>(); for (k in f.keys()) if (k.matches(Regex("hours-\\d{4}-\\d{2}"))) hrs[k.removePrefix("hours-")] = f.getJSONObject(k); Count.restore(f.optJSONObject("steps") ?: JSONObject(), hrs)
        val w = f.optJSONObject("walks")?.optJSONArray("items") ?: JSONArray(); for (i in 0 until w.length()) { val x = w.getJSONObject(i); if (Walks.all(c).none { it.s == x.optLong("s") }) Walks.add(c, x.optLong("s"), x.optLong("e"), x.optInt("n"), x.optBoolean("m")) }
        val p = o.optJSONObject("settings") ?: JSONObject(); val e = Api.sp.edit(); for (k in p.keys()) if (k in KEYS && !Api.sp.contains(k)) when (val v = p.get(k)) { is Boolean -> e.putBoolean(k, v); is Int -> e.putInt(k, v); is String -> e.putString(k, v) }; e.commit(); Board.again(); Clock.set(c); return Count.days().size - had }
    /** everything of the old Steps app on the same phone: its reading of the sensor is moved to the same moment as ours, so nothing counts twice */
    fun take(c: Context, s: String): Int { val st = JSONObject(s).getJSONObject("files").optJSONObject("steps") ?: JSONObject(); val had = Count.days().size; Count.merge(c, JSONObject().put("steps", st.toString())); bring(c, s); return Count.days().size - had }
    fun table(): String = buildString { append("Date,Steps,Distance km (estimate),Energy kcal (estimate),Active minutes," + (0..23).joinToString(",") { "%02d:00".format(it) } + "\r\n"); val m = Count.days(); for (k in m.keys.sorted()) { val d = try { LocalDate.parse(k) } catch (_: Exception) { continue }; val x = Count.day(d); val v = m[k]!!; append(String.format(java.util.Locale.US, "%s,%.0f,%.2f,%.0f,%d,", k, v, Body.kmOf(v), Body.kcalOf(v), x.active)); append(x.hours.joinToString(",") { "%d".format(java.util.Locale.US, it.toInt()) }); append("\r\n") } }
}

class BackupPage(private val a: StepsActivity) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box)
    private fun draw() { box.removeAllViews(); val d = LocalDate.now()
        box.addView(Ui.card(a).apply { addView(Ui.title(a, "Backup")); addView(Ui.label(a, "One file with every day, hour and setting. Your steps stay through every update by themselves; this is for a new phone. A backup made in the SYED Steps app works here too.", 13f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, 0, 0, Ui.dp(a, 14)) }); addView(flow(a).apply { addView(Ui.button(a, "Save a backup") { a.saveAs("Steps-backup-$d.json", "application/json") { it.write(Backup.make(a).toByteArray()) } }); addView(Ui.button(a, "Bring back", false) { Pick.files(a, "*/*", false) { l -> val u = l.firstOrNull() ?: return@files; bg { val n = try { Backup.bring(a, a.contentResolver.openInputStream(u)!!.use { it.readBytes().toString(Charsets.UTF_8) }) } catch (_: Exception) { -1 }; ui { a.toast(if (n < 0) "This file is not a Steps backup" else if (n == 0) "Done. No day was missing." else "Done. $n days came back.") } } } }) }); addView(Ui.label(a, "Bringing back never lowers a number that is already here.", 12f, Ui.muted).apply { setPadding(0, Ui.dp(a, 10), 0, 0) }) })
        box.addView(Ui.card(a).apply { addView(Ui.title(a, "Table")); addView(Ui.label(a, "A CSV file with one line per day, for Excel or Google Sheets.", 13f, Ui.muted).apply { setPadding(0, 0, 0, Ui.dp(a, 14)) }); addView(hbox(a).apply { addView(Ui.button(a, "Save the table", false) { a.saveAs("Steps-$d.csv", "text/csv") { it.write(Backup.table().toByteArray()) } }) }) }) }
    override fun start() { draw() }
}
