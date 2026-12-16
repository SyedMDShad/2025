package bd.shad.map

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.TurnLeft
import androidx.compose.material.icons.automirrored.rounded.TurnRight
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Straight
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material.icons.rounded.UTurnLeft
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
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

enum class Pick { NONE, START }

/** What the map screen is showing. Kept outside the screen so it survives tab changes. */
object MapUi {
    var selected by mutableStateOf<Place?>(null)
    var routeTo by mutableStateOf<Place?>(null)
    var routeFrom by mutableStateOf<Place?>(null)
    var route by mutableStateOf<Route?>(null)
    var routing by mutableStateOf(false)
    var routeMsg by mutableStateOf("")
    var mode by mutableStateOf(Store.travelMode)
    var measuring by mutableStateOf(false)
    var measure by mutableStateOf(listOf<LL>())
    var picking by mutableStateOf(Pick.NONE)
    var searchOpen by mutableStateOf(false)
    var saveFor by mutableStateOf<Place?>(null)
    var showSteps by mutableStateOf(false)

    fun clearRoute() { route = null; routeTo = null; routeFrom = null; routeMsg = ""; showSteps = false; picking = Pick.NONE }

    fun select(p: Place, zoomTo: Int? = 16) {
        measuring = false
        selected = p
        MapEngine.goTo(p.lat, p.lon, zoomTo)
    }

    fun syncOverlay(markColors: Map<Kind, Int>) {
        val o = MapEngine.overlay
        o.route = route?.points ?: emptyList()
        o.measure = if (measuring) measure else emptyList()
        o.pin = (selected?.takeIf { it.saved == null } ?: routeTo?.takeIf { it.saved == null })?.let { LL(it.lat, it.lon) }
        o.start = routeFrom?.let { LL(it.lat, it.lon) }
        o.marks = if (Store.showSaved || route != null) Store.saved.map { MapMark(it.lat, it.lon, it.kind.letter, markColors[it.kind] ?: 0, it.id) } else emptyList()
        o.routeColor = when (mode) { 1 -> 0xFF2EC4A0.toInt(); 2 -> 0xFF7C8CFF.toInt(); else -> 0xFF18C8DB.toInt() }
        MapEngine.redraw()
    }
}

val kindColors = mapOf(
    Kind.HOME to 0xFF0E8FB8.toInt(), Kind.INLAWS to 0xFFE8618C.toInt(), Kind.MADRASA to 0xFF2EA86B.toInt(),
    Kind.WORK to 0xFF7C6CF2.toInt(), Kind.OTHER to 0xFFF29A2E.toInt()
)

fun describe(lat: Double, lon: Double): Place {
    Places.nearest(lat, lon)?.let { return Place(it.name, it.nameEn, it.type, lat, lon, it.region) }
    val area = Places.nearestArea(lat, lon)
    val sub = area?.let { "Near " + it.title } ?: "%.5f, %.5f".format(lat, lon)
    return Place("Dropped pin", "", sub, lat, lon)
}

