package bd.shad.madrasa

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Shows a value the way people read it: dates as 16 Dec 2026, money as Tk 1,200, links as names. */
fun showValue(f: Field, v: String): String = when (f.type) {
    FType.DATE -> Fmt.date(v)
    FType.TIME -> Fmt.time(v)
    FType.MONTH -> Fmt.month(v)
    FType.MONEY -> if (v.isBlank()) "" else Fmt.tk(v.toDoubleOrNull() ?: 0.0)
    FType.BOOL -> if (v == "1") "Yes" else ""
    FType.REF -> refName(f.ref ?: "", v)
    FType.PHOTO -> ""
    else -> v
}

@Composable
fun ListScreen(m: ModuleDef, preset: Map<String, String>) {
    var q by rememberSaveable(m.key) { mutableStateOf("") }
    var filter by rememberSaveable(m.key + "f") { mutableStateOf("") }
    val all = Db.all(m.col)
    val scoped = all.filter { r -> preset.all { (k, v) -> r[k] == v } }
    val filterField = m.fields.firstOrNull { it.key == m.filterKey }
    val present = filterField?.options?.filter { o -> scoped.any { it[filterField.key] == o } } ?: emptyList()
    val shown = m.sort(scoped.filter { r ->
        (filter.isBlank() || r[m.filterKey ?: ""] == filter) &&
            (q.isBlank() || r.f.values.any { it.contains(q, ignoreCase = true) })
    })
    val presetNote = preset.entries.firstOrNull()?.let { (k, v) ->
        val f = m.fields.firstOrNull { it.key == k }
        if (f?.type == FType.REF) "For " + refName(f.ref ?: "", v) else ""
    } ?: ""
    val isRoot = Nav.stack.size == 1
    Page(
        title = m.title,
        subtitle = listOf(presetNote, "${scoped.size} saved").filter { it.isNotBlank() }.joinToString(" · "),
        root = isRoot,
        trailing = {
            m.listActions().forEach { a -> SmallIconButton(a.icon, a.label) { a.run(Rec(0)) } }
            if (scoped.isNotEmpty() && m.table.isNotEmpty()) SmallIconButton(Icons.Filled.Print, "Print list") {
                Docs.printList(m, shown, if (filter.isNotBlank()) filter else presetNote)
            }
        },
        bottomBar = {
            FloatingAdd("Add " + m.singular.lowercase(), Modifier.align(if (isRoot) Alignment.BottomEnd else Alignment.BottomEnd)
                .padding(bottom = if (isRoot) 80.dp else 0.dp)) { Nav.go(Screen.Form(m.key, 0L, preset)) }
        }
    ) {
        if (scoped.size > 6) item { SearchBox(q, { q = it }, "Search " + m.title.lowercase()) }
        if (present.size > 1) item {
            Row(Modifier.padding(bottom = 12.dp)) {
                ChoiceChips(listOf("All") + present, filter.ifBlank { "All" }) { filter = if (it == "All") "" else it }
            }
        }
        if (scoped.isEmpty()) item { EmptyCard(m.emptyHint.ifBlank { "Nothing here yet. Tap Add to start." }) }
        else if (shown.isEmpty()) item { EmptyCard("Nothing matches.", Icons.Filled.Search) }
        // a total for money lists
        val moneyField = m.fields.firstOrNull { it.type == FType.MONEY && (it.key == "amount" || it.key == "cost") }
        if (moneyField != null && shown.isNotEmpty()) item {
            GlassCard(padding = 14.dp, modifier = Modifier.padding(bottom = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Total", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    Text(Fmt.tk(shown.sumOf { it.num(moneyField.key) }), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                }
            }
        }
        val list = shown
        items(list.size, key = { list[it].id }) { i ->
            val r = list[i]
            val trail = m.trailOf(r)
            RecordRow(m.titleOf(r), m.subOf(r), trail, i == 0, i == list.lastIndex,
                lead = { PhotoAvatar(if (m.photoKey != null) r[m.photoKey] else "", m.titleOf(r)) },
                trailColor = if (trail == "Running low" || trail == "Declined" || trail == "Late") Bad else androidx.compose.ui.graphics.Color.Unspecified
            ) { Nav.go(Screen.Detail(m.key, r.id)) }
        }
    }
}

@Composable
fun DetailScreen(m: ModuleDef, id: Long) {
    val r = Db.get(m.col, id)
    if (r == null) { Spacer(Modifier.fillMaxSize()); return }
    var askDelete by remember { mutableStateOf(false) }
    Page(
        title = m.titleOf(r).ifBlank { m.singular },
        subtitle = m.subOf(r),
        trailing = {
            SmallIconButton(Icons.Filled.Edit, "Edit") { Nav.go(Screen.Form(m.key, r.id)) }
            SmallIconButton(Icons.Filled.Delete, "Delete") { askDelete = true }
        }
    ) {
        if (m.photoKey != null && r[m.photoKey].isNotBlank()) item {
            Box(Modifier.fillMaxWidth().padding(bottom = 14.dp), contentAlignment = Alignment.Center) { PhotoAvatar(r[m.photoKey], m.titleOf(r), 120.dp) }
        }
        item { DetailExtras(m, r) }
        val acts = m.actions()
        if (acts.isNotEmpty()) item { ActionGrid(acts.map { (it.label to it.icon) to { it.run(r) } }) }
        item {
            val shown = m.fields.filter { it.type != FType.PHOTO && showValue(it, r[it.key]).isNotBlank() }
            if (shown.isNotEmpty()) GlassCard(padding = 0.dp, modifier = Modifier.padding(top = 4.dp)) {
                shown.forEachIndexed { i, f ->
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text(f.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(showValue(f, r[f.key]), style = MaterialTheme.typography.bodyLarge)
                    }
                    if (i < shown.lastIndex) SoftDivider(Modifier.padding(horizontal = 16.dp))
                }
            }
        }
        m.children.forEach { c ->
            val kids = c.sort(Db.where(c.col, c.parentKey, r.id.toString()))
            item(key = "h_" + c.col) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel(c.title + if (kids.isNotEmpty()) " (${kids.size})" else "", Modifier.weight(1f))
                    TextButton(onClick = { Nav.go(Screen.Form(c.col, 0L, mapOf(c.parentKey to r.id.toString()))) }) {
                        Icon(Icons.Filled.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Add " + c.singular.lowercase())
                    }
                }
            }
            if (kids.isEmpty()) item(key = "e_" + c.col) { SmallNote("Nothing added yet.", Modifier.padding(start = 6.dp, bottom = 6.dp)) }
            items(kids.size, key = { c.col + kids[it].id }) { i ->
                val k = kids[i]
                RecordRow(c.titleOf(k), c.subOf(k), c.trailOf(k), i == 0, i == kids.lastIndex,
                    lead = { Bubble(Icons.Filled.ChevronRight, size = 30.dp) }) { Nav.go(Screen.Form(c.col, k.id)) }
            }
        }
    }
    if (askDelete) ConfirmDialog("Delete this ${m.singular.lowercase()}?",
        "\"${m.titleOf(r)}\" will be removed for good" + (if (m.children.isNotEmpty()) ", with everything listed under it." else "."),
        "Delete", onYes = {
            m.children.forEach { c -> Db.deleteWhere(c.col) { it[c.parentKey] == r.id.toString() } }
            Db.delete(m.col, r.id)
            Nav.back()
        }, onDismiss = { askDelete = false })
}

