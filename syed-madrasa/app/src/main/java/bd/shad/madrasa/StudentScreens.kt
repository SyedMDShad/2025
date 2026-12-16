package bd.shad.madrasa

import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Classes that have students, so the chips are not crowded. */
fun usedClasses(): List<String> {
    val used = Logic.studying().map { it["cls"] }.toSet()
    return Lists.classes.filter { it in used }
}

@Composable
fun ClassChips(selected: String, allowAll: Boolean = false, onPick: (String) -> Unit) {
    val opts = usedClasses()
    if (opts.isEmpty()) return
    ChoiceChips((if (allowAll) listOf("All") else emptyList()) + opts, selected.ifBlank { if (allowAll) "All" else "" }) { onPick(if (it == "All") "" else it) }
    Spacer(Modifier.height(10.dp))
}

// ---------------- Attendance ----------------
@Composable
fun AttendanceScreen() {
    var date by rememberSaveableString(Fmt.today())
    var cls by rememberSaveableString(usedClasses().firstOrNull() ?: "")
    val students = Logic.studying(cls).takeIf { cls.isNotBlank() } ?: emptyList()
    val rec = Logic.attendance(date, cls)
    val absent = Logic.ids(rec?.get("absent") ?: ""); val leave = Logic.ids(rec?.get("leave") ?: "")

    fun save(a: Set<String>, l: Set<String>) {
        val base = rec ?: Rec(0, mapOf("date" to date, "cls" to cls))
        Db.put("attendance", base.with("absent" to a.joinToString(","), "leave" to l.joinToString(","), "taken" to "1"))
    }

    Page("Attendance", "Tap a name: present → absent → leave") {
        item {
            DateBar(date) { date = it }
            ClassChips(cls) { cls = it }
            if (students.isEmpty()) EmptyCard(if (Logic.studying().isEmpty()) "Add students first. Attendance uses the students list." else "Pick a class.", Icons.Filled.FactCheck)
            else {
                Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Stat("present", (students.size - students.count { it.id.toString() in absent || it.id.toString() in leave }).toString(), Modifier.weight(1f), Good)
                    Stat("absent", students.count { it.id.toString() in absent }.toString(), Modifier.weight(1f), Bad)
                    Stat("leave", students.count { it.id.toString() in leave }.toString(), Modifier.weight(1f), Warn)
                }
                if (rec == null) SmallNote("Not taken yet for this day. Everyone shows as present until you save.", Modifier.padding(bottom = 8.dp))
            }
        }
        itemsIndexed(students, key = { _, s -> s.id }) { i, s ->
            val id = s.id.toString()
            val state = when { id in absent -> "Absent"; id in leave -> "Leave"; else -> "Present" }
            RecordRow(s["name"], (if (s["roll"].isNotBlank()) "Roll " + s["roll"] else ""), state, i == 0, i == students.lastIndex,
                { PhotoAvatar(s["photo"], s["name"], 40.dp) },
                trailColor = when (state) { "Absent" -> Bad; "Leave" -> Warn; else -> Good }) {
                when (state) {
                    "Present" -> save(absent + id, leave - id)
                    "Absent" -> save(absent - id, leave + id)
                    else -> save(absent - id, leave - id)
                }
            }
        }
        if (students.isNotEmpty()) item {
            Spacer(Modifier.height(14.dp))
            ActionGrid(listOf(
                ("Save: all present" to Icons.Filled.DoneAll) to { save(emptySet(), emptySet()); Ui.toast("Saved") },
                ("Message absent" to Icons.Filled.Sms) to {
                    val phones = students.filter { it.id.toString() in absent }.map { it["phone"] }
                    if (phones.none { it.isNotBlank() }) Ui.toast("No absent student has a guardian phone")
                    else Ui.sms(phones, "Assalamu alaikum. Your child was absent from ${Docs.name()} today (${Fmt.date(date)}).")
                },
                ("Print month" to Icons.Filled.Print) to { Papers.attendanceMonth(date.substring(0, 7), cls) }
            ))
        }
    }
}

@Composable
fun rememberSaveableString(init: String): MutableState<String> = androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(init) }

