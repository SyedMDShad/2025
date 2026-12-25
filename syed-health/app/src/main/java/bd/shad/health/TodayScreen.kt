package bd.shad.health

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.time.LocalDate

@Composable
fun rememberNow(stepMs: Long = 30_000): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(stepMs); now = System.currentTimeMillis() } }
    return now
}

fun stateColor(st: DoseState): Color = when (st) {
    DoseState.TAKEN -> OkColor
    DoseState.SKIPPED -> Color(0xFF8A7A80)
    DoseState.MISSED -> MissColor
    DoseState.DUE -> WarnColor
    DoseState.UPCOMING -> Rose
}

fun stateText(st: DoseState): String = when (st) {
    DoseState.TAKEN -> "Taken"; DoseState.SKIPPED -> "Skipped"; DoseState.MISSED -> "Missed"
    DoseState.DUE -> "Due now"; DoseState.UPCOMING -> "Later"
}

@Composable
fun TodayScreen(s: AppState, act: MainActivity, data: HealthData) {
    val now = rememberNow()
    val today = LocalDate.now(Fmt.zone)
    val logs = remember(data.logs) { data.logs.associateBy { it.key } }
    val peopleWithMeds = data.people.filter { p -> data.meds.any { it.personId == p.id && it.active } }
    val filter = s.filterPerson.takeIf { id -> peopleWithMeds.any { it.id == id } } ?: ""
    val meds = data.meds.filter { it.active && (filter.isBlank() || it.personId == filter) }
    val doses = Schedule.dosesOn(meds, today, Fmt.zone)
    val states = doses.map { it to Schedule.state(it, logs, now) }
    val taken = states.count { it.second == DoseState.TAKEN }
    val nextDose = states.firstOrNull { it.second == DoseState.UPCOMING || it.second == DoseState.DUE }?.first
    val asNeeded = meds.filter { it.asNeeded }
    val lowStock = data.meds.filter { it.active && it.stock >= 0 && it.stock <= it.refillAt }
    val visits = data.visits.filter { it.nextVisit >= Fmt.startOfDay(today) }.sortedBy { it.nextVisit }

    PageColumn {
        LargeTitle("Today", Fmt.day(now)) {
            GlassCircleButton(Icons.Filled.Add, "Add a medicine", { s.open(Page.MedEdit(null, filter)) })
        }
        AppDoors(Modifier.padding(bottom = 14.dp))
        if (!s.alarmsOk && data.meds.any { !it.asNeeded && it.active }) {
            GlassCard(strong = true, onClick = { s.open(Page.AlarmCheck) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Bubble(Icons.Filled.NotificationsOff, tint = MissColor)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Alarms may not ring", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        SmallNote("Some phone settings can stop medicine alarms. Tap to fix them.")
                    }
                    Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(14.dp))
        }
        if (data.meds.isEmpty()) {
            EmptyCard(Icons.Filled.Medication, "No medicines yet",
                "Add a medicine and its times. Health rings a loud alarm at each time, even when the phone is locked.",
                "Add a medicine") { s.open(Page.MedEdit(null)) }
            Spacer(Modifier.height(14.dp))
        } else {
            if (peopleWithMeds.size > 1) {
                FlowChips(listOf("Everyone") + peopleWithMeds.map { it.name },
                    selected = { n -> if (n == "Everyone") filter.isBlank() else peopleWithMeds.firstOrNull { it.name == n }?.id == filter },
                    onPick = { n -> s.filterPerson = if (n == "Everyone") "" else peopleWithMeds.firstOrNull { it.name == n }?.id ?: "" })
                Spacer(Modifier.height(14.dp))
            }
            // Summary
            GlassCard(strong = true) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (doses.isEmpty()) "No doses today" else "$taken of ${doses.size} taken",
                            style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
                        SmallNote(when {
                            nextDose != null -> "Next: ${nextDose.med.name} at ${Fmt.time(nextDose.at)}"
                            doses.isNotEmpty() -> "All of today's doses are done."
                            else -> "Medicines taken only when needed are below."
                        })
                    }
                    ProgressRing(if (doses.isEmpty()) 0f else taken / doses.size.toFloat())
                }
            }
            Spacer(Modifier.height(18.dp))
            if (doses.isNotEmpty()) {
                SectionLabel("Doses today")
                states.forEachIndexed { i, (dose, st) ->
                    DoseRow(s, data, dose, st, first = i == 0, last = i == states.lastIndex)
                }
                Spacer(Modifier.height(18.dp))
            }
            if (asNeeded.isNotEmpty()) {
                SectionLabel("When needed")
                asNeeded.forEachIndexed { i, m ->
                    val last = data.logs.lastOrNull { it.medId == m.id && it.status == "taken" }
                    GroupRow(i == 0, i == asNeeded.lastIndex, onClick = { s.open(Page.MedDetail(m.id)) }) {
                        LetterBubble(m.name.take(1).uppercase(), personColor(data.person(m.personId)))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("${m.name} ${m.strength}".trim(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            SmallNote((data.person(m.personId)?.name?.let { "$it · " } ?: "") +
                                (if (last != null) "Last taken ${Fmt.ago(last.at)}" else "Not taken yet"))
                        }
                        GhostButton("Took one", { s.store.takeNow(m.id); s.toast = "Saved: ${m.name} taken now." }, Modifier.width(118.dp))
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
        if (lowStock.isNotEmpty()) {
            SectionLabel("Buy soon")
            lowStock.forEachIndexed { i, m ->
                ListRow(i == 0, i == lowStock.lastIndex, Icons.Filled.ShoppingBag, "${m.name} ${m.strength}".trim(),
                    if (m.stock <= 0) "None left" else "${num(m.stock)} ${unitWord(m, m.stock)} left", tint = WarnColor,
                    onClick = { s.open(Page.MedDetail(m.id)) })
            }
            Spacer(Modifier.height(18.dp))
        }
        if (visits.isNotEmpty()) {
            SectionLabel("Doctor visits coming up")
            visits.take(4).forEachIndexed { i, v ->
                val p = data.person(v.personId)
                ListRow(i == 0, i == minOf(visits.size, 4) - 1, Icons.Filled.EventAvailable,
                    (v.doctorName.ifBlank { data.doctor(v.doctorId)?.name ?: "Doctor visit" }),
                    listOfNotNull(p?.name, Fmt.relDay(v.nextVisit)).joinToString(" · "),
                    onClick = { s.open(Page.VisitEdit(v.personId, v.id)) })
            }
            Spacer(Modifier.height(18.dp))
        }
        TabBarSpace()
    }
}

@Composable
fun ProgressRing(f: Float, size: androidx.compose.ui.unit.Dp = 64.dp) {
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val sw = 7.dp.toPx()
            val st = androidx.compose.ui.graphics.drawscope.Stroke(sw, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            val inset = sw / 2
            val sz = androidx.compose.ui.geometry.Size(this.size.width - sw, this.size.height - sw)
            drawArc(track, 0f, 360f, false, androidx.compose.ui.geometry.Offset(inset, inset), sz, style = st)
            if (f > 0f) drawArc(AccentBrush, -90f, 360f * f.coerceIn(0f, 1f), false, androidx.compose.ui.geometry.Offset(inset, inset), sz, style = st)
        }
        Text("${(f * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun DoseRow(s: AppState, data: HealthData, dose: Dose, st: DoseState, first: Boolean, last: Boolean) {
    val m = dose.med
    val p = data.person(m.personId)
    GroupRow(first, last, onClick = { s.open(Page.MedDetail(m.id)) }) {
        Column(Modifier.width(64.dp)) {
            Text(Fmt.time(dose.at), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDot(stateColor(st), size = 8.dp); Spacer(Modifier.width(4.dp))
                Text(stateText(st), style = MaterialTheme.typography.labelSmall, color = stateColor(st))
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("${m.name} ${m.strength}".trim(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            SmallNote(listOfNotNull(p?.name, doseText(m), m.meal.ifBlank { null }).joinToString(" · "))
        }
        when (st) {
            DoseState.TAKEN, DoseState.SKIPPED -> GlassCircleButton(Icons.Filled.Undo, "Undo ${m.name} at ${Fmt.time(dose.at)}",
                { s.store.markDose(m.id, dose.at, "") }, size = 40.dp)
            else -> Row {
                GlassCircleButton(Icons.Filled.Close, "Skip ${m.name} at ${Fmt.time(dose.at)}",
                    { s.store.markDose(m.id, dose.at, "skipped"); Alarms.dropSnooze(s.ctx, setOf(dose.key)) }, size = 40.dp)
                Spacer(Modifier.width(8.dp))
                TakenButton("Taken: ${m.name} at ${Fmt.time(dose.at)}") {
                    s.store.markDose(m.id, dose.at, "taken"); Alarms.dropSnooze(s.ctx, setOf(dose.key))
                    Alarms.answered(s.ctx, setOf(dose.key))
                }
            }
        }
    }
}

@Composable
fun TakenButton(desc: String, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(AccentBrush).clickable(onClick = onClick)
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center
    ) { Icon(Icons.Filled.Check, null, tint = OnAccent, modifier = Modifier.size(22.dp)) }
}
