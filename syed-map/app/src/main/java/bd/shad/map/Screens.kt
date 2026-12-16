package bd.shad.map

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------------------------------------------------------------- Saved
@Composable
fun SavedScreen(bottomPad: Int, show: (Place) -> Unit) {
    val density = LocalDensity.current
    var edit by remember { mutableStateOf<Place?>(null) }
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = with(density) { bottomPad.toDp() } + 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { LargeTitle("Saved", "${Store.saved.size} ${if (Store.saved.size == 1) "place" else "places"}, kept on this phone") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (k in listOf(Kind.HOME, Kind.INLAWS, Kind.MADRASA)) {
                    val s = Store.quick(k)
                    GlassCard(Modifier.weight(1f), padding = 14.dp, onClick = {
                        if (s != null) show(Place(s.name, "", k.label, s.lat, s.lon, saved = s))
                    }) {
                        Box(Modifier.size(40.dp).background(Color(kindColors.getValue(k)), CircleShape), contentAlignment = Alignment.Center) {
                            Icon(kindIcon(k), null, tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(k.label, fontWeight = FontWeight.Bold)
                        Text(s?.name ?: "Not set", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        if (Store.quick(Kind.HOME) == null || Store.quick(Kind.INLAWS) == null || Store.quick(Kind.MADRASA) == null) item {
            Text("To set Home, In-laws or Madrasa: find the place on the map (search or tap it), press Save and pick the type.",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
        }
        val list = Store.saved.sortedByDescending { it.created }
        if (list.isNotEmpty()) item { SectionLabel("All saved places") }
        items(list, key = { it.id }) { s ->
            val p = Place(s.name, "", s.kind.label, s.lat, s.lon, saved = s)
            GlassCard(padding = 12.dp, onClick = { show(p) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(38.dp).background(Color(kindColors.getValue(s.kind)), CircleShape), contentAlignment = Alignment.Center) {
                        Icon(kindIcon(s.kind), null, tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val l = Locator.last
                        Text(listOf(s.kind.label, l?.let { fmtDist(haversine(it.latitude, it.longitude, s.lat, s.lon)) + " away" } ?: "")
                            .filter { it.isNotEmpty() }.joinToString(" · "), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    GlassCircleButton(Icons.Rounded.Edit, "Edit ${s.name}", { edit = p }, size = 38.dp)
                }
            }
        }
    }
    edit?.let { p -> SaveDialog(p) { edit = null; MapUi.selected = null } }
}

// ---------------------------------------------------------------- Maps (offline packs)
@Composable
fun MapsScreen(bottomPad: Int) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var confirmDelete by remember { mutableStateOf<Region?>(null) }
    var used by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { Packs.refresh() } }
    LaunchedEffect(Packs.dataVersion) { used = withContext(Dispatchers.IO) { Packs.usedBytes() } }
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = with(density) { bottomPad.toDp() } + 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            LargeTitle("Offline maps", "Download once, then use without internet") {
                GlassCircleButton(Icons.Rounded.Refresh, "Refresh map list", { scope.launch(Dispatchers.IO) { Packs.refresh() } }, size = 42.dp)
            }
        }
        item {
            GlassCard(padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Storage, size = 38.dp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("${fmtSize(used)} used by maps", fontWeight = FontWeight.SemiBold)
                        Text("${fmtSize(ctx.filesDir.usableSpace)} free on this phone", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (Packs.regions.isEmpty()) item {
            GlassCard {
                if (Packs.refreshing || Packs.manifestError.isEmpty()) {
                    Text("Loading the list of maps…")
                    Spacer(Modifier.height(10.dp)); LinearProgressIndicator(Modifier.fillMaxWidth(), color = Lagoon)
                } else {
                    Text(Packs.manifestError)
                    Spacer(Modifier.height(10.dp))
                    PrimaryButton("Try again", { scope.launch(Dispatchers.IO) { Packs.refresh() } }, height = 44.dp)
                }
            }
        }
        items(Packs.regions, key = { it.id }) { r -> RegionCard(r) { confirmDelete = r } }
        item {
            Text("Map data © OpenStreetMap contributors, available under the Open Database License. Maps are refreshed every month.",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
        }
    }
    confirmDelete?.let { r ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete ${r.name}?") },
            text = { Text("The map, search and directions for this area are removed from the phone. Your saved places stay. You can download it again any time.") },
            confirmButton = { TextButton({ Router.clear(); Packs.delete(r.id); confirmDelete = null }) { Text("Delete", color = PinRed) } },
            dismissButton = { TextButton({ confirmDelete = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun RegionCard(r: Region, onDelete: () -> Unit) {
    val ctx = LocalContext.current
    val st = Packs.states[r.id]
    val have = Packs.installed.containsKey(r.id)
    GlassCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.Top) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(AccentBrush), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Map, null, tint = Color.White)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(r.name, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(r.areas, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    "${fmtSize(r.downloadSize)} download · ${fmtSize(r.diskSize)} on phone" + if (r.date.isNotEmpty()) " · ${r.date}" else "",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (have && st == null) Icon(Icons.Rounded.CheckCircle, "Downloaded", tint = Color(0xFF2EA86B))
        }
        Spacer(Modifier.height(12.dp))
        when {
            st != null && st.phase != Phase.ERROR -> {
                val label = when (st.phase) { Phase.WAITING -> "Waiting…"; Phase.INSTALLING -> "Installing…"; else -> "Downloading ${(st.progress * 100).toInt()}%" }
                Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = DeepTeal)
                Spacer(Modifier.height(6.dp))
                if (st.phase == Phase.DOWNLOADING) LinearProgressIndicator({ st.progress }, Modifier.fillMaxWidth().height(6.dp).clip(CircleShape), color = Lagoon)
                else LinearProgressIndicator(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape), color = Lagoon)
                Spacer(Modifier.height(8.dp))
                GhostButton("Cancel", { Packs.cancel(r.id) }, height = 40.dp)
            }
            have -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (Packs.hasUpdate(r.id)) PrimaryButton("Update", { Packs.start(ctx, r.id) }, Modifier.weight(1f), icon = Icons.Rounded.SystemUpdate, height = 44.dp)
                GhostButton("Delete", onDelete, Modifier.weight(1f), icon = Icons.Rounded.Delete, height = 44.dp, danger = true)
            }
            else -> {
                if (st?.phase == Phase.ERROR) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.ErrorOutline, null, tint = PinRed, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp)); Text(st.msg, fontSize = 13.sp, color = PinRed)
                    }
                    Spacer(Modifier.height(8.dp))
                }
                PrimaryButton(if (st?.phase == Phase.ERROR) "Try again" else "Download", { Packs.start(ctx, r.id) },
                    Modifier.semantics { contentDescription = "Download ${r.name}" }, icon = Icons.Rounded.Download, height = 44.dp)
            }
        }
    }
}

// ---------------------------------------------------------------- Settings
@Composable
fun SettingsScreen(bottomPad: Int, upd: UpdateState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching {
            ctx.contentResolver.openOutputStream(uri)!!.use { it.write(Store.exportJson().toByteArray()) }
            Toast.makeText(ctx, "Saved places backed up", Toast.LENGTH_SHORT).show()
        }.onFailure { Toast.makeText(ctx, "Could not save the backup", Toast.LENGTH_SHORT).show() }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            val text = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
            val n = Store.importJson(text)
            Toast.makeText(ctx, "Added $n places", Toast.LENGTH_SHORT).show()
        }.onFailure { Toast.makeText(ctx, "That file is not a SYED Map backup", Toast.LENGTH_SHORT).show() }
    }
    LaunchedEffect(Unit) { upd.check(scope, false) }
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = with(density) { bottomPad.toDp() } + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { LargeTitle("Settings") }
        item {
            SectionLabel("Look")
            GlassCard(padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) { IconBadge(Icons.Rounded.DarkMode, size = 34.dp); Spacer(Modifier.width(12.dp)); Text("Appearance", fontWeight = FontWeight.SemiBold) }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("System", Store.themeMode == 0, { Store.setTheme(0) })
                    Chip("Light", Store.themeMode == 1, { Store.setTheme(1) })
                    Chip("Dark", Store.themeMode == 2, { Store.setTheme(2) })
                }
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) { IconBadge(Icons.Rounded.Translate, size = 34.dp); Spacer(Modifier.width(12.dp)); Text("Map names", fontWeight = FontWeight.SemiBold) }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("English", Store.labels == 0, { Store.chooseLabels(0) })
                    Chip("Bangla", Store.labels == 1, { Store.chooseLabels(1) })
                }
            }
        }
        item {
            SectionLabel("Map")
            GlassCard(padding = 4.dp) {
                SettingRow(Icons.Rounded.Visibility, "Show saved places on the map", trailing = {
                    Switch(Store.showSaved, { Store.chooseShowSaved(it) }, colors = SwitchDefaults.colors(checkedTrackColor = Lagoon))
                })
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { IconBadge(Icons.Rounded.DirectionsCar, size = 34.dp); Spacer(Modifier.width(12.dp)); Text("Usual way to travel", fontWeight = FontWeight.SemiBold) }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip("Car", Store.travelMode == 0, { Store.setTravel(0); MapUi.mode = 0 })
                        Chip("Bike", Store.travelMode == 1, { Store.setTravel(1); MapUi.mode = 1 })
                        Chip("Walk", Store.travelMode == 2, { Store.setTravel(2); MapUi.mode = 2 })
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
        item {
            SectionLabel("Backup")
            GlassCard(padding = 4.dp) {
                SettingRow(Icons.Rounded.FileUpload, "Back up saved places", "Save them to a file", onClick = { exportLauncher.launch("syed-map-places.json") })
                SettingRow(Icons.Rounded.FileDownload, "Restore saved places", "Add places from a backup file", onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) })
            }
        }
        item {
            SectionLabel("App update")
            GlassCard(padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.SystemUpdate, size = 34.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("SYED Map", fontWeight = FontWeight.SemiBold)
                        Text("Version ${BuildConfig.VERSION_NAME}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(12.dp))
                val rel = upd.newRelease
                when {
                    upd.progress >= 0f -> {
                        Text("Downloading update ${(upd.progress * 100).toInt()}%", fontSize = 13.sp)
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator({ upd.progress }, Modifier.fillMaxWidth(), color = Lagoon)
                    }
                    rel != null -> PrimaryButton("Install version 1.0.${rel.build}", { upd.install(ctx, scope) }, icon = Icons.Rounded.CloudDownload, height = 46.dp)
                    else -> GhostButton(if (upd.busy) "Checking…" else "Check for update", { upd.check(scope, true) }, icon = Icons.Rounded.Refresh, height = 46.dp)
                }
                if (upd.msg.isNotEmpty()) Text(upd.msg, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                Text("Updates keep your saved places and downloaded maps.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            }
        }
        item {
            SectionLabel("About")
            GlassCard(padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Info, size = 34.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Map data © OpenStreetMap contributors (ODbL). Maps, search and directions work without internet once downloaded.",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            Column(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.Code, null, tint = Lagoon, modifier = Modifier.size(20.dp))
                Spacer(Modifier.height(6.dp))
                Text("Developed by Syed MD Shad", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text("Shad.Linux@Gmail.Com", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("+8801756684429", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
