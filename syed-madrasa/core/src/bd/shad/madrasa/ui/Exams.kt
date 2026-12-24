package bd.shad.madrasa.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import bd.shad.madrasa.data.*
import bd.shad.madrasa.paper.Papers
import kotlinx.coroutines.delay

@Composable
fun ExamsPage() {
    val d = live { recs("SELECT x.*, y.name AS year, (SELECT COUNT(*) FROM exam_class c WHERE c.exam_id=x.id) AS n, (SELECT group_concat(name, ', ') FROM (SELECT c.name FROM exam_class e JOIN class c ON c.id=e.class_id WHERE e.exam_id=x.id ORDER BY c.sort)) AS classes FROM exam x JOIN year y ON y.id=x.year_id ORDER BY y.start DESC, x.id DESC") } ?: return Loading("Exams and marks")
    Page("Exams and marks", bottom = { AddBtn("New exam") { newExam() } }) {
        if (d.isEmpty()) item { Empty("Make an exam once for all its classes. Add the subjects, type the marks, and grades, GPA and places are worked out.", Icons.Rounded.Grading) }
        lines(d, { it.id }) { x, f, l -> Line(x["name"], join(x["year"], x["classes"].ifBlank { "No class yet" }), f, l) { Nav.go("exam", "id" to x.id) } }
        item { Gap(12); TextBtn("Grades and points") { Nav.go("grades") } }
    }
}
private fun newExam() = quickForm("New exam", listOf(Field("name", "Exam", required = true, hint = "Half-yearly exam"), Field("date", "Date of the result", FT.DATE)), Rec(), "It belongs to the school year in use now.") { r -> save({ id: Long -> Nav.go("exam", "id" to id) }) { save("exam", r.with("year_id" to School.year(this))) } }

