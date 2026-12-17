package bd.shad.moving

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

fun statusColor(s: BoxStatus): Color = when (s) {
    BoxStatus.PACKING -> Color(0xFF8A8CA8)
    BoxStatus.PACKED -> Color(0xFF5B62D6)
    BoxStatus.LOADED -> Color(0xFFD9A400)
    BoxStatus.UNPACKED -> DoneColor
}

@Composable
fun BoxBadge(n: Int, size: Int = 48) {
    Box(Modifier.size(size.dp).clip(RoundedCornerShape((size * 0.3f).dp)).background(AccentBrush), contentAlignment = Alignment.Center) {
        Text("$n", color = OnAccent, fontWeight = FontWeight.Bold, fontSize = (size * (if (n >= 100) 0.34f else 0.42f)).sp)
    }
}

@Composable
fun BoxRow(b: Box, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 10.dp).semantics { contentDescription = "Box ${b.number}" },
        verticalAlignment = Alignment.CenterVertically) {
        BoxBadge(b.number)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(b.room.ifBlank { "Room not set" }, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (b.contents.isNotBlank()) Text(b.contents, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Tag(b.status.label, statusColor(b.status))
                if (b.fragile) Tag("Fragile", FragileColor)
            }
            if (b.destination.isNotBlank()) Text("To: " + b.destination, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
        }
        b.photos.firstOrNull()?.let { Spacer(Modifier.width(8.dp)); PhotoThumb(it, 52.dp) }
    }
}