// ---------------- Hifz ----------------
@Composable
fun HifzScreen() {
    val list = Logic.studying("Hifz")
    Page("Hifz Tracker", "${list.size} hifz students") {
        if (list.isEmpty()) item { EmptyCard("Add students with the class \"Hifz\". Then each one gets a page for paras, pages and daily lessons.", Icons.Filled.AutoStories) }
        else item {
            val done = list.sumOf { Logic.hifzDone(it) }
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat("students", list.size.toString(), Modifier.weight(1f))
                Stat("finished hafez", list.count { Logic.hifzDone(it) >= 30 }.toString(), Modifier.weight(1f), Good)
                Stat("avg paras", if (list.isEmpty()) "0" else String.format("%.1f", done.toDouble() / list.size), Modifier.weight(1f))
            }
        }
        itemsIndexed(list, key = { _, s -> s.id }) { i, s ->
            val last = Logic.hifzLogs(s.id).firstOrNull()
            GroupRow(i == 0, i == list.lastIndex, onClick = { Nav.go(Screen.HifzStudent(s.id)) }) {
                PhotoAvatar(s["photo"], s["name"], 42.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(s["name"], style = MaterialTheme.typography.titleMedium)
                    Text(listOf("${Logic.hifzDone(s)}/30 paras", if (s["hifzPara"].isNotBlank()) "on para ${s["hifzPara"]}" else "",
                        if (last != null) "last lesson " + Fmt.date(last["date"]) else "no lessons yet").filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    ProgressBar(Logic.hifzDone(s) / 30f, height = 6.dp)
                }
            }
        }
        if (list.isNotEmpty()) item {
            Spacer(Modifier.height(14.dp))
            GhostButton("Print progress of all", { Papers.hifzReport(list) }, icon = Icons.Filled.Print)
        }
    }
}

@Composable
fun HifzStudentScreen(id: Long) {
    val s = Db.get("students", id)
    if (s == null) { Spacer(Modifier.fillMaxSize()); return }
    var editProgress by remember { mutableStateOf(false) }
    var lesson by remember { mutableStateOf<Rec?>(null) }
    val logs = Logic.hifzLogs(id)
    Box(Modifier.fillMaxSize()) {
        Page(s["name"], "Hifz · " + s["cls"]) {
            item {
                GlassCard(Modifier.padding(bottom = 12.dp), strong = true) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PhotoAvatar(s["photo"], s["name"], 52.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("${Logic.hifzDone(s)} of 30 paras", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold))
                            Text(listOf(if (s["hifzPara"].isNotBlank()) "Now on para ${s["hifzPara"]}" else "", if (s["hifzPage"].isNotBlank()) "page ${s["hifzPage"]}" else "")
                                .filter { it.isNotBlank() }.joinToString(", ").ifBlank { "Set where the student is now" },
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    ProgressBar(Logic.hifzDone(s) / 30f)
                    if (s["hifzNote"].isNotBlank()) { Spacer(Modifier.height(10.dp)); Text("Teacher's note: " + s["hifzNote"], style = MaterialTheme.typography.bodyMedium) }
                    if (s["hifzTeacher"].isNotBlank() || s["hifzStart"].isNotBlank()) SmallNote(listOf(
                        if (s["hifzTeacher"].isNotBlank()) "Teacher: " + s["hifzTeacher"] else "", if (s["hifzStart"].isNotBlank()) "Started " + Fmt.date(s["hifzStart"]) else "")
                        .filter { it.isNotBlank() }.joinToString(" · "), Modifier.padding(top = 6.dp))
                }
                ActionGrid(listOf(
                    ("Update progress" to Icons.Filled.Edit) to { editProgress = true },
                    ("Print report" to Icons.Filled.Print) to { Papers.hifzStudent(s) },
                    ("Call guardian" to Icons.Filled.Call) to { Ui.call(s["phone"]) },
                    ("Send progress" to Icons.Filled.Sms) to {
                        Ui.sms(listOf(s["phone"]), "Assalamu alaikum. ${s["name"]} has memorised ${Logic.hifzDone(s)} of 30 paras" +
                            (if (s["hifzPara"].isNotBlank()) " and is now on para ${s["hifzPara"]}" else "") + ". — ${Docs.name()}")
                    }
                ))
                SectionLabel("Lessons (${logs.size})")
                if (logs.isEmpty()) EmptyCard("Write each day's sabaq, sabqi and manzil, with mistakes and a short note.", Icons.Filled.EditNote)
            }
            itemsIndexed(logs, key = { _, l -> l.id }) { i, l ->
                RecordRow(Fmt.date(l["date"]) + (if (l["grade"].isNotBlank()) " · " + l["grade"] else ""),
                    listOf(if (l["sabaq"].isNotBlank()) "Sabaq: " + l["sabaq"] else "", if (l["sabqi"].isNotBlank()) "Sabqi: " + l["sabqi"] else "",
                        if (l["manzil"].isNotBlank()) "Manzil: " + l["manzil"] else "", l["note"]).filter { it.isNotBlank() }.joinToString(" · "),
                    if (l["mistakes"].isNotBlank()) l["mistakes"] + " mistakes" else "", i == 0, i == logs.lastIndex,
                    { Bubble(Icons.Filled.MenuBook, size = 38.dp) }) { lesson = l }
            }
        }
        FloatingAdd("Today's lesson", Modifier.align(Alignment.BottomEnd)) {
            lesson = Rec(0, mapOf("student" to id.toString(), "date" to Fmt.today()))
        }
    }
    if (editProgress) HifzProgressDialog(s) { editProgress = false }
    lesson?.let { l -> HifzLessonDialog(l) { lesson = null } }
}

