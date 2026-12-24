package bd.shad.madrasa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import bd.shad.madrasa.data.*
import bd.shad.madrasa.paper.Papers

val studentFields = listOf(
    Field("photo", "Photo", FT.PHOTO), Field("name", "Name", required = true), Field("name_bn", "Name in Bangla", hint = "বাংলায় নাম", help = "For marksheets, ID cards and other papers in Bangla"),
    Field("class_id", "Class", FT.REF, ref = "class", required = true), Field("roll", "Roll", FT.NUMBER, hint = "Leave empty if there is none"), Field("stay", "Stays", FT.CHOICE, Opts.stay, default = { "Day student" }),
    Field("own_fee", "Monthly fee", FT.MONEY, hint = "As set for the class", help = "Write 0 if this student studies free. A new amount counts from this month on; older months stay as they were."),
    Field("father", "Father's name", head = "Family"), Field("mother", "Mother's name"), Field("phone", "Guardian's phone", FT.PHONE), Field("phone2", "Another phone", FT.PHONE), Field("guardian", "Guardian, if not the father"), Field("relation", "Guardian is the", FT.CHOICE, Opts.relation), Field("address", "Address", FT.MULTI),
    Field("dob", "Date of birth", FT.DATE, head = "More"), Field("blood", "Blood group", FT.CHOICE, Opts.blood), Field("admitted", "Admitted on", FT.DATE, default = { Fmt.today() }), Field("status", "Status", FT.CHOICE, Opts.status, default = { "Studying" }), Field("left_on", "Left on", FT.DATE, showIf = { it["status"] != "Studying" }), Field("notes", "Notes", FT.MULTI))
val studentPrint: List<Pair<String, (Rec) -> String>> = listOf("Roll" to { r -> r["roll"] }, "Name" to { r -> r["name"] }, "Class" to { r -> r["cls"] }, "Father" to { r -> r["father"] }, "Phone" to { r -> r["phone"] }, "Stays" to { r -> r["stay"] })

@Composable
fun StudentLine(s: Rec, f: Boolean, l: Boolean, trail: String = "", color: Color = Color.Unspecified, sub: String = join(s["cls"], if (s.has("roll")) "Roll " + s["roll"] else ""), end: (@Composable () -> Unit)? = null, onClick: () -> Unit) = Line(s["name"], sub, f, l, trail, color, lead = { Avatar(s["photo"], s["name"]) }, end = end, onClick = onClick)

