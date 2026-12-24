package bd.shad.madrasa.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import bd.shad.madrasa.data.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

@Composable
fun SettingsPage(root: Boolean) {
    class D(val m: Map<String, String>, val year: Rec, val trash: Long)
    val d = live { D(Meta.all(this), byId("year", School.year(this))!!, long("SELECT COUNT(*) FROM trash")) } ?: return Loading("Settings", root)
    fun m(k: String) = d.m[k].orEmpty()
    Page("Settings", root = root, acts = false) {
        item {
            Line(m("p_nameEn").ifBlank { m("p_nameBn") }.ifBlank { "Name of the madrasa" }, "Name, address, phone, who signs", true, true, lead = { ArchIcon(Icons.Rounded.Mosque) }) { Nav.go("details") }
            Section("School"); Line("School year", "${d.year["name"]}, ${Fmt.date(d.year["start"])} to ${Fmt.date(d.year["finish"])}", true, false, lead = { ArchIcon(Icons.Rounded.EventRepeat) }) { Nav.go("years") }
            Line("Classes", "Names, monthly fee and the class after", false, false, lead = { ArchIcon(Icons.Rounded.School) }) { Nav.go("edit-classes") }; Line("Grades and points", "How marks become A+, A and so on", false, false, lead = { ArchIcon(Icons.Rounded.Grading) }) { Nav.go("grades") }; Line("Funds", "What donations can be given for", false, false, lead = { ArchIcon(Icons.Rounded.AccountBalance) }) { Nav.go("edit-funds") }
            Line("Weekly holiday", m("off_day").ifBlank { "None" }, false, true, lead = { ArchIcon(Icons.Rounded.Weekend) }) { pickFrom("Weekly holiday", Fmt.daysEn.map { it to it }, m("off_day"), "None") { x -> save { Meta.set(this, "off_day", x) } } }
            Section("Printed papers"); Card { Text("Language", style = T.label, color = C.soft); Gap(8); Wrap(listOf("bn" to "বাংলা", "en" to "English"), if (m("p_printLang") == "en") "en" else "bn") { x -> save { Meta.set(this, "p_printLang", x) } }; Gap(10); OnOff("Bismillah on top", m("p_bismillah") != "0") { x -> save { Meta.set(this, "p_bismillah", if (x) "1" else "0") } } }
            Section("Your records"); Line("Backup and restore", if (P.folderName.isNotBlank()) "Daily copy in ${P.folderName}" else "Keep a copy outside this app", true, false, lead = { ArchIcon(Icons.Rounded.Backup) }) { Nav.go("backup") }
            Line("Recently deleted", if (d.trash == 0L) "Empty" else "${d.trash} can be put back", false, m("moved").isBlank(), lead = { ArchIcon(Icons.Rounded.RestoreFromTrash) }) { Nav.go("trash") }
            if (m("moved").isNotBlank()) Line("From the old app", "What came over to this one", false, true, lead = { ArchIcon(Icons.Rounded.MoveToInbox) }) { Nav.go("moved") }
            Section("App update"); UpdateCard()
            Gap(34); Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { Text("Developed by Syed MD Shad", style = T.label, color = C.soft); Text("Shad.Linux@Gmail.Com", style = T.small, color = C.soft); Text("+8801756684429", style = T.small, color = C.soft) }
        }
    }
}
@Composable
fun UpdateCard() { val u = P.update
    Card { Row(verticalAlignment = Alignment.CenterVertically) { ArchIcon(Icons.Rounded.SystemUpdate); GapW(12); Column(Modifier.weight(1f)) { Text("Version " + P.versionName, style = T.head); Text(if (u.ready.isNotBlank()) "Version ${u.ready} is ready" else "Your records stay when you update.", style = T.small, color = C.soft) } }
        if (u.msg.isNotBlank()) Note(u.msg); Gap(12)
        when { u.progress >= 0f -> { Bar(u.progress, C.lapis); Note("Downloading, ${(u.progress * 100).toInt()}%") }; u.ready.isNotBlank() -> Btn("Update now", Icons.Rounded.Download, Modifier.fillMaxWidth()) { P.installUpdate() }; else -> SoftBtn(if (u.busy) "Looking..." else "Look for an update", Icons.Rounded.Refresh, Modifier.fillMaxWidth(), !u.busy) { P.checkUpdate(true) } } } }
@Composable fun UpdatePage() = Page("App update") { item { UpdateCard() } }

