package bd.shad.health

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate

// ---------------------------------------------------------------- Family list

@Composable
fun FamilyScreen(s: AppState, data: HealthData) {
    PageColumn {
        LargeTitle("Family", "${data.people.size} ${if (data.people.size == 1) "person" else "people"}") {
            GlassCircleButton(Icons.Filled.PersonAdd, "Add a person", { s.open(Page.PersonEdit(null)) })
        }
        if (data.people.isEmpty()) {
            EmptyCard(Icons.Filled.FamilyRestroom, "Add your family", "Keep each person's blood group, allergies, medicines, BP and sugar, visits and reports.",
                "Add a person") { s.open(Page.PersonEdit(null)) }
        }
        data.people.forEachIndexed { i, p ->
            val meds = data.meds.count { it.personId == p.id && it.active }
            GroupRow(i == 0, i == data.people.lastIndex, onClick = { s.open(Page.PersonDetail(p.id)) }) {
                LetterBubble(p.name.take(1).uppercase(), personColor(p), size = 48.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    SmallNote(listOfNotNull(p.relation.ifBlank { null }, Fmt.age(p.birthYear).ifBlank { null },
                        p.blood.ifBlank { null }?.let { "Blood $it" }, if (meds > 0) "$meds ${if (meds == 1) "medicine" else "medicines"}" else null)
                        .joinToString(" · "))
                }
                Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        TabBarSpace()
    }
}

// ---------------------------------------------------------------- One person

@Composable
fun PersonDetailScreen(s: AppState, data: HealthData, id: String) {
    val p = data.person(id)
    if (p == null) { LaunchedEffect(Unit) { s.back() }; return }
    val meds = data.meds.filter { it.personId == id }.sortedBy { !it.active }
    val visits = data.visits.filter { it.personId == id }.sortedByDescending { it.at }
    val records = data.records.filter { it.personId == id }.sortedByDescending { it.at }
    val eyes = data.eyes.filter { it.personId == id }
    PageColumn {
        PageHeader(p.name, p.relation, onBack = { s.back() }) {
            GlassCircleButton(Icons.Filled.Edit, "Edit person", { s.open(Page.PersonEdit(p.id)) })
        }
        GlassCard(strong = true) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LetterBubble(p.name.take(1).uppercase(), personColor(p), size = 56.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(listOfNotNull(Fmt.age(p.birthYear).ifBlank { null }, p.gender.ifBlank { null }).joinToString(" · ").ifBlank { p.name },
                        style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    SmallNote(if (p.blood.isBlank()) "Blood group not added" else "Blood group ${p.blood}")
                }
                if (p.blood.isNotBlank()) Badge(p.blood, MissColor)
            }
            if (p.allergies.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.Top) {
                    Icon(Icons.Filled.WarningAmber, null, tint = MissColor, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp))
                    Text("Allergies: ${p.allergies}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = MissColor)
                }
            }
            if (p.conditions.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text("Conditions: ${p.conditions}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            if (p.notes.isNotBlank()) { Spacer(Modifier.height(6.dp)); SmallNote(p.notes) }
        }
        Spacer(Modifier.height(14.dp))
        // Quick add
        val quick = listOf(
            Triple(Icons.Filled.Medication, "Medicine") { s.open(Page.MedEdit(null, p.id)) },
            Triple(Icons.Filled.MonitorHeart, "BP") { s.reading = ReadingDraft(p.id, "bp") },
            Triple(Icons.Filled.Bloodtype, "Sugar") { s.reading = ReadingDraft(p.id, "sugar") },
            Triple(Icons.Filled.MonitorWeight, "Weight") { s.reading = ReadingDraft(p.id, "weight") },
            Triple(Icons.Filled.LocalHospital, "Visit") { s.open(Page.VisitEdit(p.id, null)) },
            Triple(Icons.Filled.Description, "Report") { s.open(Page.RecordEdit(p.id, null)) },
            Triple(Icons.Filled.Visibility, "Eye test") { s.open(Page.Eye(p.id)) }
        )
        quick.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (ic, label, go) -> QuickTile(ic, label, go, Modifier.weight(1f)) }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(10.dp))
        }
        Spacer(Modifier.height(8.dp))
        SectionLabel("Medicines")
        if (meds.isEmpty()) SmallNote("No medicines added.", Modifier.padding(start = 4.dp, bottom = 8.dp))
        meds.forEachIndexed { i, m -> MedRow(s, data, m, i == 0, i == meds.lastIndex) }
        Spacer(Modifier.height(18.dp))
        SectionLabel("Health readings")
        val types = listOf("bp", "sugar", "weight")
        types.forEachIndexed { i, t ->
            val last = data.readings.lastOrNull { it.personId == id && it.type == t }
            ListRow(i == 0, i == types.lastIndex, readingIcon(t), readingName(t),
                if (last == null) "No readings yet" else "${readingValue(last)} · ${Fmt.relDay(last.at)}",
                tint = if (last == null) Color.Unspecified else readingColor(last),
                onClick = { s.open(Page.Readings(id, t)) }) {
                Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(18.dp))
        SectionLabel("Doctor visits")
        if (visits.isEmpty()) SmallNote("No visits added.", Modifier.padding(start = 4.dp, bottom = 8.dp))
        visits.forEachIndexed { i, v ->
            ListRow(i == 0, i == visits.lastIndex, Icons.Filled.LocalHospital,
                v.doctorName.ifBlank { data.doctor(v.doctorId)?.name ?: "Doctor visit" },
                listOfNotNull(Fmt.date(v.at), v.reason.ifBlank { null }, if (v.photos.isNotEmpty()) "${v.photos.size} photos" else null).joinToString(" · "),
                onClick = { s.open(Page.VisitEdit(id, v.id)) })
        }
        Spacer(Modifier.height(18.dp))
        SectionLabel("Prescriptions and reports")
        if (records.isEmpty()) SmallNote("Take photos of prescriptions and test reports to keep them here.", Modifier.padding(start = 4.dp, bottom = 8.dp))
        records.forEachIndexed { i, r ->
            GroupRow(i == 0, i == records.lastIndex, onClick = { s.open(Page.RecordEdit(id, r.id)) }) {
                if (r.photos.isNotEmpty()) PhotoImage(r.photos[0], Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)), 200)
                else Bubble(Icons.Filled.Description)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.title.ifBlank { r.kind }, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    SmallNote(listOfNotNull(r.kind.takeIf { r.title.isNotBlank() }, Fmt.date(r.at),
                        if (r.photos.size > 1) "${r.photos.size} photos" else null).joinToString(" · "))
                }
            }
        }
        if (eyes.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            SectionLabel("Eye tests")
            eyes.forEachIndexed { i, e ->
                GroupRow(i == 0, i == eyes.lastIndex) {
                    Bubble(Icons.Filled.Visibility); Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Right ${eyeText(e.right)} · Left ${eyeText(e.left)}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        SmallNote(Fmt.date(e.at) + " · screening only")
                    }
                    GlassCircleButton(Icons.Filled.Delete, "Delete eye test", { s.store.deleteEye(e.id) }, size = 36.dp)
                }
            }
        }
        BottomSpace()
    }
}

