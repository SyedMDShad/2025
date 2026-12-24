package bd.shad.madrasa.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import bd.shad.madrasa.data.*
import bd.shad.madrasa.paper.Papers

@Composable fun toneColor(t: String): Color = when (t) { "good" -> C.good; "bad" -> C.bad; "warn" -> C.warn; else -> Color.Unspecified }

/** Builds the question to the records for a list page; also used for printing the same list. */
private class Ask(val k: Kind, val preset: Map<String, String>, val q: String, val filter: String, val month: String) {
    val args = ArrayList<Any?>()
    val where: String = buildList {
        preset.forEach { (c, v) -> add("$c=?"); args.add(v.toLongOrNull() ?: v) }
        if (filter.isNotBlank()) { add("${k.filter}=?"); args.add(filter.toLongOrNull() ?: filter) }
        if (month.isNotBlank()) { add("${k.dateCol} LIKE ?"); args.add("$month%") }
        if (q.isNotBlank()) { add(k.search.joinToString(" OR ", "(", ")") { "$it LIKE ?" }); k.search.forEach { _ -> args.add("%" + (if (q.all { c -> c.isDigit() || c in '০'..'৯' }) Fmt.enDigits(q) else q.trim()) + "%") } }
    }.let { if (it.isEmpty()) "" else " WHERE " + it.joinToString(" AND ") }
    fun rows(db: Sql, limit: Int) = db.recs("SELECT * FROM (${k.sql})$where ORDER BY ${k.order} LIMIT $limit", *args.toTypedArray())
}

