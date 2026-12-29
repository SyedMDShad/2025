package bd.shad.map

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bd.shad.map.route.distance
import com.shad.syed.core.Style
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun Ask(title: String, text: String, yes: String, close: () -> Unit, danger: Boolean = true, go: () -> Unit) = AlertDialog(
    onDismissRequest = close, containerColor = C.card, title = { Text(title) }, text = { Text(text, color = C.dim) },
    confirmButton = { TextButton({ close(); go() }) { Text(yes, color = if (danger) C.red else C.main, fontWeight = FontWeight.SemiBold) } },
    dismissButton = { TextButton(close) { Text("Cancel", color = C.dim) } }
)

// ---------------------------------------------------------------- search
@Composable
fun SearchPage(askPosition: () -> Unit) {
    val what = Ui.search ?: return
    val focus = remember { FocusRequester() }
    BackHandler { Ui.search = null }
    LaunchedEffect(what) { runCatching { focus.requestFocus() } }
    Column(Modifier.fillMaxSize().background(C.page).statusBarsPadding().imePadding()) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth().height(56.dp).raised(28.dp), verticalAlignment = Alignment.CenterVertically) {
            InIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", size = 54.dp) { Ui.search = null }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (Ui.typed.isEmpty()) Text(
                    when (what) { "from" -> "Start from"; "to" -> "Where to?"; "stop" -> "Stop on the way"; else -> "Place, road, shop, বাংলা বা English" },
                    color = C.dim, fontSize = 16.sp, maxLines = 1
                )
                BasicTextField(
                    Ui.typed, { Ui.type(it) }, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true,
                    textStyle = TextStyle(color = C.text, fontSize = 17.sp), cursorBrush = SolidColor(C.main),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { Ui.found.firstOrNull()?.let { Ui.take(it) } })
                )
            }
            if (Ui.typed.isNotEmpty()) InIcon(Icons.Rounded.Close, "Clear", size = 52.dp) { Ui.type("") } else Mic(Modifier.padding(end = 6.dp))
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp)) {
            if (Ui.typed.isBlank()) {
                if (what.isNotEmpty()) {
                    item { Row1(Icons.Rounded.MyLocation, "My position") {
                        if (Locator.here != null) Ui.take(Spotted.me())
                        else {
                            Ui.waiting = what
                            Ui.search = null
                            askPosition()
                        }
                    } }
                    item { Row1(Icons.Rounded.TouchApp, "Choose on the map") { Ui.search = null; Ui.picking = what } }
                }
                if (Store.saved.isNotEmpty()) item { Box(Modifier.padding(horizontal = 12.dp)) { Head("Saved") } }
                items(Store.saved.sortedBy { it.kind.ordinal }) { s -> SavedLine(s, {}) { Ui.take(Spotted.of(s)) } }
                if (Store.recent.isNotEmpty()) item {
                    Row(Modifier.padding(start = 12.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { Head("Lately") }
                        TextButton({ Store.forget(null) }) { Text("Clear", color = C.dim) }
                    }
                }
                items(Store.recent) { r ->
                    Line(r.kind, r.name, r.area, end = { InIcon(Icons.Rounded.Close, "Forget ${r.name}") { Store.forget(r) } }) { Ui.take(Spotted.of(r)) }
                }
                if (Pack.have == 0) item { Box(Modifier.padding(16.dp)) { Card { PackPanel() } } }
            } else {
                items(Ui.found) { s ->
                    val far = Locator.here?.let { distanceText(distance(it, s.at)) }
                    if (s.saved != null) SavedLine(s.saved, {}) { Ui.take(s) }
                    else Line(s.kind, s.name, listOfNotNull(bd.shad.map.find.Kinds.label(s.kind).takeIf { s.kind != 199 }, s.area.ifEmpty { null }, far).joinToString(" · ")) { Ui.take(s) }
                }
                if (Ui.found.isEmpty() && !Ui.finding) item {
                    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.SearchOff, null, tint = C.dim, modifier = Modifier.size(44.dp))
                        Spacer(Modifier.height(12.dp))
                        Text("Nothing found for \"${Ui.typed}\"", fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                        Dim(if (Pack.have == 0) "Search needs the offline map." else "Try a shorter word, or the village or road near it.", modifier = Modifier.padding(top = 6.dp))
                    }
                }
                if (Pack.have > 0 && what.isEmpty() && !Ui.finding) item {
                    val near = Ui.found.firstOrNull { it.saved == null }
                    Row1(Icons.Rounded.AddLocationAlt, "Not here? Add it yourself") { Ui.addPlace(name = Ui.typed.trim().take(80), near = near?.at) }
                    Dim("The map opens" + (near?.let { " at ${it.name}" } ?: "") + ". Touch the exact spot, and the place stays on your phone and in your search.", 13, modifier = Modifier.padding(start = 72.dp, end = 20.dp))
                }
            }
        }
    }
}