@Composable
fun BoxesScreen(nav: Nav) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val move = Repo.current() ?: return NoMoveYet(nav, "Boxes")
    var q by remember { mutableStateOf("") }
    var home by remember { mutableStateOf(Prefs.boxHome) }
    var status by remember { mutableStateOf("All") }
    var msg by remember { mutableStateOf("") }
    var bulk by remember { mutableStateOf<Pair<BoxStatus, BoxStatus>?>(null) }
    val all = Repo.boxes.filter { it.moveId == move.id }.sortedBy { it.number }
    val homesUsed = (all.map { it.destination }.filter { it.isNotBlank() } + Repo.homes).distinct()
    if (home.isNotBlank() && home !in homesUsed) home = ""
    val list = all.filter { home.isBlank() || it.destination == home }
        .filter { when (status) { "All" -> true; "Fragile" -> it.fragile; else -> it.status.label == status } }
        .filter { q.isBlank() || Plan.boxMatches(q, it) }
    val today = Fmt.iso(Clock.today())

    fun saveTo(what: String, block: (Uri) -> Unit): (Uri?) -> Unit = { uri ->
        if (uri != null) scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { block(uri) } }
            msg = if (r.isSuccess) "$what saved." else "Could not save the $what."
        }
    }
    val listOut = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf"),
        saveTo("Box list PDF") { Export.boxListPdf(ctx, it, move.id, home) })
    val labelOut = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf"),
        saveTo("Box labels PDF") { Export.labelsPdf(ctx, it, move.id) })

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        LargeTitle("Boxes", move.name) { GlassCircleButton(Icons.Filled.Add, "Add box", { nav.open(Page.EditBox(null)) }) }
        GlassCard(padding = 16.dp) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Count("${all.size}", "boxes")
                Count("${all.count { it.status != BoxStatus.PACKING }}", "packed")
                Count("${all.count { it.status == BoxStatus.LOADED || it.status == BoxStatus.UNPACKED }}", "loaded")
                Count("${all.count { it.status == BoxStatus.UNPACKED }}", "unpacked")
            }
            if (all.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Bar(all.count { it.status != BoxStatus.PACKING }.toFloat() / all.size)
            }
        }
        Spacer(Modifier.height(14.dp))
        GlassField(q, { q = it }, "", placeholder = "Search number, room or what is inside")
        Spacer(Modifier.height(12.dp))
        ChipRow(listOf("All homes") + homesUsed, if (home.isBlank()) "All homes" else home, { home = if (it == "All homes") "" else it; Prefs.boxHome = home })
        Spacer(Modifier.height(8.dp))
        ChipRow(listOf("All") + BoxStatus.entries.map { it.label } + "Fragile", status, { status = it })

        if (all.isEmpty()) {
            Spacer(Modifier.height(14.dp))
            EmptyState(Icons.Filled.Inventory2, "No boxes yet", "Add each box with its number, room and what is inside. Add a photo so you can find things later.") {
                PrimaryButton("Add the first box", { nav.open(Page.EditBox(null)) }, icon = Icons.Filled.Add)
            }
        } else {
            SectionLabel("${list.size} shown")
            if (list.isEmpty()) GlassCard { SmallNote("No box matches.") }
            else GlassCard(padding = 8.dp) {
                list.forEachIndexed { i, b ->
                    if (i > 0) SoftDivider(Modifier.padding(start = 68.dp))
                    BoxRow(b) { nav.open(Page.BoxPage(b.id)) }
                }
            }
            val packed = all.count { it.status == BoxStatus.PACKED }
            val loaded = all.count { it.status == BoxStatus.LOADED }
            if (packed > 0 || loaded > 0) {
                SectionLabel("Moving day")
                GlassCard {
                    if (packed > 0) GhostButton(if (packed == 1) "Put the 1 packed box on the truck" else "Put all $packed packed boxes on the truck",
                        { bulk = BoxStatus.PACKED to BoxStatus.LOADED }, icon = Icons.Filled.LocalShipping)
                    if (packed > 0 && loaded > 0) Spacer(Modifier.height(10.dp))
                    if (loaded > 0) GhostButton(if (loaded == 1) "Mark the 1 box on the truck as unpacked" else "Mark all $loaded boxes on the truck as unpacked",
                        { bulk = BoxStatus.LOADED to BoxStatus.UNPACKED }, icon = Icons.Filled.Unarchive)
                }
            }
            SectionLabel("Print")
            GlassCard {
                GhostButton("Export box list (PDF)", { listOut.launch("SYED-Moving-boxes-$today.pdf") }, icon = Icons.Filled.PictureAsPdf)
                if (home.isNotBlank()) SmallNote("Only boxes going to $home.", Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(10.dp))
                GhostButton("Box labels to print (PDF)", { labelOut.launch("SYED-Moving-labels-$today.pdf") }, icon = Icons.Filled.Label)
                if (msg.isNotBlank()) SmallNote(msg, Modifier.padding(top = 10.dp))
            }
        }
        TabBarSpace()
    }

    bulk?.let { (from, to) ->
        val ids = all.filter { it.status == from }.map { it.id }
        if (ids.isEmpty()) { bulk = null; msg = "No boxes are ${from.label.lowercase()} right now." }
        else ConfirmDialog("Change ${ids.size} boxes?", "${ids.size} boxes that are ${from.label.lowercase()} will be marked ${to.label.lowercase()}.", "Change", { bulk = null }) {
            Repo.setStatus(ids, to); bulk = null
        }
    }
}