@Composable
fun QuickTile(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier.clip(shape).background(Glass.fill()).border(1.dp, Glass.edge(), shape).clickable(onClick = onClick)
            .padding(vertical = 12.dp).semantics { contentDescription = "Add $label" },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
    }
}

// ---------------------------------------------------------------- Add / edit a person

private val Relations = listOf("Self", "Father", "Mother", "Wife", "Husband", "Son", "Daughter", "Brother", "Sister", "Other")
private val Bloods = listOf("A+", "A-", "B+", "B-", "O+", "O-", "AB+", "AB-")

@Composable
fun PersonEditScreen(s: AppState, data: HealthData, id: String?) {
    val old = id?.let { data.person(it) }
    var p by remember { mutableStateOf(old ?: Person(color = data.people.size % PersonColors.size)) }
    var year by remember { mutableStateOf(if ((old?.birthYear ?: 0) > 0) old!!.birthYear.toString() else "") }
    var askDelete by remember { mutableStateOf(false) }
    PageColumn {
        PageHeader(if (old == null) "Add a person" else "Edit ${old.name}", onBack = { s.back() })
        Field("Name", p.name, { p = p.copy(name = it) }, hint = "e.g. Abbu")
        SectionLabel("Relation")
        FlowChips(Relations, { it == p.relation }, { v -> p = p.copy(relation = if (p.relation == v) "" else v) })
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field("Birth year", year, { year = it.filter { c -> c.isDigit() }.take(4) }, Modifier.weight(1f), number = true, hint = "e.g. 1960")
            Column(Modifier.weight(1f)) {
                Text("Gender", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
                FlowChips(listOf("Male", "Female"), { it == p.gender }, { v -> p = p.copy(gender = if (p.gender == v) "" else v) })
            }
        }
        SectionLabel("Blood group")
        FlowChips(Bloods, { it == p.blood }, { v -> p = p.copy(blood = if (p.blood == v) "" else v) })
        Spacer(Modifier.height(16.dp))
        Field("Allergies", p.allergies, { p = p.copy(allergies = it) }, hint = "e.g. penicillin, dust")
        Field("Health conditions", p.conditions, { p = p.copy(conditions = it) }, hint = "e.g. diabetes, high BP")
        Field("Notes", p.notes, { p = p.copy(notes = it) }, lines = 2)
        SectionLabel("Colour")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PersonColors.forEachIndexed { i, c ->
                Box(Modifier.size(36.dp).clip(CircleShape).background(c)
                    .border(3.dp, if (p.color == i) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape)
                    .clickable { p = p.copy(color = i) }.semantics { contentDescription = "Colour ${i + 1}" })
            }
        }
        Spacer(Modifier.height(22.dp))
        PrimaryButton("Save", {
            val y = year.toIntOrNull() ?: 0
            val saved = p.copy(name = p.name.trim(), birthYear = if (y in 1900..LocalDate.now().year) y else 0)
            s.store.savePerson(saved)
            if (s.store.mainPerson.isBlank() || data.person(s.store.mainPerson) == null) s.store.mainPerson = saved.id
            s.back()
            if (old == null) s.open(Page.PersonDetail(saved.id))
        }, enabled = p.name.isNotBlank(), icon = Icons.Filled.Check)
        if (old != null) {
            Spacer(Modifier.height(10.dp))
            GhostButton("Delete ${old.name}", { askDelete = true }, icon = Icons.Filled.Delete, color = MaterialTheme.colorScheme.error)
        }
        BottomSpace()
    }
    if (askDelete && old != null) ConfirmDialog("Delete ${old.name}?",
        "Their medicines, alarms, readings, visits, reports and photos are all removed. This can't be undone.", "Delete",
        { s.store.deletePerson(old.id); s.back(); s.back() }, { askDelete = false })
}

