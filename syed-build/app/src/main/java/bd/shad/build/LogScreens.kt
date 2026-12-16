package bd.shad.build

import android.app.DatePickerDialog
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

fun pickDate(ctx: Context, day: String, onPick: (String) -> Unit) {
    val d = Day.parse(day)
    DatePickerDialog(ctx, { _, y, m, dd -> onPick(Day.of(y, m + 1, dd)) }, d.year, d.monthValue - 1, d.dayOfMonth).show()
}

fun categoryIcon(c: String) = when (c) {
    "Material" -> Icons.Filled.Inventory2
    "Labour" -> Icons.Filled.Engineering
    "Transport" -> Icons.Filled.LocalShipping
    "Tools" -> Icons.Filled.Handyman
    "Food" -> Icons.Filled.Restaurant
    else -> Icons.Filled.Receipt
}

@Composable
fun LogScreen(onAdd: () -> Unit, onOpen: (String) -> Unit) {
    val pid = Repo.currentId
    var filter by remember { mutableStateOf("All") }
    val all = Repo.logs.filter { it.projectId == pid }
    val list = all.filter { filter == "All" || it.category == filter }
        .sortedWith(compareByDescending<LogEntry> { it.day }.thenByDescending { it.created })
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            LargeTitle("Daily log", Repo.current.name)
            GlassCard(strong = true) {
                Text("SPENT ON WORK", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(Fmt.tk(all.sumOf { it.amount }), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                SmallNote("${Fmt.count(all.size, "entry", "entries")} · ${Fmt.count(all.map { it.day }.distinct().size, "day")} · ${Fmt.count(all.sumOf { it.photos.size }, "photo")}")
                val byCat = LogCategories.map { c -> c to all.filter { it.category == c }.sumOf { it.amount } }.filter { it.second > 0 }
                if (byCat.isNotEmpty()) {
                    Gap(10)
                    byCat.forEach { (c, v) -> ResultRow(c, Fmt.tk(v)) }
                }
            }
            Gap(12)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (listOf("All") + LogCategories).forEach { c -> GlassChip(c, c == filter, { filter = c }) }
            }
            Gap(6)
            if (list.isEmpty()) {
                Gap(8)
                EmptyState(Icons.Filled.EditNote, if (all.isEmpty()) "No log entries yet" else "Nothing in $filter",
                    "Press + to note today's work, money spent and photos of the site.")
            }
            list.groupBy { it.day }.forEach { (day, items) ->
                SectionLabel(Day.nice(day)) { Text(Fmt.tk(items.sumOf { it.amount }), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                GlassCard(padding = 8.dp) {
                    items.forEachIndexed { i, e -> if (i > 0) SoftDivider(); LogRow(e) { onOpen(e.id) } }
                }
            }
            TabBarSpace()
        }
        RoundAddButton("Add log entry", onAdd, Modifier.align(Alignment.BottomEnd).padding(end = 22.dp, bottom = 100.dp))
    }
}

@Composable
fun LogRow(e: LogEntry, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (e.photos.isNotEmpty()) PhotoThumb(e.photos.first(), 44.dp) else Bubble(categoryIcon(e.category), size = 44.dp, steel = true)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(e.title.ifBlank { e.category }, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = listOfNotNull(Day.short(e.day), e.category, e.note.lineSequence().firstOrNull()?.takeIf { it.isNotBlank() },
                if (e.photos.size > 1) "${e.photos.size} photos" else null).joinToString(" · ")
            SmallNote(sub)
        }
        if (e.amount > 0) Text(Fmt.tk(e.amount), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun LogEditScreen(id: String?, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val old = Repo.logs.firstOrNull { it.id == id }
    var day by remember { mutableStateOf(old?.day ?: Day.today()) }
    var title by remember { mutableStateOf(old?.title ?: "") }
    var note by remember { mutableStateOf(old?.note ?: "") }
    var amount by remember { mutableStateOf(old?.amount?.takeIf { it > 0 }?.let { Fmt.num(it).replace(",", "") } ?: "") }
    var cat by remember { mutableStateOf(old?.category ?: "Material") }
    val photos = remember { mutableStateListOf<String>().apply { old?.photos?.let { addAll(it) } } }
    val added = remember { mutableListOf<String>() }
    var busy by remember { mutableStateOf(false) }
    var view by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf(false) }

    fun importAll(uris: List<android.net.Uri>) {
        if (uris.isEmpty()) return
        busy = true
        scope.launch {
            val names = withContext(Dispatchers.IO) { uris.mapNotNull { Photos.import(ctx, it) } }
            photos.addAll(names); added.addAll(names); busy = false
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { importAll(it) }
    val camFile = remember { File(File(ctx.cacheDir, "camera").apply { mkdirs() }, "shot.jpg") }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) importAll(listOf(android.net.Uri.fromFile(camFile)))
    }
    fun leave() {
        // Photos added but not saved are removed again.
        added.forEach { Photos.file(it).delete() }
        onDone()
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        PageHeader(if (old == null) "New log entry" else "Log entry", Repo.current.name, onBack = { leave() })
        GlassCard {
            FieldLabel("Date")
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Glass.strongFill()).clickable { pickDate(ctx, day) { day = it } }
                    .padding(horizontal = 14.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.CalendarMonth, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Text(Day.nice(day), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                Text("Change", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            Gap()
            GlassField(title, { title = it }, "What", placeholder = "e.g. 2000 bricks, roof casting")
            Gap()
            GlassField(amount, { amount = it }, "Money spent", placeholder = "0", number = true, suffix = "Tk")
            Gap()
            FieldLabel("Type")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LogCategories.forEach { c -> GlassChip(c, c == cat, { cat = c }) }
            }
            Gap()
            GlassField(note, { note = it }, "Notes", placeholder = "Work done today, who came, what is next", singleLine = false)
        }
        SectionLabel("Photos")
        GlassCard {
            if (photos.isNotEmpty()) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    photos.forEach { n ->
                        Box {
                            PhotoThumb(n, 92.dp, onClick = { view = n })
                            Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(26.dp).clip(CircleShape).background(Color(0xAA000000))
                                .clickable { photos.remove(n) }, contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Close, "Remove photo", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
                Gap()
            }
            if (busy) { LinearProgressIndicator(Modifier.fillMaxWidth(), color = Safety); Gap() }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton("Take photo", {
                    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", camFile)
                    runCatching { camera.launch(uri) }
                }, Modifier.weight(1f), icon = Icons.Filled.PhotoCamera)
                GhostButton("Gallery", { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    Modifier.weight(1f), icon = Icons.Filled.PhotoLibrary)
            }
        }
        Gap(16)
        PrimaryButton("Save", {
            val e = (old ?: LogEntry(projectId = Repo.currentId, day = day, title = "")).copy(
                day = day, title = title.trim(), note = note.trim(), amount = Fmt.parse(amount) ?: 0.0, category = cat, photos = photos.toList())
            added.clear()
            Repo.upsertLog(e)
            onDone()
        }, icon = Icons.Filled.Check, enabled = !busy)
        if (old != null) {
            Gap(10)
            GhostButton("Delete entry", { confirm = true }, icon = Icons.Filled.Delete, color = Bad)
        }
        Spacer(Modifier.height(40.dp))
    }
    androidx.activity.compose.BackHandler { leave() }
    view?.let { n -> PhotoViewer(n) { view = null } }
    if (confirm && old != null) ConfirmDialog("Delete this entry?", "Its photos will be deleted too.", "Delete",
        onYes = { added.forEach { Photos.file(it).delete() }; Repo.deleteLog(old.id); confirm = false; onDone() }, onNo = { confirm = false })
}

@Composable
fun PhotoViewer(name: String, onClose: () -> Unit) {
    val img by produceState<ImageBitmap?>(null, name) { value = withContext(Dispatchers.IO) { Photos.load(name, 1600)?.asImageBitmap() } }
    GlassDialog(onClose) {
        img?.let { Image(it, "Photo", Modifier.fillMaxWidth().heightIn(max = 520.dp).clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.Fit) }
            ?: Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Safety) }
        Gap()
        GhostButton("Close", onClose)
    }
}
