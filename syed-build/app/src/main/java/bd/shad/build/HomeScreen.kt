package bd.shad.build

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun HomeScreen(
    onSettings: () -> Unit, onEditProject: (String?) -> Unit, onCalc: (Int, Int) -> Unit, onTab: (Tab) -> Unit,
    onAddLog: () -> Unit, onOpenLog: (String) -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val p = Repo.current
    val t = Repo.totals(p)
    var pick by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }

    val pdfSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openOutputStream(uri, "wt")!!.use { Export.reportPdf(p, it) } }.isSuccess }
            msg = if (ok) "Report saved." else "Could not save the report."
        }
    }
    var csvKind by remember { mutableIntStateOf(0) }
    val csvSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(Export.csv(csvKind, p).toByteArray(Charsets.UTF_8)) } }.isSuccess
            }
            msg = if (ok) "CSV file saved. It opens in Excel or Google Sheets." else "Could not save the file."
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        LargeTitle(p.name, "Project", trailing = { GlassCircleButton(Icons.Filled.Settings, "Settings", onSettings) })
        AppDoors(Modifier.padding(bottom = 12.dp))

        // Project card
        GlassCard(strong = true, onClick = { pick = true }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Bubble(Icons.Filled.HomeWork, size = 46.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    SmallNote(listOfNotNull(p.place.ifBlank { null }, "Started ${Day.nice(java.time.Instant.ofEpochMilli(p.created).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString())}").joinToString(" · "))
                }
                Text(if (Repo.projects.size > 1) "Switch" else "Projects", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Spent", Fmt.tk(t.spent), Modifier.weight(1f), "Expenses + wages paid", accent = true)
            StatTile("Labour due", Fmt.tk(t.labourDue.coerceAtLeast(0.0)), Modifier.weight(1f), "Earned ${Fmt.tk(t.labourEarned)}")
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Estimates", Fmt.tk(t.estimated), Modifier.weight(1f), "${Repo.estimates.count { it.projectId == p.id }} saved")
            if (t.budget > 0) StatTile("Budget left", Fmt.tk(t.budget - t.spent), Modifier.weight(1f), "of ${Fmt.tk(t.budget)}")
            else StatTile("Budget", "Not set", Modifier.weight(1f), "Tap Edit project")
        }
        if (t.budget > 0) {
            Spacer(Modifier.height(12.dp))
            val used = (t.spent / t.budget).toFloat().coerceIn(0f, 1f)
            GlassCard(padding = 14.dp) {
                Row { Text("Budget used", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    Text("${(t.spent / t.budget * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, color = if (t.spent > t.budget) Bad else MaterialTheme.colorScheme.primary) }
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(progress = { used }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                    color = if (t.spent > t.budget) Bad else Safety, trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            }
        }

        SectionLabel("Quick tools")
        val tools = listOf(
            ToolDef("Paint", Icons.Filled.FormatPaint) { onCalc(0, 0) },
            ToolDef("Tiles", Icons.Filled.GridOn) { onCalc(1, 0) },
            ToolDef("Bricks", Icons.Filled.ViewModule) { onCalc(2, 0) },
            ToolDef("Concrete", Icons.Filled.Foundation) { onCalc(2, 1) },
            ToolDef("Plaster", Icons.Filled.Layers) { onCalc(2, 2) },
            ToolDef("Rod", Icons.Filled.LinearScale) { onCalc(3, 0) },
            ToolDef("Add expense", Icons.Filled.ReceiptLong) { onAddLog() },
            ToolDef("Attendance", Icons.Filled.HowToReg) { onTab(Tab.LABOUR) }
        )
        tools.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { d -> ToolTile(d.label, d.icon, Modifier.weight(1f), d.go) }
            }
        }

        SectionLabel("Latest log") { Text("See all", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable { onTab(Tab.LOG) }) }
        val recent = Repo.logs.filter { it.projectId == p.id }.sortedWith(compareByDescending<LogEntry> { it.day }.thenByDescending { it.created }).take(3)
        if (recent.isEmpty()) EmptyState(Icons.Filled.EditNote, "Nothing logged yet", "Keep a daily note of the work, money spent and photos.")
        else GlassCard(padding = 8.dp) {
            recent.forEachIndexed { i, e ->
                if (i > 0) SoftDivider()
                LogRow(e) { onOpenLog(e.id) }
            }
        }

        SectionLabel("Share and export")
        GlassCard {
            SmallNote("A PDF report has the totals, estimates, every expense, labour and your plans.")
            Spacer(Modifier.height(12.dp))
            PrimaryButton("Save report (PDF)", { pdfSaver.launch("Build-${safeName(p.name)}-${Day.today()}.pdf") }, icon = Icons.Filled.PictureAsPdf)
            Spacer(Modifier.height(10.dp))
            GhostButton("Share report", {
                scope.launch {
                    val f = withContext(Dispatchers.IO) { runCatching { Export.reportFile(ctx, p) }.getOrNull() }
                    if (f != null) Export.share(ctx, f, "application/pdf") else msg = "Could not make the report."
                }
            }, icon = Icons.Filled.Share)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Expenses", "Labour", "Estimates").forEachIndexed { i, l ->
                    GlassChip("$l CSV", false, { csvKind = i; csvSaver.launch("Build-${safeName(p.name)}-${l.lowercase()}-${Day.today()}.csv") }, Modifier.weight(1f))
                }
            }
            if (msg.isNotBlank()) SmallNote(msg, Modifier.padding(top = 10.dp))
        }
        Spacer(Modifier.height(14.dp))
        GhostButton("Edit project", { onEditProject(p.id) }, icon = Icons.Filled.Edit)
        TabBarSpace()
    }

    if (pick) ProjectPicker(onDismiss = { pick = false }, onNew = { pick = false; onEditProject(null) })
}