// ---------------------------------------------------------------- Readings (BP, sugar, weight)

fun readingName(t: String) = when (t) { "bp" -> "Blood pressure"; "sugar" -> "Blood sugar"; else -> "Weight" }
fun readingIcon(t: String) = when (t) { "bp" -> Icons.Filled.MonitorHeart; "sugar" -> Icons.Filled.Bloodtype; else -> Icons.Filled.MonitorWeight }
fun readingValue(r: Reading): String = when (r.type) {
    "bp" -> "${num(r.v1)}/${num(r.v2)} mmHg" + if (r.v3 > 0) " · pulse ${num(r.v3)}" else ""
    "sugar" -> "${num(r.v1)} mmol/L" + if (r.tag.isNotBlank()) " · ${r.tag.lowercase()}" else ""
    else -> "${num(r.v1)} kg"
}

/** A rough colour for a reading: green in the usual range, amber a little out, red far out. Not a diagnosis. */
fun readingColor(r: Reading): Color = when (r.type) {
    "bp" -> when {
        r.v1 >= 160 || r.v2 >= 100 || r.v1 < 90 || r.v2 < 60 -> MissColor
        r.v1 >= 140 || r.v2 >= 90 -> WarnColor
        else -> OkColor
    }
    "sugar" -> {
        val fasting = r.tag == "Fasting"
        when {
            r.v1 < 3.9 -> MissColor
            fasting && r.v1 >= 7.0 -> MissColor
            fasting && r.v1 > 6.1 -> WarnColor
            !fasting && r.v1 >= 11.1 -> MissColor
            !fasting && r.v1 >= 7.8 -> WarnColor
            else -> OkColor
        }
    }
    else -> Rose
}