@Composable
fun ListPage(r: Route) {
    val k = Kinds[r["kind"]]
    val preset = remember(r.key) { r.args.filterKeys { it != "kind" } }
    var q by rememberSaveable { mutableStateOf("") }; var filter by rememberSaveable { mutableStateOf("") }; var month by rememberSaveable { mutableStateOf("") }; var limit by rememberSaveable { mutableStateOf(100) }
    class D(val rows: List<Rec>, val n: Long, val all: Long, val sum: Long, val opts: List<Pair<String, String>>, val about: String)
    val d = live(q, filter, month, limit) {
        val a = Ask(k, preset, q, filter, month); val base = Ask(k, preset, "", "", "")
        val ref = k.fields.firstOrNull { it.key == k.filter }?.ref ?: ""
        val opts = if (k.filter.isBlank()) emptyList() else query("SELECT ${k.filter}, COUNT(*) FROM (${k.sql})${base.where} GROUP BY ${k.filter} ORDER BY COUNT(*) DESC", base.args) { it.str(0) ?: "" }.filter { it.isNotBlank() && it !in preset.values }
            .map { v -> v to if (ref.isNotBlank()) Refs.name(this, ref, v) else if (k.table == "money") (if (v == "in") "Came in" else "Spent") else v }
        val not = if (k.fields.any { it.key == "no" } && k.sumCol.isNotBlank()) "CASE WHEN cancelled=1 THEN 0 ELSE ${k.sumCol} END" else if (k.table == "money") "CASE WHEN dir='in' THEN amount ELSE -amount END" else k.sumCol
        D(a.rows(this, limit), long("SELECT COUNT(*) FROM (${k.sql})${a.where}", *a.args.toTypedArray()), long("SELECT COUNT(*) FROM (${k.sql})${base.where}", *base.args.toTypedArray()),
            if (k.sumCol.isNotBlank()) long("SELECT SUM($not) FROM (${k.sql})${a.where}", *a.args.toTypedArray()) else 0, opts,
            preset.entries.mapNotNull { (c, v) -> k.fields.firstOrNull { it.key == c }?.ref?.takeIf { it.isNotBlank() }?.let { Refs.name(this, it, v) } }.joinToString())
    } ?: return Loading(k.title)
    val note = join(d.about, d.opts.firstOrNull { it.first == filter }?.second ?: "", if (month.isNotBlank()) Fmt.month(month) else "")
    Page(k.title, d.about, actions = {
        if (d.n > 0 && k.print.isNotEmpty()) IconBtn(Icons.Rounded.Print, "Print this list") { Papers.go { list(this, k, Ask(k, preset, q, filter, month).rows(this, 5000), note) } }
    }, bottom = { AddBtn("Add " + k.one.lowercase()) { Nav.go("form", "kind" to k.table, *preset.toList().toTypedArray()) } }) {
        if (d.all > 8 || q.isNotBlank()) item(key = "search") { Search(q, { q = it; limit = 100 }, "Search " + k.title.lowercase()) }
        if (k.dateCol.isNotBlank() && d.all > 8) item(key = "month") { Chips(listOf("" to "All time", Fmt.thisMonth() to "This month", Fmt.shiftMonth(Fmt.thisMonth(), -1) to "Last month") + (if (month.isNotBlank() && month !in listOf(Fmt.thisMonth(), Fmt.shiftMonth(Fmt.thisMonth(), -1))) listOf(month to Fmt.monthShort(month)) else emptyList()) + listOf("pick" to "Another month"), month, Modifier.padding(bottom = 10.dp)) { m -> if (m == "pick") pickFrom("Which month?", (0..59).map { Fmt.shiftMonth(Fmt.thisMonth(), -it) }.map { it to Fmt.month(it) }, month) { month = it } else month = m } }
        if (d.opts.size > 1) item(key = "filter") { Chips(listOf("" to "All") + d.opts, filter, Modifier.padding(bottom = 12.dp)) { filter = it; limit = 100 } }
        if (k.sumCol.isNotBlank() && d.n > 0) item(key = "sum") { Row(Modifier.fillMaxWidth().padding(bottom = 10.dp, start = 2.dp, end = 2.dp), verticalAlignment = Alignment.Bottom) { Text(Fmt.tk(d.sum), style = T.figure, color = if (d.sum < 0) C.bad else C.ink, modifier = Modifier.weight(1f)); Text("${d.n} " + if (d.n == 1L) "entry" else "entries", style = T.small, color = C.soft) } }
        if (d.all == 0L) item(key = "empty") { Empty(k.empty.ifBlank { "Nothing here yet." }, k.icon) }
        else if (d.rows.isEmpty()) item(key = "none") { Empty("Nothing matches.", Icons.Rounded.SearchOff) }
        lines(d.rows, { it.id }) { x, f, l -> KindLine(k, x, f, l) { Nav.go("record", "kind" to k.table, "id" to x.id) } }
        if (d.rows.size < d.n) item(key = "more") { LaunchedEffect(limit) { limit += 200 }; Note("Reading more...", Modifier.padding(12.dp)) }
    }
}
@Composable
fun KindLine(k: Kind, x: Rec, f: Boolean, l: Boolean, onClick: () -> Unit) = Line(k.name(x), k.sub(x) + if (x.yes("cancelled")) " · Cancelled" else "", f, l, k.trail(x), toneColor(k.tone(x)), strike = k.strike(x),
    lead = if (k.photo.isNotBlank()) ({ Avatar(x[k.photo], k.name(x)) }) else if (k.table in setOf("speaker", "volunteer", "alumni")) ({ Avatar("", x["name"]) }) else null, onClick = onClick)