@Composable
fun DetailsPage(r: Route) {
    val fields = listOf(Field("p_nameEn", "Name in English"), Field("p_nameBn", "Name in Bangla", hint = "বাংলায় নাম", help = "Used on papers printed in Bangla"), Field("p_address", "Address", FT.MULTI), Field("p_phone", "Phone", FT.PHONE), Field("p_email", "Email"), Field("p_est", "Founded in (year)", FT.NUMBER), Field("p_principal", "Principal or muhtamim", help = "Signs certificates, marksheets and notices"))
    val v = rememberForm(); val start = rememberForm(); var ready by rememberSaveable { mutableStateOf(false) }
    val d = live { Meta.all(this) } ?: return Loading("The madrasa")
    LaunchedEffect(Unit) { if (!ready) { fields.forEach { v[it.key] = d[it.key].orEmpty(); start[it.key] = v[it.key]!! }; ready = true } }
    DisposableEffect(Unit) { val g = { fields.all { (v[it.key] ?: "") == (start[it.key] ?: "") } }; Nav.guard = g; onDispose { if (Nav.guard === g) Nav.guard = null } }
    Page("The madrasa", "Stands on top of every printed paper", solid = true, bottom = { Btn("Save", Icons.Rounded.Check, Modifier.fillMaxWidth()) { save({ _: Unit -> Nav.done(); P.toast("Saved") }) { fields.forEach { Meta.set(this, it.key, v[it.key].orEmpty()) } } } }) { item(key = "f") { FormFields(r.key, fields, v, emptyMap(), emptyMap()) } }
}

@Composable
fun EditClasses() {
    val d = live { recs("SELECT c.*, n.name AS next, (SELECT COUNT(*) FROM enrol e WHERE e.class_id=c.id) + (SELECT COUNT(*) FROM exam_class x WHERE x.class_id=c.id) + (SELECT COUNT(*) FROM att_day a WHERE a.class_id=c.id) + (SELECT COUNT(*) FROM qpaper q WHERE q.class_id=c.id) AS used FROM class c LEFT JOIN class n ON n.id=c.next_id ORDER BY c.active DESC, c.sort, c.id") } ?: return Loading("Classes")
    val refs = mapOf("class" to d.filter { it.yes("active") }.map { it["id"] to it["name"] })
    val fields = listOf(Field("name", "Name", required = true), Field("name_bn", "Name in Bangla", help = "For papers printed in Bangla"), Field("fee", "Monthly fee", FT.MONEY, help = "For students without a fee of their own"), Field("next_id", "Class after this one", FT.REF, ref = "class", help = "Where students go in the new year"))
    fun edit(c: Rec?) = quickForm(c?.get("name") ?: "New class", fields, c ?: Rec(), refs = refs, extra = { v, close -> if (c != null) {
        OnOff("A hifz class", c["kind"] == "hifz", "Its students get the 30 paras and daily lessons") { on -> close(); save { exec("UPDATE class SET kind=? WHERE id=?", if (on) "hifz" else "class", c.id) } }
        OnOff("In use", c.yes("active"), "Switched off, it stays in old years") { on -> close(); save { exec("UPDATE class SET active=? WHERE id=?", if (on) 1 else 0, c.id) } }
        if (c.long("used") == 0L) TextBtn("Delete this class", C.bad, Modifier.fillMaxWidth()) { close(); save { exec("DELETE FROM class WHERE id=?", c.id) } } } }) { n -> save { save("class", if (c != null) n.with("id" to c.id) else n.with("sort" to long("SELECT COALESCE(MAX(sort),0)+10 FROM class"))) } }
    Page("Classes", "Tap one to change it", bottom = { AddBtn("Add a class") { edit(null) } }) {
        lines(d, { it.id }) { c, f, l -> Line(c["name"], join(c["name_bn"], if (c.long("fee") > 0) Fmt.tk(c.long("fee")) + " a month" else "", if (c.has("next")) "then ${c["next"]}" else "", if (!c.yes("active")) "Off" else ""), f, l, strike = !c.yes("active"), end = { IconBtn(Icons.Rounded.ArrowUpward, "Move ${c["name"]} up", C.soft) { val i = d.indexOf(c); if (i > 0) save { val o = d.toMutableList(); o.removeAt(i); o.add(i - 1, c); o.forEachIndexed { n, b -> exec("UPDATE class SET sort=? WHERE id=?", n * 10, b.id) } } } }) { edit(c) } }
    }
}
@Composable
fun EditFunds() {
    val d = live { recs("SELECT * FROM fund ORDER BY active DESC, sort, id") } ?: return Loading("Funds")
    Page("Funds", "What donations can be given for", bottom = { AddBtn("Add a fund") { editFund(null) } }) { lines(d, { it.id }) { x, f, l -> Line(x["name"], join(x["name_bn"], if (x.long("opening") != 0L) "Started with ${Fmt.tk(x.long("opening"))}" else "", if (!x.yes("active")) "Off" else ""), f, l, strike = !x.yes("active")) { editFund(x) } }; item { FundSettings() } }
}
@Composable
fun GradesPage() {
    val d = live { School.grades(this) } ?: return Loading("Grades")
    val fields = listOf(Field("letter", "Grade", required = true), Field("min_pct", "From how many percent", FT.DECIMAL, required = true), Field("point", "Point", FT.DECIMAL, required = true))
    Page("Grades and points", "From the highest down. Below the pass marks it is always F.", bottom = { AddBtn("Add a grade") { quickForm("New grade", fields, Rec()) { r -> save { save("grade", r) } } } }) {
        lines(d, { it.id }) { x, f, l -> Line(x["letter"], "From ${x["min_pct"]}%", f, l, "%.2f".format(java.util.Locale.US, x.num("point"))) { quickForm("Grade " + x["letter"], fields, x, extra = { _, close -> TextBtn("Delete this grade", C.bad, Modifier.fillMaxWidth()) { close(); save { Trash.remove(this, "grade", x.id, "Grade", x["letter"]) } } }) { r -> save { save("grade", r.with("id" to x.id)) } } } }
        item { Note("A changed scale also changes how earlier exams are shown.") }
    }
}

