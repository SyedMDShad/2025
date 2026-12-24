package bd.shad.madrasa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import bd.shad.madrasa.data.*
import bd.shad.madrasa.paper.Papers

@Composable
fun MoneyPage(root: Boolean) {
    var month by rememberSaveable { mutableStateOf(Fmt.thisMonth()) }; var whole by rememberSaveable { mutableStateOf(false) }
    class D(val sum: Money.Sum, val rows: List<Rec>, val funds: List<Rec>, val last: List<Rec>, val year: Rec)
    val d = live(month, whole) { val y = byId("year", School.year(this))!!; val a = if (whole) y["start"] else "$month-01"; val b = if (whole) y["finish"] else "$month-31"; D(Money.sum(this, a, b), Money.bySource(this, a, b), Money.funds(this).filter { it.long("got") != 0L || it.long("spent") != 0L || it.long("opening") != 0L }, Money.book(this, a, b, limit = 6), y) } ?: return Loading("Money", root)
    val from = if (whole) d.year["start"] else "$month-01"; val to = if (whole) d.year["finish"] else "$month-31"; val label = if (whole) "Year ${d.year["name"]}" else Fmt.month(month)
    Page("Money", root = root, actions = { IconBtn(Icons.Rounded.Print, "Print these accounts") { Papers.go { accounts(this, from, to, whole) } } }) {
        item { Chips(listOf("m" to "By month", "y" to "Whole year"), if (whole) "y" else "m", Modifier.padding(bottom = 10.dp)) { whole = it == "y" }; if (!whole) MonthBar(month) { month = it }
            Column(Modifier.fillMaxWidth().clip(R20).background(C.hero).padding(18.dp)) { Text("Left over, $label", style = T.small, color = C.onHero.copy(alpha = .8f)); Text(Fmt.tk(d.sum.balance), style = T.display, color = if (d.sum.balance < 0) androidx.compose.ui.graphics.Color(0xFFFFB9A8) else C.onHero); Gap(14)
                Row { Column(Modifier.weight(1f)) { Text("Came in", style = T.small, color = C.onHero.copy(alpha = .8f)); Text(Fmt.tk(d.sum.income), style = T.money, color = C.onHero) }; Column(Modifier.weight(1f)) { Text("Went out", style = T.small, color = C.onHero.copy(alpha = .8f)); Text(Fmt.tk(d.sum.spent), style = T.money, color = C.onHero) } } }
            Gap(12); Acts(listOf(Act("New receipt", Icons.Rounded.ReceiptLong) { Nav.go("form", "kind" to "receipt") }, Act("Write spending", Icons.Rounded.RemoveCircleOutline) { Nav.go("form", "kind" to "money") }, Act("Fees", Icons.Rounded.Payments) { Nav.go("fees") }, Act("Salaries", Icons.Rounded.AccountBalanceWallet) { Nav.go("salary") })) }
        val inn = d.rows.filter { it["dir"] == "in" }; val out = d.rows.filter { it["dir"] == "out" }
        if (inn.isNotEmpty()) { item { Section("What came in") }; lines(inn) { x, f, l -> Line(srcLabel(x), "", f, l, Fmt.tk(x.long("amount"))) { openSrc(x) } } }
        if (out.isNotEmpty()) { item { Section("What went out") }; lines(out) { x, f, l -> Line(srcLabel(x), "", f, l, Fmt.tk(x.long("amount"))) { openSrc(x) } } }
        if (d.rows.isEmpty()) item { Gap(12); Empty("No money written for $label.", Icons.Rounded.AccountBalance) }
        if (d.funds.isNotEmpty()) { item { Section("In each fund now", "All funds") { Nav.go("funds") } }; lines(d.funds) { x, f, l -> Line(x["name"], "", f, l, Fmt.tk(x.long("left")), if (x.long("left") < 0) C.bad else C.good) { Nav.go("fund", "id" to x.id) } } }
        if (d.last.isNotEmpty()) { item { Section("Cash book", "See all") { Nav.go("book", "from" to from, "to" to to, "label" to label) } }; lines(d.last) { x, f, l -> BookLine(x, f, l) } }
    }
}
private fun srcLabel(x: Rec) = when { x["src"] == "receipt" -> "Donations, " + x["fund"].ifBlank { "no fund" }.replaceFirstChar { it.lowercase() }; x["src"] == "money" -> x["category"].ifBlank { if (x["dir"] == "in") "Other income" else "Other spending" }; else -> Money.srcName(x["src"]).let { if (it.endsWith("fee")) "Student fees" else if (it == "Salary") "Salaries" else if (it.endsWith("advance")) "Salary advances" else it } }
private fun openSrc(x: Rec) { when (x["src"]) { "receipt" -> Nav.go("list", "kind" to "receipt", "fund_id" to x["fund_id"]); "money" -> Nav.go("list", "kind" to "money"); "fee" -> Nav.go("fees"); "salary", "advance" -> Nav.go("salary"); "meal" -> Nav.go("list", "kind" to "meal"); "stock" -> Nav.go("list", "kind" to "stock") } }
@Composable
fun BookLine(x: Rec, f: Boolean, l: Boolean) = Line(x["title"], join(Money.srcName(x["src"]), Fmt.dateShort(x["date"])), f, l, (if (x.long("amount") > 0) "+" else "") + Fmt.tk(x.long("amount")), if (x.long("amount") > 0) C.good else C.ink) {
    val id = x["ref"]; when (x["src"]) { "receipt" -> Nav.go("record", "kind" to "receipt", "id" to id); "money" -> Nav.go("record", "kind" to "money", "id" to id); "fee" -> showPayment(id.toLong()); "salary", "advance" -> Nav.go("salary", "month" to x["date"].take(7)); "meal" -> Nav.go("record", "kind" to "meal", "id" to id); else -> Nav.go("list", "kind" to "stock") } }