// ---------- one record ----------
@Composable
fun RecordPage(r: Route) {
    val k = Kinds[r["kind"]]; val id = r.id()
    class D(val x: Rec?, val shown: List<Pair<String, String>>, val kids: List<Pair<Kid, List<Rec>>>)
    val d = live(id) {
        val x = rec("SELECT * FROM (${k.sql}) WHERE id=?", id)
        D(x, if (x == null) emptyList() else k.fields.filter { it.type != FT.PHOTO }.map { f -> f.label to show(this, f, x[f.key]) }.filter { it.second.isNotBlank() && it.second != k.name(x) },
            k.kids.map { c -> val ck = Kinds[c.kind]; c to recs("SELECT * FROM (${ck.sql}) WHERE ${c.parent}=? ORDER BY ${ck.order}", id) })
    } ?: return Loading()
    val x = d.x ?: return Page("Not here any more") { item { Note("This was deleted. You can put it back in Settings, Recently deleted.") } }
    Page(k.name(x), k.sub(x), actions = {
        if (!x.yes("cancelled")) IconBtn(Icons.Rounded.Edit, "Edit") { Nav.go("form", "kind" to k.table, "id" to id) }
        IconBtn(Icons.Rounded.MoreVert, "More") { more(k, x) }
    }) {
        if (x.yes("cancelled")) item { Card(Modifier.padding(bottom = 10.dp), color = C.brassSoft) { Text("Cancelled", style = T.head, color = C.bad); Text(x["cancel_note"].ifBlank { "This receipt does not count in the accounts. Its number stays in the book." }, style = T.small) } }
        if (k.photo.isNotBlank() && x.has(k.photo)) item { Box(Modifier.fillMaxWidth().padding(bottom = 14.dp), contentAlignment = Alignment.Center) { Avatar(x[k.photo], k.name(x), 124.dp) } }
        item { Extras(k, x) }
        val acts = if (k.table == "receipt") receiptActs(x) else if (k.table == "event") eventActs(x) else k.acts(x).filter { a -> x.has("phone") || a.label !in setOf("Call", "Message") }
        if (acts.isNotEmpty()) item { Acts(acts); Gap(14) }
        if (d.shown.isNotEmpty()) item {
            Card(pad = 4) { d.shown.forEachIndexed { i, (l, v) -> Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp)) { Text(l, style = T.small, color = C.soft); Text(v, style = T.body) } } }
        }
        d.kids.forEach { (c, list) ->
            val ck = Kinds[c.kind]
            item(key = "h" + c.kind) { Section(c.title, "Add") { Nav.go("form", "kind" to c.kind, c.parent to id) } }
            if (list.isEmpty()) item(key = "e" + c.kind) { Note("Nothing yet.") }
            lines(list, { c.kind + it.id }) { y, f, l ->
                Line(ck.name(y), ck.sub(y), f, l, if (c.kind == "event_task") "" else ck.trail(y), toneColor(ck.tone(y)), strike = ck.strike(y),
                    end = if (c.kind == "event_task") ({ IconBtn(if (y.yes("done")) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, if (y.yes("done")) "Done" else "Mark done", if (y.yes("done")) C.good else C.soft) { save { exec("UPDATE event_task SET done=1-done WHERE id=?", y.id) } } }) else if (c.kind == "loan" && !y.has("returned")) ({ TextBtn("Came back") { save({ _: Int -> P.toast("Marked as returned") }) { exec("UPDATE loan SET returned=? WHERE id=?", Fmt.today(), y.id) } } }) else null) { Nav.go("form", "kind" to c.kind, "id" to y.id) }
            }
        }
    }
}
fun show(db: Sql, f: Field, v: String): String = when (f.type) {
    FT.DATE -> Fmt.date(v); FT.TIME -> Fmt.time(v); FT.MONEY -> if (v.isBlank() || v == "0") "" else Fmt.tk(v.toLongOrNull() ?: 0); FT.BOOL -> if (v == "1") "Yes" else ""; FT.REF -> Refs.name(db, f.ref, v)
    FT.CHOICE -> if (f.key == "dir") (if (v == "in") "Came in" else if (v == "out") "Spent" else v) else v; else -> v
}
private fun more(k: Kind, x: Rec) = Over.sheet { close ->
    Text(k.name(x), style = T.title, modifier = Modifier.padding(horizontal = 20.dp)); Gap(8)
    Column(Modifier.padding(horizontal = 14.dp)) {
        if (k.table == "receipt") { if (!x.yes("cancelled")) Line("Cancel this receipt", "It stays in the book with its number, but no longer counts", onClick = { close(); cancelReceipt("receipt", x) }) }
        else Line("Delete", "It can be put back for 90 days", onClick = { close(); askDelete(k, x) { Nav.done() } })
    }; Gap(18)
}
fun askDelete(k: Kind, x: Rec, after: () -> Unit) = Over.ask("Delete " + k.name(x).take(60) + "?", (k.keepReason + " You can put it back for 90 days in Settings, Recently deleted.").trim(), "Delete", danger = true) {
    save({ _: Unit -> after(); P.toast("Deleted. It can be put back in Settings.") }) { Trash.remove(this, k.table, x.id, k.one, k.name(x)) }
}
fun cancelReceipt(table: String, x: Rec) = Over.dialog { close ->
    var why by remember { mutableStateOf("") }
    Column(Modifier.padding(22.dp)) { Text("Cancel receipt no. ${x["no"]}?", style = T.title); Gap(8); Text("It stays in the book, marked cancelled, and its money is taken out of the accounts. This cannot be turned back.", style = T.body, color = C.soft); Gap(14)
        Input("Why (optional)", why, { why = it }, hint = "Written twice"); Btn("Cancel the receipt", danger = true, modifier = Modifier.fillMaxWidth()) { close(); save({ _: Unit -> P.toast("Receipt cancelled") }) { Money.cancel(this, table, x.id, why) } }; TextBtn("Keep it", C.soft, Modifier.fillMaxWidth(), close) }
}
private fun receiptActs(x: Rec) = listOf(Act("Print receipt", Icons.Rounded.Print) { Papers.go { receipt(this, x) } },
    Act("Send to donor", Icons.Rounded.Sms) { work({ s: String -> if (x.has("phone")) P.sms(listOf(x["phone"]), s) else P.share(s) }) { Papers.receiptText(this, x) } }).filter { !x.yes("cancelled") }