// ---------- school years ----------
@Composable
fun YearsPage() {
    class D(val years: List<Rec>, val now: Long)
    val d = live { D(recs("SELECT y.*, (SELECT COUNT(*) FROM enrol e WHERE e.year_id=y.id) AS n FROM year y ORDER BY y.start DESC"), School.year(this)) } ?: return Loading("School years")
    val fields = listOf(Field("name", "Name", required = true), Field("start", "First day", FT.DATE, required = true), Field("finish", "Last day", FT.DATE, required = true))
    Page("School years", "Each year keeps its own classes, rolls, attendance and results", bottom = { AddBtn("Start a new year", Icons.Rounded.EventRepeat) { Nav.go("new-year") } }) {
        lines(d.years, { it.id }) { y, f, l -> Line(y["name"], "${Fmt.date(y["start"])} to ${Fmt.date(y["finish"])}", f, l, "${y["n"]}", trailSub = if (y.id == d.now) "in use now" else "students", trailColor = if (y.id == d.now) C.good else C.ink) { quickForm("Year " + y["name"], fields, y) { r -> if (r["finish"] <= r["start"]) P.toast("The last day must come after the first") else save { save("year", r.with("id" to y.id)) } } } }
        item { Note("To look at an older year's class lists, open Students and tap the year at the top.") }
    }
}
/** Moves everybody into the new year: one page to look over, then one button. */
@Composable
fun NewYearPage(r: Route) {
    class D(val old: Rec, val students: List<Rec>, val classes: List<Rec>, val due: Int)
    val d = live(r.key) { D(byId("year", School.year(this))!!, School.studying(this), School.classes(this), 0) } ?: return Loading("New school year")
    var name by rememberSaveable { mutableStateOf("") }; var start by rememberSaveable { mutableStateOf("") }; var end by rememberSaveable { mutableStateOf("") }; var rolls by rememberSaveable { mutableStateOf("keep") }; var busy by remember { mutableStateOf(false) }; var open by rememberSaveable { mutableStateOf("") }
    val act = rememberForm(); val to = rememberForm()
    LaunchedEffect(d.old.id) { if (name.isBlank()) { start = Fmt.plusDays(d.old["finish"], 1); end = Fmt.parse(start)!!.plusYears(1).minusDays(1).toString(); name = d.old["name"].toIntOrNull()?.let { "${it + 1}" } ?: start.take(4) }
        d.students.forEach { s -> val c = d.classes.firstOrNull { it.id == s.long("class_id") }; if (s["id"] !in act) { act[s["id"]] = if (c?.has("next_id") == true) "Promoted" else "Same class"; to[s["id"]] = if (c?.has("next_id") == true) c["next_id"] else s["class_id"] } } }
    val byClass = d.students.groupBy { it["class_id"] }; fun cn(id: String) = d.classes.firstOrNull { it["id"] == id }?.get("name") ?: ""
    fun set(s: Rec, a: String) { act[s["id"]] = a; to[s["id"]] = if (a == "Promoted") d.classes.firstOrNull { it.id == s.long("class_id") }?.get("next_id").orEmpty().ifBlank { s["class_id"] } else s["class_id"] }
    val n = act.values.groupingBy { it }.eachCount()
    Page("New school year", "After ${d.old["name"]}", solid = true, bottom = { Btn("Start $name", Icons.Rounded.Check, Modifier.fillMaxWidth(), name.isNotBlank() && !busy) {
        if (end <= start || start <= d.old["start"]) { P.toast("Check the first and last day"); return@Btn }
        Over.ask("Start the year $name?", join("${n["Promoted"] ?: 0} go up a class", "${n["Same class"] ?: 0} stay", "${n["Completed"] ?: 0} complete", "${n["Left"] ?: 0} leave").replace(" · ", ", ") + ". The year ${d.old["name"]} stays as it is, and a backup is made first.", "Start $name") { busy = true
            save({ _: Long -> Nav.done(); P.toast("$name has begun") }, { busy = false }) {
                File(Data.root, "autobackup/before-year-$name-${Data.stamp()}.zip").apply { parentFile.mkdirs() }.outputStream().use { Data.export(it, false) }
                val next = HashMap<String, Long>()
                School.startYear(this, name, start, end, d.students.filter { it.has("class_id") || act[it["id"]] in setOf("Left", "Completed") }.map { s -> val a = act[s["id"]] ?: "Same class"; val c = to[s["id"]].orEmpty(); val roll = when (rolls) { "keep" -> s["roll"].toLongOrNull(); "new" -> (next[c] ?: 0L) + 1; else -> null }; if (a == "Promoted" || a == "Same class") next[c] = (next[c] ?: 0L) + 1; School.Move(s.id, a, c.toLongOrNull() ?: 0, roll) }) } } } }) {
        item { Input("Name of the year", name, { name = it }); Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Box(Modifier.weight(1f)) { DateBox("First day", start, clear = false) { start = it } }; Box(Modifier.weight(1f)) { DateBox("Last day", end, clear = false) { end = it } } }
            Text("Rolls in the new year", style = T.label, color = C.soft); Gap(6); Wrap(listOf("keep" to "Keep them", "new" to "Number again from 1", "none" to "Leave empty"), rolls) { rolls = it }; Gap(6); Section("Who goes where"); Note("Everybody goes up to the class after theirs. Open a class to change single students."); Gap(4) }
        byClass.forEach { (c, list) -> val on = open == c; item(key = "c$c") { Gap(6); val target = d.classes.firstOrNull { it["id"] == c }?.get("next_id").orEmpty(); Line(cn(c).ifBlank { "No class" }, if (target.isNotBlank()) "goes to ${cn(target)}" else "stays, unless you change it", true, !on, "${list.size}", end = { Icon(if (on) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = C.soft) }) { open = if (on) "" else c } }
            if (on) lines(list, { "s" + it.id }) { s, _, l -> val a = act[s["id"]] ?: ""; Line(s["name"], when (a) { "Promoted" -> "to " + cn(to[s["id"]].orEmpty()); "Same class" -> "stays in ${cn(c)}"; "Completed" -> "completes, joins former students"; else -> "leaves" }, false, l, trail = a, trailColor = when (a) { "Promoted" -> C.good; "Left" -> C.bad; else -> C.ink }) {
                pickFrom(s["name"], listOf("Promoted" to "Goes up a class", "Same class" to "Stays in the same class", "other" to "Goes to another class", "Completed" to "Completed", "Left" to "Leaves the madrasa"), a) { x -> if (x == "other") pickFrom("Which class?", d.classes.map { it["id"] to it["name"] }) { k -> act[s["id"]] = "Promoted"; to[s["id"]] = k } else set(s, x) } } } }
        if (d.students.isEmpty()) item { Note("There are no students yet. The new year starts empty.") }
    }
}