@Composable
fun MapScreen(bottomPad: Int, goMaps: () -> Unit, needLocation: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dark = isDark()

    // keep the overlay in step with the screen state
    LaunchedEffect(MapUi.route, MapUi.measure, MapUi.measuring, MapUi.selected, MapUi.routeFrom, MapUi.routeTo, Store.saved, Store.showSaved, MapUi.mode) {
        MapUi.syncOverlay(kindColors)
    }
    LaunchedEffect(Unit) {
        val o = MapEngine.overlay
        o.onTap = { lat, lon, mark ->
            when {
                MapUi.measuring -> MapUi.measure = MapUi.measure + LL(lat, lon)
                MapUi.picking == Pick.START -> {
                    MapUi.picking = Pick.NONE
                    scope.launch {
                        MapUi.routeFrom = withContext(Dispatchers.IO) { describe(lat, lon) }
                    }
                }
                mark != null -> Store.saved.firstOrNull { it.id == mark.id }?.let { s ->
                    MapUi.selected = Place(s.name, "", s.kind.label, s.lat, s.lon, saved = s)
                }
                MapUi.route != null -> Unit
                else -> scope.launch { MapUi.selected = withContext(Dispatchers.IO) { describe(lat, lon) } }
            }
        }
        o.onLong = { lat, lon ->
            if (!MapUi.measuring && MapUi.route == null) scope.launch { MapUi.selected = withContext(Dispatchers.IO) { describe(lat, lon) } }
        }
    }

    // work out the route when its ends or the travel mode change
    LaunchedEffect(MapUi.routeTo, MapUi.routeFrom, MapUi.mode, Locator.last != null) {
        val to = MapUi.routeTo ?: return@LaunchedEffect
        val from = MapUi.routeFrom ?: Locator.last?.let { Place("My location", "", "", it.latitude, it.longitude) }
        if (from == null) { MapUi.route = null; MapUi.routeMsg = ""; return@LaunchedEffect }
        MapUi.routing = true; MapUi.routeMsg = ""
        val r = withContext(Dispatchers.Default) {
            runCatching { Router.route(from.lat, from.lon, to.lat, to.lon, MapUi.mode) }
        }
        MapUi.routing = false
        r.onSuccess { rt ->
            MapUi.route = rt
            if (rt == null) {
                MapUi.routeMsg = if (Packs.installed.isEmpty()) "Download a map pack to get directions."
                else "No route found. Directions need a map pack that covers both places (All Bangladesh covers long trips)."
            } else MapEngine.fit(rt.points, with(density) { 300.dp.roundToPx() })
        }.onFailure { MapUi.route = null; MapUi.routeMsg = "Could not work out the route: ${it.message}" }
    }

    Box(Modifier.fillMaxSize()) {
        // top: search capsule or mode banners
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp)) {
            when {
                MapUi.measuring -> Banner(Icons.Rounded.Straighten, "Measuring", "Tap the map to add points")
                MapUi.picking == Pick.START -> Banner(Icons.Rounded.TouchApp, "Choose a start", "Tap the map where the trip starts")
                MapUi.route == null && MapUi.routeTo == null -> SearchCapsule { MapUi.searchOpen = true }
                else -> Unit
            }
            if (!MapEngine.hasDetail && Packs.installed.isEmpty() && !MapUi.measuring) {
                Spacer(Modifier.height(10.dp))
                FloatPanel(padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Rounded.Map, size = 38.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Get offline maps", fontWeight = FontWeight.SemiBold)
                            Text("Download Dhaka, Barishal or the north to see every street without internet.",
                                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    PrimaryButton("Choose maps", goMaps, height = 44.dp)
                }
            }
            if (MapEngine.error.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                FloatPanel(padding = 12.dp) { Text(MapEngine.error, fontSize = 13.sp, color = PinRed) }
            }
        }

        // right side buttons
        Column(
            Modifier.align(Alignment.CenterEnd).padding(end = 12.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GlassCircleButton(Icons.Rounded.Add, "Zoom in", { MapEngine.zoomBy(1) })
            GlassCircleButton(Icons.Rounded.Remove, "Zoom out", { MapEngine.zoomBy(-1) })
            Spacer(Modifier.height(6.dp))
            GlassCircleButton(Icons.Rounded.Straighten, "Measure distance", {
                MapUi.measuring = !MapUi.measuring
                if (MapUi.measuring) { MapUi.selected = null; MapUi.measure = emptyList() }
            }, active = MapUi.measuring)
            GlassCircleButton(Icons.Rounded.MyLocation, "My location", {
                val l = Locator.last
                if (l != null) MapEngine.goTo(l.latitude, l.longitude, 16) else needLocation()
            }, active = Locator.last != null)
        }

        // bottom panels
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = with(density) { bottomPad.toDp() } + 8.dp)
        ) {
            Text(
                "© OpenStreetMap contributors",
                fontSize = 10.sp, color = if (dark) Color.White.copy(alpha = 0.55f) else Color(0xFF34474D).copy(alpha = 0.7f),
                modifier = Modifier.align(Alignment.Start).padding(start = 6.dp, bottom = 4.dp)
            )
            val shown = when {
                MapUi.measuring -> "measure"
                MapUi.routeTo != null -> "route"
                MapUi.selected != null -> "place"
                else -> ""
            }
            AnimatedVisibility(shown.isNotEmpty(), enter = slideInVertically { it / 2 } + fadeIn(), exit = slideOutVertically { it / 2 } + fadeOut()) {
                when (shown) {
                    "measure" -> MeasurePanel()
                    "route" -> RoutePanel(needLocation)
                    "place" -> MapUi.selected?.let { PlacePanel(it, needLocation) }
                    else -> Unit
                }
            }
        }

        if (MapUi.searchOpen) SearchOverlay(onClose = { MapUi.searchOpen = false }) { p ->
            MapUi.searchOpen = false
            MapUi.clearRoute()
            MapUi.select(p)
        }
        MapUi.saveFor?.let { p -> SaveDialog(p) { MapUi.saveFor = null } }
    }
}