private fun eventActs(e: Rec) = listOf(Act("Speakers", Icons.Rounded.RecordVoiceOver) { Nav.go("list", "kind" to "speaker", "event_id" to e.id) }, Act("Volunteers", Icons.Rounded.VolunteerActivism) { Nav.go("list", "kind" to "volunteer", "event_id" to e.id) },
    Act("Poster", Icons.Rounded.Palette) { posterFor(e.id) }, Act("Donations", Icons.Rounded.ReceiptLong) { Nav.go("list", "kind" to "receipt", "event_id" to e.id) },
    Act("Print program", Icons.Rounded.Print) { Papers.go { eventProgram(this, e) } }, Act("Print accounts", Icons.Rounded.RequestQuote) { Papers.go { eventMoney(this, e) } },
    Act("Text volunteers", Icons.Rounded.Sms) { work({ p: Pair<List<String>, String> -> if (p.first.isEmpty()) P.toast("No volunteer phone numbers yet") else P.sms(p.first, p.second) }) { recs("SELECT phone FROM volunteer WHERE event_id=? AND phone<>''", e.id).map { it["phone"] } to "Assalamu alaikum. ${e["title"]}, ${Fmt.date(e["date"])}" + (if (e.has("venue")) ", ${e["venue"]}" else "") + "." } })

