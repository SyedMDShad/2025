package bd.shad.madrasa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import bd.shad.madrasa.data.*
import bd.shad.madrasa.paper.Papers

@Composable
fun HifzPage() {
    var show by rememberSaveable { mutableStateOf("today") }
    class D(val list: List<Rec>, val today: Map<Long, Rec>)
    val d = live { D(School.hifzStudents(this), recs("SELECT * FROM hifz_log WHERE date=? ORDER BY id", Fmt.today()).associateBy { it.long("student_id") }) } ?: return Loading("Hifz")
    val left = d.list.count { it.id !in d.today }
    Page("Hifz", if (d.list.isEmpty()) "" else "${d.list.size} students", actions = { if (d.list.isNotEmpty()) IconBtn(Icons.Rounded.Print, "Print everybody's progress") { Papers.go { hifzAll(this, d.list) } } }) {
        if (d.list.isEmpty()) item { Empty("Add students and choose a hifz class for them. Each one then gets a page with 30 paras and daily lessons.", Icons.Rounded.AutoStories) }
        else {
            item { val done = d.list.sumOf { it.int("done") }; Facts(Triple("${d.list.size - left} of ${d.list.size}", "heard today", if (left == 0) C.good else null), Triple("%.1f".format(java.util.Locale.US, done.toDouble() / d.list.size), "paras on average", null), Triple("${d.list.count { it.int("done") >= 30 }}", "finished hafez", null)); Gap(12)
                Chips(listOf("today" to "Today's lessons", "progress" to "Progress"), show, Modifier.padding(bottom = 12.dp)) { show = it } }
            if (show == "today") lines(d.list.sortedBy { it.id in d.today }, { it.id }) { s, f, l -> val x = d.today[s.id]
                Line(s["name"], if (x != null) lesson(x).ifBlank { "Heard" } else if (s.has("last_sabaq")) "Last: ${s["last_sabaq"]}, ${Fmt.dateShort(s["last_date"])}" else "No lesson written yet", f, l, if (x != null) x["grade"].ifBlank { "Done" } else "", C.good, lead = { Avatar(s["photo"], s["name"]) }, end = if (x == null) ({ TextBtn("Write") { writeLesson(s, null) } }) else null) { if (x != null) writeLesson(s, x) else Nav.go("hifz-student", "id" to s.id) } }
            else lines(d.list, { it.id }) { s, f, l -> Line(s["name"], join("${minOf(30, s.int("done"))} of 30 paras", if (s.has("hifz_para")) "now on para ${s["hifz_para"]}" else ""), f, l, lead = { Avatar(s["photo"], s["name"]) }, end = { Box(Modifier.width(84.dp)) { Bar(s.int("done") / 30f) } }) { Nav.go("hifz-student", "id" to s.id) } }
        }
    }
}
fun lesson(l: Rec) = join(if (l.has("sabaq")) "Sabaq ${l["sabaq"]}" else "", if (l.has("sabqi")) "Sabqi ${l["sabqi"]}" else "", if (l.has("manzil")) "Manzil ${l["manzil"]}" else "", if (l.int("mistakes") > 0) "${l["mistakes"]} mistakes" else "", l["note"])