@Composable
fun Row1(icon: ImageVector, text: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().tap(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).tinted(21.dp), contentAlignment = Alignment.Center) { Icon(icon, null, tint = C.main, modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.width(14.dp))
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun SavedLine(s: SavedPlace, end: @Composable () -> Unit, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().tap(onClick = onClick).padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(PINS.getOrNull(s.color) ?: savedColor(s.kind)), contentAlignment = Alignment.Center) {
            Icon(savedIcon(s.kind), null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(s.name, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val far = Locator.here?.let { distanceText(distance(it.lat, it.lon, s.lat, s.lon)) + " away" }
            Dim(listOfNotNull(s.kind.label, far, s.note.ifBlank { null }).joinToString(" · "), 13, 1)
        }
        end()
    }
}

// ---------------------------------------------------------------- saved places
@Composable
fun SavedPage(bar: Int) {
    LazyColumn(
        Modifier.fillMaxSize().background(C.page).statusBarsPadding(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = with(LocalDensity.current) { bar.toDp() } + 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                InIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", C.text) { Ui.tab = Tab.MORE }
                Title("Saved places")
            }
        }
        item { MainButton("Add a place", Icons.Rounded.AddLocationAlt, Modifier.fillMaxWidth()) { Ui.addPlace() } }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (k in listOf(Kind.HOME, Kind.WORK)) {
                    val s = Store.quick(k)
                    Column(
                        Modifier.weight(1f).sheet(22.dp).tap("${k.label} directions") {
                            if (s != null) Ui.go(Spotted.of(s))
                            else Ui.addPlace(k, k.label)
                        }.padding(vertical = 14.dp, horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(Modifier.size(46.dp).clip(CircleShape).background(savedColor(k).copy(alpha = if (s != null) 1f else 0.35f)), contentAlignment = Alignment.Center) {
                            Icon(savedIcon(k), null, tint = Color.White)
                        }
                        Text(k.label, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                        Dim(if (s != null) "Go there" else "Set it on the map", 12, 1)
                    }
                }
            }
        }
        val list = Store.saved.sortedByDescending { it.created }
        if (list.isEmpty()) item {
            Card { Text("No places yet", fontWeight = FontWeight.SemiBold); Dim("Is a shop or a road missing on the map? Add it here and find it in search. You can also touch any place on the map and press Save.") }
        } else item {
            Card(pad = 0.dp) {
                Spacer(Modifier.height(6.dp))
                for (s in list) SavedLine(s, { InIcon(Icons.Rounded.Edit, "Edit ${s.name}") { Ui.edit(Spotted.of(s)) } }) { Ui.open(Spotted.of(s)) }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

/** Saves a place, or changes one that is saved. */
@Composable
fun SaveDialog(p: Spotted) {
    val old = p.saved
    var name by remember(p) { mutableStateOf(p.name) }
    var note by remember(p) { mutableStateOf(old?.note ?: "") }
    var kind by remember(p) { mutableStateOf(old?.kind ?: Ui.saveAs) }
    var color by remember(p) { mutableIntStateOf(old?.color ?: -1) }
    val close = { Ui.save = null }
    val colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = C.main, cursorColor = C.main, focusedLabelColor = C.main, unfocusedBorderColor = C.line)
    AlertDialog(
        onDismissRequest = close, containerColor = C.card,
        title = { Text(if (old != null) "Saved place" else if (p.name.isEmpty()) "Name of the place" else "Save this place") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it.take(80) }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true, shape = RoundedCornerShape(14.dp), colors = colors)
                OutlinedTextField(note, { note = it.take(300) }, Modifier.fillMaxWidth(), label = { Text("Note, if you like") }, maxLines = 3, shape = RoundedCornerShape(14.dp), colors = colors)
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (k in Kind.entries) Choice(if (k == Kind.OTHER) "Other" else k.label, kind == k) { kind = k }
                }
                PinColors(color) { color = if (color == it) -1 else it }
                val there = Store.quick(kind)
                if (kind == Kind.HOME && there != null && there.id != old?.id) Dim("${kind.label} is now ${there.name}. It will be replaced.", 13)
                if (old != null) Row(Modifier.clip(RoundedCornerShape(12.dp)).tap { Store.remove(old.id); close(); if (Ui.place != null) Ui.close() else Ui.marks() }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Delete, null, tint = C.red, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Remove from saved", color = C.red)
                }
            }
        },
        confirmButton = {
            TextButton({
                val s = SavedPlace(old?.id ?: System.currentTimeMillis(), name.trim(), kind, p.at.lat, p.at.lon, note.trim(), old?.created ?: System.currentTimeMillis(), color)
                Store.put(s)
                close()
                if (Ui.place != null) Ui.open(Spotted.of(s), false) else Ui.marks()
            }, enabled = name.isNotBlank()) { Text("Save", color = C.main, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { TextButton(close) { Text("Cancel", color = C.dim) } }
    )
}

// ---------------------------------------------------------------- more
@Composable
fun MorePage(bar: Int) {
    val ctx = LocalContext.current
    var used by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Pack.changed) { used = withContext(Dispatchers.IO) { Pack.used() } }
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { Pack.refresh() }; Updater.check(false) }
    val out = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching { ctx.contentResolver.openOutputStream(uri)!!.use { it.write(Store.exportJson().toByteArray()) } }
            .onSuccess { Toast.makeText(ctx, "Saved places are backed up", Toast.LENGTH_SHORT).show() }
            .onFailure { Toast.makeText(ctx, "The backup could not be written", Toast.LENGTH_SHORT).show() }
    }
    val back = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching { Store.importJson(ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }) }
            .onSuccess { Ui.marks(); Toast.makeText(ctx, "$it places added", Toast.LENGTH_SHORT).show() }
            .onFailure { Toast.makeText(ctx, "That file is not a backup of this app", Toast.LENGTH_SHORT).show() }
    }
    LazyColumn(
        Modifier.fillMaxSize().background(C.page).statusBarsPadding(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = with(LocalDensity.current) { bar.toDp() } + 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item { Title("More") }
        item {
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("App update", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    Text("Version ${BuildConfig.VERSION_NAME}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = C.main)
                }
                Dim("Updates keep your saved places, the map, your steps and trips.", 13, modifier = Modifier.padding(bottom = 12.dp))
                val rel = Updater.newRelease
                when {
                    Updater.progress >= 0f -> UpdateBar()
                    rel != null -> {
                        if (rel.notes.isNotEmpty()) {
                            Text("New in ${rel.name}", fontWeight = FontWeight.Medium, fontSize = 15.sp)
                            Dim(rel.notes, 14, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
                        }
                        MainButton("Install ${rel.name} (${sizeText(rel.size)})", Icons.Rounded.SystemUpdate, Modifier.fillMaxWidth()) { Updater.install(ctx) }
                    }
                    else -> MainButton(if (Updater.busy) "Checking" else "Check for update", Icons.Rounded.Refresh, Modifier.fillMaxWidth()) { Updater.check(true) }
                }
                if (Updater.msg.isNotEmpty()) Dim(Updater.msg, 13, modifier = Modifier.padding(top = 10.dp))
            }
        }
        item {
            Card(pad = 6.dp) {
                Row1(Icons.Rounded.Bookmark, "Saved places") { Ui.tab = Tab.SAVED }
                Row1(Icons.Rounded.FileUpload, "Back up saved places") { out.launch("bd-map-places.json") }
                Row1(Icons.Rounded.FileDownload, "Bring back from a file") { back.launch(arrayOf("*/*")) }
            }
        }
        item {
            Head("Offline map")
            Card(pad = 6.dp) {
                Row(Modifier.fillMaxWidth().tap("Offline map") { Rides.open(RidePage.Offline) }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(42.dp).tinted(21.dp), contentAlignment = Alignment.Center) { Icn("map", C.main, 9.dp) }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        val n = Pack.parts.orEmpty().count { it != "base" }
                        Text(if (Pack.have == 0) "Not on the phone yet" else if (Pack.parts == null) "All Bangladesh is on the phone" else if (n == 1) "1 division is on the phone" else "$n divisions are on the phone", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        Dim(if (Pack.busy) "Downloading" else if (Pack.hasUpdate()) "A newer map is there" else if (Pack.have == 0) "The whole country, or only your divisions" else "${sizeText(used)}, map of ${Pack.haveDate}", 13)
                    }
                    Icn("right", C.dim, 5.dp)
                }
            }
        }
        item {
            Head("Useful")
            Card(pad = 6.dp) {
                Row1(Icons.Rounded.AccountBalance, "Government services") { Rides.open(RidePage.Services) }
                Row1(Icons.Rounded.Call, "Helplines") { Rides.open(RidePage.Helplines) }
            }
        }
        item {
            Head("Look")
            Card {
                Store.lookNo
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Style.STYLES.forEachIndexed { i, t -> Choice(t, Style.style == i, Modifier.weight(1f)) { Store.chooseLook(i, Style.mode) } }
                }
                Row(Modifier.padding(top = 10.dp, bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Style.MODES.forEachIndexed { i, t -> Choice(t, Style.mode == i, Modifier.weight(1f)) { Store.chooseLook(Style.style, i) } }
                }
                Text("Names on the map", fontWeight = FontWeight.Medium)
                Row(Modifier.padding(top = 8.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Choice("English", Store.labels == 0) { Store.chooseLabels(0) }
                    Choice("বাংলা", Store.labels == 1) { Store.chooseLabels(1) }
                }
                SwitchLine("Saved places on the map", "", Store.showSaved) { Store.chooseShowSaved(it); Ui.marks() }
            }
        }
        item {
            Head("Voice on the way")
            Card {
                SwitchLine("Speak the turns", "", Store.speak) { Store.chooseSpeak(it) }
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Choice("বাংলা", Store.speakBangla) { Store.chooseSpeakBangla(true) }
                    Choice("English", !Store.speakBangla) { Store.chooseSpeakBangla(false) }
                    Choice("Hear it", false) { Store.chooseSpeak(true); Guide.test(ctx) }
                }
                Dim("The voice comes from the phone. If it has no Bangla voice, it speaks English.", 13, modifier = Modifier.padding(top = 10.dp))
            }
        }
        item {
            Column(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Developed by Syed MD Shad", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Dim("Shad.Linux@Gmail.Com", 13)
                Dim("+8801756684429", 13)
            }
        }
    }
}