/** What an event page shows on top: how far along it is. */
@Composable
private fun Extras(k: Kind, x: Rec) {
    if (k.table == "event") {
        val d = live(x.id) { listOf(long("SELECT COUNT(*) FROM speaker WHERE event_id=? AND status<>'Declined'", x.id), long("SELECT COUNT(*) FROM speaker WHERE event_id=? AND status='Confirmed'", x.id), long("SELECT COUNT(*) FROM volunteer WHERE event_id=?", x.id),
            long("SELECT COALESCE(SUM(amount),0) FROM ledger WHERE event_id=? AND amount>0", x.id), long("SELECT COALESCE(SUM(-amount),0) FROM ledger WHERE event_id=? AND amount<0", x.id)) } ?: return
        val days = Fmt.daysUntil(x["date"])
        Facts(Triple(if (days == null) "No date" else if (days > 0) "$days" else if (days == 0L) "Today" else "Over", if (days != null && days > 0) (if (days == 1L) "day to go" else "days to go") else "", null), Triple("${d[1]} of ${d[0]}", "speakers confirmed", null), Triple("${d[2]}", if (d[2] == 1L) "volunteer" else "volunteers", null)); Gap(8)
        Card(Modifier.padding(bottom = 14.dp)) { Row { Column(Modifier.weight(1f)) { Text("Came in", style = T.small, color = C.soft); Text(Fmt.tk(d[3]), style = T.head, color = C.good) }; Column(Modifier.weight(1f)) { Text("Spent", style = T.small, color = C.soft); Text(Fmt.tk(d[4]), style = T.head, color = C.bad) } }
            if (x.long("budget") > 0) { Gap(12); Bar(d[4].toFloat() / x.long("budget")); Note("${Fmt.tk(d[4])} of the ${Fmt.tk(x.long("budget"))} budget") } }
    }
    if (k.table == "receipt") { Text(Fmt.tk(x.long("amount")), style = T.display); Note(Fmt.wordsEn(x.long("amount")), Modifier.padding(bottom = 10.dp)) }
    if (k.table == "stock") Card(Modifier.padding(bottom = 14.dp)) { Text(k.trail(x), style = T.figure, color = if (k.tone(x) == "bad") C.bad else C.ink); Text("in stock now", style = T.small, color = C.soft) }
}

// ---------- writing one ----------
private val formSaver = mapSaver<androidx.compose.runtime.snapshots.SnapshotStateMap<String, String>>({ it.toMap() }, { m -> mutableStateMapOf<String, String>().apply { m.forEach { (k, v) -> put(k, v as String) } } })
@Composable fun rememberForm(): androidx.compose.runtime.snapshots.SnapshotStateMap<String, String> = rememberSaveable(saver = formSaver) { mutableStateMapOf() }

/** Turns a record into what the boxes show, and back. */
fun toForm(fields: List<Field>, r: Rec): Map<String, String> = fields.associate { f -> f.key to if (f.type == FT.MONEY) (if (r.has(f.key)) Fmt.typed(r.long(f.key)).let { if (it == "0" && f.key != "own_fee") "" else it } else "") else r[f.key] }
fun fromForm(fields: List<Field>, v: Map<String, String>): Rec = Rec(fields.associate { f -> f.key to (if (f.showIf?.invoke(v) == false && f.type != FT.DATE) "" else when (f.type) { FT.MONEY -> v[f.key]?.let { Fmt.poisha(it)?.toString() } ?: if (f.key == "own_fee") "" else "0"; FT.NUMBER, FT.DECIMAL, FT.PHONE -> Fmt.enDigits(v[f.key] ?: "").replace(",", ""); else -> v[f.key] ?: "" }) })
fun problems(fields: List<Field>, v: Map<String, String>): Map<String, String> = fields.filter { it.showIf?.invoke(v) != false }.mapNotNull { f -> val x = v[f.key].orEmpty().trim(); when {
    f.required && x.isEmpty() -> f.key to if (f.type == FT.CHOICE || f.type == FT.REF || f.type == FT.DATE) "Choose one" else "Fill this in"
    f.type == FT.MONEY && x.isNotEmpty() && (Fmt.poisha(x) ?: -1) < 0 -> f.key to "Write an amount, like 500"
    f.type == FT.MONEY && f.required && Fmt.poisha(x) == 0L -> f.key to "Write an amount, like 500"
    (f.type == FT.NUMBER || f.type == FT.DECIMAL) && x.isNotEmpty() && Fmt.enDigits(x).replace(",", "").toDoubleOrNull() == null -> f.key to "Write a number"
    else -> null } }.toMap()