/** The students tab: everybody of the year, by class. Also shows older years and who left. */
@Composable
fun StudentsPage(root: Boolean) {
    var q by rememberSaveable { mutableStateOf("") }; var cls by rememberSaveable { mutableStateOf("") }; var year by rememberSaveable { mutableStateOf(0L) }
    class D(val list: List<Rec>, val classes: List<Rec>, val years: List<Rec>, val year: Rec?, val now: Long, val total: Int, val gone: Long, val noClass: Int)
    val d = live(q, cls, year) {
        val now = School.year(this); val y = if (year == 0L) now else year
        val all = when (cls) { "left" -> recs("${School.STUDENT} WHERE s.status<>'Studying' ORDER BY s.left_on DESC, s.name", y); else -> if (y == now) School.studying(this, 0, y) else recs("${School.STUDENT} WHERE e.id IS NOT NULL${School.BY_ROLL}", y) }
        val t = q.trim(); val digits = Fmt.enDigits(t)
        D(all.filter { (cls.isBlank() || cls == "left" || it["class_id"] == cls || (cls == "none" && !it.has("class_id"))) && (t.isBlank() || listOf("name", "name_bn", "father", "guardian", "address").any { k -> it[k].contains(t, true) } || it["roll"] == digits || (digits.length > 3 && (it["phone"] + " " + it["phone2"]).contains(digits))) },
            School.usedClasses(this, y), School.years(this), byId("year", y), now, all.size, long("SELECT COUNT(*) FROM student WHERE status<>'Studying'"), all.count { !it.has("class_id") })
    } ?: return Loading("Students", root)
    val old = d.year != null && d.year.id != d.now
    Page("Students", join("${d.total} " + (if (cls == "left") "who left" else if (d.total == 1) "student" else "students"), "Year " + (d.year?.get("name") ?: "")), root, actions = {
        if (d.years.size > 1) TextBtn(d.year?.get("name") ?: "") { pickFrom("Which school year?", d.years.map { it["id"] to it["name"] + if (it.id == d.now) " (now)" else "" }, d.year?.get("id") ?: "") { year = it.toLong(); cls = "" } }
        if (d.list.isNotEmpty()) IconBtn(Icons.Rounded.Print, "Print this list") { Papers.go { table(this, "Students", studentPrint, d.list, d.classes.firstOrNull { it["id"] == cls }?.let { Papers.cls(this, it) } ?: "") } }
    }, bottom = if (old) null else ({ AddBtn("Add student") { Nav.go("student-form", "class_id" to cls.toLongOrNull()) } })) {
        if (old) item { Card(Modifier.padding(bottom = 12.dp), color = C.brassSoft) { Text("This is the school year ${d.year!!["name"]}, as it was. New records go into the year in use.", style = T.small); TextBtn("Back to this year") { year = 0; cls = "" } } }
        if (d.total > 8 || q.isNotBlank()) item(key = "s") { Search(q, { q = it }, "Name, roll, father or phone") }
        if (d.classes.isNotEmpty() || d.gone > 0) item(key = "c") { Chips(listOf("" to "All") + d.classes.map { it["id"] to "${it["name"]}  ${it["n"]}" } + (if (d.noClass > 0 && !old) listOf("none" to "No class  ${d.noClass}") else emptyList()) + (if (d.gone > 0) listOf("left" to "Left") else emptyList()), cls, Modifier.padding(bottom = 12.dp)) { cls = it } }
        if (d.total == 0 && q.isBlank()) item { Empty("Add your students once. Attendance, fees, hifz, marksheets and ID cards all use this list.", Icons.Rounded.School) }
        else if (d.list.isEmpty()) item { Empty("Nobody matches.", Icons.Rounded.SearchOff) }
        lines(d.list, { it.id }) { s, f, l -> StudentLine(s, f, l, if (s["status"] != "Studying") s["status"] else "", sub = join(s["cls"], if (s.has("roll")) "Roll " + s["roll"] else "", if (s["stay"] != "Day student") s["stay"] else "")) { Nav.go("student", "id" to s.id) } }
    }
}