class ToolDef(val label: String, val icon: ImageVector, val go: () -> Unit)

fun safeName(s: String): String = s.replace(Regex("[^A-Za-z0-9]+"), "-").trim('-').ifBlank { "project" }

@Composable
fun ToolTile(label: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier.clip(shape).background(Glass.fill()).clickable(onClick = onClick).padding(vertical = 12.dp).semantics { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Bubble(icon, size = 40.dp)
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium, fontSize = 11.5.sp),
            color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun ProjectPicker(onDismiss: () -> Unit, onNew: () -> Unit) {
    GlassDialog(onDismiss) {
        Text("Projects", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(12.dp))
        Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
            Repo.projects.forEach { pr ->
                val sel = pr.id == Repo.currentId
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(if (sel) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent)
                        .clickable { Repo.setCurrent(pr.id); onDismiss() }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(if (sel) Icons.Filled.CheckCircle else Icons.Filled.HomeWork, null,
                        tint = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(pr.name, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                        SmallNote("Spent ${Fmt.tk(Repo.totals(pr).spent)}")
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        PrimaryButton("New project", onNew, icon = Icons.Filled.Add)
    }
}

@Composable
fun ProjectEditScreen(id: String?, onDone: () -> Unit) {
    val old = Repo.projects.firstOrNull { it.id == id }
    var name by remember { mutableStateOf(old?.name ?: "") }
    var place by remember { mutableStateOf(old?.place ?: "") }
    var budget by remember { mutableStateOf(old?.budget?.takeIf { it > 0 }?.let { Fmt.num(it, 0).replace(",", "") } ?: "") }
    var notes by remember { mutableStateOf(old?.notes ?: "") }
    var confirm by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        PageHeader(if (old == null) "New project" else "Edit project", "Each project keeps its own totals", onBack = onDone)
        GlassCard {
            GlassField(name, { name = it }, "Project name", placeholder = "e.g. Village house, 2nd floor")
            Spacer(Modifier.height(12.dp))
            GlassField(place, { place = it }, "Place", placeholder = "e.g. Chilahati, Domar")
            Spacer(Modifier.height(12.dp))
            GlassField(budget, { budget = it }, "Budget", placeholder = "Optional", number = true, suffix = "Tk")
            Spacer(Modifier.height(12.dp))
            GlassField(notes, { notes = it }, "Notes", placeholder = "Optional", singleLine = false)
        }
        Spacer(Modifier.height(16.dp))
        PrimaryButton("Save", {
            val p = (old ?: Project(name = "")).copy(name = name.trim().ifBlank { "My project" }, place = place.trim(),
                budget = Fmt.parse(budget) ?: 0.0, notes = notes.trim())
            Repo.upsertProject(p)
            if (old == null) Repo.setCurrent(p.id)
            onDone()
        }, icon = Icons.Filled.Check)
        if (old != null && Repo.projects.size > 1) {
            Spacer(Modifier.height(10.dp))
            GhostButton("Delete project", { confirm = true }, icon = Icons.Filled.Delete, color = Bad)
        }
        Spacer(Modifier.height(40.dp))
    }
    if (confirm && old != null) ConfirmDialog("Delete ${old.name}?", "Its log, photos, workers, estimates and plans will be deleted too.", "Delete",
        onYes = { Repo.deleteProject(old.id); confirm = false; onDone() }, onNo = { confirm = false })
}

@Composable
fun ConfirmDialog(title: String, text: String, yes: String, onYes: () -> Unit, onNo: () -> Unit) {
    GlassDialog(onNo) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton("Cancel", onNo, Modifier.weight(1f))
            GhostButton(yes, onYes, Modifier.weight(1f), color = Bad)
        }
    }
}
