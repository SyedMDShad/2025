package bd.shad.health

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val Specialties = listOf("Medicine", "Heart", "Diabetes", "Eye", "Child", "Gynae", "Bone", "Skin", "ENT", "Dental", "Kidney", "Nerve", "Chest")

@Composable
fun DoctorsScreen(s: AppState, data: HealthData) {
    var q by remember { mutableStateOf("") }
    val list = data.doctors.filter { d -> q.isBlank() || listOf(d.name, d.specialty, d.chamber).any { it.contains(q, true) } }
        .sortedBy { it.name.lowercase() }
    PageColumn {
        PageHeader("Doctors", "${data.doctors.size} saved", onBack = { s.back() }) {
            GlassCircleButton(Icons.Filled.Add, "Add a doctor", { s.open(Page.DoctorEdit(null)) })
        }
        if (data.doctors.isEmpty()) {
            EmptyCard(Icons.Filled.LocalHospital, "No doctors yet", "Save each doctor's phone, chamber and the days they sit, so you can call or go any time.",
                "Add a doctor") { s.open(Page.DoctorEdit(null)) }
        } else {
            if (data.doctors.size > 5) { SearchBox(q, { q = it }, "Search doctors"); Spacer(Modifier.height(14.dp)) }
            list.forEachIndexed { i, d ->
                ListRow(i == 0, i == list.lastIndex, Icons.Filled.LocalHospital, d.name,
                    listOfNotNull(d.specialty.ifBlank { null }, d.chamber.ifBlank { null }, d.schedule.ifBlank { null }).joinToString(" · "),
                    onClick = { s.open(Page.DoctorDetail(d.id)) }) {
                    Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        BottomSpace()
    }
}

@Composable
fun DoctorDetailScreen(s: AppState, data: HealthData, id: String) {
    val d = data.doctor(id)
    if (d == null) { LaunchedEffect(Unit) { s.back() }; return }
    val ctx = LocalContext.current
    val visits = data.visits.filter { it.doctorId == id }.sortedByDescending { it.at }
    PageColumn {
        PageHeader(d.name, d.specialty, onBack = { s.back() }) {
            GlassCircleButton(Icons.Filled.Edit, "Edit doctor", { s.open(Page.DoctorEdit(d.id)) })
        }
        if (d.phone.isNotBlank()) {
            PrimaryButton("Call ${d.phone}", {
                runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + d.phone.filter { it.isDigit() || it == '+' })).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }, icon = Icons.Filled.Call)
            Spacer(Modifier.height(14.dp))
        }
        val rows = listOfNotNull(
            d.chamber.ifBlank { null }?.let { Triple(Icons.Filled.Business, "Chamber", it) },
            d.address.ifBlank { null }?.let { Triple(Icons.Filled.Place, "Address", it) },
            d.schedule.ifBlank { null }?.let { Triple(Icons.Filled.Schedule, "Sits on", it) },
            d.fee.ifBlank { null }?.let { Triple(Icons.Filled.Payments, "Fee", it) },
            d.notes.ifBlank { null }?.let { Triple(Icons.Filled.Notes, "Notes", it) }
        )
        rows.forEachIndexed { i, (ic, t, v) -> ListRow(i == 0, i == rows.lastIndex, ic, v, t) }
        if (d.address.isNotBlank() || d.chamber.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            GhostButton("Open in maps", {
                val q = Uri.encode(listOf(d.chamber, d.address).filter { it.isNotBlank() }.joinToString(", "))
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$q")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    .onFailure { s.toast = "No maps app found." }
            }, icon = Icons.Filled.Map)
        }
        if (visits.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            SectionLabel("Visits")
            visits.forEachIndexed { i, v ->
                ListRow(i == 0, i == visits.lastIndex, Icons.Filled.EventNote, data.person(v.personId)?.name ?: "Visit",
                    listOfNotNull(Fmt.date(v.at), v.reason.ifBlank { null }).joinToString(" · "),
                    onClick = { s.open(Page.VisitEdit(v.personId, v.id)) })
            }
        }
        BottomSpace()
    }
}

@Composable
fun DoctorEditScreen(s: AppState, data: HealthData, id: String?) {
    val old = id?.let { data.doctor(it) }
    var d by remember { mutableStateOf(old ?: Doctor()) }
    var askDelete by remember { mutableStateOf(false) }
    PageColumn {
        PageHeader(if (old == null) "Add a doctor" else "Edit doctor", onBack = { s.back() })
        Field("Name", d.name, { d = d.copy(name = it) }, hint = "e.g. Dr. Abdur Rahman")
        SectionLabel("Speciality")
        FlowChips(Specialties, { it == d.specialty }, { v -> d = d.copy(specialty = if (d.specialty == v) "" else v) })
        Spacer(Modifier.height(10.dp))
        Field("Or type it", if (d.specialty in Specialties) "" else d.specialty, { d = d.copy(specialty = it) }, hint = "e.g. Medicine and diabetes")
        Field("Phone (for serial)", d.phone, { d = d.copy(phone = it) }, phone = true, hint = "01XXXXXXXXX")
        Field("Chamber", d.chamber, { d = d.copy(chamber = it) }, hint = "e.g. Popular Diagnostic, Room 504")
        Field("Address", d.address, { d = d.copy(address = it) }, hint = "e.g. Dhanmondi, Dhaka")
        Field("Days and time", d.schedule, { d = d.copy(schedule = it) }, hint = "e.g. Sat-Thu, 5 PM to 9 PM")
        Field("Fee", d.fee, { d = d.copy(fee = it) }, hint = "e.g. 1000 Tk, report 500 Tk")
        Field("Notes", d.notes, { d = d.copy(notes = it) }, lines = 2)
        PrimaryButton("Save", { s.store.saveDoctor(d.copy(name = d.name.trim())); s.back() }, enabled = d.name.isNotBlank(), icon = Icons.Filled.Check)
        if (old != null) {
            Spacer(Modifier.height(10.dp))
            GhostButton("Delete doctor", { askDelete = true }, icon = Icons.Filled.Delete, color = MaterialTheme.colorScheme.error)
        }
        BottomSpace()
    }
    if (askDelete && old != null) ConfirmDialog("Delete ${old.name}?", "Visits stay, with the doctor's name kept.", "Delete",
        { s.store.deleteDoctor(old.id); s.back(); s.back() }, { askDelete = false })
}