@Composable
fun StudentPage(r: Route) {
    val id = r.id()
    class D(val s: Rec?, val shown: List<Pair<String, String>>, val due: Long, val att: School.Att, val hifz: Int, val years: List<Rec>, val exams: List<Triple<String, String, Long>>, val loans: List<Rec>, val certs: List<Rec>)
    val d = live(id) {
        val s = School.student(this, id); val y = byId("year", School.year(this))!!
        D(s, if (s == null) emptyList() else studentFields.filter { it.type != FT.PHOTO && it.key !in setOf("name", "class_id", "roll", "status") }.map { f -> f.label to if (f.key == "own_fee") (if (s.long("fee") > 0) Fmt.tk(s.long("fee")) + (if (!s.has("own_fee")) " (as the class)" else "") else "Free") else show(this, f, s[f.key]) }.filter { it.second.isNotBlank() },
            Money.dueOf(this, id), School.attendanceOf(this, id, y["start"], y["finish"]), if (s != null && (s["cls_kind"] == "hifz" || School.hifzDone(this, id) > 0 || long("SELECT COUNT(*) FROM hifz_log WHERE student_id=?", id) > 0)) School.hifzDone(this, id) else -1,
            recs("SELECT e.*, y.name AS year, c.name AS cls FROM enrol e JOIN year y ON y.id=e.year_id JOIN class c ON c.id=e.class_id WHERE e.student_id=? ORDER BY y.start DESC", id),
            recs("SELECT DISTINCT x.id, x.name, b.class_id, y.name AS year FROM mark m JOIN exam_subject b ON b.id=m.subject_id JOIN exam x ON x.id=b.exam_id JOIN year y ON y.id=x.year_id WHERE m.student_id=? ORDER BY x.id DESC LIMIT 12", id).map { x ->
                val res = School.results(this, x.id, x.long("class_id")).first { it.student.id == id }; Triple(x["name"] + " · " + x["year"], when (res.state) { "pass" -> "GPA %.2f · ".format(java.util.Locale.US, res.gpa) + "place ${res.position}"; "fail" -> "Failed"; else -> "Marks missing" }, x.id) },
            recs("${"SELECT l.*, b.title AS book FROM loan l JOIN book b ON b.id=l.book_id"} WHERE l.student_id=? AND l.returned='' ORDER BY l.due", id), recs("SELECT * FROM certificate WHERE student_id=? ORDER BY id DESC", id))
    } ?: return Loading()
    val s = d.s ?: return Page("Not here any more") { item { Note("This student was deleted. Look in Settings, Recently deleted.") } }
    Page(s["name"], join(s["cls"].ifBlank { "Not in a class this year" }, if (s.has("roll")) "Roll " + s["roll"] else "", if (s["status"] != "Studying") s["status"] + (if (s.has("left_on")) " " + Fmt.date(s["left_on"]) else "") else ""), actions = {
        IconBtn(Icons.Rounded.Edit, "Edit") { Nav.go("student-form", "id" to id) }
        IconBtn(Icons.Rounded.MoreVert, "More") { studentMore(s) }
    }) {
        item { Row(Modifier.padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) { Avatar(s["photo"], s["name"], 96.dp); GapW(16); Column { if (s.has("name_bn")) Text(s["name_bn"], style = T.title); if (s.has("father")) Text("Father: " + s["father"], style = T.small, color = C.soft)
            if (s.has("phone")) Row(Modifier.padding(top = 6.dp)) { SoftBtn("Call", Icons.Rounded.Call) { P.call(s["phone"]) }; GapW(8); SoftBtn("Message", Icons.Rounded.Sms) { P.sms(listOf(s["phone"]), "") } } } } }
        item {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Fact(if (d.due > 0) Fmt.tk(d.due) else "Clear", if (d.due > 0) "owed" else "no fees owed", Modifier.weight(1f).fillMaxHeight(), if (d.due > 0) C.bad else C.good) { Nav.go("fee-student", "id" to id) }
                Fact(if (d.att.days == 0) "None" else "${d.att.pct}%", if (d.att.days == 0) "attendance yet" else "present this year", Modifier.weight(1f).fillMaxHeight()) { Nav.go("attendance-student", "id" to id) }
                if (d.hifz >= 0) Fact("${d.hifz}", "of 30 paras", Modifier.weight(1f).fillMaxHeight()) { Nav.go("hifz-student", "id" to id) }
            }; Gap(10)
            Acts(listOf(Act("Take a fee", Icons.Rounded.Payments) { payFee(id) }, Act("ID card", Icons.Rounded.Badge) { Papers.go { idCards(this, listOf(s), false) } },
                Act("Certificate", Icons.Rounded.WorkspacePremium) { Nav.go("form", "kind" to "certificate", "student_id" to id) }, Act("Print details", Icons.Rounded.Print) { Papers.go { student(this, s) } }))
        }
        item { Section("Details"); Card(pad = 4) { d.shown.forEach { (l, v) -> Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp)) { Text(l, style = T.small, color = C.soft); Text(v, style = T.body) } } } }
        if (d.exams.isNotEmpty()) { item { Section("Exams") }; lines(d.exams) { x, f, l -> Line(x.first, x.second, f, l) { Nav.go("results", "id" to x.third) } } }
        if (d.loans.isNotEmpty()) { item { Section("Library books at home") }; lines(d.loans) { x, f, l -> Line(x["book"], "Bring back by " + Fmt.date(x["due"]), f, l, if ((Fmt.daysUntil(x["due"]) ?: 0) < 0) "Late" else "", C.bad) { Nav.go("record", "kind" to "book", "id" to x["book_id"]) } } }
        if (d.certs.isNotEmpty()) { item { Section("Certificates") }; lines(d.certs) { x, f, l -> Line(x["kind"], join("No. " + x["no"], Fmt.date(x["date"])), f, l) { Nav.go("record", "kind" to "certificate", "id" to x.id) } } }
        if (d.years.size > 1) { item { Section("Year by year") }; lines(d.years) { x, f, l -> Line("${x["year"]} · ${x["cls"]}", join(if (x.has("roll")) "Roll " + x["roll"] else "", x["outcome"]), f, l) } }
    }
}
private fun studentMore(s: Rec) = Over.sheet { close ->
    Text(s["name"], style = T.title, modifier = Modifier.padding(horizontal = 20.dp)); Gap(8)
    Column(Modifier.padding(horizontal = 14.dp)) {
        if (s["status"] == "Studying") { Line("Left the madrasa", "Goes off the class list; every record stays", true, false) { close(); save { School.saveStudent(this, Rec("id" to s.id, "status" to "Left", "left_on" to Fmt.today())) } }
            Line("Completed", "Also joins the former students", false, false) { close(); save { School.saveStudent(this, Rec("id" to s.id, "status" to "Completed", "left_on" to Fmt.today())); School.toAlumni(this, s.id, School.year(this)) } } }
        else Line("Studies here again", "Back on the class list", true, false) { close(); save { School.saveStudent(this, Rec("id" to s.id, "status" to "Studying")); Money.writeMonths(this) } }
        Line("Delete", "Only for somebody added by mistake", false, true) { close(); work({ n: Long -> Over.ask("Delete ${s["name"]}?", if (n > 0) "This student has $n saved entries: fees, attendance, marks or lessons. Deleting takes them away too, also from the accounts of past months. If the student has gone, choose Left instead." else "You can put it back for 90 days in Settings, Recently deleted.", if (n > 0) "Delete everything" else "Delete", danger = true,
            other = if (n > 0 && s["status"] == "Studying") "Mark as left instead" to { save { School.saveStudent(this, Rec("id" to s.id, "status" to "Left", "left_on" to Fmt.today())) } } else null) { save({ _: Unit -> Nav.done(); P.toast("Deleted. It can be put back in Settings.") }) { Trash.remove(this, "student", s.id, "Student", s["name"]) } } }) {
            listOf("pay", "att_mark", "mark", "hifz_log").sumOf { long("SELECT COUNT(*) FROM $it WHERE student_id=?", s.id) } } }
    }; Gap(18)
}