@Composable
fun BookPage(r: Route) {
    val fund = r["fund"].toLongOrNull(); var limit by rememberSaveable { mutableStateOf(200) }
    val d = live(limit) { Money.book(this, r["from"], r["to"].ifBlank { "9999" }, fund, limit) } ?: return Loading("Cash book")
    Page("Cash book", r["label"], actions = { if (d.isNotEmpty()) IconBtn(Icons.Rounded.Print, "Print the cash book") { Papers.go { cashBook(this, Money.book(this, r["from"], r["to"].ifBlank { "9999" }, fund).reversed(), r["label"], Money.before(this, r["from"], fund)) } } }) {
        if (d.isEmpty()) item { Empty("Nothing written yet.", Icons.Rounded.AccountBalance) }
        lines(d) { x, f, l -> BookLine(x, f, l) }
        if (d.size == limit) item { LaunchedEffect(limit) { limit += 400 }; Note("Reading more...") }
    }
}

// ---------- funds ----------
@Composable
fun FundsPage() {
    val d = live { Money.funds(this).filter { it.yes("active") || it.long("left") != 0L } } ?: return Loading("Funds")
    Page("Funds", "What each one got, spent and has now", actions = { IconBtn(Icons.Rounded.Print, "Print the funds") { Papers.go { funds(this) } }; IconBtn(Icons.Rounded.Edit, "Change the list of funds") { Nav.go("edit-funds") } }) {
        lines(d) { x, f, l -> Line(x["name"], if (x.long("got") == 0L && x.long("spent") == 0L) "" else "Got ${Fmt.tk(x.long("got"))}, spent ${Fmt.tk(x.long("spent"))}", f, l, Fmt.tk(x.long("left")), if (x.long("left") < 0) C.bad else if (x.long("left") == 0L) C.soft else C.good) { Nav.go("fund", "id" to x.id) } }
        item { FundSettings() }
    }
}
/** Which fund the fees go into and the kitchen is paid from. */
@Composable
fun FundSettings() {
    class D(val funds: List<Pair<String, String>>, val fee: String, val kitchen: String)
    val d = live { D(Refs.list(this, "fund"), Meta.get(this, "fee_fund"), Meta.get(this, "kitchen_fund")) } ?: return
    Section("Where money belongs"); fun n(id: String) = d.funds.firstOrNull { it.first == id }?.second ?: "Not chosen"
    Line("Student fees go into", n(d.fee), true, false) { pickFrom("Student fees go into", d.funds, d.fee, "No fund") { x -> save { Meta.set(this, "fee_fund", x) } } }
    Line("Kitchen is paid from", n(d.kitchen), false, true) { pickFrom("Kitchen and bazaar are paid from", d.funds, d.kitchen, "No fund") { x -> save { Meta.set(this, "kitchen_fund", x) } } }
    Note("Salaries: each person's own page says which fund pays.")
}
@Composable
fun FundPage(r: Route) {
    val id = r.id()
    class D(val f: Rec?, val last: List<Rec>, val donors: Long)
    val d = live { D(Money.funds(this).firstOrNull { it.id == id }, Money.book(this, "", "9999", id, 12), long("SELECT COUNT(DISTINCT lower(trim(donor))) FROM receipt WHERE fund_id=? AND cancelled=0", id)) } ?: return Loading()
    val f = d.f ?: return Page("Fund") { item { Note("This fund is not here any more.") } }
    Page(f["name"], f["purpose"], actions = { if (id != 0L) { IconBtn(Icons.Rounded.Print, "Print a statement") { Papers.go { fundStatement(this, f) } }; IconBtn(Icons.Rounded.Edit, "Edit") { editFund(f) } } }) {
        item { Card { Text("In hand now", style = T.small, color = C.soft); Text(Fmt.tk(f.long("left")), style = T.display, color = if (f.long("left") < 0) C.bad else C.ink)
                if (f.long("target") > 0) { val got = f.long("got") + f.long("opening"); Gap(12); Bar(got.toFloat() / f.long("target")); Note("Collected ${Fmt.tk(got)} of ${Fmt.tk(f.long("target"))}" + if (got < f.long("target")) ", ${Fmt.tk(f.long("target") - got)} still needed." else ". The target is reached.") } }
            Gap(8); Facts(Triple(Fmt.tk(f.long("got")), "came in", C.good), Triple(Fmt.tk(f.long("spent")), "spent", C.bad), Triple("${d.donors}", if (d.donors == 1L) "donor" else "donors", null)); Gap(10)
            if (id != 0L) Acts(listOf(Act("Add a donation", Icons.Rounded.Add) { Nav.go("form", "kind" to "receipt", "fund_id" to id) }, Act("Write spending", Icons.Rounded.RemoveCircleOutline) { Nav.go("form", "kind" to "money", "fund_id" to id) }, Act("Donations", Icons.Rounded.ReceiptLong) { Nav.go("list", "kind" to "receipt", "fund_id" to id) }, Act(if (f.long("target") > 0) "Change target" else "Set a target", Icons.Rounded.Flag) { editFund(f) })) }
        if (f.long("opening") != 0L) item { Note("Started with ${Fmt.tk(f.long("opening"))}.") }
        item { Section("Latest entries", if (d.last.size == 12) "See all" else "") { Nav.go("book", "from" to "", "fund" to id, "label" to f["name"]) } }
        if (d.last.isEmpty()) item { Note("Nothing yet.") }
        lines(d.last) { x, a, l -> BookLine(x, a, l) }
    }
}
val fundFields = listOf(Field("name", "Name", required = true), Field("name_bn", "Name in Bangla", help = "For printed receipts"), Field("opening", "What it already had", FT.MONEY, help = "The money in this fund before you began writing here"), Field("target", "Target", FT.MONEY, help = "Leave empty if there is none"), Field("purpose", "What it is for", hint = "New mosque floor"))
fun editFund(f: Rec?) = quickForm(if (f == null) "New fund" else f["name"], fundFields, f ?: Rec(), extra = { v, close -> if (f != null) { OnOff("In use", f.yes("active"), "Switched off, it stays in old records but can't be chosen") { on -> close(); save { exec("UPDATE fund SET active=? WHERE id=?", if (on) 1 else 0, f.id) } } } }) { r -> save { save("fund", if (f != null) r.with("id" to f.id) else r.with("sort" to long("SELECT COALESCE(MAX(sort),0)+10 FROM fund"))) } }