@Composable
fun ReadingsScreen(s: AppState, data: HealthData, personId: String, type: String) {
    val p = data.person(personId)
    val list = data.readings.filter { it.personId == personId && it.type == type }.sortedByDescending { it.at }
    var range by remember { mutableStateOf("3 months") }
    val since = when (range) { "1 month" -> 30L; "3 months" -> 91L; "1 year" -> 365L; else -> 36500L }
    val shown = list.filter { it.at >= System.currentTimeMillis() - since * 86_400_000L }
    PageColumn {
        PageHeader(readingName(type), p?.name ?: "", onBack = { s.back() }) {
            GlassCircleButton(Icons.Filled.Add, "Add a reading", { s.reading = ReadingDraft(personId, type) })
        }
        GlassCard(strong = true) {
            FlowChips(listOf("1 month", "3 months", "1 year", "All"), { it == range }, { range = it })
            Spacer(Modifier.height(16.dp))
            val series = when (type) {
                "bp" -> listOf(Series("Upper", Raspberry, shown.map { it.at to it.v1 }), Series("Lower", Color(0xFF7A6CF0), shown.map { it.at to it.v2 }))
                else -> listOf(Series(readingName(type), Raspberry, shown.map { it.at to it.v1 }))
            }
            LineChart(series, guides = when (type) { "bp" -> listOf(140.0, 90.0); "sugar" -> listOf(7.0); else -> emptyList() })
        }
        Spacer(Modifier.height(10.dp))
        SmallNote(when (type) {
            "bp" -> "Dashed lines: 140 and 90. Readings often above them are worth showing a doctor."
            "sugar" -> "Dashed line: 7 mmol/L. Ask your doctor what range is right for you."
            else -> "Weigh at the same time of day for a fair comparison."
        }, Modifier.padding(horizontal = 4.dp))
        Spacer(Modifier.height(18.dp))
        if (list.isEmpty()) EmptyCard(readingIcon(type), "No readings yet", "Add a reading after each check.", "Add a reading") {
            s.reading = ReadingDraft(personId, type)
        }
        list.forEachIndexed { i, r ->
            GroupRow(i == 0, i == list.lastIndex, onClick = { s.reading = ReadingDraft(personId, type, r.id) }) {
                StatusDot(readingColor(r), size = 12.dp); Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(readingValue(r), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    SmallNote(listOfNotNull(Fmt.dayTime(r.at), r.note.ifBlank { null }).joinToString(" · "))
                }
            }
        }
        BottomSpace()
    }
}

@Composable
fun ReadingDialog(s: AppState, draft: ReadingDraft) {
    val old = draft.id?.let { id -> s.store.d.readings.firstOrNull { it.id == id } }
    var at by remember(draft) { mutableLongStateOf(old?.at ?: System.currentTimeMillis()) }
    var a by remember(draft) { mutableStateOf(old?.v1?.let(::num) ?: "") }
    var b by remember(draft) { mutableStateOf(old?.v2?.takeIf { it > 0 }?.let(::num) ?: "") }
    var c by remember(draft) { mutableStateOf(old?.v3?.takeIf { it > 0 }?.let(::num) ?: "") }
    var tag by remember(draft) { mutableStateOf(old?.tag ?: if (draft.type == "sugar") "Fasting" else "") }
    var note by remember(draft) { mutableStateOf(old?.note ?: "") }
    var pick by remember { mutableStateOf(false) }
    val close = { s.reading = null }
    fun clean(t: String) = t.filter { ch -> ch.isDigit() || ch == '.' }.take(6)
    GlassDialog(close) {
        Text((if (old == null) "Add " else "Edit ") + readingName(draft.type).lowercase(), style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(14.dp))
        when (draft.type) {
            "bp" -> {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Field("Upper", a, { a = clean(it) }, Modifier.weight(1f), number = true, hint = "120")
                    Field("Lower", b, { b = clean(it) }, Modifier.weight(1f), number = true, hint = "80")
                }
                Field("Pulse (optional)", c, { c = clean(it) }, number = true, hint = "72")
            }
            "sugar" -> {
                Field("Sugar (mmol/L)", a, { a = clean(it) }, decimal = true, hint = "5.6")
                FlowChips(listOf("Fasting", "After meal", "Random"), { it == tag }, { tag = it })
                Spacer(Modifier.height(12.dp))
            }
            else -> Field("Weight (kg)", a, { a = clean(it) }, decimal = true, hint = "65")
        }
        PickBox(Fmt.dayTime(at), "Reading time", label = "When") { pick = true }
        Field("Note (optional)", note, { note = it })
        val v1 = a.toDoubleOrNull() ?: 0.0
        val v2 = b.toDoubleOrNull() ?: 0.0
        val ok = v1 > 0 && (draft.type != "bp" || v2 > 0)
        PrimaryButton("Save", {
            s.store.saveReading(Reading(id = old?.id ?: newId(), personId = draft.personId, type = draft.type, at = at,
                v1 = v1, v2 = v2, v3 = c.toDoubleOrNull() ?: 0.0, tag = if (draft.type == "sugar") tag else "", note = note.trim()))
            close()
        }, enabled = ok)
        Spacer(Modifier.height(10.dp))
        if (old != null) {
            GhostButton("Delete", { s.store.deleteReading(old.id); close() }, color = MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(10.dp))
        }
        GhostButton("Cancel", close)
    }
    if (pick) DateTimePick(at, { at = it }, { pick = false })
}