// ---------- backup, deleted, moved ----------
/** Shown while a restore runs. */
object Busy { var text by mutableStateOf("") }
fun restoreFrom(open: () -> java.io.InputStream) = Over.ask("Put this backup back?", "Everything in the app now is replaced by what is in the backup. A copy of what is here now is kept first, so you can go back.", "Put it back") {
    Busy.text = "Checking the backup and putting it back..."
    (scope ?: appScope).launch { val r = withContext(io) { runCatching { open().use { Data.restore(it) } } }; Busy.text = ""; r.onSuccess { Nav.reset(); P.toast("Your records are back") }.onFailure { e -> Over.ask("It was not put back", (e.message?.takeIf { it.length < 160 } ?: "This file could not be read.") + "\n\nYour records are as they were.", "All right", no = "Close") { } } }
}
@Composable
fun BackupPage() {
    val v = Data.version; class D(val last: String, val copies: List<File>)
    val d = live(v) { D(Meta.get(this, "outside_ok"), Data.copies()) } ?: return Loading("Backup and restore")
    Page("Backup and restore") {
        item { Card { Text("Daily copy outside the app", style = T.title); Gap(4)
                Text(if (P.folderName.isBlank()) "Choose a folder once, like Documents. The app then saves a full backup there each day you use it, and it stays even if the app or this phone's data is removed." else "A full backup with photos goes to ${P.folderName} each day you use the app, and the newest 14 stay there." + if (d.last.isNotBlank()) " The last one: ${Fmt.date(d.last)}." else "", style = T.body, color = C.soft); Gap(12)
                SoftBtn(if (P.folderName.isBlank()) "Choose a folder" else "Change the folder", Icons.Rounded.CreateNewFolder, Modifier.fillMaxWidth()) { P.chooseFolder() } }; Gap(12)
            Btn("Save a backup now", Icons.Rounded.SaveAlt, Modifier.fillMaxWidth()) { P.saveBackup() }; Note("Save it to Google Drive, so your records are safe even if the phone is lost."); Gap(6)
            SoftBtn("Restore a backup", Icons.Rounded.SettingsBackupRestore, Modifier.fillMaxWidth()) { P.openBackup() }; Note("Backups made with SYED Madrasa, the old app, work too."); Section("Copies on this phone") }
        if (d.copies.isEmpty()) item { Note("The app keeps a copy of each of the last 14 days here. The first one comes once you have some records.") }
        lines(d.copies.take(24)) { f, a, l -> val n = f.name.removeSuffix(".zip"); Line(when { n.startsWith("daily-") -> Fmt.date(n.removePrefix("daily-")); n.startsWith("before-restore") -> "Before a restore"; n.startsWith("before-year") -> "Before a new school year"; else -> n }, join(if (n.startsWith("daily-")) "Daily copy" else Fmt.date(Regex("\\d{4}-\\d\\d-\\d\\d").find(n)?.value ?: ""), "${maxOf(1, f.length() / 1024)} KB"), a, l, end = { TextBtn("Put back") { restoreFrom { f.inputStream() } } }) }
    }
}
@Composable
fun TrashPage() {
    val d = live { recs("SELECT id,at,what,title FROM trash ORDER BY id DESC") } ?: return Loading("Recently deleted")
    Page("Recently deleted", "Kept for 90 days, with everything that belonged to it") {
        if (d.isEmpty()) item { Empty("Nothing was deleted.", Icons.Rounded.RestoreFromTrash) }
        lines(d, { it.id }) { x, f, l -> Line(x["title"], join(x["what"], "deleted " + Fmt.date(x["at"])), f, l, end = { TextBtn("Put back") { save({ _: Unit -> P.toast("Put back") }) { Trash.putBack(this, x.id) } } }) }
    }
}
@Composable
fun MovedPage() {
    val d = live { Meta.get(this, "moved") } ?: return Loading()
    val o = runCatching { JSONObject(d) }.getOrNull() ?: JSONObject(); val c = o.optJSONObject("counts") ?: JSONObject()
    Page("Your records are here", "Everything from SYED Madrasa came over") {
        item { Note("The old files are still kept on this phone, untouched."); Gap(10) }
        lines(c.keys().asSequence().toList().sortedBy { Legacy.names.indexOf(it).let { i -> if (i < 0) 99 else i } }) { k, f, l -> Line(k, "", f, l, c.optString(k)) }
        val notes = o.optString("notes").lines().filter { it.isNotBlank() }
        if (notes.isNotEmpty()) { item { Section("Please look at these") }; item { Card { notes.forEachIndexed { i, n -> if (i > 0) Gap(12); Text(n, style = T.body) } } } }
        item { Section("What is new"); listOf("Each school year keeps its own classes, rolls and results.", "Fees that were not paid add up month after month.", "Every fund shows what it has left.", "Deleted things can be put back for 90 days.").forEach { Row(Modifier.padding(vertical = 5.dp)) { Icon(Icons.Rounded.Check, null, tint = C.good, modifier = Modifier.size(20.dp)); GapW(10); Text(it, style = T.body) } }; Gap(16); Btn("Go on", modifier = Modifier.fillMaxWidth()) { Nav.back() } }
    }
}