/** A small form in a sheet. */
fun quickForm(title: String, fields: List<Field>, start: Rec, sub: String = "", refs: Map<String, List<Pair<String, String>>> = emptyMap(), extra: @Composable (Map<String, String>, () -> Unit) -> Unit = { _, _ -> }, onSave: (Rec) -> Unit) = Over.sheet { close ->
    val v = remember { mutableStateMapOf<String, String>().apply { putAll(toForm(fields, start)) } }; var errors by remember { mutableStateOf(emptyMap<String, String>()) }
    SheetBody(title, sub, foot = { Btn("Save", Icons.Rounded.Check, Modifier.fillMaxWidth()) { errors = problems(fields, v); if (errors.isEmpty()) { close(); onSave(fromForm(fields, v)) } } }) { FormFields(0, fields, v, errors, refs) { errors = errors - it }; extra(v, close) }
}

// ---------- fees ----------
@Composable
fun FeesPage() {
    var month by rememberSaveable { mutableStateOf(Fmt.thisMonth()) }; var cls by rememberSaveable { mutableStateOf("") }; var show by rememberSaveable { mutableStateOf("due") }; var q by rememberSaveable { mutableStateOf("") }
    class D(val list: List<Rec>, val classes: List<Rec>, val left: List<Rec>, val got: Long)
    val d = live(month, cls) { D(Money.feeList(this, month, cls.toLongOrNull() ?: 0), School.usedClasses(this), Money.leftDue(this), long("SELECT COALESCE(SUM(amount),0) FROM ledger WHERE src='fee' AND date LIKE ?", "$month%")) } ?: return Loading("Fees")
    val list = d.list.filter { (q.isBlank() || it["name"].contains(q.trim(), true) || it["roll"] == Fmt.enDigits(q.trim())) && when (show) { "due" -> it.long("due") > 0; "paid" -> it.long("charged") > 0 && it.long("due_now") == 0L; else -> true } }
    val charged = d.list.sumOf { it.long("charged") }; val paid = d.list.sumOf { it.long("paid_now") }
    Page("Fees", actions = { IconBtn(Icons.Rounded.Print, "Print the fee list") { val c = cls.toLongOrNull() ?: 0; val m = month; Papers.go { fees(this, m, c) } } }) {
        item { MonthBar(month) { month = it }
            Card { Row { Column(Modifier.weight(1f)) { Text("Paid for this month", style = T.small, color = C.soft); Text(Fmt.tk(paid), style = T.figure, color = C.good) }; Column(Modifier.weight(1f)) { Text("Still owed, all months", style = T.small, color = C.soft); Text(Fmt.tk(d.list.sumOf { it.long("due") }), style = T.figure, color = C.bad) } }
                if (charged > 0) { Gap(12); Bar(paid.toFloat() / charged); Note("${Fmt.tk(charged)} due for ${Fmt.month(month)}. ${Fmt.tk(d.got)} was taken in during the month.") } }; Gap(12)
            if (d.classes.size > 1) Chips(listOf("" to "All classes") + d.classes.map { it["id"] to it["name"] }, cls, Modifier.padding(bottom = 8.dp)) { cls = it }
            Chips(listOf("due" to "Owes", "paid" to "Paid this month", "all" to "Everybody"), show, Modifier.padding(bottom = 12.dp)) { show = it }; if (d.list.size > 12) Search(q, { q = it }, "Name or roll") }
        if (d.list.isEmpty()) item { Empty("Add students and what they pay each month. Write 0 for those who study free.", Icons.Rounded.Payments) }
        else if (list.isEmpty()) item { Empty(if (show == "due") "Nobody owes anything." else "Nobody here.", Icons.Rounded.Done) }
        lines(list, { it.id }) { s, f, l -> val older = s.long("due") - s.long("due_now")
            Line(s["name"], join(s["cls"], if (s.long("fee") > 0) Fmt.tk(s.long("fee")) + " a month" else "Free", if (older > 0) "${Fmt.tk(older)} from before" else ""), f, l, if (s.long("due") > 0) Fmt.tk(s.long("due")) else if (s.long("charged") > 0) "Paid" else "", if (s.long("due") > 0) C.bad else C.good, lead = { Avatar(s["photo"], s["name"]) }) { payFee(s.id) } }
        item { Gap(14); val due = d.list.filter { it.long("due") > 0 && it.has("phone") }.map { it["phone"] }.distinct()
            Acts(listOfNotNull(Act("Charge a class", Icons.Rounded.GroupAdd) { chargeClass(d.classes, cls) }, if (due.isNotEmpty()) Act("Remind ${due.size}", Icons.Rounded.Sms) { work({ n: String -> textMany(due, "Assalamu alaikum. A gentle reminder: the madrasa fee is still due. $n") }) { Papers.madrasa(this) } } else null))
            Note("A month's fee is written by itself on the first day you open the app in that month.") }
        if (d.left.isNotEmpty()) { item { Section("Left, but still owe") }; lines(d.left) { s, f, l -> Line(s["name"], s["phone"], f, l, Fmt.tk(s.long("due")), C.bad) { Nav.go("fee-student", "id" to s.id) } } }
    }
}
private fun chargeClass(classes: List<Rec>, now: String) = quickForm("Charge a class", listOf(Field("class_id", "Class", FT.REF, ref = "class", help = "Leave empty for all classes"), Field("kind", "What for", FT.CHOICE, Money.feeKinds.drop(1), required = true), Field("amount", "Amount for each student", FT.MONEY, required = true), Field("note", "Note", hint = "Half-yearly exam")), Rec("class_id" to now, "kind" to "Exam fee"), "Exam fee, admission or books, for every student in it.", mapOf("class" to classes.map { it["id"] to it["name"] })) { r ->
    work({ s: List<Rec> -> Over.ask("Charge ${s.size} students?", "Each of them will owe ${Fmt.tk(r.long("amount"))} more for ${r["kind"].lowercase()}.", "Charge them") { save({ _: Unit -> P.toast("Done") }) { Money.addCharge(this, s.map { it.id }, Fmt.thisMonth(), r["kind"], r.long("amount"), r["note"]) } } }) { School.studying(this, r.long("class_id")) } }