// ---------------------------------------------------------------- Doctor visits

@Composable
fun VisitEditScreen(s: AppState, act: MainActivity, data: HealthData, personId: String, id: String?) {
    val old = id?.let { i -> data.visits.firstOrNull { it.id == i } }
    var v by remember { mutableStateOf(old ?: Visit(personId = personId)) }
    var pickAt by remember { mutableStateOf(false) }
    var pickNext by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }
    val p = data.person(personId)
    PageColumn {
        PageHeader(if (old == null) "Doctor visit" else "Edit visit", p?.name ?: "", onBack = { s.back() })
        PickBox(Fmt.dayTime(v.at), "Visit date", label = "Date") { pickAt = true }
        if (data.doctors.isNotEmpty()) {
            SectionLabel("Doctor")
            FlowChips(data.doctors.map { it.name }, { n -> data.doctors.firstOrNull { it.name == n }?.id == v.doctorId }, { n ->
                data.doctors.firstOrNull { it.name == n }?.let { d -> v = if (v.doctorId == d.id) v.copy(doctorId = "", doctorName = "") else v.copy(doctorId = d.id, doctorName = d.name) }
            })
            Spacer(Modifier.height(12.dp))
        }
        Field(if (data.doctors.isEmpty()) "Doctor" else "Or type a doctor's name", if (v.doctorId.isBlank()) v.doctorName else "",
            { v = v.copy(doctorName = it, doctorId = "") }, hint = "e.g. Dr. Rahman")
        Field("Reason", v.reason, { v = v.copy(reason = it) }, hint = "e.g. BP check-up")
        Field("What the doctor said", v.notes, { v = v.copy(notes = it) }, lines = 3)
        PickBox(if (v.nextVisit == 0L) "Not set" else Fmt.date(v.nextVisit), "Next visit", label = "Next visit") { pickNext = true }
        SectionLabel("Photos")
        PhotoStrip(s, act, v.photos) { v = v.copy(photos = it) }
        Spacer(Modifier.height(22.dp))
        PrimaryButton("Save", { s.store.saveVisit(v.copy(doctorName = v.doctorName.trim())); s.back() }, icon = Icons.Filled.Check,
            enabled = v.doctorName.isNotBlank() || v.reason.isNotBlank() || v.notes.isNotBlank() || v.photos.isNotEmpty())
        if (old != null) {
            Spacer(Modifier.height(10.dp))
            GhostButton("Delete visit", { askDelete = true }, icon = Icons.Filled.Delete, color = MaterialTheme.colorScheme.error)
        }
        BottomSpace()
    }
    if (pickAt) DateTimePick(v.at, { v = v.copy(at = it) }, { pickAt = false })
    if (pickNext) DatePickDialog(if (v.nextVisit == 0L) LocalDate.now(Fmt.zone).plusDays(30) else Fmt.localDate(v.nextVisit),
        { d -> v = v.copy(nextVisit = Fmt.startOfDay(d) + 10 * 3600_000L) }, { pickNext = false }, clearText = "Clear", onClear = { v = v.copy(nextVisit = 0) })
    if (askDelete && old != null) ConfirmDialog("Delete this visit?", "Its notes and photos are removed.", "Delete",
        { s.store.deleteVisit(old.id); s.back() }, { askDelete = false })
}

// ---------------------------------------------------------------- Prescriptions and reports

private val Kinds = listOf("Prescription", "Test report", "X-ray or scan", "Discharge paper", "Other")