@Composable
private fun HifzProgressDialog(s: Rec, close: () -> Unit) {
    var done by remember { mutableStateOf(s["hifzDone"]) }
    var para by remember { mutableStateOf(s["hifzPara"]) }
    var page by remember { mutableStateOf(s["hifzPage"]) }
    var teacher by remember { mutableStateOf(s["hifzTeacher"]) }
    var start by remember { mutableStateOf(s["hifzStart"]) }
    var note by remember { mutableStateOf(s["hifzNote"]) }
    AlertDialog(onDismissRequest = close, title = { Text("Hifz progress") },
        text = {
            Column(Modifier.verticalScrollable()) {
                Input("Paras memorised (0–30)", done, { done = it.filter { c -> c.isDigit() }.take(2) }, type = FType.NUMBER)
                Input("Now on para", para, { para = it.filter { c -> c.isDigit() }.take(2) }, type = FType.NUMBER)
                Input("Page", page, { page = it.take(4) }, type = FType.NUMBER)
                Input("Teacher", teacher, { teacher = it })
                PickerField("Started hifz on", Fmt.date(start), Icons.Filled.Event, onClear = { start = "" }) { pickDate(start) { start = it } }
                Input("Teacher's note", note, { note = it }, singleLine = false, minLines = 2)
            }
        },
        confirmButton = { TextButton(onClick = {
            val d = (done.toIntOrNull() ?: 0).coerceIn(0, 30)
            Db.put("students", s.with("hifzDone" to d.toString(), "hifzPara" to para, "hifzPage" to page, "hifzTeacher" to teacher, "hifzStart" to start, "hifzNote" to note))
            close()
        }) { Text("Save") } },
        dismissButton = { TextButton(onClick = close) { Text("Cancel") } })
}

@Composable
private fun HifzLessonDialog(l: Rec, close: () -> Unit) {
    var f by remember { mutableStateOf(l.f) }
    fun v(k: String) = f[k].orEmpty()
    fun set(k: String, x: String) { f = f + (k to x) }
    var askDelete by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = close, title = { Text(if (l.id == 0L) "Today's lesson" else "Lesson") },
        text = {
            Column(Modifier.verticalScrollable()) {
                PickerField("Date", Fmt.date(v("date")), Icons.Filled.Event) { pickDate(v("date")) { set("date", it) } }
                Input("New lesson (sabaq)", v("sabaq"), { set("sabaq", it) }, hint = "e.g. Para 12, page 5–6")
                Input("Recent lessons (sabqi)", v("sabqi"), { set("sabqi", it) })
                Input("Old revision (manzil)", v("manzil"), { set("manzil", it) })
                Input("Mistakes", v("mistakes"), { set("mistakes", it.filter { c -> c.isDigit() }) }, type = FType.NUMBER)
                ChoiceChips(listOf("Excellent", "Good", "Fair", "Weak"), v("grade")) { set("grade", if (v("grade") == it) "" else it) }
                Spacer(Modifier.height(8.dp))
                Input("Note", v("note"), { set("note", it) }, singleLine = false, minLines = 2)
            }
        },
        confirmButton = { TextButton(onClick = { Db.put("hifz_log", Rec(l.id, f)); close() }) { Text("Save") } },
        dismissButton = {
            Row {
                if (l.id != 0L) TextButton(onClick = { askDelete = true }) { Text("Delete", color = Bad) }
                TextButton(onClick = close) { Text("Cancel") }
            }
        })
    if (askDelete) ConfirmDialog("Delete this lesson?", "This can't be undone.", "Delete", { Db.delete("hifz_log", l.id); close() }, { askDelete = false })
}

