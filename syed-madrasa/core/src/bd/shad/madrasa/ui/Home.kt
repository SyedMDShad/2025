package bd.shad.madrasa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import bd.shad.madrasa.data.*

/** Something that waits to be done, said with its number and one tap away. */
private class Todo(val icon: ImageVector, val title: String, val sub: String, val open: () -> Unit)

@Composable
fun HomePage() {
    class D(val name: String, val students: Long, val year: String, val today: Pair<Int, Int>, val owed: Long, val owing: Int, val month: Money.Sum, val todo: List<Todo>, val event: Rec?, val confirmed: Long, val open: Long, val hifz: Pair<Int, Int>, val empty: Boolean)
    val d = live(Fmt.today()) {
        val t = Fmt.today(); val y = byId("year", School.year(this))!!; val n = long("SELECT COUNT(*) FROM student WHERE status='Studying'")
        val classes = School.usedClasses(this); val taken = long("SELECT COUNT(*) FROM att_day WHERE date=?", t).toInt(); val off = Fmt.dayName(t) == Meta.get(this, "off_day")
        val fees = Money.feeList(this, Fmt.thisMonth()); val owing = fees.filter { it.long("due") > 0 }; val sal = Money.salarySheet(this, Fmt.thisMonth()).filter { !it.yes("paid") }
        val low = recs("SELECT * FROM (${School.STOCK}) WHERE low>0 AND qty<low"); val late = long("SELECT COUNT(*) FROM loan WHERE returned='' AND due<>'' AND due<?", t)
        val ev = rec("SELECT * FROM event WHERE (CASE WHEN end_date='' THEN date ELSE end_date END)>=? ORDER BY date LIMIT 1", t)
        val hz = School.hifzStudents(this); val heard = long("SELECT COUNT(DISTINCT student_id) FROM hifz_log WHERE date=?", t).toInt()
        val todo = buildList {
            if (classes.isNotEmpty() && !off && taken < classes.size) add(Todo(Icons.Rounded.FactCheck, if (taken == 0) "Take attendance" else "Attendance: ${classes.size - taken} more", "$taken of ${classes.size} classes done today") { Nav.go("attendance") })
            if (hz.isNotEmpty() && !off && heard < hz.size) add(Todo(Icons.Rounded.AutoStories, "Hear the hifz lessons", "$heard of ${hz.size} written today") { Nav.go("hifz") })
            if (sal.isNotEmpty() && Fmt.now().dayOfMonth >= 25) add(Todo(Icons.Rounded.AccountBalanceWallet, "Pay ${sal.size} " + if (sal.size == 1) "salary" else "salaries", Fmt.tk(sal.sumOf { it.long("net") }) + " for ${Fmt.month(Fmt.thisMonth())}") { Nav.go("salary") })
            if (low.isNotEmpty()) add(Todo(Icons.Rounded.Inventory2, "Kitchen runs low", low.take(3).joinToString { it["name"] } + if (low.size > 3) " and ${low.size - 3} more" else "") { Nav.go("list", "kind" to "stock") })
            if (late > 0) add(Todo(Icons.Rounded.LocalLibrary, "$late library " + if (late == 1L) "book is late" else "books are late", "See who has them") { Nav.go("list", "kind" to "loan") })
            if (y["finish"] < Fmt.plusDays(t, 21) && (y["finish"] < t || long("SELECT COUNT(*) FROM student") > 0)) add(Todo(Icons.Rounded.EventRepeat, "Start the new school year", if (y["finish"] < t) "${y["name"]} is over" else "${y["name"]} ends on ${Fmt.date(y["finish"])}") { Nav.go("new-year") })
        }
        D(Meta.get(this, "p_nameEn").ifBlank { Meta.get(this, "p_nameBn") }, n, y["name"], (if (off) -1 else taken) to classes.size, owing.sumOf { it.long("due") }, owing.size, Money.sum(this, "${Fmt.thisMonth()}-01", t), todo, ev, long("SELECT COUNT(*) FROM speaker WHERE event_id=? AND status='Confirmed'", ev?.id ?: 0), long("SELECT COUNT(*) FROM event_task WHERE event_id=? AND done=0", ev?.id ?: 0), heard to hz.size, n == 0L)
    }
    val hero = C.hero; val deep = if (C.dark) Color(0xFF101D3E) else Color(0xFF142650)
    LazyColumn(Modifier.fillMaxSize().background(C.bg), contentPadding = PaddingValues(bottom = 120.dp)) {
        item(key = "hero") {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(0.dp, 0.dp, 30.dp, 30.dp)).background(Brush.verticalGradient(listOf(hero, deep))).drawBehind { tiles(Color(0xFFD9A94C).copy(alpha = 0.16f), 74.dp.toPx()) }.windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(horizontal = 20.dp).padding(top = 18.dp, bottom = 22.dp)) {
                Text(Fmt.dayName(Fmt.today()) + ", " + Fmt.date(Fmt.today()), style = T.small, color = Color(0xFFE6C98F))
                Gap(4)
                Text(d?.name?.ifBlank { "Madrasa" } ?: "", style = T.display, color = C.onHero, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() }); Gap(16)
                Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).clip(R14).background(Color.White.copy(alpha = .13f)).clickable { Nav.go("search") }.padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Search, null, tint = C.onHero, modifier = Modifier.size(20.dp)); GapW(10); Text("Find a student, donor or receipt", style = T.body, color = C.onHero.copy(alpha = .88f)) }
                if (d != null && !d.empty) { Gap(16); Row { HeroFact("${d.students}", if (d.students == 1L) "student" else "students", Modifier.weight(1f)) { Nav.pick(Tab.STUDENTS) }; HeroFact(if (d.today.first < 0) "Off" else "${d.today.first}/${d.today.second}", if (d.today.first < 0) "weekly holiday" else "classes taken", Modifier.weight(1f)) { Nav.go("attendance") }; HeroFact(Fmt.tk(d.owed), "fees owed", Modifier.weight(1.25f)) { Nav.go("fees") } } }
            }
        }
        if (d == null) return@LazyColumn
        item(key = "body") { Column(Modifier.padding(horizontal = 18.dp)) {
            if (P.update.ready.isNotBlank()) { Gap(14); Card(color = C.brassSoft, onClick = { Nav.go("update") }) { Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.SystemUpdate, null, tint = C.brassText); GapW(12); Column { Text("Version ${P.update.ready} is ready", style = T.head); Text("Tap to update. Your records stay.", style = T.small, color = C.soft) } } } }
            if (d.name.isBlank()) { Gap(14); Card(onClick = { Nav.go("details") }) { Text("What is your madrasa called?", style = T.head); Text("Its name, address and phone go on top of every receipt and paper.", style = T.small, color = C.soft); Gap(10); SoftBtn("Write the name", Icons.Rounded.Edit, Modifier.fillMaxWidth()) { Nav.go("details") } } }
            if (d.empty) { Section("Begin here"); Line("Add your students", "Attendance, fees and marks use this list", true, false, lead = { ArchIcon(Icons.Rounded.School) }) { Nav.go("student-form") }; Line("Teachers and staff", "For the salary sheet and ID cards", false, false, lead = { ArchIcon(Icons.Rounded.Groups) }) { Nav.go("list", "kind" to "staff") }; Line("Write a donation", "With a printed receipt", false, true, lead = { ArchIcon(Icons.Rounded.ReceiptLong) }) { Nav.go("form", "kind" to "receipt") } }
            if (d.todo.isNotEmpty()) { Section("To do"); d.todo.forEachIndexed { i, t -> Line(t.title, t.sub, i == 0, i == d.todo.lastIndex, lead = { ArchIcon(t.icon, bg = C.brassSoft, fg = C.brassText) }, end = { Icon(Icons.Rounded.ChevronRight, null, tint = C.soft) }, onClick = t.open) } }
            Section("Write something"); val quick = listOf(Act("Donation", Icons.Rounded.ReceiptLong) { Nav.go("form", "kind" to "receipt") }, Act("Fee", Icons.Rounded.Payments) { pickStudent("Fee from whom?") { payFee(it) } }, Act("Spending", Icons.Rounded.RemoveCircleOutline) { Nav.go("form", "kind" to "money") }, Act("Student", Icons.Rounded.PersonAdd) { Nav.go("student-form") })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { quick.forEach { a -> Column(Modifier.weight(1f).clip(R20).background(C.card).border(1.dp, C.line, R20).clickable(onClick = a.run).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) { ArchIcon(a.icon, 44.dp); Gap(6); Text(a.label, style = T.label) } } }
            d.event?.let { e -> val days = Fmt.daysUntil(e["date"]) ?: 0; Section("Next event"); Card(onClick = { Nav.go("record", "kind" to "event", "id" to e.id) }) { Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(62.dp, 72.dp).clip(Arch).background(C.lapis), contentAlignment = Alignment.Center) { Column(Modifier.padding(top = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) { Text(if (days <= 0) "Now" else "$days", style = T.title, color = Color(0xFFFFFDF6)); if (days > 0) Text(if (days == 1L) "day" else "days", style = T.tiny, color = Color(0xFFFFFDF6)) } }; GapW(14)
                Column { Text(e["title"], style = T.head, maxLines = 2); Text(join(Fmt.date(e["date"]), e["venue"]), style = T.small, color = C.soft); Text("${d.confirmed} speakers confirmed, ${d.open} things to do", style = T.small, color = C.lapisText) } } } }
            Section("${Fmt.month(Fmt.thisMonth())} so far"); Card(onClick = { Nav.pick(Tab.MONEY) }) { Row { Column(Modifier.weight(1f)) { Text("Came in", style = T.small, color = C.soft); Text(Fmt.tk(d.month.income), style = T.head, color = C.good) }; Column(Modifier.weight(1f)) { Text("Went out", style = T.small, color = C.soft); Text(Fmt.tk(d.month.spent), style = T.head, color = C.bad) }; Column(Modifier.weight(1f)) { Text("Left over", style = T.small, color = C.soft); Text(Fmt.tk(d.month.balance), style = T.head) } } }
        } }
    }
}
@Composable private fun HeroFact(v: String, l: String, m: Modifier, f: () -> Unit) = Column(m.clip(R14).clickable(onClick = f).padding(vertical = 4.dp)) { Text(v, style = T.figure, color = C.onHero, maxLines = 1); Text(l, style = T.small, color = C.onHero.copy(alpha = .82f)) }
fun pickStudent(title: String, then: (Long) -> Unit) = work({ l: List<Pair<String, String>> -> if (l.isEmpty()) P.toast("Add a student first") else pickFrom(title, l) { then(it.toLong()) } }) { Refs.list(this, "student") }