@Composable
fun RecordEditScreen(s: AppState, act: MainActivity, data: HealthData, personId: String, id: String?) {
    val old = id?.let { i -> data.records.firstOrNull { it.id == i } }
    var r by remember { mutableStateOf(old ?: Record(personId = personId)) }
    var pickAt by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }
    val p = data.person(personId)
    PageColumn {
        PageHeader(if (old == null) "Add a paper" else r.title.ifBlank { r.kind }, p?.name ?: "", onBack = { s.back() })
        SectionLabel("Photos")
        PhotoStrip(s, act, r.photos) { r = r.copy(photos = it) }
        Spacer(Modifier.height(16.dp))
        SectionLabel("Type")
        FlowChips(Kinds, { it == r.kind }, { r = r.copy(kind = it) })
        Spacer(Modifier.height(16.dp))
        Field("Title", r.title, { r = r.copy(title = it) }, hint = "e.g. CBC test, Dr. Rahman")
        PickBox(Fmt.date(r.at), "Paper date", label = "Date") { pickAt = true }
        Field("Notes", r.notes, { r = r.copy(notes = it) }, lines = 3)
        Spacer(Modifier.height(10.dp))
        PrimaryButton("Save", { s.store.saveRecord(r.copy(title = r.title.trim())); s.back() }, icon = Icons.Filled.Check,
            enabled = r.photos.isNotEmpty() || r.title.isNotBlank())
        if (old != null) {
            Spacer(Modifier.height(10.dp))
            GhostButton("Delete", { askDelete = true }, icon = Icons.Filled.Delete, color = MaterialTheme.colorScheme.error)
        }
        BottomSpace()
    }
    if (pickAt) DatePickDialog(Fmt.localDate(r.at), { d -> r = r.copy(at = Fmt.startOfDay(d) + 12 * 3600_000L) }, { pickAt = false })
    if (askDelete && old != null) ConfirmDialog("Delete this paper?", "Its photos are removed from the app.", "Delete",
        { s.store.deleteRecord(old.id); s.back() }, { askDelete = false })
}

/** A row of photo thumbnails with buttons to add from the camera or the gallery. Tap a photo to see it large. */
@Composable
fun PhotoStrip(s: AppState, act: MainActivity, photos: List<String>, onChange: (List<String>) -> Unit) {
    val cur by rememberUpdatedState(photos)
    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(photos.size) { i ->
            Box {
                PhotoImage(photos[i], Modifier.size(96.dp).clip(RoundedCornerShape(16.dp)).clickable { s.open(Page.Photos(photos, i)) }, 300)
                Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(28.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))
                    .clickable { onChange(cur - photos[i]) }.semantics { contentDescription = "Remove photo ${i + 1}" },
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Close, null, tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AddPhotoTile(Icons.Filled.PhotoCamera, "Camera") { act.takePhoto { onChange(cur + it) } }
                AddPhotoTile(Icons.Filled.PhotoLibrary, "Gallery") { act.pickPhotos { onChange(cur + it) } }
            }
        }
    }
}

@Composable
private fun AddPhotoTile(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.size(96.dp).clip(shape).background(Glass.strongFill()).border(1.dp, Glass.edge(), shape).clickable(onClick = onClick)
            .semantics { contentDescription = "Add photo from $label" },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** Full-screen photos: swipe between them, pinch to zoom. */
@Composable
fun PhotoViewer(s: AppState, names: List<String>, start: Int) {
    val pager = rememberPagerState(initialPage = start.coerceIn(0, maxOf(0, names.size - 1))) { names.size }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, Modifier.fillMaxSize()) { i ->
            var scale by remember { mutableFloatStateOf(1f) }
            var off by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
            Box(Modifier.fillMaxSize().pointerInput(i) {
                // Two fingers zoom; when zoomed in, one finger moves the photo. Otherwise a swipe goes to the next photo.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val ev = awaitPointerEvent()
                        if (ev.changes.size > 1 || scale > 1.01f) {
                            scale = (scale * ev.calculateZoom()).coerceIn(1f, 5f)
                            off = if (scale <= 1.01f) androidx.compose.ui.geometry.Offset.Zero else off + ev.calculatePan()
                            ev.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (ev.changes.any { it.pressed })
                }
            }, contentAlignment = Alignment.Center) {
                PhotoImage(names[i], Modifier.fillMaxSize().graphicsLayer {
                    scaleX = scale; scaleY = scale; translationX = off.x; translationY = off.y
                }, 2400, crop = false)
            }
        }
        Row(Modifier.statusBarsPadding().padding(16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            GlassCircleButton(Icons.Filled.Close, "Close photo", { s.back() })
            Spacer(Modifier.weight(1f))
            if (names.size > 1) Text("${pager.currentPage + 1} / ${names.size}", color = Color.White, style = MaterialTheme.typography.labelLarge)
        }
    }
}