/** Taking money from a student: what is owed is ticked already, the oldest first. */
fun payFee(student: Long) = Over.sheet { close ->
    class D(val s: Rec, val open: List<Rec>, val by: String, val next: String)
    val d = live(student) { val ch = Money.charges(this, student); val lastM = ch.filter { it["kind"] == Money.MONTHLY }.maxOfOrNull { it["month"] } ?: Fmt.shiftMonth(Fmt.thisMonth(), -1); D(School.student(this, student)!!, ch.filter { it.long("due") > 0 }, str("SELECT by_name FROM pay ORDER BY id DESC LIMIT 1"), Fmt.shiftMonth(maxOf(lastM, Fmt.shiftMonth(Fmt.thisMonth(), -1)), 1)) }
    if (d == null) { Gap(320); return@sheet }
    val on = remember { mutableStateMapOf<Long, Boolean>().apply { d.open.filter { it["month"] <= Fmt.thisMonth() }.forEach { put(it.id, true) } } }
    var ahead by remember { mutableStateOf(0) }; val extra = remember { mutableStateListOf<Money.Line>() }
    var typed by remember { mutableStateOf("") }; var method by remember { mutableStateOf("Cash") }; var txn by remember { mutableStateOf("") }; var date by remember { mutableStateOf(Fmt.today()) }; var by by remember { mutableStateOf(d.by) }; var note by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }
    val fee = d.s.long("fee")
    val all = d.open.filter { on[it.id] == true }.map { Money.Line(it.id, it["month"], it["kind"], it.long("due")) } + (0 until ahead).map { Money.Line(0, Fmt.shiftMonth(d.next, it), Money.MONTHLY, fee) } + extra
    val sum = all.sumOf { it.amount }; val pay = if (typed.isBlank()) sum else Fmt.poisha(typed) ?: -1; val bad = pay < 0 || pay > sum
    fun go(print: Boolean) { if (busy || bad || pay == 0L) return; busy = true; var rest = pay; val ls = all.map { l -> val a = minOf(rest, l.amount); rest -= a; l.copy(amount = a) }
        save({ id: Long -> close(); P.toast("${Fmt.tk(pay)} from ${d.s["name"]} saved"); if (print) Papers.go { feeReceipt(this, id) } }, { busy = false }) { Money.takePayment(this, student, date, method, txn, by, note, ls) } }
    SheetBody("Fee from " + d.s["name"], join(d.s["cls"], if (d.s.has("roll")) "Roll " + d.s["roll"] else "", if (fee > 0) Fmt.tk(fee) + " a month" else "Studies free"), foot = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { SoftBtn("Save and print", Icons.Rounded.Print, Modifier.weight(1f).heightIn(min = 52.dp)) { go(true) }; Btn(if (pay > 0 && !bad) "Take ${Fmt.tk(pay)}" else "Take", modifier = Modifier.weight(1f), enabled = !bad && pay > 0) { go(false) } } }) {
        if (d.open.isEmpty() && extra.isEmpty() && ahead == 0) Note("Nothing is owed. You can take a month ahead, or something else.")
        d.open.forEach { c -> Tick(on[c.id] == true, if (c["kind"] == Money.MONTHLY) Fmt.month(c["month"]) else c["kind"], join(if (c["kind"] != Money.MONTHLY) Fmt.month(c["month"]) else "", if (c.long("paid") > 0) "${Fmt.tk(c.long("paid"))} of ${Fmt.tk(c.long("amount"))} paid" else "", c["note"]), Fmt.tk(c.long("due"))) { on[c.id] = on[c.id] != true; typed = "" } }
        (0 until ahead).forEach { i -> Tick(true, Fmt.month(Fmt.shiftMonth(d.next, i)), "Ahead", Fmt.tk(fee)) { ahead--; typed = "" } }
        extra.toList().forEach { e -> Tick(true, e.kind, "", Fmt.tk(e.amount)) { extra.remove(e); typed = "" } }
        Row { if (fee > 0) TextBtn("+ A month ahead") { ahead++; typed = "" }; TextBtn("+ Something else") { quickForm("Something else", listOf(Field("kind", "What for", FT.CHOICE, Money.feeKinds.drop(1), required = true), Field("amount", "Amount", FT.MONEY, required = true)), Rec("kind" to "Admission")) { r -> extra.add(Money.Line(0, Fmt.thisMonth(), r["kind"], r.long("amount"))); typed = "" } } }; Gap(8)
        Input("Amount taken", typed.ifBlank { if (sum > 0) Fmt.typed(sum) else "" }, { typed = it }, keys = Keys.DECIMAL, prefix = "৳", error = if (typed.isNotBlank() && bad) (if (pay > sum) "That is more than what is ticked. Add a month ahead or something else." else "Write an amount, like 500") else "", help = if (!bad && pay in 1 until sum) "The oldest is paid first. ${Fmt.tk(sum - pay)} stays owed." else "")
        Text("Paid by", style = T.label, color = C.soft); Gap(6); Wrap(Opts.pay.map { it to it }, method) { method = it }; Gap(14); if (method != "Cash") Input("Transaction ID", txn, { txn = it })
        DateBox("Date", date, clear = false) { date = it }; Input("Received by", by, { by = it }); Input("Note", note, { note = it })
        TextBtn("Fee history of ${d.s["name"]}", modifier = Modifier.fillMaxWidth()) { close(); Nav.go("fee-student", "id" to student) }
    }
}
@Composable
private fun Tick(on: Boolean, a: String, b: String, c: String, f: () -> Unit) = Row(Modifier.fillMaxWidth().clip(R14).clickable(onClick = f).padding(vertical = 8.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(if (on) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank, if (on) "Ticked" else "Not ticked", tint = if (on) C.lapisText else C.soft); GapW(10); Column(Modifier.weight(1f)) { Text(a, style = T.head); if (b.isNotBlank()) Text(b, style = T.small, color = C.soft) }; Text(c, style = T.money) }

@Composable
fun FeeStudent(r: Route) {
    val id = r.id()
    class D(val s: Rec, val charges: List<Rec>, val pays: List<Rec>, val due: Long)
    val d = live { D(School.student(this, id)!!, Money.charges(this, id).reversed(), Money.payments(this, id), Money.dueOf(this, id)) } ?: return Loading("Fees")
    Page("Fees", d.s["name"], actions = { IconBtn(Icons.Rounded.Print, "Print the fee history") { Papers.go { feeHistory(this, d.s) } } }, bottom = { AddBtn("Take a fee", Icons.Rounded.Payments) { payFee(id) } }) {
        item { Card { Text(if (d.due > 0) "Owed now" else "Nothing owed", style = T.small, color = C.soft); Text(Fmt.tk(d.due), style = T.display, color = if (d.due > 0) C.bad else C.good) } }
        item { Section("Receipts") }; if (d.pays.isEmpty()) item { Note("No payment yet.") }
        lines(d.pays, { "p" + it.id }) { x, f, l -> Line("No. ${x["no"]}" + if (x.yes("cancelled")) " · Cancelled" else "", join(Fmt.date(x["date"]), x["method"]), f, l, Fmt.tk(x.long("amount")), strike = x.yes("cancelled")) { showPayment(x.id) } }
        item { Section("What was charged") }; if (d.charges.isEmpty()) item { Note("Nothing yet.") }
        lines(d.charges, { "c" + it.id }) { c, f, l -> Line(if (c["kind"] == Money.MONTHLY) Fmt.month(c["month"]) else c["kind"], join(if (c["kind"] != Money.MONTHLY) Fmt.month(c["month"]) else "", Fmt.tk(c.long("amount")), c["note"]), f, l, if (c.long("due") > 0) Fmt.tk(c.long("due")) + " owed" else if (c.long("amount") == 0L) "Waived" else "Paid", if (c.long("due") > 0) C.bad else C.good) {
            quickForm(if (c["kind"] == Money.MONTHLY) Fmt.month(c["month"]) else c["kind"], listOf(Field("amount", "What this student has to pay", FT.MONEY, help = "Write less for a discount, or 0 to let it go." + if (c.long("paid") > 0) " ${Fmt.tk(c.long("paid"))} is paid already." else ""), Field("note", "Reason", hint = "Discount for two brothers")), c) { n -> save { exec("UPDATE charge SET amount=?, note=? WHERE id=?", maxOf(n.long("amount"), c.long("paid")), n["note"], c.id) } } } }
    }
}
fun showPayment(id: Long) = Over.sheet { close ->
    class D(val p: Rec, val lines: List<Rec>, val who: String)
    val d = live(id) { val p = Money.payment(this, id)!!; D(p, Money.lines(this, id), str("SELECT name FROM student WHERE id=?", p.long("student_id"))) }
    if (d == null) { Gap(200); return@sheet }
    SheetBody("Fee receipt no. ${d.p["no"]}", join(d.who, Fmt.date(d.p["date"]), d.p["method"]), foot = { if (!d.p.yes("cancelled")) { Btn("Print", Icons.Rounded.Print, Modifier.fillMaxWidth()) { close(); Papers.go { feeReceipt(this, id) } }; TextBtn("Cancel this receipt", C.bad, Modifier.fillMaxWidth()) { close(); cancelReceipt("pay", d.p) } } else TextBtn("Close", modifier = Modifier.fillMaxWidth(), onClick = close) }) {
        if (d.p.yes("cancelled")) Text("Cancelled" + if (d.p.has("cancel_note")) ": " + d.p["cancel_note"] else "", style = T.head, color = C.bad)
        d.lines.forEach { Row(Modifier.padding(vertical = 5.dp)) { Text(if (it["kind"] == Money.MONTHLY) Fmt.month(it["month"]) else it["kind"], style = T.body, modifier = Modifier.weight(1f)); Text(Fmt.tk(it.long("amount")), style = T.money) } }
        Row(Modifier.padding(vertical = 8.dp)) { Text("Total", style = T.head, modifier = Modifier.weight(1f)); Text(Fmt.tk(d.p.long("amount")), style = T.figure) }; if (d.p.has("by_name")) Note("Received by " + d.p["by_name"]); if (d.p.has("note")) Note(d.p["note"])
    }
}

// ---------- salaries ----------
@Composable
fun SalaryPage(r: Route) {
    var month by rememberSaveable { mutableStateOf(r["month"].ifBlank { Fmt.thisMonth() }) }
    val d = live(month) { Money.salarySheet(this, month) } ?: return Loading("Salary sheet")
    val paid = d.filter { it.yes("paid") }
    Page("Salary sheet", actions = { if (d.isNotEmpty()) IconBtn(Icons.Rounded.Print, "Print the salary sheet") { val m = month; Papers.go { salary(this, m) } } }) {
        item { MonthBar(month) { month = it }; if (d.isNotEmpty()) { Facts(Triple(Fmt.tk(d.sumOf { it.long("net") }), "to pay this month", null), Triple("${paid.size} of ${d.size}", "paid", if (paid.size == d.size) C.good else null)); Gap(12) } }
        if (d.isEmpty()) item { Empty("Add teachers and staff with their monthly salary first.", Icons.Rounded.AccountBalanceWallet, "Teachers and staff") { Nav.go("list", "kind" to "staff") } }
        lines(d, { it.id }) { s, f, l -> Line(s["name"], join(s["role"], if (s.long("bonus") > 0) "Bonus ${Fmt.tk(s.long("bonus"))}" else "", if (s.long("cut") > 0) "Cut ${Fmt.tk(s.long("cut"))}" else "", if (s.long("advance_cut") > 0) "Advance −${Fmt.tk(s.long("advance_cut"))}" else "", if (s.long("advance_left") > 0) "${Fmt.tk(s.long("advance_left"))} advance open" else ""), f, l, Fmt.tk(s.long("net")), trailSub = if (s.yes("paid")) "Paid" else "Not paid", trailColor = if (s.yes("paid")) C.good else C.ink, lead = { Avatar(s["photo"], s["name"]) }) { paySalary(s, month) } }
    }
}
private fun paySalary(s: Rec, month: String) = Over.sheet { close ->
    var basic by remember { mutableStateOf(Fmt.typed(s.long("basic"))) }; fun t(k: String) = if (s.long(k) == 0L) "" else Fmt.typed(s.long(k))
    var bonus by remember { mutableStateOf(t("bonus")) }; var cut by remember { mutableStateOf(t("cut")) }; var adv by remember { mutableStateOf(t("advance_cut")) }
    var paid by remember { mutableStateOf(s.yes("paid")) }; var on by remember { mutableStateOf(s["paid_on"].ifBlank { Fmt.today() }) }; var how by remember { mutableStateOf(s["method"].ifBlank { "Cash" }) }; var note by remember { mutableStateOf(s["pay_note"]) }
    fun p(x: String) = if (x.isBlank()) 0L else Fmt.poisha(x) ?: -1L
    val open = s.long("advance_left") + if (s.yes("paid")) s.long("advance_cut") else 0; val parts = listOf(p(basic), p(bonus), p(cut), p(adv)); val net = parts[0] + parts[1] - parts[2] - parts[3]; val ok = parts.all { it >= 0 } && net >= 0 && parts[3] <= open
    fun go(pay: Boolean) { close(); save({ _: Any -> P.toast(if (pay) "${s["name"]} is paid" else "Saved") }) { Money.saveSalary(this, s.id, month, Rec("basic" to parts[0], "bonus" to parts[1], "cut" to parts[2], "advance_cut" to parts[3], "paid" to if (pay) 1 else 0, "paid_on" to if (pay) on else "", "method" to how, "note" to note)) } }
    SheetBody(s["name"], Fmt.month(month) + " · " + s["role"], foot = { Btn(if (paid) "Save" else "Pay ${Fmt.tk(net)}", Icons.Rounded.Check, Modifier.fillMaxWidth(), ok) { go(true) }; TextBtn(if (paid) "Mark as not paid" else "Save without paying", C.soft, Modifier.fillMaxWidth()) { if (ok) go(false) } }) {
        Input("Salary", basic, { basic = it }, keys = Keys.DECIMAL, prefix = "৳"); Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Input("Bonus", bonus, { bonus = it }, Modifier.weight(1f), hint = "0", keys = Keys.DECIMAL, prefix = "৳"); Input("Cut", cut, { cut = it }, Modifier.weight(1f), hint = "0", keys = Keys.DECIMAL, prefix = "৳") }
        if (open > 0 || parts[3] != 0L) Input("Take back from the advance", adv, { adv = it }, hint = "0", keys = Keys.DECIMAL, prefix = "৳", help = "${Fmt.tk(open)} of the advance is still open.", error = if (parts[3] > open) "Only ${Fmt.tk(open)} is open" else "")
        Card(Modifier.padding(bottom = 14.dp), color = C.lapisSoft) { Text("To pay", style = T.small, color = C.soft); Text(if (ok) Fmt.tk(net) else "Check the amounts", style = T.figure) }
        Text("Paid by", style = T.label, color = C.soft); Gap(6); Wrap(Opts.pay.map { it to it }, how) { how = it }; Gap(14); DateBox("Paid on", on, clear = false) { on = it }; Input("Note", note, { note = it })
        SoftBtn("Give an advance", Icons.Rounded.Add, Modifier.fillMaxWidth()) { close(); quickForm("Advance for " + s["name"], listOf(Field("amount", "Amount", FT.MONEY, required = true), Field("date", "Date", FT.DATE, required = true), Field("note", "Note")), Rec("date" to Fmt.today()), "It counts as spent on that day, and can be taken back from later salaries.") { r -> save({ _: Long -> P.toast("Advance saved") }) { save("advance", r.with("staff_id" to s.id)) } } }
        SoftBtn("Salary history", Icons.Rounded.History, Modifier.fillMaxWidth().padding(top = 8.dp)) { close(); Nav.go("salary-staff", "id" to s.id) }
    }
}
@Composable
fun SalaryStaff(r: Route) {
    val id = r.id(); class D(val s: Rec, val pays: List<Rec>, val adv: List<Rec>, val open: Long)
    val d = live { D(byId("staff", id)!!, recs("SELECT *, basic+bonus-cut-advance_cut AS net FROM salary WHERE staff_id=? ORDER BY month DESC", id), recs("SELECT * FROM advance WHERE staff_id=? ORDER BY date DESC", id), long("SELECT ${Money.ADVANCE_LEFT} FROM staff t WHERE t.id=?", id)) } ?: return Loading()
    Page(d.s["name"], "Salary history") {
        if (d.open != 0L) item { Card(Modifier.padding(bottom = 12.dp), color = C.brassSoft) { Text("${Fmt.tk(d.open)} of advances still open", style = T.head) } }
        lines(d.pays, { "s" + it.id }) { x, f, l -> Line(Fmt.month(x["month"]), if (x.yes("paid")) "Paid " + Fmt.date(x["paid_on"]) else "Not paid", f, l, Fmt.tk(x.long("net")), if (x.yes("paid")) C.good else C.ink) }
        if (d.adv.isNotEmpty()) { item { Section("Advances") }; lines(d.adv, { "a" + it.id }) { x, f, l -> Line(Fmt.date(x["date"]), x["note"], f, l, Fmt.tk(x.long("amount"))) { Over.ask("Delete this advance?", "${Fmt.tk(x.long("amount"))}, ${Fmt.date(x["date"])}. You can put it back for 90 days.", "Delete", danger = true) { save { Trash.remove(this, "advance", x.id, "Salary advance", d.s["name"] + ", " + Fmt.tk(x.long("amount"))) } } } } }
    }
}