@Composable
fun StudentForm(r: Route) {
    val id = r.id(); val v = rememberForm(); val start = rememberForm(); var ready by rememberSaveable { mutableStateOf(false) }; var errors by remember { mutableStateOf(emptyMap<String, String>()) }; var busy by remember { mutableStateOf(false) }
    class D(val first: Map<String, String>, val classes: List<Rec>)
    val d = live(r.key) {
        val s = if (id != 0L) School.student(this, id) else null
        val first = if (s != null) toForm(studentFields, s) + ("own_fee" to if (s.has("own_fee")) Fmt.typed(s.long("own_fee")) else "") else studentFields.associate { f -> f.key to (f.default?.invoke(this) ?: "") } + r.args
        D(first, School.classes(this))
    }
    LaunchedEffect(d) { if (d != null && !ready) { v.putAll(d.first); start.putAll(d.first); ready = true } }
    if (d == null || !ready) return Loading(if (id == 0L) "New student" else "Edit student")
    DisposableEffect(Unit) { val g = { studentFields.all { (v[it.key] ?: "") == (start[it.key] ?: "") } }; Nav.guard = g; onDispose { if (Nav.guard === g) Nav.guard = null } }
    fun store(rec: Rec, again: Boolean) { if (busy) return; busy = true
        save({ nid: Long -> if (again) { P.toast("Saved"); Nav.swap("student-form", "class_id" to v["class_id"]) } else if (id == 0L) Nav.swap("student", "id" to nid) else Nav.done() }, { busy = false }) { School.saveStudent(this, rec).also { Money.feeChanged(this, it) } } }
    fun go(again: Boolean) {
        errors = problems(studentFields, v); if (errors.isNotEmpty()) { P.toast("Look at the boxes in red"); return }
        val rec = fromForm(studentFields, v).with(*(if (id != 0L) arrayOf<Pair<String, Any?>>("id" to id) else emptyArray()))
        work({ who: String -> if (who.isBlank()) store(rec, again) else Over.ask("Roll ${rec["roll"]} is taken", "$who has this roll in the same class. Save it anyway?", "Save anyway", no = "Change the roll") { store(rec, again) } }) { if (rec.long("roll") > 0) School.rollTaken(this, rec.long("class_id"), rec.long("roll"), id) else "" }
    }
    Page(if (id == 0L) "New student" else "Edit student", solid = true, bottom = { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { if (id == 0L) SoftBtn("Save and add another", modifier = Modifier.weight(1f).heightIn(min = 52.dp)) { go(true) }; Btn("Save", Icons.Rounded.Check, Modifier.weight(1f)) { go(false) } } }) {
        item(key = "form") { FormFields(r.key, studentFields, v, errors, mapOf("class" to d.classes.map { it["id"] to it["name"] })) { errors = errors - it } }
    }
}