@Composable
private fun Count(n: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(n, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun BoxScreen(id: String, nav: Nav) {
    val b = Repo.box(id)
    if (b == null) { LaunchedEffect(Unit) { nav.back() }; return }
    var askDelete by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        PageHeader(b.label, Repo.move(b.moveId)?.name ?: "", onBack = { nav.back() }) {
            GlassCircleButton(Icons.Filled.Edit, "Edit box", { nav.open(Page.EditBox(b.id)) })
        }
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BoxBadge(b.number, 72)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(b.room.ifBlank { "Room not set" }, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    if (b.destination.isNotBlank()) SmallNote("Goes to " + b.destination)
                    if (b.fragile) { Spacer(Modifier.height(6.dp)); Tag("FRAGILE", FragileColor) }
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("Where is it now?", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp))
            Segmented(listOf("Packing", "Packed", "Truck", "Unpacked"), b.status.ordinal, { Repo.upsertBox(b.copy(status = BoxStatus.entries[it])) })
        }
        SectionLabel("Inside")
        GlassCard {
            Text(b.contents.ifBlank { "Nothing written yet." }, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            if (b.note.isNotBlank()) { Spacer(Modifier.height(8.dp)); SmallNote(b.note) }
        }
        if (b.photos.isNotEmpty()) {
            SectionLabel("Photos")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                b.photos.forEach { PhotoThumb(it, 120.dp, onClick = { nav.open(Page.Photo(it)) }, maxPx = 500) }
            }
        }
        Spacer(Modifier.height(20.dp))
        GhostButton("Delete box", { askDelete = true }, icon = Icons.Filled.Delete, color = DangerColor)
        Spacer(Modifier.height(40.dp))
    }
    if (askDelete) ConfirmDialog("Delete ${b.label}?", "The box and its photos are deleted.", "Delete", { askDelete = false }) {
        askDelete = false; Repo.deleteBox(b.id); nav.back()
    }
}