@Composable
fun HifzStudent(r: Route) {
    val id = r.id(); var limit by rememberSaveable { mutableStateOf(40) }
    class D(val s: Rec, val done: Int, val paras: Map<Int, Int>, val logs: List<Rec>, val n: Long)
    val d = live(limit) { D(School.student(this, id)!!, School.hifzDone(this, id), School.paras(this, id), recs("SELECT * FROM hifz_log WHERE student_id=? ORDER BY date DESC, id DESC LIMIT $limit", id), long("SELECT COUNT(*) FROM hifz_log WHERE student_id=?", id)) } ?: return Loading()
    val s = d.s; val marked = d.paras.count { it.value == 2 }
    Page(s["name"], "Hifz", actions = { IconBtn(Icons.Rounded.Print, "Print the hifz report") { Papers.go { hifzStudent(this, s) } }; IconBtn(Icons.Rounded.Person, "Student page") { Nav.go("student", "id" to id) } }, bottom = { AddBtn("Write a lesson", Icons.Rounded.EditNote) { writeLesson(s, null) } }) {
        item { Card { Row(verticalAlignment = Alignment.Bottom) { Text("${d.done}", style = T.display); GapW(8); Text("of 30 paras", style = T.body, color = C.soft, modifier = Modifier.padding(bottom = 6.dp).weight(1f)); TextBtn("Details") { hifzDetails(s) } }; Gap(8); Bar(d.done / 30f)
            Note(join(if (s.has("hifz_para")) "Now on para ${s["hifz_para"]}" + (if (s.has("hifz_page")) ", page ${s["hifz_page"]}" else "") else "", if (s.has("hifz_teacher")) "Teacher ${s["hifz_teacher"]}" else "", if (s.has("hifz_start")) "since ${Fmt.date(s["hifz_start"])}" else "").ifBlank { "Tap a para when it is being learned, and again when it is memorised." })
            if (s.has("hifz_note")) Text(s["hifz_note"], style = T.body) } }
        if (s.int("hifz_count") > marked) item { Card(Modifier.padding(top = 10.dp), color = C.brassSoft) { val n = s.int("hifz_count"); Text("$n paras were saved as a number before. Which ones?", style = T.head); Gap(10)
            Acts(listOf(Act("Para 1 to $n", Icons.Rounded.ArrowUpward) { fill(id, 1..n) }, Act("Para 30 down to ${31 - n}", Icons.Rounded.ArrowDownward) { fill(id, (31 - n)..30) })); Note("Or tap them one by one below.") } }
        item { Section("The 30 paras"); (1..30).chunked(6).forEach { row -> Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { row.forEach { p -> val st = d.paras[p] ?: 0
            Box(Modifier.weight(1f).aspectRatio(0.92f).clip(Arch).background(when (st) { 2 -> C.lapis; 1 -> C.brassSoft; else -> C.sunk }).clickable { val nx = (st + 1) % 3; save({ x: Int -> if (nx == 2 && x == 30) P.toast("Alhamdulillah, all 30 paras!") }) { School.setPara(this, id, p, nx); School.hifzDone(this, id) } }.semantics { contentDescription = "Para $p, " + when (st) { 2 -> "memorised"; 1 -> "learning now"; else -> "not started" } }, contentAlignment = Alignment.Center) {
                Text("$p", style = T.title, color = when (st) { 2 -> C.onHero; 1 -> C.brassText; else -> C.soft }, modifier = Modifier.padding(top = 6.dp)) } } } }
            Row(verticalAlignment = Alignment.CenterVertically) { listOf(C.lapis to "Memorised", C.brassSoft to "Learning now", C.sunk to "Not yet").forEach { (c, t) -> Box(Modifier.size(12.dp).clip(Arch).background(c)); GapW(6); Text(t, style = T.small, color = C.soft); GapW(14) } } }
        if (s.has("phone")) item { Gap(12); SoftBtn("Send progress to the guardian", Icons.Rounded.Sms, Modifier.fillMaxWidth()) { work({ n: String -> P.sms(listOf(s["phone"]), "Assalamu alaikum. ${s["name"]} has memorised ${d.done} of 30 paras" + (if (s.has("hifz_para")) " and is now on para ${s["hifz_para"]}" else "") + ". $n") }) { Papers.madrasa(this) } } }
        item { Section("Lessons" + if (d.n > 0) " (${d.n})" else "") }
        if (d.logs.isEmpty()) item { Note("Write each day's sabaq, sabqi and manzil, with the mistakes.") }
        lines(d.logs, { it.id }) { x, f, l -> Line(Fmt.date(x["date"]), lesson(x), f, l, x["grade"], if (x["grade"] == "Weak") C.bad else if (x["grade"] == "Fair") C.warn else C.good) { writeLesson(s, x) } }
        if (d.logs.size < d.n) item { TextBtn("Show older lessons", modifier = Modifier.fillMaxWidth()) { limit += 100 } }
    }
}
private fun fill(id: Long, r: IntRange) = save { r.forEach { exec("INSERT OR REPLACE INTO hifz_para(student_id,para,state) VALUES(?,?,2)", id, it) }; exec("UPDATE student SET hifz_count=0 WHERE id=?", id) }