// ---------- attendance ----------
@Composable
fun AttendancePage(r: Route) {
    var date by rememberSaveable { mutableStateOf(r["date"].ifBlank { Fmt.today() }) }; var cls by rememberSaveable { mutableStateOf(r["class"]) }
    class D(val classes: List<Rec>, val cls: Long, val list: List<Rec>, val marks: Map<Long, String>?, val taken: Set<Long>, val off: String)
    val d = live(date, cls) {
        val y = School.yearOf(this, date); val cs = School.usedClasses(this, y); val taken = query("SELECT class_id FROM att_day WHERE date=?", listOf(date)) { it.long(0) }.toSet()
        val c = cls.toLongOrNull()?.takeIf { x -> cs.any { it.id == x } } ?: (cs.firstOrNull { it.id !in taken } ?: cs.firstOrNull())?.id ?: 0
        val m = School.attendance(this, date, c)
        val list = School.studying(this, c, y).filter { !it.has("admitted") || it["admitted"] <= date || m?.containsKey(it.id) == true }
        val extra = m?.keys?.filter { k -> list.none { it.id == k } }?.mapNotNull { School.student(this, it, y) } ?: emptyList() // left or moved since
        D(cs, c, list + extra, m, taken, Meta.get(this, "off_day"))
    } ?: return Loading("Attendance")
    // taps show at once; the day is written as a whole after each tap
    val now = remember(d.cls, date) { mutableStateMapOf<Long, String>() }
    LaunchedEffect(d) { d.list.forEach { now[it.id] = d.marks?.get(it.id) ?: "P" } }
    fun store() { val all = d.list.associate { it.id to (now[it.id] ?: "P") }; val c = d.cls; val day = date; cls = c.toString(); save { School.saveAttendance(this, day, c, all) } }
    val future = date > Fmt.today(); val next = d.classes.firstOrNull { it.id !in d.taken && it.id != d.cls }
    Page("Attendance", actions = { if (d.cls != 0L) IconBtn(Icons.Rounded.Print, "Print this month") { val c = d.cls; val m = date.take(7); Papers.go { attendanceMonth(this, m, c) } } },
        solid = d.marks == null, bottom = if (d.list.isNotEmpty() && d.marks == null && !future) ({ Btn("Everybody else is present: save", Icons.Rounded.DoneAll, Modifier.fillMaxWidth()) { store() } })
            else if (d.marks != null && next != null) ({ AddBtn("Next: ${next["name"]}", Icons.AutoMirrored.Rounded.ArrowForward) { cls = next["id"] } }) else null) {
        item(key = "day") { Stepper(Fmt.date(date), join(if (date == Fmt.today()) "Today" else "", Fmt.dayName(date), if (Fmt.dayName(date) == d.off) "Weekly holiday" else ""), "Day before", "Next day", { date = Fmt.plusDays(date, -1) }, { date = Fmt.plusDays(date, 1) }, date < Fmt.today()) { pickDate(date) { date = it } } }
        if (d.classes.isEmpty()) item { Empty("Add students first. Attendance uses the students list.", Icons.Rounded.FactCheck, "Go to students") { Nav.pick(Tab.STUDENTS) } }
        else item(key = "cls") { Chips(d.classes.map { it["id"] to it["name"] + if (it.id in d.taken) "  ✓" else "" }, d.cls.toString(), Modifier.padding(bottom = 12.dp)) { cls = it } }
        if (d.list.isNotEmpty() && !future) {
            item(key = "sum") { val n = d.list.groupingBy { now[it.id] ?: "P" }.eachCount(); Facts(Triple("${n["P"] ?: 0}", "present", C.good), Triple("${n["A"] ?: 0}", "absent", C.bad), Triple("${n["L"] ?: 0}", "on leave", C.warn)); Gap(4)
                Note(if (d.marks == null) "Not saved yet for this day. Mark who is away, then save." else "Saved. A tap on a mark changes it."); Gap(6) }
            lines(d.list, { it.id }) { s, f, l -> Line(s["name"], if (s.has("roll")) "Roll " + s["roll"] else "", f, l, lead = { Avatar(s["photo"], s["name"]) }, end = { PAL(now[s.id] ?: "P", s["name"]) { now[s.id] = it; if (d.marks != null) store() } }) }
            if (d.marks != null) item(key = "after") { Gap(14); val away = d.list.filter { now[it.id] == "A" && it.has("phone") }
                Acts(listOfNotNull(if (away.isNotEmpty()) Act("Text ${away.size} absent", Icons.Rounded.Sms) { work({ n: String -> P.sms(away.map { it["phone"] }, "Assalamu alaikum. Your child was absent from $n on ${Fmt.date(date)}.") }) { Papers.madrasa(this) } } else null,
                    Act("Undo this day", Icons.Rounded.Undo) { Over.ask("Take back this day?", "The attendance of this class on ${Fmt.date(date)} will be empty again, as if it was not taken.", "Take back", danger = true) { val c = d.cls; val day = date; save { School.clearAttendance(this, day, c) } } })) }
        }
    }
}
/** Present, absent, leave: three keys side by side, so one tap is always enough. */
@Composable
private fun PAL(on: String, who: String, set: (String) -> Unit) = Row(Modifier.clip(R14).background(C.sunk).padding(3.dp)) {
    listOf(Triple("P", "present", C.good), Triple("A", "absent", C.bad), Triple("L", "on leave", C.warn)).forEach { (k, w, c) -> Box(Modifier.size(42.dp, 40.dp).clip(R14).background(if (on == k) c else Color.Transparent).clickable { set(k) }.semantics { contentDescription = "$who $w" + if (on == k) ", chosen" else "" }, contentAlignment = Alignment.Center) { Text(k, style = T.head, color = if (on == k) (if (C.dark) C.bg else Color.White) else C.soft) } }
}
@Composable
fun AttendanceStudent(r: Route) {
    val id = r.id(); var month by rememberSaveable { mutableStateOf(Fmt.thisMonth()) }
    class D(val s: Rec, val days: Map<String, String>, val y: School.Att, val m: School.Att)
    val d = live(month) { val y = byId("year", School.year(this))!!; D(School.student(this, id)!!, query("SELECT d.date,m.state FROM att_mark m JOIN att_day d ON d.id=m.day_id WHERE m.student_id=? AND d.date LIKE ?", listOf(id, "$month%")) { it.str(0)!! to it.str(1)!! }.toMap(), School.attendanceOf(this, id, y["start"], y["finish"]), School.attendanceOf(this, id, "$month-01", "$month-31")) } ?: return Loading("Attendance")
    Page("Attendance", d.s["name"]) {
        item { MonthBar(month) { month = it }; Facts(Triple("${d.m.present}", "present", C.good), Triple("${d.m.absent}", "absent", C.bad), Triple("${d.m.leave}", "on leave", C.warn)); Gap(12)
            Card { Row { Fmt.daysEn.forEach { Text(it.take(2), style = T.tiny, color = C.soft, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) } }; Gap(6)
                val lead = Fmt.weekday("$month-01"); val n = Fmt.daysIn(month)
                (0 until (lead + n + 6) / 7).forEach { w -> Row { (0..6).forEach { c -> val x = w * 7 + c - lead + 1; val st = d.days["$month-" + x.toString().padStart(2, '0')]
                    Box(Modifier.weight(1f).padding(2.dp).height(40.dp).clip(R14).background(when (st) { "P" -> C.good.copy(alpha = .18f); "A" -> C.bad.copy(alpha = .22f); "L" -> C.warn.copy(alpha = .22f); else -> Color.Transparent }), contentAlignment = Alignment.Center) { if (x in 1..n) Text("$x", style = T.small, color = when (st) { "A" -> C.bad; "L" -> C.warn; "P" -> C.ink; else -> C.soft }) } } } } }
            Note("This school year: ${d.y.present} of ${d.y.days} days present" + if (d.y.days > 0) ", ${d.y.pct}%." else ".") }
    }
}