@Composable
fun ExamPage(r: Route) {
    val id = r.id(); class C0(val c: Rec, val subs: List<Rec>, val students: Int, val left: Int, val pass: Int, val fail: Int)
    class D(val x: Rec?, val classes: List<C0>, val other: List<Rec>)
    val d = live { val x = rec("SELECT x.*, y.name AS year FROM exam x JOIN year y ON y.id=x.year_id WHERE x.id=?", id); val cs = recs("SELECT c.* FROM exam_class e JOIN class c ON c.id=e.class_id WHERE e.exam_id=? ORDER BY c.sort", id)
        D(x, cs.map { c -> val res = School.results(this, id, c.id); C0(c, School.subjects(this, id, c.id), res.size, res.count { it.state == "missing" }, res.count { it.state == "pass" }, res.count { it.state == "fail" }) }, School.classes(this).filter { c -> cs.none { it.id == c.id } }) } ?: return Loading()
    val x = d.x ?: return Page("Not here any more") { }
    Page(x["name"], join("Year " + x["year"], Fmt.date(x["date"])), actions = { IconBtn(Icons.Rounded.Edit, "Edit") { quickForm("Edit exam", listOf(Field("name", "Exam", required = true), Field("date", "Date of the result", FT.DATE)), x) { n -> save { save("exam", n.with("id" to id)) } } }
        IconBtn(Icons.Rounded.DeleteOutline, "Delete") { Over.ask("Delete ${x["name"]}?", "Its subjects and all marks go with it. You can put it back for 90 days in Settings, Recently deleted.", "Delete", danger = true) { save({ _: Unit -> Nav.done() }) { Trash.remove(this, "exam", id, "Exam", x["name"] + " " + x["year"]) } } } },
        bottom = { AddBtn("Add a class") { pickFrom("Which class?", d.other.map { it["id"] to it["name"] }) { c -> save { School.addExamClass(this, id, c.toLong()) } } } }) {
        if (d.classes.isEmpty()) item { Empty("Add the classes that sit this exam. A class brings its subjects from its last exam.", Icons.Rounded.School) }
        d.classes.forEach { c -> item(key = c.c.id) { Card(Modifier.padding(bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(c.c["name"], style = T.title); Text(join(many(c.students, "student"), many(c.subs.size, "subject")), style = T.small, color = C.soft) }; TextBtn("Subjects") { Nav.go("subjects", "id" to id, "class" to c.c.id) } }
            if (c.subs.isNotEmpty() && c.students > 0) { Gap(8); Bar(1f - c.left.toFloat() / c.students); Note(if (c.left > 0) many(c.left, "student") + " without all marks yet." else "All marks are in: ${c.pass} passed, ${c.fail} failed.") }; Gap(8)
            Acts(if (c.subs.isEmpty()) listOf(Act("Add subjects", Icons.Rounded.Add) { Nav.go("subjects", "id" to id, "class" to c.c.id) }) else listOf(Act("Type marks", Icons.Rounded.EditNote) { Nav.go("marks", "id" to id, "class" to c.c.id) }, Act("Results", Icons.Rounded.Leaderboard) { Nav.go("results", "id" to id, "class" to c.c.id) }))
        } } }
    }
}
@Composable
fun SubjectsPage(r: Route) {
    val id = r.id(); val cls = r.id("class"); class D(val subs: List<Rec>, val name: String, val marks: Long)
    val d = live { D(School.subjects(this, id, cls), str("SELECT name FROM class WHERE id=?", cls), long("SELECT COUNT(*) FROM mark m JOIN exam_subject b ON b.id=m.subject_id WHERE b.exam_id=? AND b.class_id=?", id, cls)) } ?: return Loading("Subjects")
    val fields = listOf(Field("name", "Subject", required = true, hint = "Quran Majid"), Field("full_marks", "Full marks", FT.DECIMAL, required = true), Field("pass_marks", "Pass marks", FT.DECIMAL, required = true))
    fun edit(s: Rec?) = quickForm(s?.get("name") ?: "New subject", fields, s ?: Rec("full_marks" to d.subs.lastOrNull()?.get("full_marks").orEmpty().ifBlank { "100" }, "pass_marks" to d.subs.lastOrNull()?.get("pass_marks").orEmpty().ifBlank { "33" }), extra = { _, close -> if (s != null) TextBtn("Delete this subject", C.bad, Modifier.fillMaxWidth()) { close(); Over.ask("Delete ${s["name"]}?", "Its marks go with it. You can put it back for 90 days.", "Delete", danger = true) { save { Trash.remove(this, "exam_subject", s.id, "Subject", s["name"] + ", " + d.name) } } } }) { n ->
        save { save("exam_subject", if (s != null) n.with("id" to s.id) else n.with("exam_id" to id, "class_id" to cls, "sort" to long("SELECT COALESCE(MAX(sort),0)+1 FROM exam_subject WHERE exam_id=? AND class_id=?", id, cls))) } }
    Page("Subjects", d.name, actions = { IconBtn(Icons.Rounded.DeleteOutline, "Take this class out of the exam") { Over.ask("Take ${d.name} out of this exam?", if (d.marks > 0) "${d.marks} marks of this class would be deleted for good." else "Its subjects here go too.", "Take out", danger = true) { save({ _: Any -> Nav.done() }) { exec("DELETE FROM exam_subject WHERE exam_id=? AND class_id=?", id, cls); exec("DELETE FROM exam_class WHERE exam_id=? AND class_id=?", id, cls) } } } }, bottom = { AddBtn("Add subject") { edit(null) } }) {
        if (d.subs.isEmpty()) item { Empty("Add each subject with its full and pass marks.", Icons.Rounded.Grading) }
        lines(d.subs, { it.id }) { s, f, l -> Line(s["name"], "Pass ${s["pass_marks"]}", f, l, s["full_marks"], end = { IconBtn(Icons.Rounded.ArrowUpward, "Move ${s["name"]} up", C.soft) { val i = d.subs.indexOf(s); if (i > 0) save { val o = d.subs.toMutableList(); o.removeAt(i); o.add(i - 1, s); o.forEachIndexed { n, b -> exec("UPDATE exam_subject SET sort=? WHERE id=?", n, b.id) } } } }) { edit(s) } }
    }
}

