package bd.shad.health

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate

@Composable
fun MedsScreen(s: AppState, data: HealthData) {
    PageColumn {
        LargeTitle("Medicines", "${data.meds.count { it.active }} in use") {
            GlassCircleButton(Icons.Filled.Add, "Add a medicine", { s.open(Page.MedEdit(null)) })
        }
        if (data.meds.isEmpty()) {
            EmptyCard(Icons.Filled.Medication, "No medicines yet", "Add each medicine with its times. You can add medicines for every family member.",
                "Add a medicine") { s.open(Page.MedEdit(null)) }
        }
        val groups = data.meds.groupBy { it.personId }
        val order = data.people.map { it.id }.filter { groups.containsKey(it) } + groups.keys.filter { k -> data.people.none { it.id == k } }
        order.forEach { pid ->
            val list = groups[pid].orEmpty().sortedWith(compareBy<Med>({ !it.active }, { it.name.lowercase() }))
            val p = data.person(pid)
            SectionLabel(p?.name ?: "Not linked to a person")
            list.forEachIndexed { i, m -> MedRow(s, data, m, i == 0, i == list.lastIndex) }
            Spacer(Modifier.height(18.dp))
        }
        TabBarSpace()
    }
}

@Composable
fun MedRow(s: AppState, data: HealthData, m: Med, first: Boolean, last: Boolean) {
    GroupRow(first, last, onClick = { s.open(Page.MedDetail(m.id)) }) {
        LetterBubble(m.name.take(1).uppercase(), if (m.active) personColor(data.person(m.personId)) else MaterialTheme.colorScheme.outline)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("${m.name} ${m.strength}".trim(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            SmallNote(medPlan(m))
        }
        when {
            !m.active -> Badge("Paused", MaterialTheme.colorScheme.outline)
            m.endDay != 0L && m.endDay < LocalDate.now(Fmt.zone).toEpochDay() -> Badge("Finished", MaterialTheme.colorScheme.outline)
            m.stock >= 0 && m.stock <= m.refillAt -> Badge("Buy soon", WarnColor)
            else -> Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** "1 tablet at 8:00 AM, 8:00 PM · after meal" */
fun medPlan(m: Med): String {
    val t = if (m.asNeeded) "When needed" else m.times.sorted().joinToString(", ") { Fmt.minute(it) }
    return listOfNotNull(doseText(m) + if (m.asNeeded) "" else " at $t", if (m.asNeeded) t else null,
        if (m.days != 0) Fmt.days(m.days) else null, m.meal.ifBlank { null }).joinToString(" · ")
}

@Composable
fun MedDetailScreen(s: AppState, data: HealthData, id: String) {
    val m = data.med(id)
    if (m == null) { LaunchedEffect(Unit) { s.back() }; return }
    val now = rememberNow()
    val logs = remember(data.logs) { data.logs.associateBy { it.key } }
    val p = data.person(m.personId)
    val infoIndex = remember(m.name) { MedInfo.find(s.info, m.name) }
    var askDelete by remember { mutableStateOf(false) }
    var addStock by remember { mutableStateOf(false) }
    val adh = Schedule.adherence(listOf(m), logs, now, 14, Fmt.zone)
    PageColumn {
        PageHeader("${m.name} ${m.strength}".trim(), p?.name ?: "", onBack = { s.back() }) {
            GlassCircleButton(Icons.Filled.Edit, "Edit medicine", { s.open(Page.MedEdit(m.id)) })
        }
        GlassCard(strong = true) {
            Text(medPlan(m), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            val course = listOfNotNull(
                if (m.startDay != 0L) "From ${Fmt.dateOf(m.startDay)}" else null,
                if (m.endDay != 0L) "until ${Fmt.dateOf(m.endDay)}" else "no end date"
            ).joinToString(" ")
            SmallNote(course.replaceFirstChar { it.uppercase() })
            if (m.notes.isNotBlank()) { Spacer(Modifier.height(6.dp)); SmallNote(m.notes) }
            if (adh != null) {
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProgressRing(if (adh.second == 0) 0f else adh.first / adh.second.toFloat(), 56.dp)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text("${adh.first} of ${adh.second} doses taken", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        SmallNote("Last 14 days")
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        if (m.asNeeded) {
            PrimaryButton("Took one now", { s.store.takeNow(m.id); s.toast = "Saved: ${m.name} taken now." }, icon = Icons.Filled.Check)
            Spacer(Modifier.height(14.dp))
        }
        SectionLabel("Stock")
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (m.stock < 0) "Not counted" else "${num(m.stock)} ${unitWord(m, m.stock)} left",
                        style = MaterialTheme.typography.titleMedium, color = if (m.stock in 0.0..m.refillAt) WarnColor else MaterialTheme.colorScheme.onSurface)
                    SmallNote(if (m.stock < 0) "Add how many you have to get a reminder before they run out."
                        else "Reminder when ${num(m.refillAt)} or fewer are left" + daysLeft(m))
                }
                GhostButton("Bought more", { addStock = true }, Modifier.width(140.dp))
            }
        }
        Spacer(Modifier.height(18.dp))
        if (infoIndex != null) {
            ListRow(true, true, Icons.Filled.MenuBook, "About ${s.info[infoIndex].generic}", "Use, dose and warnings in Bangla",
                onClick = { s.open(Page.InfoDetail(infoIndex)) }) {
                Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(18.dp))
        }
        if (!m.asNeeded) {
            SectionLabel("Last 14 days")
            val today = LocalDate.now(Fmt.zone)
            val doses = (0..13).flatMap { Schedule.dosesOn(listOf(m), today.minusDays(it.toLong()), Fmt.zone) }
                .filter { it.at >= m.created - 60_000 && it.at <= now + 12 * 3600_000L }.sortedByDescending { it.at }
            if (doses.isEmpty()) SmallNote("No doses yet.", Modifier.padding(start = 4.dp))
            doses.take(30).forEachIndexed { i, d ->
                val st = Schedule.state(d, logs, now)
                GroupRow(i == 0, i == minOf(doses.size, 30) - 1) {
                    StatusDot(stateColor(st)); Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("${Fmt.relDay(d.at)}, ${Fmt.time(d.at)}", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                        logs[d.key]?.let { SmallNote("Marked at ${Fmt.time(it.doneAt)}") }
                    }
                    Text(stateText(st), style = MaterialTheme.typography.labelLarge, color = stateColor(st))
                }
            }
        } else {
            SectionLabel("Taken")
            val taken = data.logs.filter { it.medId == m.id && it.status == "taken" }.sortedByDescending { it.at }
            if (taken.isEmpty()) SmallNote("Not taken yet.", Modifier.padding(start = 4.dp))
            taken.take(30).forEachIndexed { i, l ->
                GroupRow(i == 0, i == minOf(taken.size, 30) - 1) {
                    StatusDot(OkColor); Spacer(Modifier.width(12.dp))
                    Text("${Fmt.relDay(l.at)}, ${Fmt.time(l.at)}", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                    GlassCircleButton(Icons.Filled.Delete, "Remove this dose", { s.store.markDose(m.id, l.at, "") }, size = 36.dp)
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        GhostButton(if (m.active) "Pause this medicine" else "Start again", {
            s.store.saveMed(m.copy(active = !m.active))
        }, icon = if (m.active) Icons.Filled.Pause else Icons.Filled.PlayArrow)
        Spacer(Modifier.height(10.dp))
        GhostButton("Delete medicine", { askDelete = true }, icon = Icons.Filled.Delete, color = MaterialTheme.colorScheme.error)
        BottomSpace()
    }
    if (askDelete) ConfirmDialog("Delete ${m.name}?", "Its alarms and its history are removed. To stop it for now, pause it instead.", "Delete",
        { s.store.deleteMed(m.id); s.back() }, { askDelete = false })
    if (addStock) StockDialog(m, { n -> s.store.saveMed(m.copy(stock = round2(maxOf(0.0, m.stock) + n))) }, { addStock = false })
}

fun daysLeft(m: Med): String {
    if (m.stock <= 0 || m.asNeeded || m.times.isEmpty()) return ""
    val perDay = m.amount * m.times.size * (if (m.days == 0) 1.0 else Integer.bitCount(m.days) / 7.0)
    if (perDay <= 0) return ""
    val d = (m.stock / perDay).toInt()
    return " · about $d ${if (d == 1) "day" else "days"} left"
}

@Composable
fun StockDialog(m: Med, onAdd: (Double) -> Unit, onDismiss: () -> Unit) {
    var t by remember { mutableStateOf("") }
    GlassDialog(onDismiss) {
        Text("Bought more ${m.name}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(12.dp))
        Field("How many ${unitWord(m, 2.0)} did you buy?", t, { t = it.filter { c -> c.isDigit() || c == '.' } }, decimal = true, hint = "30")
        PrimaryButton("Add", { t.toDoubleOrNull()?.let { onAdd(it) }; onDismiss() }, enabled = (t.toDoubleOrNull() ?: 0.0) > 0)
        Spacer(Modifier.height(10.dp))
        GhostButton("Cancel", onDismiss)
    }
}

private val Forms = listOf("Tablet", "Capsule", "Syrup", "Drops", "Inhaler", "Injection", "Sachet", "Cream", "Other")
private val Meals = listOf("Before meal", "After meal", "With meal", "Empty stomach", "At bedtime")
private val Often = listOf("Once a day", "Twice a day", "3 times a day", "4 times a day", "When needed")
private val DayNames = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

@Composable
fun MedEditScreen(s: AppState, data: HealthData, id: String?, personId: String) {
    val old = id?.let { data.med(it) }
    val firstPerson = personId.ifBlank { s.store.mainPerson.takeIf { p -> data.person(p) != null } ?: data.people.firstOrNull()?.id ?: "" }
    var m by remember { mutableStateOf(old ?: Med(personId = firstPerson, startDay = LocalDate.now(Fmt.zone).toEpochDay())) }
    var stockText by remember { mutableStateOf(if ((old?.stock ?: -1.0) >= 0) num(old!!.stock) else "") }
    var refillText by remember { mutableStateOf(num(old?.refillAt ?: 5.0)) }
    var pickTime by remember { mutableIntStateOf(-1) }
    var pickEnd by remember { mutableStateOf(false) }
    var pickStart by remember { mutableStateOf(false) }
    var someDays by remember { mutableStateOf((old?.days ?: 0) != 0) }
    val suggestions = remember(m.name) {
        if (m.name.trim().length < 2) emptyList()
        else s.info.flatMap { i -> (i.brands + i.generic).filter { it.lowercase().startsWith(m.name.trim().lowercase()) && !it.equals(m.name.trim(), true) } }
            .distinct().take(6)
    }
    PageColumn {
        PageHeader(if (old == null) "Add medicine" else "Edit medicine", onBack = { s.back() })
        if (data.people.isNotEmpty()) {
            SectionLabel("For")
            FlowChips(data.people.map { it.name }, { n -> data.people.firstOrNull { it.name == n }?.id == m.personId },
                { n -> data.people.firstOrNull { it.name == n }?.let { m = m.copy(personId = it.id) } })
            Spacer(Modifier.height(16.dp))
        }
        Field("Medicine name", m.name, { m = m.copy(name = it) }, hint = "e.g. Napa")
        if (suggestions.isNotEmpty()) {
            FlowChips(suggestions, { false }, { m = m.copy(name = it) })
            Spacer(Modifier.height(12.dp))
        }
        Field("Strength", m.strength, { m = m.copy(strength = it) }, hint = "e.g. 500 mg")
        SectionLabel("Type")
        FlowChips(Forms, { it == m.form }, { m = m.copy(form = it) })
        Spacer(Modifier.height(16.dp))
        SectionLabel("Each dose")
        GlassCard(padding = 12.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlassCircleButton(Icons.Filled.Remove, "Less", { m = m.copy(amount = maxOf(0.25, m.amount - if (m.amount > 1) 1.0 else 0.25)) })
                Text(doseText(m), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                GlassCircleButton(Icons.Filled.Add, "More", { m = m.copy(amount = m.amount + if (m.amount >= 1) 1.0 else 0.25) })
            }
        }
        Spacer(Modifier.height(16.dp))
        SectionLabel("How often")
        FlowChips(Often, { o -> oftenName(m) == o }, { o ->
            m = m.copy(times = when (o) {
                "Once a day" -> listOf(8 * 60)
                "Twice a day" -> listOf(8 * 60, 20 * 60)
                "3 times a day" -> listOf(8 * 60, 14 * 60, 21 * 60)
                "4 times a day" -> listOf(8 * 60, 12 * 60, 16 * 60, 21 * 60)
                else -> emptyList()
            })
        })
        Spacer(Modifier.height(12.dp))
        if (!m.asNeeded) {
            m.times.sorted().forEachIndexed { i, t ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PickBox(Fmt.minute(t), "Dose time ${i + 1}: ${Fmt.minute(t)}", Modifier.weight(1f)) { pickTime = t }
                    if (m.times.size > 1) {
                        Spacer(Modifier.width(8.dp))
                        GlassCircleButton(Icons.Filled.Close, "Remove time ${Fmt.minute(t)}", { m = m.copy(times = m.times - t) },
                            Modifier.padding(bottom = 12.dp), size = 40.dp)
                    }
                }
            }
            GhostButton("Add another time", {
                val last = m.times.maxOrNull() ?: (8 * 60)
                var n = (last + 4 * 60) % (24 * 60); while (n in m.times) n = (n + 30) % (24 * 60)
                m = m.copy(times = m.times + n)
            }, icon = Icons.Filled.MoreTime)
            Spacer(Modifier.height(16.dp))
            SectionLabel("Days")
            FlowChips(listOf("Every day", "Some days"), { (it == "Some days") == someDays }, { someDays = it == "Some days"; if (!someDays) m = m.copy(days = 0) })
            if (someDays) {
                Spacer(Modifier.height(10.dp))
                FlowChips(DayNames, { n -> (m.days shr DayNames.indexOf(n)) and 1 == 1 }, { n ->
                    m = m.copy(days = m.days xor (1 shl DayNames.indexOf(n)))
                })
            }
            Spacer(Modifier.height(16.dp))
        }
        SectionLabel("When to take")
        FlowChips(Meals, { it == m.meal }, { v -> m = m.copy(meal = if (m.meal == v) "" else v) })
        Spacer(Modifier.height(16.dp))
        SectionLabel("Course")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PickBox(if (m.startDay == 0L) "Today" else Fmt.dateOf(m.startDay), "Start day", Modifier.weight(1f), label = "Starts") { pickStart = true }
            PickBox(if (m.endDay == 0L) "No end" else Fmt.dateOf(m.endDay), "End day", Modifier.weight(1f), label = "Ends") { pickEnd = true }
        }
        FlowChips(listOf("3 days", "5 days", "7 days", "10 days", "14 days", "30 days", "No end"), { false }, { v ->
            val start = if (m.startDay == 0L) LocalDate.now(Fmt.zone).toEpochDay() else m.startDay
            m = if (v == "No end") m.copy(endDay = 0) else m.copy(endDay = start + v.substringBefore(" ").toLong() - 1)
        })
        Spacer(Modifier.height(16.dp))
        SectionLabel("Stock (optional)")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field("How many you have", stockText, { stockText = it.filter { c -> c.isDigit() || c == '.' } }, Modifier.weight(1f), decimal = true, hint = "e.g. 30")
            Field("Remind when left", refillText, { refillText = it.filter { c -> c.isDigit() || c == '.' } }, Modifier.weight(1f), decimal = true)
        }
        Field("Notes", m.notes, { m = m.copy(notes = it) }, hint = "e.g. prescribed by Dr. Rahman", lines = 2)
        Spacer(Modifier.height(6.dp))
        val ok = m.name.isNotBlank() && (m.asNeeded || !someDays || m.days != 0)
        PrimaryButton("Save", {
            val saved = m.copy(name = m.name.trim(), strength = m.strength.trim(), times = m.times.distinct().sorted(),
                stock = stockText.toDoubleOrNull() ?: -1.0, refillAt = refillText.toDoubleOrNull() ?: 5.0,
                days = if (someDays) m.days else 0)
            s.store.saveMed(saved)
            if (saved.personId.isNotBlank() && s.store.mainPerson.isBlank()) s.store.mainPerson = saved.personId
            s.toast = if (saved.asNeeded) "Saved." else "Saved. Alarms are set."
            s.back()
        }, enabled = ok, icon = Icons.Filled.Check)
        if (!ok && m.name.isNotBlank()) SmallNote("Pick at least one day.", Modifier.padding(top = 8.dp, start = 4.dp))
        BottomSpace()
    }
    if (pickTime >= 0) TimePickDialog("Dose time", pickTime, { n ->
        val t = pickTime
        m = m.copy(times = (m.times.filter { it != t } + n).distinct())
    }, { pickTime = -1 })
    if (pickStart) DatePickDialog(if (m.startDay == 0L) LocalDate.now(Fmt.zone) else LocalDate.ofEpochDay(m.startDay),
        { d -> m = m.copy(startDay = d.toEpochDay(), endDay = if (m.endDay != 0L && m.endDay < d.toEpochDay()) d.toEpochDay() else m.endDay) },
        { pickStart = false })
    if (pickEnd) DatePickDialog(if (m.endDay == 0L) LocalDate.now(Fmt.zone).plusDays(6) else LocalDate.ofEpochDay(m.endDay),
        { d -> m = m.copy(endDay = maxOf(d.toEpochDay(), if (m.startDay == 0L) 0L else m.startDay)) },
        { pickEnd = false }, clearText = "No end", onClear = { m = m.copy(endDay = 0) })
}

fun oftenName(m: Med): String = when (m.times.size) {
    0 -> "When needed"; 1 -> "Once a day"; 2 -> "Twice a day"; 3 -> "3 times a day"; 4 -> "4 times a day"; else -> ""
}

@Composable
fun DoseHistoryScreen(s: AppState, data: HealthData) {
    val now = rememberNow()
    val logs = remember(data.logs) { data.logs.associateBy { it.key } }
    val today = LocalDate.now(Fmt.zone)
    PageColumn {
        PageHeader("Dose history", "Last 30 days", onBack = { s.back() })
        val adh = Schedule.adherence(data.meds, logs, now, 30, Fmt.zone)
        if (adh != null) {
            GlassCard(strong = true) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProgressRing(if (adh.second == 0) 0f else adh.first / adh.second.toFloat())
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text("${adh.first} of ${adh.second} doses taken", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        SmallNote("Doses that were due in the last 30 days")
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
        var shown = 0
        for (k in 0..29) {
            val day = today.minusDays(k.toLong())
            val doses = Schedule.dosesOn(data.meds, day, Fmt.zone).filter { it.at >= it.med.created - 60_000 && it.at <= now }
            val extra = data.logs.filter { l -> data.med(l.medId)?.asNeeded == true && Fmt.localDate(l.at) == day }
            if (doses.isEmpty() && extra.isEmpty()) continue
            shown++
            SectionLabel(Fmt.relDay(Fmt.startOfDay(day)))
            val rows: List<Triple<Long, Med, DoseState>> = (doses.map { Triple(it.at, it.med, Schedule.state(it, logs, now)) } +
                extra.mapNotNull { l -> data.med(l.medId)?.let { Triple(l.at, it, DoseState.TAKEN) } }).sortedByDescending { it.first }
            rows.forEachIndexed { i, (at, m, st) ->
                GroupRow(i == 0, i == rows.lastIndex) {
                    StatusDot(stateColor(st)); Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("${m.name} ${m.strength}".trim(), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface)
                        SmallNote(listOfNotNull(data.person(m.personId)?.name, Fmt.time(at)).joinToString(" · "))
                    }
                    Text(stateText(st), style = MaterialTheme.typography.labelLarge, color = stateColor(st))
                }
            }
            Spacer(Modifier.height(14.dp))
        }
        if (shown == 0) EmptyCard(Icons.Filled.History, "Nothing yet", "Doses show here once they are due.")
        BottomSpace()
    }
}