@Composable
fun Modifier.verticalScrollable(): Modifier = this.verticalScroll(androidx.compose.foundation.rememberScrollState())

// ---------------- Guardians ----------------
@Composable
fun GuardiansScreen() {
    var cls by rememberSaveableString("")
    var q by rememberSaveableString("")
    var msgAll by remember { mutableStateOf(false) }
    val list = Logic.studying(cls).filter { q.isBlank() || (it["name"] + " " + it["father"] + " " + it["guardian"] + " " + it["phone"]).contains(q, true) }
    Page("Guardians", "Call or message parents") {
        item {
            SearchBox(q, { q = it }, "Search by name or phone")
            ClassChips(cls, allowAll = true) { cls = it }
            if (list.isNotEmpty()) GhostButton("Message all ${list.count { it["phone"].isNotBlank() }} shown", { msgAll = true }, icon = Icons.Filled.Sms)
            Spacer(Modifier.height(10.dp))
            if (list.isEmpty()) EmptyCard("No students here yet. Guardians come from each student's details.", Icons.Filled.ContactPhone)
        }
        itemsIndexed(list, key = { _, s -> s.id }) { i, s ->
            GroupRow(i == 0, i == list.lastIndex) {
                Column(Modifier.weight(1f).clickable { Nav.go(Screen.Detail("students", s.id)) }) {
                    Text(s["guardian"].ifBlank { s["father"] }.ifBlank { "Guardian of " + s["name"] }, style = MaterialTheme.typography.titleMedium)
                    Text(listOf(s["name"], s["cls"], s["phone"]).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (s["phone"].isNotBlank()) {
                    SmallIconButton(Icons.Filled.Sms, "Message ${s["name"]}'s guardian") { Ui.sms(listOf(s["phone"])) }
                    SmallIconButton(Icons.Filled.Call, "Call ${s["name"]}'s guardian") { Ui.call(s["phone"]) }
                }
            }
        }
    }
    if (msgAll) {
        var text by remember { mutableStateOf("Assalamu alaikum. ") }
        AlertDialog(onDismissRequest = { msgAll = false }, title = { Text("Message guardians") },
            text = { Column { SmallNote("Your messages app opens with all the numbers. Check it there and send."); Spacer(Modifier.height(8.dp)); Input("Message", text, { text = it }, singleLine = false, minLines = 3) } },
            confirmButton = { TextButton(onClick = { msgAll = false; Ui.sms(list.map { it["phone"] }, text) }) { Text("Open messages") } },
            dismissButton = { TextButton(onClick = { msgAll = false }) { Text("Cancel") } })
    }
}

// ---------------- Certificate ----------------
@Composable
fun CertificateScreen(studentId: Long) {
    ListScreen(Modules.certificates, if (studentId > 0) mapOf("student" to studentId.toString()) else emptyMap())
}

// ---------------- ID cards ----------------
@Composable
fun IdCardScreen() {
    var who by rememberSaveableString("Students")
    var cls by rememberSaveableString("")
    var valid by rememberSaveableString(Db.profile()["idValid"].ifBlank { "${Fmt.year()}-12-31" })
    val people = if (who == "Staff") Logic.working() else Logic.studying(cls)
    val noPhoto = people.count { it["photo"].isBlank() }
    Page("ID Card", "10 cards on each A4 page, cut and laminate") {
        item {
            ChoiceChips(listOf("Students", "Staff"), who) { who = it }
            Spacer(Modifier.height(10.dp))
            if (who == "Students") ClassChips(cls, allowAll = true) { cls = it }
            PickerField("Valid till", Fmt.date(valid), Icons.Filled.Event, onClear = { valid = "" }) {
                pickDate(valid) { valid = it; Db.saveProfile(Db.profile().with("idValid", it)) }
            }
            GlassCard(Modifier.padding(bottom = 12.dp)) {
                Text("${people.size} cards", style = MaterialTheme.typography.titleLarge)
                SmallNote(if (noPhoto > 0) "$noPhoto without a photo. Add photos in each person's details for nicer cards." else "Everyone has a photo.")
            }
            PrimaryButton("Print ID cards", { Papers.idCards(people, who == "Staff", valid) }, icon = Icons.Filled.Print, enabled = people.isNotEmpty())
            SmallNote("In the print screen choose \"Save as PDF\" to keep a copy, or pick a printer.", Modifier.padding(top = 10.dp))
        }
    }
}

// ---------------- Marks ----------------
@Composable
fun MarksScreen(examId: Long) {
    val exam = Db.get("exams", examId)
    if (exam == null) { Spacer(Modifier.fillMaxSize()); return }
    val subs = Logic.subjects(examId)
    var subId by remember { mutableStateOf(subs.firstOrNull()?.id ?: 0L) }
    val sub = subs.firstOrNull { it.id == subId }
    val students = Logic.studying(exam["cls"])
    Page("Enter marks", exam["name"] + " · " + exam["cls"]) {
        item {
            if (subs.isEmpty()) {
                EmptyCard("This exam has no subjects yet. Add subjects on the exam's page first.", Icons.Filled.Grading)
                GhostButton("Add a subject", { Nav.go(Screen.Form("exam_subject", 0L, mapOf("exam" to examId.toString()))) }, icon = Icons.Filled.Add)
            } else {
                ChoiceChips(subs.map { it["subject"] }, sub?.get("subject") ?: "") { name -> subId = subs.first { it["subject"] == name }.id }
                Spacer(Modifier.height(8.dp))
                if (sub != null) SmallNote("Full marks ${sub["full"].ifBlank { "100" }}, pass ${sub["pass"].ifBlank { "33" }}. Type AB if absent. Marks save as you type.", Modifier.padding(bottom = 10.dp))
                if (students.isEmpty()) EmptyCard("No students in ${exam["cls"]} yet.", Icons.Filled.School)
            }
        }
        if (sub != null) itemsIndexed(students, key = { _, s -> "${sub.id}-${s.id}" }) { i, s ->
            val mr = Logic.marksRec(examId, s.id)
            var v by remember(sub.id, s.id) { mutableStateOf(mr?.get("s_" + sub.id) ?: "") }
            GroupRow(i == 0, i == students.lastIndex) {
                Column(Modifier.weight(1f)) {
                    Text(s["name"], style = MaterialTheme.typography.titleMedium)
                    if (s["roll"].isNotBlank()) Text("Roll " + s["roll"], style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedTextField(v, { x ->
                    val clean = x.uppercase().filter { it.isDigit() || it == '.' || it == 'A' || it == 'B' }.take(5)
                    v = clean
                    val cur = Logic.marksRec(examId, s.id) ?: Rec(0, mapOf("exam" to examId.toString(), "student" to s.id.toString()))
                    Db.put("marks", cur.with("s_" + sub.id, clean))
                }, singleLine = true, modifier = Modifier.width(96.dp), placeholder = { Text("—") },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Text),
                    isError = run { val n = v.toDoubleOrNull(); n != null && n > (sub.num("full").takeIf { it > 0 } ?: 100.0) })
            }
        }
        if (subs.isNotEmpty()) item {
            Spacer(Modifier.height(14.dp))
            PrimaryButton("See results", { Nav.go(Screen.Results(examId)) }, icon = Icons.Filled.Leaderboard)
        }
    }
}

@Composable
fun ResultsScreen(examId: Long) {
    val exam = Db.get("exams", examId)
    if (exam == null) { Spacer(Modifier.fillMaxSize()); return }
    val res = Logic.results(exam)
    Page("Results", exam["name"] + " · " + exam["cls"]) {
        item {
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat("students", res.size.toString(), Modifier.weight(1f))
                Stat("passed", res.count { !it.fail }.toString(), Modifier.weight(1f), Good)
                Stat("failed", res.count { it.fail }.toString(), Modifier.weight(1f), Bad)
            }
            ActionGrid(listOf(
                ("Print result sheet" to Icons.Filled.TableChart) to { Papers.tabulation(exam) },
                ("Print all marksheets" to Icons.Filled.Print) to { Papers.marksheets(exam) }
            ))
            if (res.isEmpty()) EmptyCard("No students in this class yet.", Icons.Filled.School)
        }
        itemsIndexed(res, key = { _, r -> r.student.id }) { i, r ->
            RecordRow((if (r.fail) "" else "${r.position}. ") + r.student["name"],
                "Total ${Fmt.num(r.total)} of ${Fmt.num(r.full)}" + (if (!r.complete) " · marks missing" else ""),
                if (r.fail) "F" else String.format("%.2f", r.gpa) + " " + r.grade, i == 0, i == res.lastIndex,
                { PhotoAvatar(r.student["photo"], r.student["name"], 40.dp) },
                trailColor = if (r.fail) Bad else Good) { Papers.marksheets(exam, r.student.id) }
        }
        if (res.isNotEmpty()) item { SmallNote("Tap a student to print their marksheet.", Modifier.padding(top = 10.dp)) }
    }
}