private fun hifzDetails(s: Rec) = Over.sheet { close ->
    var para by remember { mutableStateOf(s["hifz_para"]) }; var page by remember { mutableStateOf(s["hifz_page"]) }; var t by remember { mutableStateOf(s["hifz_teacher"]) }; var st by remember { mutableStateOf(s["hifz_start"]) }; var note by remember { mutableStateOf(s["hifz_note"]) }
    SheetBody("Hifz of " + s["name"], foot = { Btn("Save", Icons.Rounded.Check, Modifier.fillMaxWidth()) { close(); save { save("student", Rec("id" to s.id, "hifz_para" to para, "hifz_page" to page, "hifz_teacher" to t, "hifz_start" to st, "hifz_note" to note)) } } }) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Input("Now on para", para, { x -> para = Fmt.enDigits(x).filter { it.isDigit() }.take(2) }, Modifier.weight(1f), keys = Keys.NUMBER); Input("Page", page, { page = it.take(6) }, Modifier.weight(1f), keys = Keys.NUMBER) }
        Input("Teacher", t, { t = it }); DateBox("Began hifz on", st) { st = it }; Input("Teacher's note", note, { note = it }, lines = 2) }
}
/** One day's lesson; a new one starts from the last, so only the page number has to change. */
fun writeLesson(s: Rec, old: Rec?) = Over.sheet { close ->
    val last = if (old == null) live { rec("SELECT * FROM hifz_log WHERE student_id=? ORDER BY date DESC, id DESC LIMIT 1", s.id) ?: Rec() } else old
    if (last == null) { Gap(300); return@sheet }
    var date by remember { mutableStateOf(old?.get("date") ?: Fmt.today()) }; var sabaq by remember { mutableStateOf(last["sabaq"]) }; var sabqi by remember { mutableStateOf(last["sabqi"]) }; var manzil by remember { mutableStateOf(last["manzil"]) }
    var bad by remember { mutableStateOf(old?.get("mistakes") ?: "") }; var grade by remember { mutableStateOf(old?.get("grade") ?: "") }; var note by remember { mutableStateOf(old?.get("note") ?: "") }
    SheetBody(s["name"], if (old == null && last.has("date")) "Starts with the last lesson, ${Fmt.dateShort(last["date"])}. Change what is new." else "Lesson", foot = {
        Btn("Save lesson", Icons.Rounded.Check, Modifier.fillMaxWidth()) { close(); save { save("hifz_log", Rec("student_id" to s.id, "date" to date, "sabaq" to sabaq, "sabqi" to sabqi, "manzil" to manzil, "mistakes" to bad, "grade" to grade, "note" to note).let { if (old != null) it.with("id" to old.id) else it }) } }
        if (old != null) TextBtn("Delete this lesson", C.bad, Modifier.fillMaxWidth()) { close(); Over.ask("Delete this lesson?", "You can put it back for 90 days in Settings, Recently deleted.", "Delete", danger = true) { save { Trash.remove(this, "hifz_log", old.id, "Hifz lesson", s["name"] + ", " + Fmt.date(old["date"])) } } }
    }) {
        DateBox("Date", date, clear = false) { date = it }
        Input("New lesson (sabaq)", sabaq, { sabaq = it }, hint = "Para 12, page 5 to 6"); Input("Recent lessons (sabqi)", sabqi, { sabqi = it }); Input("Old revision (manzil)", manzil, { manzil = it })
        Text("How was it?", style = T.label, color = C.soft); Gap(6); Wrap(listOf("Excellent", "Good", "Fair", "Weak").map { it to it }, grade) { grade = if (grade == it) "" else it }; Gap(14)
        Input("Mistakes", bad, { x -> bad = Fmt.enDigits(x).filter { it.isDigit() }.take(3) }, keys = Keys.NUMBER); Input("Note", note, { note = it }, lines = 2)
    }
}