@Composable
private fun Banner(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String) {
    FloatPanel(shape = RoundedCornerShape(22.dp), padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(icon, size = 34.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(sub, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SearchCapsule(onClick: () -> Unit) {
    FloatPanel(shape = RoundedCornerShape(28.dp), padding = 0.dp, modifier = Modifier.clickable(onClick = onClick).semantics { contentDescription = "Search places" }) {
        Row(Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Search, null, tint = Lagoon)
            Spacer(Modifier.width(12.dp))
            Text("Search places", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Box(Modifier.size(32.dp).background(AccentBrush, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Place, null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
    }
}

private fun placeDistance(p: Place): String {
    val l = Locator.last ?: return ""
    return fmtDist(haversine(l.latitude, l.longitude, p.lat, p.lon)) + " away"
}

@Composable
private fun PlacePanel(p: Place, needLocation: () -> Unit) {
    val ctx = LocalContext.current
    FloatPanel {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(p.title, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val sub = listOf(p.subtitle, p.type, placeDistance(p)).filter { it.isNotEmpty() }.joinToString(" · ")
                if (sub.isNotEmpty()) Text(sub, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            GlassCircleButton(Icons.Rounded.Close, "Close", { MapUi.selected = null }, size = 36.dp)
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton("Directions", {
                MapUi.routeFrom = null
                MapUi.routeTo = p
                MapUi.selected = null
                if (Locator.last == null) needLocation()
            }, Modifier.weight(1.3f), icon = Icons.Rounded.Directions, height = 48.dp)
            GhostButton(if (p.saved != null) "Saved" else "Save", { MapUi.saveFor = p }, Modifier.weight(1f),
                icon = if (p.saved != null) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, height = 48.dp)
            GhostButton("Share", {
                val text = "${p.title}\nhttps://www.openstreetmap.org/?mlat=%.6f&mlon=%.6f#map=17/%.6f/%.6f".format(p.lat, p.lon, p.lat, p.lon)
                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Share place"))
            }, Modifier.weight(1f), icon = Icons.Rounded.Share, height = 48.dp)
        }
    }
}

@Composable
private fun RoutePanel(needLocation: () -> Unit) {
    val to = MapUi.routeTo ?: return
    val r = MapUi.route
    FloatPanel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("To ${to.title}", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val fromName = MapUi.routeFrom?.title ?: if (Locator.last != null) "My location" else "No start yet"
                Text("From $fromName", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                    modifier = Modifier.clickable { MapUi.picking = Pick.START })
            }
            GlassCircleButton(Icons.Rounded.Close, "Close directions", { MapUi.clearRoute(); MapEngine.redraw() }, size = 36.dp)
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Car", MapUi.mode == 0, { MapUi.mode = 0 }, icon = Icons.Rounded.DirectionsCar)
            Chip("Bike", MapUi.mode == 1, { MapUi.mode = 1 }, icon = Icons.Rounded.TwoWheeler)
            Chip("Walk", MapUi.mode == 2, { MapUi.mode = 2 }, icon = Icons.AutoMirrored.Rounded.DirectionsWalk)
        }
        Spacer(Modifier.height(14.dp))
        when {
            MapUi.routing -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp, color = Lagoon)
                Spacer(Modifier.width(12.dp)); Text("Finding the best way…")
            }
            r != null -> {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(fmtTime(r.seconds), fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Lagoon)
                    Spacer(Modifier.width(10.dp))
                    Text(fmtDist(r.meters), fontSize = 17.sp, modifier = Modifier.padding(bottom = 4.dp))
                }
                Text(if (MapUi.showSteps) "Hide steps" else "Show ${r.steps.size} steps", color = DeepTeal, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 6.dp).clickable { MapUi.showSteps = !MapUi.showSteps })
                if (MapUi.showSteps) {
                    LazyColumn(Modifier.heightIn(max = 260.dp).padding(top = 8.dp)) {
                        items(r.steps) { s -> StepRow(s) }
                    }
                }
            }
            MapUi.routeFrom == null && Locator.last == null -> {
                Text("Where does the trip start?", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton("My location", needLocation, Modifier.weight(1f), icon = Icons.Rounded.MyLocation, height = 46.dp)
                    GhostButton("Tap the map", { MapUi.picking = Pick.START }, Modifier.weight(1f), icon = Icons.Rounded.TouchApp, height = 46.dp)
                }
            }
            else -> Text(MapUi.routeMsg, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StepRow(s: Step) {
    val icon = when (s.turn) {
        2, 1 -> Icons.AutoMirrored.Rounded.TurnRight
        -2, -1 -> Icons.AutoMirrored.Rounded.TurnLeft
        5 -> Icons.Rounded.UTurnLeft
        9 -> Icons.Rounded.Flag
        else -> Icons.Rounded.Straight
    }
    Row(Modifier.fillMaxWidth().clickable { MapEngine.goTo(s.lat, s.lon, 17) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Lagoon, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(s.text, Modifier.weight(1f), fontSize = 14.sp)
        if (s.meters > 0) Text(fmtDist(s.meters), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MeasurePanel() {
    val pts = MapUi.measure
    var total = 0.0
    for (i in 1 until pts.size) total += haversine(pts[i - 1].lat, pts[i - 1].lon, pts[i].lat, pts[i].lon)
    FloatPanel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (pts.size < 2) "Tap two or more points" else fmtDist(total), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Sun.copy(red = 0.95f))
                Text("${pts.size} points" + if (pts.size > 1) " · straight line" else "", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            GlassCircleButton(Icons.AutoMirrored.Rounded.Undo, "Undo point", { if (pts.isNotEmpty()) MapUi.measure = pts.dropLast(1) }, size = 42.dp)
            Spacer(Modifier.width(8.dp))
            GlassCircleButton(Icons.Rounded.Close, "Stop measuring", { MapUi.measuring = false; MapUi.measure = emptyList() }, size = 42.dp)
        }
    }
}