@Composable
fun FormFields(key: Long, fields: List<Field>, v: androidx.compose.runtime.snapshots.SnapshotStateMap<String, String>, errors: Map<String, String>, refs: Map<String, List<Pair<String, String>>>, changed: (String) -> Unit = {}) {
    fun set(k: String, x: String) { v[k] = x; changed(k) }
    for (f in fields) if (f.showIf?.invoke(v) != false) key(f.key) {
        if (f.head.isNotBlank()) { Gap(4); Section(f.head) }
        val x = v[f.key].orEmpty(); val e = errors[f.key].orEmpty()
        when (f.type) {
            FT.TEXT -> Input(f.label, x, { set(f.key, it) }, hint = f.hint, help = f.help, error = e)
            FT.MULTI -> Input(f.label, x, { set(f.key, it) }, hint = f.hint, help = f.help, error = e, lines = if (f.key in setOf("body", "q")) 5 else 2)
            FT.NUMBER -> Input(f.label, x, { set(f.key, it) }, hint = f.hint, help = f.help, error = e, keys = Keys.NUMBER)
            FT.DECIMAL -> Input(f.label, x, { set(f.key, it) }, hint = f.hint, help = f.help, error = e, keys = Keys.DECIMAL)
            FT.MONEY -> Input(f.label, x, { set(f.key, it) }, hint = f.hint.ifBlank { "0" }, help = f.help, error = e, keys = Keys.DECIMAL, prefix = "৳")
            FT.PHONE -> Input(f.label, x, { set(f.key, it) }, hint = f.hint, help = f.help, error = e, keys = Keys.PHONE)
            FT.DATE -> PickBox(f.label, Fmt.date(x), Icons.Rounded.CalendarMonth, "No date", e, f.help, if (f.required) null else ({ set(f.key, "") })) { pickDate(x) { set(f.key, it) } }
            FT.TIME -> PickBox(f.label, Fmt.time(x), Icons.Rounded.Schedule, "No time", e, f.help, { set(f.key, "") }) { pickTime(x) { set(f.key, it) } }
            FT.CHOICE -> Column(Modifier.padding(bottom = 14.dp)) { Text(f.label, style = T.label, color = if (e.isNotBlank()) C.bad else C.soft, modifier = Modifier.padding(start = 2.dp, bottom = 6.dp))
                val opts = (f.opts + listOf(x).filter { it.isNotBlank() && it !in f.opts }).map { it to if (f.key == "dir") (when (it) { "in" -> "Came in"; "out" -> "Spent"; else -> it }) else it }
                Wrap(opts, x) { set(f.key, if (it == x && !f.required && f.default == null) "" else it) }; if (e.isNotBlank()) Text(e, style = T.small, color = C.bad, modifier = Modifier.padding(top = 4.dp)) }
            FT.BOOL -> { OnOff(f.label, x == "1", f.help) { set(f.key, if (it) "1" else "0") }; Gap(8) }
            FT.REF -> { val list = refs[f.ref].orEmpty(); PickBox(f.label, list.firstOrNull { it.first == x }?.second ?: "", hint = if (list.isEmpty()) "Nothing to choose yet" else "Choose", error = e, help = f.help, onClear = if (f.required) null else ({ set(f.key, "") })) { pickFrom(f.label, list, x, if (f.required) "" else "None") { set(f.key, it) } } }
            FT.PHOTO -> PhotoField(key, f.key, x, v["name"].orEmpty()) { set(f.key, it) }
        }
    }
}
@Composable
fun PhotoField(route: Long, key: String, x: String, name: String, set: (String) -> Unit) {
    val k = "$route/$key"; val got = Picked.photo[k]
    LaunchedEffect(got) { if (got != null) { Picked.photo.remove(k); set(got) } }
    Row(Modifier.padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.clip(Arch).clickable { P.pickPhoto(k) }) { Avatar(x, name, 76.dp) }; GapW(12)
        SoftBtn(if (x.isBlank()) "Add a photo" else "Change", Icons.Rounded.AddAPhoto) { P.pickPhoto(k) }; if (x.isNotBlank()) TextBtn("Remove", C.soft) { set("") } }
}