// ---------- guardians ----------
@Composable
fun GuardiansPage() {
    var q by rememberSaveable { mutableStateOf("") }; var cls by rememberSaveable { mutableStateOf("") }
    class D(val list: List<Rec>, val classes: List<Rec>, val all: Int)
    val d = live(q, cls) { val a = School.studying(this, cls.toLongOrNull() ?: 0); D(a.filter { q.isBlank() || listOf("name", "father", "guardian", "phone", "phone2").any { k -> it[k].contains(Fmt.enDigits(q.trim()), true) || it[k].contains(q.trim(), true) } }, School.usedClasses(this), a.size) } ?: return Loading("Guardians")
    val phones = d.list.map { it["phone"] }.filter { it.isNotBlank() }.distinct()
    Page("Guardians", "Call or text the parents", bottom = if (phones.isNotEmpty()) ({ AddBtn("Text ${phones.size}", Icons.Rounded.Sms) { textMany(phones) } }) else null) {
        item(key = "s") { Search(q, { q = it }, "Name or phone") }
        if (d.classes.size > 1) item(key = "c") { Chips(listOf("" to "All") + d.classes.map { it["id"] to it["name"] }, cls, Modifier.padding(bottom = 12.dp)) { cls = it } }
        if (d.list.isEmpty()) item { Empty(if (d.all == 0) "Guardians come from each student's details." else "Nobody matches.", Icons.Rounded.ContactPhone) }
        lines(d.list, { it.id }) { s, f, l -> Line(s["guardian"].ifBlank { s["father"] }.ifBlank { "Guardian of " + s["name"] }, join(s["name"], s["cls"], s["phone"].ifBlank { "No phone saved" }), f, l, end = if (s.has("phone")) ({ Row { IconBtn(Icons.Rounded.Sms, "Text the guardian of ${s["name"]}", C.lapisText) { P.sms(listOf(s["phone"]), "") }; IconBtn(Icons.Rounded.Call, "Call the guardian of ${s["name"]}", C.lapisText) { P.call(s["phone"]) } } }) else null) { Nav.go("student", "id" to s.id) } }
    }
}
fun textMany(phones: List<String>, first: String = "Assalamu alaikum. ") = Over.sheet { close -> var t by remember { mutableStateOf(first) }
    SheetBody("Text ${phones.size} guardians", "Your messages app opens with the numbers filled in. Check it there and press send.", foot = { Btn("Open messages", Icons.Rounded.Sms, Modifier.fillMaxWidth()) { close(); P.sms(phones, t) } }) { Input("Message", t, { t = it }, lines = 4) } }

