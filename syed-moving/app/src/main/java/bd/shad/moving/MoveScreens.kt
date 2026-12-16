package bd.shad.moving

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun EditMoveScreen(id: String?, nav: Nav) {
    val ctx = LocalContext.current
    val old = Repo.move(id)
    var name by remember { mutableStateOf(old?.name ?: "") }
    var from by remember { mutableStateOf(old?.from ?: "") }
    var to by remember { mutableStateOf(old?.to ?: "") }
    var day by remember { mutableStateOf(old?.day) }
    var budget by remember { mutableStateOf(old?.budget?.takeIf { it > 0 }?.let { Fmt.plain(it) } ?: "") }
    var note by remember { mutableStateOf(old?.note ?: "") }
    var done by remember { mutableStateOf(old?.done ?: false) }
    var checklist by remember { mutableStateOf(true) }
    var pickDay by remember { mutableStateOf(false) }
    var pickFrom by remember { mutableStateOf(false) }
    var pickTo by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).imePadding()) {
        PageHeader(if (old == null) "New move" else "Edit move", onBack = { nav.back() })
        GlassCard {
            GlassField(name, { name = it }, "Name", placeholder = "e.g. Move to Dhaka home")
            Spacer(Modifier.height(14.dp))
            PickField("From", from, "Where you are moving from", { pickFrom = true }, icon = Icons.Filled.Home)
            Spacer(Modifier.height(14.dp))
            PickField("To", to, "Where you are moving to", { pickTo = true }, icon = Icons.Filled.Place)
            Spacer(Modifier.height(14.dp))
            PickField("Moving day", day?.let { Fmt.longDate(it) } ?: "", "Pick the day", { pickDay = true }, icon = Icons.Filled.Event)
            Spacer(Modifier.height(14.dp))
            GlassField(budget, { budget = it }, "Budget (optional)", placeholder = "0", number = true, suffix = "Tk")
            Spacer(Modifier.height(14.dp))
            GlassField(note, { note = it }, "Note (optional)", placeholder = "Anything to remember", singleLine = false)
        }
        if (old == null) {
            Spacer(Modifier.height(14.dp))
            GlassCard(padding = 14.dp) {
                SettingRow(Icons.Filled.Checklist, "Add the ready-made checklist", "${Checklist.count()} tasks from 4 weeks before to after the move",
                    trailing = { LemonSwitch(checklist) { checklist = it } })
            }
        } else {
            Spacer(Modifier.height(14.dp))
            GlassCard(padding = 14.dp) {
                SettingRow(Icons.Filled.TaskAlt, "Move is finished", "Finished moves stay in the list of moves",
                    trailing = { LemonSwitch(done) { done = it } })
            }
        }
        if (err.isNotBlank()) SmallNote(err, Modifier.padding(top = 10.dp), color = DangerColor)
        Spacer(Modifier.height(18.dp))
        PrimaryButton("Save", {
            val b = if (budget.isBlank()) 0L else Fmt.parse(budget)
            when {
                name.isBlank() && to.isBlank() -> err = "Give the move a name, or say where you are moving to."
                b == null -> err = "The budget is not a number."
                else -> {
                    val m = (old ?: Move(name = "")).copy(name = name.trim().ifBlank { "Move to ${to.trim()}" }, from = from.trim(), to = to.trim(),
                        day = day, budget = b, note = note.trim(), done = done)
                    Repo.upsertMove(m, withChecklist = old == null && checklist)
                    if (old == null || !done) Prefs.currentMove = m.id
                    Reminders.schedule(ctx)
                    nav.back()
                }
            }
        }, icon = Icons.Filled.Check)
        if (old != null) {
            Spacer(Modifier.height(10.dp))
            GhostButton("Delete this move", { askDelete = true }, icon = Icons.Filled.Delete, color = DangerColor)
        }
        Spacer(Modifier.height(40.dp))
    }

    if (pickDay) DayPicker(day, { pickDay = false }) { day = it }
    if (pickFrom) ListPickDialog("Moving from", Repo.homes.toList(), from, { pickFrom = false }) { from = it }
    if (pickTo) ListPickDialog("Moving to", Repo.homes.toList(), to, { pickTo = false }) { to = it }
    if (askDelete && old != null) ConfirmDialog("Delete \"${old.name}\"?",
        "Its tasks, boxes, box photos, costs and contacts are deleted too. This cannot be undone.", "Delete", { askDelete = false }) {
        askDelete = false; Repo.deleteMove(old.id); nav.back()
    }
}

@Composable
fun MovesScreen(nav: Nav) {
    val today = Clock.today()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        PageHeader("All moves", "${Repo.moves.size} moves", onBack = { nav.back() })
        val cur = Repo.current()?.id
        val list = Repo.moves.sortedWith(compareBy<Move>({ it.done }, { it.day ?: Long.MAX_VALUE }))
        list.forEach { m ->
            val p = Plan.progress(m, Repo.tasks, Repo.boxes, Repo.expenses, today)
            GlassCard(Modifier.padding(bottom = 12.dp), strong = m.id == cur, onClick = { Prefs.currentMove = m.id; nav.back() }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Bubble(if (m.done) Icons.Filled.TaskAlt else Icons.Filled.LocalShipping, size = 42.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(m.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        val route = listOf(m.from, m.to).filter { it.isNotBlank() }.joinToString(" → ")
                        if (route.isNotBlank()) SmallNote(route)
                        SmallNote((m.day?.let { Fmt.date(it) + " · " } ?: "") + "${p.tasksDone}/${p.tasksTotal} tasks · ${p.boxes} boxes" +
                            if (m.done) " · finished" else "")
                    }
                    if (m.id == cur) Tag("Open", if (isDark()) Lemon else Indigo)
                    GlassCircleButton(Icons.Filled.Edit, "Edit ${m.name}", { nav.open(Page.EditMove(m.id)) }, Modifier.padding(start = 8.dp), size = 38.dp)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        PrimaryButton("New move", { nav.open(Page.EditMove(null)) }, icon = Icons.Filled.Add)
        Spacer(Modifier.height(40.dp))
    }
}

/** The person's homes, used to pick "from", "to" and where each box goes. */
@Composable
fun HomesScreen(nav: Nav) {
    val list = remember { mutableStateListOf<String>().apply { addAll(Repo.homes) } }
    var add by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).imePadding()) {
        PageHeader("My homes", "Used for from, to and where boxes go", onBack = { Repo.setHomes(list); nav.back() })
        GlassCard(padding = 10.dp) {
            list.forEachIndexed { i, h ->
                if (i > 0) SoftDivider()
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp, horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Home, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Text(h, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    GlassCircleButton(Icons.Filled.Close, "Remove $h", { list.remove(h) }, size = 34.dp)
                }
            }
            if (list.isEmpty()) SmallNote("No homes. The usual three come back if you leave this empty.", Modifier.padding(8.dp))
        }
        Spacer(Modifier.height(14.dp))
        GlassField(add, { add = it }, "Add a home", placeholder = "e.g. Office flat, Uttara")
        Spacer(Modifier.height(10.dp))
        GhostButton("Add", { if (add.isNotBlank() && add.trim() !in list) list.add(add.trim()); add = "" }, icon = Icons.Filled.Add)
        Spacer(Modifier.height(10.dp))
        PrimaryButton("Save", { Repo.setHomes(list); nav.back() }, icon = Icons.Filled.Check)
        Spacer(Modifier.height(40.dp))
    }
}