@Composable
fun FormPage(r: Route) {
    val k = Kinds[r["kind"]]; val id = r.id(); val v = rememberForm(); val start = rememberForm()
    var ready by rememberSaveable { mutableStateOf(false) }; var errors by remember { mutableStateOf(emptyMap<String, String>()) }; var busy by remember { mutableStateOf(false) }
    class D(val first: Map<String, String>, val refs: Map<String, List<Pair<String, String>>>)
    val d = live(r.key) {
        val old = if (id != 0L) byId(k.table, id) else null
        val first = if (old != null) toForm(k.fields, old) else k.fields.associate { f -> f.key to (f.default?.invoke(this) ?: "") } + r.args.filterKeys { it != "kind" && it != "id" }
        val refs = k.fields.map { it.ref }.filter { it.isNotBlank() }.distinct().associateWith { ref -> val l = Refs.list(this, ref); val cur = k.fields.filter { it.ref == ref }.map { first[it.key].orEmpty() }.filter { c -> c.isNotBlank() && l.none { it.first == c } }; l + cur.map { it to Refs.name(this, ref, it) } }
        D(first, refs)
    }
    LaunchedEffect(d) { if (d != null && !ready) { v.putAll(d.first); start.putAll(d.first); ready = true } }
    if (d == null || !ready) return Loading((if (id == 0L) "New " else "Edit ") + k.one.lowercase())
    DisposableEffect(Unit) { val g = { k.fields.all { (v[it.key] ?: "") == (start[it.key] ?: "") } }; Nav.guard = g; onDispose { if (Nav.guard === g) Nav.guard = null } }
    val hidden = r.args.filterKeys { a -> a.endsWith("_id") && k.fields.none { it.key == a } } // the parent of a line, like the event of a to-do
    fun go(again: Boolean) {
        errors = problems(k.fields, v); if (errors.isNotEmpty()) { P.toast("Look at the boxes in red"); return }
        if (busy) return; busy = true
        val rec = Rec(fromForm(k.fields, v).f + hidden + if (id != 0L) mapOf("id" to id.toString()) else emptyMap())
        save({ nid: Long -> if (nid < 0) errors = mapOf("no" to "Receipt no. ${rec["no"]} is already used") else if (again) { P.toast("Saved"); Nav.swap("form", *(r.args - "id").toList().toTypedArray()) }
            else if (id == 0L && k.table in setOf("receipt", "event", "book", "stock", "qpaper", "notice", "certificate")) Nav.swap("record", "kind" to k.table, "id" to nid) else Nav.done() }, { busy = false }) {
            if (k.table == "receipt" && long("SELECT COUNT(*) FROM receipt WHERE no=? AND id<>?", rec.long("no"), id) > 0) -1L
            else save(k.table, rec).also { n -> k.saved?.invoke(this, n) }
        }
    }
    Page((if (id == 0L) "New " else "Edit ") + k.one.lowercase(), actions = { if (id != 0L && k.table in setOf("event_program", "event_task", "loan", "stock_move", "qp_item")) IconBtn(Icons.Rounded.DeleteOutline, "Delete", C.bad) { askDelete(k, fromForm(k.fields, v).with("id" to id)) { Nav.done() } } },
        solid = true, bottom = { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (id == 0L && k.table in setOf("qp_item", "event_program", "event_task", "volunteer", "speaker", "book", "stock_move", "alumni", "money", "receipt")) SoftBtn("Save and add another", modifier = Modifier.weight(1f).heightIn(min = 52.dp)) { go(true) }
            Btn("Save", Icons.Rounded.Check, Modifier.weight(1f)) { go(false) } } }) {
        item(key = "form") { FormFields(r.key, k.fields, v, errors, d.refs) { errors = errors - it } }
    }
}
