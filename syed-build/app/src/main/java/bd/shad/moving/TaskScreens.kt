package bd.shad.moving

import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@Composable
fun NoMoveYet(nav: Nav, title: String) {
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        LargeTitle(title)
        EmptyState(Icons.Filled.LocalShipping, "No move yet", "Make a move first. Everything here belongs to a move.") {
            PrimaryButton("New move", { nav.open(Page.EditMove(null)) }, icon = Icons.Filled.Add)
        }
    }
}

@Composable
fun TaskRow(t: Task, move: Move, today: Long, onOpen: () -> Unit) {
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        TickCircle(t.done, { Repo.toggleTask(t.id); Reminders.schedule(ctx) }, if (t.done) "Done: ${t.title}" else "Tick: ${t.title}")
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(t.title, style = MaterialTheme.typography.bodyLarge.copy(textDecoration = if (t.done) TextDecoration.LineThrough else null),
                color = if (t.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 3, overflow = TextOverflow.Ellipsis)
            val due = t.due(move)
            val bits = ArrayList<String>()
            if (!t.done && due != null) bits.add(Fmt.dueText(due, today) + " · " + Fmt.shortDate(due, today))
            if (t.done && t.doneAt > 0) bits.add("Done")
            if (t.note.isNotBlank()) bits.add(t.note)
            if (bits.isNotEmpty()) Text(bits.joinToString("  ·  "), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = if (t.late(move, today)) DangerColor else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (t.remindAt > 0 && !t.done) Icon(if (t.reminded) Icons.Filled.NotificationsNone else Icons.Filled.NotificationsActive, "Reminder set",
            tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 6.dp).size(18.dp))
    }
}