@Composable
fun FormScreen(target: String, id: Long, preset: Map<String, String>) {
    val module = Modules.all.firstOrNull { it.key == target }
    val child = if (module == null) Modules.childByCol(target) else null
    val col = module?.col ?: child?.col ?: target
    val fields = module?.fields ?: child?.fields ?: emptyList()
    val singular = module?.singular ?: child?.singular ?: "Item"
    val old = if (id != 0L) Db.get(col, id) else null
    val values = remember(target, id) {
        mutableStateMapOf<String, String>().apply {
            if (old != null) putAll(old.f)
            else { fields.forEach { f -> f.default?.let { put(f.key, it()) } }; putAll(preset) }
        }
    }
    var error by remember { mutableStateOf("") }
    var askDelete by remember { mutableStateOf(false) }
    var refPick by remember { mutableStateOf<Field?>(null) }

    fun save() {
        val missing = fields.filter { f -> f.required && (f.showIf?.invoke(values) != false) && values[f.key].isNullOrBlank() }
        if (missing.isNotEmpty()) { error = "Please fill in: " + missing.joinToString(", ") { it.label }; return }
        val clean = values.filterValues { it.isNotEmpty() }.mapValues { (k, v) ->
            val f = fields.firstOrNull { it.key == k }
            if (f != null && (f.type == FType.MONEY || f.type == FType.NUMBER)) v.replace(",", "").trim() else v.trim()
        }
        val saved = Db.put(col, Rec(old?.id ?: 0L, (old?.f ?: emptyMap()).filterKeys { k -> fields.none { it.key == k } } + clean))
        if (old == null && module != null) Nav.replace(Screen.Detail(module.key, saved.id)) else Nav.back()
    }

    Page(
        title = (if (old == null) "New " else "Edit ") + singular.lowercase(),
        trailing = { if (old != null) SmallIconButton(Icons.Filled.Delete, "Delete") { askDelete = true } },
        bottomBar = { BottomAction("Save", Icons.Filled.Check, Modifier.align(Alignment.BottomCenter)) { save() } }
    ) {
        items(fields.size, key = { fields[it].key }) { i ->
            val f = fields[i]
            if (f.showIf?.invoke(values) == false) return@items
            FieldEditor(f, values[f.key] ?: "", { values[f.key] = it }, onRef = { refPick = f })
        }
        if (error.isNotBlank()) item { Text(error, color = Bad, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(8.dp)) }
        item { Spacer(Modifier.height(60.dp)) }
    }
    refPick?.let { f ->
        RefPickerDialog(f, onPick = { values[f.key] = it; refPick = null }, onDismiss = { refPick = null })
    }
    if (askDelete && old != null) ConfirmDialog("Delete this ${singular.lowercase()}?", "It will be removed for good.", "Delete",
        onYes = {
            module?.children?.forEach { c -> Db.deleteWhere(c.col) { it[c.parentKey] == old.id.toString() } }
            Db.delete(col, old.id)
            if (module != null) { Nav.back(); Nav.back() } else Nav.back()
        }, onDismiss = { askDelete = false })
}

