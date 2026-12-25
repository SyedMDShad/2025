package bd.shad.floorplan

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Architecture
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun HomeScreen(onOpen: (String) -> Unit, onSettings: () -> Unit) {
    var creating by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<Plan?>(null) }
    var renaming by remember { mutableStateOf<Plan?>(null) }
    var deleting by remember { mutableStateOf<Plan?>(null) }
    val plans = Repo.plans.sortedByDescending { it.updated }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 120.dp)) {
            item {
                LargeTitle("Floor Plans", if (plans.isEmpty()) "Home Build" else "${plans.size} plan" + if (plans.size == 1) "" else "s") {
                    GlassCircleButton(Icons.Filled.Settings, "Settings", onSettings)
                }
            }
            if (plans.isEmpty()) item {
                Spacer(Modifier.height(40.dp))
                EmptyState(Icons.Filled.Architecture, "No plans yet",
                    "Draw your house to scale: rooms, doors, windows, stairs, washrooms and every switch board and light.")
                Spacer(Modifier.height(20.dp))
                PrimaryButton("New plan", { creating = true })
            }
            items(plans, key = { it.id }) { p ->
                PlanCard(p, onOpen = { onOpen(p.id) }, onMenu = { menuFor = p })
                Spacer(Modifier.height(14.dp))
            }
        }
        if (plans.isNotEmpty()) RoundAddButton("New plan", { creating = true },
            Modifier.align(Alignment.BottomEnd).padding(24.dp))
    }

    if (creating) NewPlanDialog(onDismiss = { creating = false }, onCreate = { p -> creating = false; Repo.upsert(p); onOpen(p.id) })

    menuFor?.let { p ->
        GlassDialog({ menuFor = null }) {
            Text(p.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Gap(6)
            SettingRow(Icons.Filled.DriveFileRenameOutline, "Rename", onClick = { menuFor = null; renaming = p })
            SettingRow(Icons.Filled.ContentCopy, "Duplicate", "Make a copy to try changes", onClick = { menuFor = null; Repo.duplicate(p.id) })
            SettingRow(Icons.Filled.Delete, "Delete", onClick = { menuFor = null; deleting = p })
        }
    }
    renaming?.let { p ->
        var t by remember(p.id) { mutableStateOf(p.name) }
        GlassDialog({ renaming = null }) {
            Text("Rename plan", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Gap(12)
            GlassField(t, { t = it }, "Name")
            Gap(16)
            PrimaryButton("Save", {
                Repo.get(p.id)?.let { cur -> Repo.upsert(cur.copy(name = t.trim())) }
                renaming = null
            }, enabled = t.isNotBlank())
        }
    }
    deleting?.let { p ->
        ConfirmDialog("Delete ${p.name}?", "This plan and all its floors will be removed from this phone. A daily copy may still have it.", "Delete",
            onYes = { Repo.delete(p.id); deleting = null }, onNo = { deleting = null })
    }
}

@Composable
private fun PlanCard(p: Plan, onOpen: () -> Unit, onMenu: () -> Unit) {
    val dark = isDark()
    val pal = remember(dark) { if (dark) Palette.dark() else Palette.light() }
    val density = LocalDensity.current.density
    GlassCard(padding = 0.dp, onClick = onOpen) {
        val f = p.floors.firstOrNull { !it.isEmpty() } ?: p.floors.first()
        Canvas(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .semantics { contentDescription = "Preview of ${p.name}" }) {
            val v = ViewT.fit(Geo.bounds(f), size.width, size.height, 18f * density)
            val o = RenderOpts(pal, p.units, p.wallThick, density * 0.7f, dims = false, furniture = true, elec = true, grid = false)
            drawIntoCanvas { Renderer.draw(it.nativeCanvas, f, v, o, size.width, size.height) }
        }
        Row(Modifier.padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(p.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val rooms = p.floors.sumOf { it.rooms.size }
                Text("${Fmt.area(p.area, p.units)} · $rooms rooms · ${p.floors.size} floor${if (p.floors.size == 1) "" else "s"}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                Text("Changed ${Fmt.date(p.updated)}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f))
            }
            MiniIcon(Icons.Filled.MoreVert, "Options for ${p.name}", onMenu)
        }
    }
}

@Composable
private fun NewPlanDialog(onDismiss: () -> Unit, onCreate: (Plan) -> Unit) {
    var name by remember { mutableStateOf("My House") }
    var units by remember { mutableIntStateOf(if (Prefs.units == Units.FEET) 0 else 1) }
    var tpl by remember { mutableIntStateOf(0) }
    GlassDialog(onDismiss) {
        Text("New plan", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Gap(12)
        GlassField(name, { name = it }, "Plan name")
        Gap(12)
        FieldLabel("Units")
        Segmented(listOf("Feet & inches", "Metres"), units, { units = it })
        Gap(12)
        FieldLabel("Start from")
        Templates.names.forEachIndexed { i, t ->
            val sel = i == tpl
            val shape = RoundedCornerShape(16.dp)
            Row(
                Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(shape)
                    .background(if (sel) Azure.copy(alpha = 0.16f) else Glass.fill())
                    .border(1.dp, if (sel) androidx.compose.ui.graphics.SolidColor(Azure) else Glass.edge(), shape)
                    .clickable { tpl = i }.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(t, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal),
                        color = MaterialTheme.colorScheme.onSurface)
                    Text(when (i) { 0 -> "Empty grid"; 1 -> "Rooms, hall, stairs and washrooms to change to your sizes"; else -> "Two bedrooms, living, kitchen, bath" },
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (sel) Box(Modifier.size(10.dp).clip(RoundedCornerShape(50)).background(Azure))
            }
        }
        Gap(18)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton("Cancel", onDismiss, Modifier.weight(1f))
            PrimaryButton("Create", {
                val u = if (units == 0) Units.FEET else Units.METRES
                onCreate(Templates.make(tpl, name.trim().ifBlank { "My House" }, u, Prefs.wall))
            }, Modifier.weight(1f))
        }
    }
}