@Composable
fun MarksPage(r: Route) {
    val id = r.id(); val cls = r.id("class"); var sub by rememberSaveable { mutableStateOf(0L) }
    class D(val subs: List<Rec>, val students: List<Rec>, val marks: Map<Pair<Long, Long>, String>, val name: String)
    // read once for the page and not after each key, so typing is never disturbed
    val d = remember { mutableStateOf<D?>(null) }
    LaunchedEffect(Unit) { kotlinx.coroutines.withContext(io) { Data.read { D(School.subjects(this, id, cls), School.examStudents(this, id, cls), query("SELECT m.subject_id,m.student_id,m.value,m.absent FROM mark m JOIN exam_subject b ON b.id=m.subject_id WHERE b.exam_id=? AND b.class_id=?", listOf(id, cls)) { (it.long(0) to it.long(1)) to if (it.long(3) == 1L) "AB" else it.str(2) ?: "" }.toMap(), str("SELECT name FROM class WHERE id=?", cls)) } }.let { d.value = it } }
    val x = d.value ?: return Loading("Marks"); val typed = remember { mutableStateMapOf<Pair<Long, Long>, String>().apply { putAll(x.marks) } }
    val s = x.subs.firstOrNull { it.id == sub } ?: x.subs.firstOrNull() ?: return Page("Marks") { item { Empty("This class has no subjects in this exam yet.", Icons.Rounded.Grading, "Add subjects") { Nav.swap("subjects", *r.args.toList().toTypedArray()) } } }
    val full = s.num("full_marks"); val n = x.students.count { !typed[s.id to it.id].isNullOrBlank() }
    Page("Marks", x.name, big = false, solid = true, bottom = { Btn("See the results", Icons.Rounded.Leaderboard, Modifier.fillMaxWidth()) { Nav.go("results", "id" to id, "class" to cls) } }) {
        item(key = "subs") { Chips(x.subs.map { b -> b["id"] to b["name"] + if (x.students.all { !typed[b.id to it.id].isNullOrBlank() } && x.students.isNotEmpty()) "  ✓" else "" }, s["id"], Modifier.padding(top = 6.dp, bottom = 6.dp)) { sub = it.toLong() }; Note("Full marks ${s["full_marks"]}, pass ${s["pass_marks"]}. Press AB for a student who was away. $n of ${x.students.size} typed; everything saves by itself."); Gap(6) }
        if (x.students.isEmpty()) item { Empty("Nobody is in this class.", Icons.Rounded.School) }
        lines(x.students, { "${s.id}-${it.id}" }) { st, f, l -> val key = s.id to st.id; val v = typed[key] ?: ""; val num = Fmt.enDigits(v).toDoubleOrNull(); val bad = v.isNotBlank() && v != "AB" && (num == null || num > full)
            LaunchedEffect(v) { if (v != (x.marks[key] ?: "") && !bad) { delay(350); kotlinx.coroutines.withContext(io) { Data.write { School.setMark(this, s.id, st.id, v) } } } }
            DisposableEffect(key) { onDispose { val w = typed[key] ?: ""; val q = Fmt.enDigits(w).toDoubleOrNull(); if (w != (x.marks[key] ?: "") && (w.isBlank() || w == "AB" || (q != null && q <= full))) save { School.setMark(this, s.id, st.id, w) } } }
            Line(st["name"], join(if (st.has("roll")) "Roll " + st["roll"] else "", if (bad) "At most ${s["full_marks"]}" else if (num != null && num < s.num("pass_marks")) "Below pass" else ""), f, l, end = { Row(verticalAlignment = Alignment.CenterVertically) {
                TypeBox(v, { t -> typed[key] = Fmt.enDigits(t).filter { it.isDigit() || it == '.' }.take(5) }, Modifier.width(78.dp), "", Keys.DECIMAL, bad = bad, style = T.head.copy(textAlign = TextAlign.Center), name = "Marks of ${st["name"]} in ${s["name"]}")
                TextBtn("AB", if (v == "AB") C.bad else C.soft) { typed[key] = if (v == "AB") "" else "AB" } } }) }
    }
}
@Composable
fun ResultsPage(r: Route) {
    val id = r.id(); var cls by rememberSaveable { mutableStateOf(r.id("class")) }
    class D(val x: Rec, val classes: List<Rec>, val c: Long, val res: List<School.Result>)
    val d = live(cls) { val cs = recs("SELECT c.* FROM exam_class e JOIN class c ON c.id=e.class_id WHERE e.exam_id=? ORDER BY c.sort", id); val c = if (cls != 0L) cls else cs.firstOrNull()?.id ?: 0; D(byId("exam", id)!!, cs, c, School.results(this, id, c)) } ?: return Loading("Results")
    val pass = d.res.count { it.state == "pass" }; val fail = d.res.count { it.state == "fail" }; val miss = d.res.count { it.state == "missing" }
    Page("Results", d.x["name"]) {
        item { if (d.classes.size > 1) Chips(d.classes.map { it["id"] to it["name"] }, d.c.toString(), Modifier.padding(bottom = 12.dp)) { cls = it.toLong() }
            Facts(Triple("$pass", "passed", C.good), Triple("$fail", "failed", if (fail > 0) C.bad else null), Triple("$miss", "not complete", if (miss > 0) C.warn else null)); Gap(10)
            Acts(listOf(Act("Result sheet", Icons.Rounded.TableChart) { Papers.go { resultSheet(this, id, d.c) } }, Act("All marksheets", Icons.Rounded.Print) { Papers.go { marksheets(this, id, d.c, 0) } })); Gap(12) }
        if (d.res.isEmpty()) item { Empty("Nobody is in this class.", Icons.Rounded.School) }
        lines(d.res, { it.student.id }) { x, f, l -> Line((if (x.state == "pass") "${x.position}.  " else "") + x.student["name"], join("${Fmt.plain(x.total)} of ${Fmt.plain(x.full)}", when (x.state) { "missing" -> "misses " + x.marks.filter { it.missing }.joinToString { it.subject["name"] }; "fail" -> "failed in " + x.marks.filter { it.fail }.joinToString { it.subject["name"] }; else -> "" }), f, l, when (x.state) { "pass" -> "%.2f  %s".format(java.util.Locale.US, x.gpa, x.grade); "fail" -> "F"; else -> "" }, if (x.state == "pass") C.good else C.bad) { Papers.go { marksheets(this, id, d.c, x.student.id) } } }
        if (d.res.isNotEmpty()) item { Note("Tap a student to print the marksheet.") }
    }
}