@Composable
fun FieldEditor(f: Field, v: String, set: (String) -> Unit, onRef: () -> Unit) {
    val label = f.label + if (f.required) " *" else ""
    when (f.type) {
        FType.TEXT, FType.PHONE, FType.NUMBER, FType.MONEY -> Input(label, v, set, type = f.type, hint = f.hint)
        FType.MULTI -> Input(label, v, set, hint = f.hint, singleLine = false, minLines = 3)
        FType.DATE -> PickerField(label, Fmt.date(v), Icons.Filled.CalendarMonth, onClear = if (f.required) null else ({ set("") })) { pickDate(v, set) }
        FType.TIME -> PickerField(label, if (v.isBlank()) "" else Fmt.time(v), Icons.Filled.Schedule, onClear = { set("") }) { pickTime(v, set) }
        FType.MONTH -> MonthBar(v.ifBlank { Fmt.thisMonth() }, set)
        FType.CHOICE -> Column(Modifier.padding(bottom = 14.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp, bottom = 8.dp))
            ChoiceChips(f.options, v) { set(if (it == v && !f.required) "" else it) }
        }
        FType.BOOL -> GlassCard(padding = 12.dp, modifier = Modifier.padding(bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(f.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                AccentSwitch(v == "1", { set(if (it) "1" else "") }, f.label)
            }
        }
        FType.REF -> {
            val col = f.ref ?: ""
            val r = v.toLongOrNull()?.let { Db.get(col, it) }
            PickerField(label, r?.let { refLabel(col, it) } ?: "", Icons.Filled.Link, onClear = { set("") }) { onRef() }
        }
        FType.PHOTO -> GlassCard(padding = 12.dp, modifier = Modifier.padding(bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PhotoAvatar(v, "+", 64.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    TextButton(onClick = { Ui.act.pickPhoto { set(it) } }) { Text(if (v.isBlank()) "Choose photo" else "Change photo") }
                    if (v.isNotBlank()) TextButton(onClick = { set("") }) { Text("Remove photo", color = Bad) }
                }
            }
        }
    }
}

@Composable
fun RefPickerDialog(f: Field, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val col = f.ref ?: return
    var q by remember { mutableStateOf("") }
    val recs = Db.all(col).filter { f.refFilter?.invoke(it) != false }
        .let { l -> if (col == "students") Modules.students.sort(l) else l.sortedByDescending { it.id } }
        .filter { q.isBlank() || refLabel(col, it).contains(q, ignoreCase = true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose " + f.label.lowercase()) },
        text = {
            Column {
                if (Db.all(col).size > 6) SearchBox(q, { q = it })
                if (recs.isEmpty()) Text("Nothing saved yet in " + (Modules.all.firstOrNull { it.col == col }?.title ?: col) + ".")
                androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(recs, key = { it.id }) { r ->
                        Text(refLabel(col, r), style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.fillMaxWidth().clickableRow { onPick(r.id.toString()) }.padding(vertical = 12.dp))
                        SoftDivider()
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

fun Modifier.clickableRow(onClick: () -> Unit): Modifier = this.then(Modifier.clickable(onClick = onClick))