@Composable
fun ToolsPage(root: Boolean) {
    var q by rememberSaveable { mutableStateOf("") }
    val shown = Tools.all.filter { q.isBlank() || (it.title + " " + it.words + " " + it.group).contains(q.trim(), true) }
    Page("Tools", root = root, acts = false) {
        item(key = "s") { Search(q, { q = it }, "Find a tool") }
        Tools.groups.forEach { g -> val l = shown.filter { it.group == g }; if (l.isNotEmpty()) { item(key = g) { Section(g) }
            item(key = "$g-t") { l.chunked(2).forEach { row -> Row(Modifier.padding(bottom = 8.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) { row.forEach { t -> Row(Modifier.weight(1f).fillMaxHeight().heightIn(min = 66.dp).clip(R20).background(C.card).border(1.dp, C.line, R20).clickable(onClick = t.open).padding(10.dp), verticalAlignment = Alignment.CenterVertically) { ArchIcon(t.icon, 38.dp); GapW(10); Text(t.title, style = T.label, maxLines = 2) } }; if (row.size == 1) Spacer(Modifier.weight(1f)) } } } } }
        if (shown.isEmpty()) item { Empty("No tool with that name.", Icons.Rounded.SearchOff) }
    }
}

@Composable
fun SearchPage() {
    var q by rememberSaveable { mutableStateOf("") }
    class D(val students: List<Rec>, val receipts: List<Rec>, val donors: List<Rec>, val staff: List<Rec>, val fees: List<Rec>)
    val d = live(q) { val t = q.trim(); val n = Fmt.enDigits(t); val like = "%$t%"; val num = n.all { it.isDigit() }
        if (t.length < 2 && !num || t.isEmpty()) D(emptyList(), emptyList(), emptyList(), emptyList(), emptyList()) else D(
            recs("${School.STUDENT} WHERE s.name LIKE ? OR s.name_bn LIKE ? OR s.father LIKE ? OR (s.phone LIKE ? AND length(?)>3)${School.BY_ROLL} LIMIT 25", School.year(this), like, like, like, "%$n%", n),
            if (num) recs("SELECT * FROM (${Kinds["receipt"].sql}) WHERE no=? OR (phone LIKE ? AND length(?)>5) ORDER BY no DESC LIMIT 15", n.toLongOrNull(), "%$n%", n) else emptyList(),
            if (num) emptyList() else recs("SELECT donor AS name, COUNT(*) AS n, SUM(amount) AS total, MAX(phone) AS phone FROM receipt WHERE cancelled=0 AND donor LIKE ? GROUP BY lower(trim(donor)) ORDER BY SUM(amount) DESC LIMIT 15", like),
            recs("SELECT * FROM staff WHERE name LIKE ? OR name_bn LIKE ? OR (phone LIKE ? AND length(?)>3) LIMIT 10", like, like, "%$n%", n), if (num) recs("SELECT p.*, s.name FROM pay p JOIN student s ON s.id=p.student_id WHERE p.no=?", n.toLongOrNull()) else emptyList()) }
    Page("Find", big = false) {
        item(key = "q") { Gap(6); Search(q, { q = it }, "Name, phone or receipt number") }
        if (d == null) return@Page
        if (d.students.isNotEmpty()) { item { Section("Students") }; lines(d.students, { "s" + it.id }) { s, f, l -> StudentLine(s, f, l, if (s["status"] != "Studying") s["status"] else "") { Nav.go("student", "id" to s.id) } } }
        if (d.staff.isNotEmpty()) { item { Section("Teachers and staff") }; lines(d.staff, { "t" + it.id }) { s, f, l -> Line(s["name"], s["role"], f, l, lead = { Avatar(s["photo"], s["name"]) }) { Nav.go("record", "kind" to "staff", "id" to s.id) } } }
        if (d.donors.isNotEmpty()) { item { Section("Donors") }; lines(d.donors) { x, f, l -> Line(x["name"], "${x["n"]} " + if (x["n"] == "1") "donation" else "donations", f, l, Fmt.tk(x.long("total"))) { Nav.go("list", "kind" to "receipt", "donor" to x["name"]) } } }
        if (d.receipts.isNotEmpty()) { item { Section("Donation receipts") }; lines(d.receipts, { "r" + it.id }) { x, f, l -> KindLine(Kinds["receipt"], x, f, l) { Nav.go("record", "kind" to "receipt", "id" to x.id) } } }
        if (d.fees.isNotEmpty()) { item { Section("Fee receipts") }; lines(d.fees, { "f" + it.id }) { x, f, l -> Line(x["name"], "No. ${x["no"]} · ${Fmt.date(x["date"])}", f, l) { showPayment(x.id) } } }
        if (q.isNotBlank() && d.students.isEmpty() && d.staff.isEmpty() && d.donors.isEmpty() && d.receipts.isEmpty() && d.fees.isEmpty()) item { Note("Nothing found for \"$q\".") }
    }
}

@Composable
fun MenuPage() {
    val d = live { recs("SELECT * FROM menu").associateBy { it.int("day") } } ?: return Loading("Weekly menu")
    Page("Weekly menu", "The same every week, for the kitchen wall", actions = { IconBtn(Icons.Rounded.Print, "Print the menu") { bd.shad.madrasa.paper.Papers.go { menu(this) } } }) {
        lines((0..6).toList()) { i, f, l -> val r = d[i] ?: Rec(); Line(Fmt.daysEn[i], join(r["b"], r["l"], r["d"]).ifBlank { "Not written yet" }, f, l) {
            quickForm(Fmt.daysEn[i], listOf(Field("b", "Breakfast"), Field("l", "Lunch"), Field("d", "Dinner"), Field("notes", "Note")), r) { n -> save { exec("INSERT OR REPLACE INTO menu(day,b,l,d,notes) VALUES(?,?,?,?,?)", i, n["b"], n["l"], n["d"], n["notes"]) } } } }
    }
}