/** How far the new app has come. */
@Composable
fun UpdateBar() = Column {
    Dim("Fetching the update, ${(Updater.progress * 100).toInt()}%", 14, modifier = Modifier.padding(bottom = 8.dp))
    Progress { Updater.progress }
}

/**
 * The owner wants no list of credits in the pages. The licences of the map data ask for a notice, so it stands small on the map
 * itself, and a touch shows the rest. Keep every name here as long as its data is in the map.
 */
@Composable
fun MapCredit(modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Text(
        "© OpenStreetMap", fontSize = 10.sp, lineHeight = 12.sp, color = C.text.copy(alpha = 0.75f),
        modifier = modifier.clip(RoundedCornerShape(6.dp)).background(C.card.copy(alpha = 0.6f)).tap("Map data © OpenStreetMap contributors") { open = true }.padding(horizontal = 6.dp, vertical = 3.dp)
    )
    if (open) AlertDialog(
        onDismissRequest = { open = false }, containerColor = C.card,
        title = { Text("Map data", fontSize = 18.sp) },
        text = {
            Dim(
                "© OpenStreetMap contributors and Microsoft roads, ODbL (openstreetmap.org/copyright). Overture Maps Foundation, CDLA Permissive 2.0 and Apache 2.0. GeoNames, CC BY 4.0. " +
                    "geoBoundaries with BBS and OCHA, CC BY 3.0 IGO. Data changed for this app.\nMap drawing: VTM and Mapsforge, LGPL 3.0; code: github.com/SyedMDShad/2025. Icons: Material Icons, Apache 2.0.\n\n" +
                    "Something can be missing or wrong. Times are without traffic.", 13
            )
        },
        confirmButton = { TextButton({ open = false }) { Text("Close", color = C.main) } }
    )
}