@Composable
fun IdCardsPage() {
    var who by rememberSaveable { mutableStateOf("students") }; var cls by rememberSaveable { mutableStateOf("") }
    class D(val people: List<Rec>, val classes: List<Rec>, val valid: String)
    val d = live(who, cls) { D(if (who == "staff") recs("SELECT * FROM staff WHERE status='Working' ORDER BY name") else School.studying(this, cls.toLongOrNull() ?: 0), School.usedClasses(this), Meta.get(this, "p_idValid").ifBlank { byId("year", School.year(this))!!["finish"] }) } ?: return Loading("ID cards")
    val without = d.people.filter { !it.has("photo") }
    Page("ID cards", "10 on each A4 page, ready to cut") {
        item { Chips(listOf("students" to "Students", "staff" to "Staff"), who, Modifier.padding(bottom = 10.dp)) { who = it }
            if (who == "students" && d.classes.size > 1) Chips(listOf("" to "All classes") + d.classes.map { it["id"] to "${it["name"]}  ${it["n"]}" }, cls, Modifier.padding(bottom = 14.dp)) { cls = it }
            DateBox("Valid till", d.valid) { x -> save { Meta.set(this, "p_idValid", x) } }
            Card { Text("${d.people.size} cards", style = T.figure); Note(if (without.isEmpty()) "Everybody has a photo." else "${without.size} have no photo yet. Tap a name below to add one.") }; Gap(14)
            Btn("Print the cards", Icons.Rounded.Print, Modifier.fillMaxWidth(), d.people.isNotEmpty()) { val staff = who == "staff"; Papers.go { idCards(this, d.people, staff) } }; Note("In the print window you can also choose Save as PDF.") }
        if (without.isNotEmpty()) { item { Section("Without a photo") }; lines(without, { it.id }) { s, f, l -> Line(s["name"], s["cls"].ifBlank { s["role"] }, f, l, lead = { Avatar("", s["name"]) }) { if (who == "staff") Nav.go("form", "kind" to "staff", "id" to s.id) else Nav.go("student-form", "id" to s.id) } } }
    }
}
