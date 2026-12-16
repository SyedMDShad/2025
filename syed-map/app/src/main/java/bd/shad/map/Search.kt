package bd.shad.map

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.AddRoad
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

fun kindIcon(k: Kind): ImageVector = when (k) {
    Kind.HOME -> Icons.Rounded.Home; Kind.INLAWS -> Icons.Rounded.People; Kind.MADRASA -> Icons.Rounded.Mosque
    Kind.WORK -> Icons.Rounded.Work; Kind.OTHER -> Icons.Rounded.Star
}

fun typeIcon(t: String): ImageVector = when (t) {
    "Mosque", "Madrasa", "Place of worship", "Temple", "Church" -> Icons.Rounded.Mosque
    "School", "College", "University" -> Icons.Rounded.School
    "Hospital", "Clinic", "Doctor", "Pharmacy", "Health", "Dentist" -> Icons.Rounded.LocalHospital
    "Railway station", "Bus station", "Bus stop", "Station" -> Icons.Rounded.Train
    "City", "Town", "District", "Division", "Upazila", "Area", "Village" -> Icons.Rounded.LocationCity
    "Road" -> Icons.Rounded.AddRoad
    else -> Icons.Rounded.Place
}

@Composable
fun SearchOverlay(onClose: () -> Unit, onPick: (Place) -> Unit) {
    var q by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(listOf<Place>()) }
    var busy by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    BackHandler(onBack = onClose)
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LaunchedEffect(q, Packs.dataVersion) {
        if (q.isBlank()) { results = emptyList(); return@LaunchedEffect }
        delay(180)
        busy = true
        val near = Locator.last?.let { LL(it.latitude, it.longitude) } ?: MapEngine.center()
        results = withContext(Dispatchers.Default) { Places.search(q, near?.lat, near?.lon) }
        busy = false
    }
    Box(Modifier.fillMaxSize()) {
        SeaBackground()
        Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().padding(horizontal = 14.dp)) {
            Spacer(Modifier.height(8.dp))
            FloatPanel(shape = RoundedCornerShape(28.dp), padding = 0.dp) {
                Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    GlassCircleButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClose, size = 40.dp)
                    TextField(
                        q, { q = it }, Modifier.weight(1f).focusRequester(focus),
                        placeholder = { Text("Search places, roads, mosques…") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { results.firstOrNull()?.let(onPick) }),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent
                        )
                    )
                    if (q.isNotEmpty()) GlassCircleButton(Icons.Rounded.Close, "Clear", { q = "" }, size = 36.dp)
                }
            }
            Spacer(Modifier.height(12.dp))
            if (q.isBlank()) {
                SectionLabel("Your places")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (k in listOf(Kind.HOME, Kind.INLAWS, Kind.MADRASA)) {
                        val s = Store.quick(k)
                        GlassCard(Modifier.weight(1f), padding = 12.dp, onClick = s?.let { { onPick(Place(it.name, "", k.label, it.lat, it.lon, saved = it)) } }) {
                            Box(Modifier.size(34.dp).background(Color(kindColors.getValue(k)), CircleShape), contentAlignment = Alignment.Center) {
                                Icon(kindIcon(k), null, tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(k.label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(s?.name ?: "Not set", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                val others = Store.saved.filter { it.kind !in listOf(Kind.HOME, Kind.INLAWS, Kind.MADRASA) }
                if (others.isNotEmpty()) {
                    LazyColumn {
                        items(others, key = { it.id }) { s ->
                            ResultRow(Place(s.name, "", s.kind.label, s.lat, s.lon, saved = s)) { onPick(it) }
                        }
                    }
                } else if (Packs.installed.isEmpty()) {
                    Text("Search works offline once a map pack is downloaded (Maps tab).", fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(6.dp))
                }
            } else {
                if (results.isEmpty() && !busy) {
                    Text(if (Packs.installed.isEmpty()) "No map packs yet. Download one in the Maps tab to search places offline."
                        else "Nothing found for “$q”. Try another spelling.",
                        fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(6.dp))
                }
                LazyColumn {
                    items(results) { p -> ResultRow(p) { onPick(it) } }
                    item { Spacer(Modifier.height(80.dp)) }
                }
            }
        }
    }
}

@Composable
private fun ResultRow(p: Place, onClick: (Place) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onClick(p) }.padding(vertical = 10.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        val c = p.saved?.let { Color(kindColors.getValue(it.kind)) } ?: Lagoon
        Box(Modifier.size(38.dp).background(c.copy(alpha = 0.16f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(p.saved?.let { kindIcon(it.kind) } ?: typeIcon(p.type), null, tint = c, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(p.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val l = Locator.last
            val sub = listOf(p.subtitle, p.type, l?.let { fmtDist(haversine(it.latitude, it.longitude, p.lat, p.lon)) } ?: "")
                .filter { it.isNotEmpty() }.joinToString(" · ")
            Text(sub, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun SaveDialog(p: Place, onDone: () -> Unit) {
    val existing = p.saved
    var name by remember { mutableStateOf(existing?.name ?: if (p.title == "Dropped pin") "" else p.title) }
    var kind by remember { mutableStateOf(existing?.kind ?: Kind.OTHER) }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(if (existing != null) "Edit saved place" else "Save place") },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                Text("Save as", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("Home", kind == Kind.HOME, { kind = Kind.HOME })
                    Chip("In-laws", kind == Kind.INLAWS, { kind = Kind.INLAWS })
                    Chip("Madrasa", kind == Kind.MADRASA, { kind = Kind.MADRASA })
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("Work", kind == Kind.WORK, { kind = Kind.WORK })
                    Chip("Other", kind == Kind.OTHER, { kind = Kind.OTHER })
                }
                if (kind in listOf(Kind.HOME, Kind.INLAWS, Kind.MADRASA) && Store.quick(kind)?.let { it.id != existing?.id } == true)
                    Text("This replaces your current ${kind.label} place.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = {
            TextButton({
                val n = name.trim().ifEmpty { kind.label }
                Store.put(SavedPlace(existing?.id ?: System.currentTimeMillis(), n, kind, p.lat, p.lon, existing?.note ?: ""))
                MapUi.selected = Store.saved.lastOrNull()?.let { Place(it.name, "", it.kind.label, it.lat, it.lon, saved = it) }
                onDone()
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (existing != null) TextButton({ Store.remove(existing.id); MapUi.selected = null; onDone() }) { Text("Remove", color = PinRed) }
                TextButton(onDone) { Text("Cancel") }
            }
        }
    )
}
