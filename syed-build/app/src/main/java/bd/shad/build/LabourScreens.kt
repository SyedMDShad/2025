package bd.shad.build

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object LabourNav { var day by mutableStateOf(Day.today()) }

@Composable
fun LabourScreen(onAddWorker: () -> Unit, onOpenWorker: (String) -> Unit) {
    val ctx = LocalContext.current
    val pid = Repo.currentId
    val workers = Repo.workers.filter { it.projectId == pid }
    val active = workers.filter { it.active }
    val t = Repo.totals()
    val day = LabourNav.day
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            LargeTitle("Labour", Repo.current.name)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Earned", Fmt.tk(t.labourEarned), Modifier.weight(1f))
                StatTile("Paid", Fmt.tk(t.labourPaid), Modifier.weight(1f))
                StatTile("Due", Fmt.tk(t.labourDue), Modifier.weight(1f), accent = true)
            }
            SectionLabel("Attendance")
            GlassCard(strong = true) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlassCircleButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Day before", { LabourNav.day = Day.plus(day, -1) }, size = 38.dp)
                    Column(Modifier.weight(1f).clickable { pickDate(ctx, day) { LabourNav.day = it } }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (day == Day.today()) "Today" else Day.nice(day), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        val cost = active.sumOf { Repo.attendance(it.id, day) * it.wage }
                        val n = active.sumOf { Repo.attendance(it.id, day) }
                        SmallNote("${Fmt.num(n)} ${if (n == 1.0) "day" else "days"} of work · ${Fmt.tk(cost)}")
                    }
                    GlassCircleButton(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next day", { LabourNav.day = Day.plus(day, 1) }, size = 38.dp)
                }
                if (active.isEmpty()) {
                    Gap()
                    SmallNote("Add your workers below, then mark who came each day.")
                }
                active.forEach { w ->
                    Gap(10); SoftDivider(); Gap(10)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(w.name, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            SmallNote("${shortRole(w.role)} · ${Fmt.tk(w.wage)}/day")
                        }
                        AttendPicker(Repo.attendance(w.id, day)) { Repo.setAttendance(w, day, it) }
                    }
                }
            }
            SectionLabel("Workers") { Text("${workers.size}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (workers.isEmpty()) EmptyState(Icons.Filled.Engineering, "No workers yet", "Add a mason, helper or any worker with the daily wage.")
            else GlassCard(padding = 8.dp) {
                workers.sortedBy { !it.active }.forEachIndexed { i, w ->
                    if (i > 0) SoftDivider()
                    val due = Sums.workerEarned(w.id, Repo.attends) - Sums.workerPaid(w.id, Repo.payments)
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { onOpenWorker(w.id) }.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(if (w.active) AccentBrush else SteelBrush), contentAlignment = Alignment.Center) {
                            Text(w.name.trim().take(1).uppercase(), color = OnAccent, style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(w.name, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            SmallNote("${shortRole(w.role)} · ${Fmt.count(Sums.workerDays(w.id, Repo.attends), "day")}" + if (!w.active) " · stopped" else "")
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(Fmt.tk(due), style = MaterialTheme.typography.labelLarge,
                                color = if (due > 0.5) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                            SmallNote(if (due > 0.5) "due" else if (due < -0.5) "advance" else "settled")
                        }
                    }
                }
            }
            TabBarSpace()
        }
        RoundAddButton("Add worker", onAddWorker, Modifier.align(Alignment.BottomEnd).padding(end = 22.dp, bottom = 100.dp))
    }
}

fun shortRole(r: String): String = r.substringBefore(" (")