@Composable
fun EditBoxScreen(id: String?, nav: Nav) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val old = Repo.box(id)
    val move = Repo.move(old?.moveId) ?: Repo.current()
    if (move == null) { NoMoveYet(nav, "Box"); return }
    var number by remember { mutableStateOf((old?.number ?: Plan.nextBoxNumber(move.id, Repo.boxes)).toString()) }
    var room by remember { mutableStateOf(old?.room ?: "") }
    var dest by remember { mutableStateOf(old?.destination ?: move.to) }
    var contents by remember { mutableStateOf(old?.contents ?: "") }
    var note by remember { mutableStateOf(old?.note ?: "") }
    var fragile by remember { mutableStateOf(old?.fragile ?: false) }
    var status by remember { mutableStateOf(old?.status ?: BoxStatus.PACKING) }
    val photos = remember { mutableStateListOf<String>().apply { old?.photos?.let { addAll(it) } } }
    var pickRoom by remember { mutableStateOf(false) }
    var pickDest by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    var camUri by remember { mutableStateOf<Uri?>(null) }
    // Photos added in this edit but not saved are removed if the person leaves without saving.
    val added = remember { mutableStateListOf<String>() }
    var saved by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { if (!saved) added.forEach { File(Repo.photoDir, it).delete() } } }

    fun importAll(uris: List<Uri>) {
        if (uris.isEmpty()) return
        busy = true
        scope.launch {
            val names = withContext(Dispatchers.IO) { uris.mapNotNull { Photos.import(ctx, it) } }
            photos.addAll(names); added.addAll(names); busy = false
            if (names.size < uris.size) err = "Some photos could not be added."
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> val u = camUri; if (ok && u != null) importAll(listOf(u)) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(6)) { importAll(it) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).imePadding()) {
        PageHeader(if (old == null) "New box" else "Edit box", move.name, onBack = { nav.back() })
        GlassCard {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassField(number, { number = it.filter { c -> c.isDigit() }.take(4) }, "Box number", Modifier.weight(0.42f), number = true)
                PickField("Room", room, "Pick", { pickRoom = true }, Modifier.weight(0.58f))
            }
            Spacer(Modifier.height(14.dp))
            GlassField(contents, { contents = it }, "What is inside", placeholder = "e.g. Plates, glasses, rice cooker", singleLine = false)
            Spacer(Modifier.height(14.dp))
            PickField("Goes to", dest, "Which home", { pickDest = true }, icon = Icons.Filled.Home)
            Spacer(Modifier.height(14.dp))
            GlassField(note, { note = it }, "Note (optional)", placeholder = "e.g. Open first, heavy")
        }
        Spacer(Modifier.height(14.dp))
        GlassCard(padding = 14.dp) {
            SettingRow(Icons.Filled.Warning, "Fragile", "Handle with care, shown in red on lists and labels", trailing = { LemonSwitch(fragile) { fragile = it } })
            SoftDivider(Modifier.padding(vertical = 6.dp))
            Text("Where is it now?", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp, bottom = 6.dp))
            Segmented(listOf("Packing", "Packed", "Truck", "Unpacked"), status.ordinal, { status = BoxStatus.entries[it] })
        }
        SectionLabel("Photos")
        GlassCard {
            if (photos.isNotEmpty()) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    photos.forEach { name ->
                        Box {
                            PhotoThumb(name, 96.dp, onClick = { nav.open(Page.Photo(name)) })
                            Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(26.dp).clip(RoundedCornerShape(50)).background(Color(0xAA000000))
                                .clickable { photos.remove(name) }.semantics { contentDescription = "Remove photo" }, contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Close, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton("Camera", {
                    runCatching {
                        val dir = File(ctx.cacheDir, "camera").apply { mkdirs() }
                        val f = File(dir, "shot_${System.currentTimeMillis()}.jpg")
                        val u = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                        camUri = u; camera.launch(u)
                    }.onFailure { err = "The camera could not be opened." }
                }, Modifier.weight(1f), icon = Icons.Filled.PhotoCamera)
                GhostButton("Gallery", { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    Modifier.weight(1f), icon = Icons.Filled.PhotoLibrary)
            }
            if (busy) SmallNote("Adding photos…", Modifier.padding(top = 8.dp))
        }
        if (err.isNotBlank()) SmallNote(err, Modifier.padding(top = 10.dp), color = DangerColor)
        Spacer(Modifier.height(18.dp))
        PrimaryButton("Save", {
            val n = number.toIntOrNull()
            val clash = Repo.boxes.any { it.moveId == move.id && it.number == n && it.id != old?.id }
            when {
                n == null || n <= 0 -> err = "Give the box a number."
                clash -> err = "Box $n is already in this move. Use another number."
                busy -> err = "Wait until the photos are added."
                else -> {
                    val b = (old ?: Box(moveId = move.id, number = n)).copy(number = n, room = room.trim(), destination = dest.trim(),
                        contents = contents.trim(), note = note.trim(), fragile = fragile, status = status, photos = photos.toList())
                    Repo.upsertBox(b)
                    saved = true
                    added.filter { it !in photos }.forEach { File(Repo.photoDir, it).delete() }
                    if (old == null) nav.replace(Page.BoxPage(b.id)) else nav.back()
                }
            }
        }, icon = Icons.Filled.Check)
        Spacer(Modifier.height(40.dp))
    }
    if (pickRoom) ListPickDialog("Room", Repo.roomsFor(move.id), room, { pickRoom = false }) { room = it }
    if (pickDest) ListPickDialog("Goes to", (Repo.homes + listOf(move.to)).filter { it.isNotBlank() }.distinct(), dest, { pickDest = false }) { dest = it }
}

/** One photo, full screen. Pinch to zoom. */
@Composable
fun PhotoScreen(name: String, nav: Nav) {
    val img by produceState<ImageBitmap?>(null, name) { value = withContext(Dispatchers.IO) { Photos.load(name, 2000)?.asImageBitmap() } }
    var scale by remember { mutableFloatStateOf(1f) }
    var offX by remember { mutableFloatStateOf(0f) }
    var offY by remember { mutableFloatStateOf(0f) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        img?.let {
            Image(it, "Box photo", Modifier.fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 5f)
                        if (scale > 1f) { offX += pan.x; offY += pan.y } else { offX = 0f; offY = 0f }
                    }
                }
                .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offX, translationY = offY), contentScale = ContentScale.Fit)
        }
        GlassCircleButton(Icons.Filled.Close, "Close", { nav.back() }, Modifier.align(Alignment.TopStart).padding(16.dp))
    }
}