@Composable
fun TasksScreen(nav: Nav) {
    val move = Repo.current() ?: return NoMoveYet(nav, "Checklist")
    val today = Clock.today()
    var filter by remember { mutableIntStateOf(0) }
    val all = Repo.tasks.filter { it.moveId == move.id }
    val done = all.count { it.done }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        LargeTitle("Checklist", move.name) {
            GlassCircleButton(Icons.Filled.Add, "Add task", { nav.open(Page.EditTask(null)) })
        }
        GlassCard(padding = 16.dp) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$done", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(" of ${all.size} done", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp))
                Spacer(Modifier.weight(1f))
                val late = all.count { it.late(move, today) }
                if (late > 0) Tag("$late late", DangerColor)
            }
            Spacer(Modifier.height(10.dp))
            Bar(if (all.isEmpty()) 0f else done.toFloat() / all.size)
        }
        Spacer(Modifier.height(14.dp))
        Segmented(listOf("To do", "All", "Done"), filter, { filter = it })
        if (all.isEmpty()) {
            Spacer(Modifier.height(14.dp))
            EmptyState(Icons.Filled.Checklist, "No tasks yet", "Add the ready-made moving checklist, or your own tasks.") {
                PrimaryButton("Add ready-made checklist", { Repo.addMissingChecklist(move.id) }, icon = Icons.Filled.PlaylistAdd)
            }
        }
        for (phase in Phase.entries) {
            val list = all.filter { it.phase == phase }.filter { when (filter) { 0 -> !it.done; 2 -> it.done; else -> true } }
                .sortedWith(compareBy<Task>({ it.done }, { it.due(move) ?: Long.MAX_VALUE }, { it.order }))
            val inPhase = all.filter { it.phase == phase }
            if (inPhase.isEmpty() && filter != 1) continue
            if (list.isEmpty() && filter == 2) continue
            val day = move.day?.let { it + phase.offset }
            SectionLabel(phase.label + (day?.let { " · " + Fmt.shortDate(it, today) } ?: "")) {
                Text("${inPhase.count { it.done }}/${inPhase.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            GlassCard(padding = 8.dp) {
                list.forEachIndexed { i, t ->
                    if (i > 0) SoftDivider(Modifier.padding(start = 52.dp))
                    TaskRow(t, move, today, onOpen = { nav.open(Page.EditTask(t.id)) })
                }
                if (list.isEmpty()) SmallNote("All done here.", Modifier.padding(12.dp))
                if (filter != 2) {
                    SoftDivider()
                    Row(Modifier.fillMaxWidth().clickable { nav.open(Page.EditTask(null, phase)) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Add, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("Add to ${phase.label.lowercase()}", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        if (all.isNotEmpty() && all.size < Checklist.count()) {
            Spacer(Modifier.height(14.dp))
            GhostButton("Add missing ready-made tasks", { Repo.addMissingChecklist(move.id) }, icon = Icons.Filled.PlaylistAdd)
        }
        TabBarSpace()
    }
}

private fun atHour(day: Long, hour: Int, minute: Int): Long =
    LocalDate.ofEpochDay(day).atTime(LocalTime.of(hour, minute)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

@Composable
fun EditTaskScreen(id: String?, phase0: Phase, nav: Nav) {
    val ctx = LocalContext.current
    val old = Repo.task(id)
    val move = Repo.move(old?.moveId) ?: Repo.current()
    if (move == null) { NoMoveYet(nav, "Task"); return }
    val today = Clock.today()
    var title by remember { mutableStateOf(old?.title ?: "") }
    var phase by remember { mutableStateOf(old?.phase ?: phase0) }
    var own by remember { mutableStateOf(old?.dueOverride) }
    var note by remember { mutableStateOf(old?.note ?: "") }
    var done by remember { mutableStateOf(old?.done ?: false) }
    val r0 = old?.remindAt?.takeIf { it > 0 }?.let { java.time.Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()) }
    var remind by remember { mutableStateOf(r0 != null) }
    var rDay by remember { mutableStateOf(r0?.toLocalDate()?.toEpochDay()) }
    var rHour by remember { mutableIntStateOf(r0?.hour ?: 9) }
    var rMin by remember { mutableIntStateOf(r0?.minute ?: 0) }
    var pickDue by remember { mutableStateOf(false) }
    var pickRDay by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    val autoDue = move.day?.let { it + phase.offset }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).imePadding()) {
        PageHeader(if (old == null) "New task" else "Task", move.name, onBack = { nav.back() })
        GlassCard {
            GlassField(title, { title = it }, "Task", placeholder = "What needs doing", singleLine = false)
            Spacer(Modifier.height(14.dp))
            Text("When", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
            ChipRow(Phase.entries.map { it.short }, phase.short, { s -> phase = Phase.entries.first { it.short == s } })
            Spacer(Modifier.height(14.dp))
            val due = own ?: autoDue
            PickField("Do by", due?.let { Fmt.longDate(it) + if (own == null) " (from the moving day)" else "" } ?: "",
                "Pick a day (or set the moving day)", { pickDue = true }, icon = Icons.Filled.Event)
            if (own != null) Text("Follow the moving day instead", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.clickable { own = null }.padding(top = 8.dp, start = 4.dp))
            Spacer(Modifier.height(14.dp))
            GlassField(note, { note = it }, "Note (optional)", placeholder = "Phone number, price, who will do it…", singleLine = false)
        }
        Spacer(Modifier.height(14.dp))
        GlassCard(padding = 14.dp) {
            SettingRow(Icons.Filled.NotificationsActive, "Remind me", if (remind && rDay != null) Fmt.dateTime(atHour(rDay!!, rHour, rMin)) else "Off",
                trailing = { LemonSwitch(remind) { remind = it; if (it && rDay == null) rDay = maxOf(today, (own ?: autoDue ?: today)) } })
            if (remind) {
                SoftDivider(Modifier.padding(vertical = 6.dp))
                PickField("Day", rDay?.let { Fmt.longDate(it) } ?: "", "Pick a day", { pickRDay = true }, icon = Icons.Filled.Event)
                Spacer(Modifier.height(12.dp))
                Text("Time", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
                ChipRow((6..23).map { Fmt.hour(it) }, Fmt.hour(rHour), { s -> rHour = (6..23).first { Fmt.hour(it) == s } })
                Spacer(Modifier.height(8.dp))
                Segmented(listOf(":00", ":15", ":30", ":45"), rMin / 15, { rMin = it * 15 })
            }
            if (old != null) {
                SoftDivider(Modifier.padding(vertical = 6.dp))
                SettingRow(Icons.Filled.TaskAlt, "Done", if (done) "Ticked" else "Not done yet", trailing = { LemonSwitch(done) { done = it } })
            }
        }
        if (err.isNotBlank()) SmallNote(err, Modifier.padding(top = 10.dp), color = DangerColor)
        Spacer(Modifier.height(18.dp))
        PrimaryButton("Save", {
            val at = if (remind && rDay != null) atHour(rDay!!, rHour, rMin) else 0L
            when {
                title.isBlank() -> err = "Write what needs doing."
                remind && at <= System.currentTimeMillis() && at != old?.remindAt -> err = "The reminder time has already passed. Pick a later time."
                else -> {
                    val t = (old ?: Task(moveId = move.id, title = "", custom = true)).copy(
                        title = title.trim(), phase = phase, dueOverride = own, note = note.trim(),
                        done = done, doneAt = if (done) (old?.doneAt?.takeIf { it > 0 } ?: System.currentTimeMillis()) else 0,
                        remindAt = at, reminded = if (at != old?.remindAt) false else (old?.reminded ?: false))
                    Repo.upsertTask(t)
                    Reminders.schedule(ctx)
                    nav.back()
                }
            }
        }, icon = Icons.Filled.Check)
        if (old != null) {
            Spacer(Modifier.height(10.dp))
            GhostButton("Delete task", { askDelete = true }, icon = Icons.Filled.Delete, color = DangerColor)
        }
        Spacer(Modifier.height(40.dp))
    }
    if (pickDue) DayPicker(own ?: autoDue, { pickDue = false }) { own = it }
    if (pickRDay) DayPicker(rDay, { pickRDay = false }) { rDay = it }
    if (askDelete && old != null) ConfirmDialog("Delete this task?", old.title, "Delete", { askDelete = false }) {
        askDelete = false; Repo.deleteTask(old.id); Reminders.schedule(ctx); nav.back()
    }
}