@Composable
fun AttendPicker(value: Double, onPick: (Double) -> Unit) {
    val opts = listOf(0.0 to "Absent", 0.5 to "Half", 1.0 to "Full")
    val shape = RoundedCornerShape(14.dp)
    Row(Modifier.clip(shape).background(Glass.fill()).border(1.dp, Glass.edge(), shape).padding(3.dp)) {
        opts.forEach { (v, l) ->
            val sel = value == v
            Box(
                Modifier.clip(RoundedCornerShape(11.dp))
                    .background(if (sel) (if (v == 0.0) SolidColor(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)) else AccentBrushH) else SolidColor(Color.Transparent))
                    .clickable { onPick(v) }.padding(horizontal = 10.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(l, fontSize = 12.5.sp, style = MaterialTheme.typography.labelLarge,
                    color = if (sel && v > 0) OnAccent else MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
fun WorkerEditScreen(id: String?, onDone: (String?) -> Unit) {
    val old = Repo.workers.firstOrNull { it.id == id }
    var name by remember { mutableStateOf(old?.name ?: "") }
    var role by remember { mutableStateOf(old?.role ?: WorkerRoles[0]) }
    var phone by remember { mutableStateOf(old?.phone ?: "") }
    var wage by remember { mutableStateOf(old?.wage?.takeIf { it > 0 }?.let { Fmt.num(it).replace(",", "") } ?: "") }
    var active by remember { mutableStateOf(old?.active ?: true) }
    var note by remember { mutableStateOf(old?.note ?: "") }
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        PageHeader(if (old == null) "New worker" else "Edit worker", Repo.current.name, onBack = { onDone(old?.id) })
        GlassCard {
            GlassField(name, { name = it }, "Name", placeholder = "e.g. Karim mistri")
            Gap()
            FieldLabel("Work")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WorkerRoles.forEach { r -> GlassChip(shortRole(r), r == role, { role = r }) }
            }
            Gap()
            GlassField(wage, { wage = it }, "Daily wage", placeholder = "e.g. 900", number = true, suffix = "Tk/day")
            Gap()
            GlassField(phone, { phone = it }, "Phone", placeholder = "Optional", number = true)
            Gap()
            GlassField(note, { note = it }, "Notes", placeholder = "Optional", singleLine = false)
            if (old != null) {
                Gap(8)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Still working here", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                        SmallNote("Turn off when the work is finished. Their record stays.")
                    }
                    BuildSwitch(active) { active = it }
                }
                SmallNote("A new wage counts from today. Days already marked keep the old wage.", Modifier.padding(top = 8.dp))
            }
        }
        Gap(16)
        PrimaryButton("Save", {
            val w = (old ?: Worker(projectId = Repo.currentId, name = "")).copy(name = name.trim().ifBlank { "Worker" }, role = role,
                phone = phone.trim(), wage = Fmt.parse(wage) ?: 0.0, active = active, note = note.trim())
            Repo.upsertWorker(w)
            onDone(w.id)
        }, icon = Icons.Filled.Check)
        if (old != null) {
            Gap(10)
            GhostButton("Delete worker", { confirm = true }, icon = Icons.Filled.Delete, color = Bad)
        }
        Spacer(Modifier.height(40.dp))
    }
    if (confirm && old != null) ConfirmDialog("Delete ${old.name}?", "Their attendance and payments will be deleted too. To keep the record, turn off Still working here instead.",
        "Delete", onYes = { Repo.deleteWorker(old.id); confirm = false; onDone(null) }, onNo = { confirm = false })
}

@Composable
fun WorkerScreen(id: String, onBack: () -> Unit, onEdit: () -> Unit) {
    val ctx = LocalContext.current
    val w = Repo.workers.firstOrNull { it.id == id }
    if (w == null) { LaunchedEffect(Unit) { onBack() }; return }
    val earned = Sums.workerEarned(w.id, Repo.attends)
    val paid = Sums.workerPaid(w.id, Repo.payments)
    val days = Sums.workerDays(w.id, Repo.attends)
    var pay by remember { mutableStateOf(false) }
    var delPay by remember { mutableStateOf<Payment?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        PageHeader(w.name, "${shortRole(w.role)} · ${Fmt.tk(w.wage)}/day", onBack = onBack, trailing = { GlassCircleButton(Icons.Filled.Edit, "Edit worker", onEdit) })
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Days", Fmt.num(days), Modifier.weight(1f))
            StatTile("Earned", Fmt.tk(earned), Modifier.weight(1f))
        }
        Gap(10)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Paid", Fmt.tk(paid), Modifier.weight(1f))
            StatTile(if (earned - paid < -0.5) "Advance" else "Due", Fmt.tk(kotlin.math.abs(earned - paid)), Modifier.weight(1f), accent = true)
        }
        Gap(14)
        PrimaryButton("Pay ${w.name}", { pay = true }, icon = Icons.Filled.Payments)
        if (w.phone.isNotBlank()) {
            Gap(10)
            GhostButton("Call ${w.phone}", { runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + w.phone))) } }, icon = Icons.Filled.Call)
        }
        val pays = Repo.payments.filter { it.workerId == w.id }.sortedByDescending { it.day }
        SectionLabel("Payments")
        if (pays.isEmpty()) GlassCard { SmallNote("No payments yet.") }
        else GlassCard(padding = 8.dp) {
            pays.forEachIndexed { i, p ->
                if (i > 0) SoftDivider()
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(Fmt.tk(p.amount), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                        SmallNote(listOf(Day.nice(p.day), p.note).filter { it.isNotBlank() }.joinToString(" · "))
                    }
                    MiniIcon(Icons.Filled.DeleteOutline, "Delete payment", { delPay = p })
                }
            }
        }
        val att = Repo.attends.filter { it.workerId == w.id }.sortedByDescending { it.day }
        SectionLabel("Days worked")
        if (att.isEmpty()) GlassCard { SmallNote("No days marked yet. Mark attendance on the Labour tab.") }
        else GlassCard(padding = 12.dp) {
            att.groupBy { it.day.take(7) }.forEach { (month, list) ->
                Text(Day.parse("$month-01").month.name.lowercase().replaceFirstChar { it.uppercase() } + " " + month.take(4) +
                    " · ${Fmt.count(list.sumOf { it.value }, "day")} · ${Fmt.tk(list.sumOf { it.value * it.wage })}",
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(vertical = 6.dp))
                list.forEach { a ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                        Text(Day.nice(a.day), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                        Text(if (a.value >= 1) "Full day" else "Half day", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(12.dp))
                        Text(Fmt.tk(a.value * a.wage), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
        Spacer(Modifier.height(40.dp))
    }
    if (pay) {
        val ctx2 = LocalContext.current
        var amount by remember { mutableStateOf(Fmt.num((earned - paid).coerceAtLeast(0.0), 0).replace(",", "")) }
        var note by remember { mutableStateOf("") }
        var day by remember { mutableStateOf(Day.today()) }
        GlassDialog({ pay = false }) {
            Text("Pay ${w.name}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Gap()
            GlassField(amount, { amount = it }, "Amount", number = true, suffix = "Tk")
            Gap()
            GlassField(note, { note = it }, "Note", placeholder = "e.g. weekly pay, advance")
            Gap()
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { pickDate(ctx2, day) { day = it } }.padding(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.CalendarMonth, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(Day.nice(day), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            }
            Gap(16)
            PrimaryButton("Save payment", {
                val a = Fmt.parse(amount) ?: 0.0
                if (a > 0) Repo.addPayment(Payment(workerId = w.id, projectId = w.projectId, day = day, amount = a, note = note.trim()))
                pay = false
            }, icon = Icons.Filled.Check)
        }
    }
    delPay?.let { p -> ConfirmDialog("Delete this payment?", "${Fmt.tk(p.amount)} on ${Day.nice(p.day)}", "Delete",
        onYes = { Repo.deletePayment(p.id); delPay = null }, onNo = { delPay = null }) }
}
