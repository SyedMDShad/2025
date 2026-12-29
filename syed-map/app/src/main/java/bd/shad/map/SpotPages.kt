package bd.shad.map

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import bd.shad.map.find.Kinds
import bd.shad.map.route.LL
import bd.shad.map.route.Travel
import bd.shad.map.route.distance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The five colours of his own pins. */
val PINS = listOf(Color(0xFFD6303C), Color(0xFFD67814), Color(0xFF008C60), Color(0xFF2F62C4), Color(0xFF8F5ADC))
private val PIN_NAMES = listOf("Red", "Orange", "Green", "Blue", "Purple")

@Composable
fun PinColors(at: Int, pick: (Int) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
    PINS.forEachIndexed { i, c -> Box(Modifier.size(38.dp).let { if (i == at) it.border(2.dp, C.text, CircleShape) else it }.clip(CircleShape).semantics { contentDescription = PIN_NAMES[i] + if (i == at) ", chosen" else "" }.clickable { pick(i) }, contentAlignment = Alignment.Center) { Box(Modifier.size(26.dp).clip(CircleShape).background(c)) } }
}

// ---------------------------------------------------------------- the exact spot
/** The exact place, to send, to go to, or to keep as a pin. */
@Composable
fun BoxScope.SpotPanel(p: Spotted) {
    val ctx = LocalContext.current
    val near = Locator.last?.takeIf { p.mine || distance(LL(it.latitude, it.longitude), p.at) < 5 }
    val at = if (p.mine && near != null) LL(near.latitude, near.longitude) else p.at
    var by by remember(p) { mutableStateOf("") }
    var note by remember(p) { mutableStateOf("") }
    var col by remember(p) { mutableIntStateOf(0) }
    var kept by remember(p) { mutableStateOf(false) }
    LaunchedEffect(p, "%.4f %.4f".format(at.lat, at.lon)) { by = withContext(Dispatchers.IO) { Describe.where(at) } }
    Low(if (p.mine) "This exact spot" else p.name, { near?.takeIf { it.hasAccuracy() }?.let { Dim("within ${kotlin.math.ceil(it.accuracy).toInt()} m", 13, modifier = Modifier.padding(end = 6.dp)) } }, { Ui.sheet = "" }) {
        Card {
            Text("%.5f, %.5f".format(java.util.Locale.US, at.lat, at.lon), fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            if (by.isNotEmpty()) Dim(by, 13, modifier = Modifier.padding(top = 5.dp))
            Dim("Sent as a link that opens any map app", 12, modifier = Modifier.padding(top = 5.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PlainButton("Send", "share", Modifier.weight(1f), true) { sendSpot(ctx, at, by) }
            PlainButton("Go there", "go", Modifier.weight(1f)) { Ui.sheet = ""; Ui.go(Spotted(p.name.takeIf { !p.mine } ?: "Exact spot", "", 199, at, p.area)) }
        }
        Card {
            Text("Keep it as a pin", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Box(Modifier.padding(top = 10.dp).fillMaxWidth().heightIn(min = 46.dp).hollow(15.dp).padding(horizontal = 15.dp, vertical = 12.dp), contentAlignment = Alignment.CenterStart) {
                if (note.isEmpty()) Text("Name or note", color = C.dim, fontSize = 15.sp)
                BasicTextField(note, { note = it.take(80); kept = false }, Modifier.fillMaxWidth(), singleLine = true, textStyle = TextStyle(color = C.text, fontSize = 15.sp), cursorBrush = SolidColor(C.main))
            }
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { PinColors(col) { col = it; kept = false } }
                PlainButton(if (kept) "Saved" else "Save", if (kept) "check" else null, primary = !kept) {
                    if (!kept) { Store.put(SavedPlace(System.currentTimeMillis(), note.trim().ifEmpty { p.name.takeIf { !p.mine } ?: "Pin of ${java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("d MMM", java.util.Locale.ENGLISH))}" }, Kind.OTHER, at.lat, at.lon, color = col)); kept = true; Ui.marks() }
                }
            }
        }
    }
}

/** A button with one of the drawn icons. */
@Composable
fun PlainButton(text: String, icon: String?, modifier: Modifier = Modifier, primary: Boolean = false, color: Color = C.fillMain, onClick: () -> Unit) = Row(
    modifier.height(50.dp).glassy().raised(25.dp, 4.dp, if (primary) color else null).tap(onClick = onClick).padding(horizontal = 18.dp),
    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
) {
    if (icon != null) { Icn(icon, if (primary) C.onMain else C.main, 8.dp, lw = 2.dp); Spacer(Modifier.width(8.dp)) }
    Text(text, color = if (primary) C.onMain else C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
}

private fun sendSpot(ctx: Context, at: LL, by: String) {
    val text = listOf("I am sending an exact place:", by, "https://www.google.com/maps/search/?api=1&query=%.6f,%.6f".format(java.util.Locale.US, at.lat, at.lon)).filter { it.isNotEmpty() }.joinToString("\n")
    runCatching { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Send the exact spot")) }
}

/** A place in words: the road it is at, and how far it is from something with a name. */
object Describe {
    fun where(p: LL): String {
        val road = Atlas.road(p)
        val near = runCatching { Atlas.places()?.nearby(listOf(100, 101, 102, 103, 20, 40, 71, 72, 30, 31, 32, 104, 90, 134), p, 600.0, 1)?.firstOrNull() }.getOrNull()
        val a = near?.let { "${distanceText(distance(p, it.at))} from ${if (Store.labels == 0) it.en.ifEmpty { it.name } else it.name}" }
        return when { road.isNotEmpty() && a != null -> "By $road, $a"; road.isNotEmpty() -> "By $road"; a != null -> a.replaceFirstChar { it.uppercase() }; else -> Atlas.area(p) }
    }
}

// ---------------------------------------------------------------- help
/** Hospital, police and fire service near him, the closest first. */
object Help {
    class At(val spot: Spotted, val kind: Int, val meters: Double, val minutes: Int)
    val NAMES = listOf("All", "Hospital", "Police", "Fire")
    val KINDS = listOf(listOf(40, 41), listOf(120), listOf(121))
    fun icon(k: Int) = when (k) { 1 -> "cross"; 2 -> "shield"; else -> "flame" }
    @Composable fun color(k: Int) = when (k) { 1 -> C.red; 2 -> C.blue; else -> C.gold }
}

@Composable
fun HelpPanel() {
    val ctx = LocalContext.current
    Sheet {
        Row(Modifier.padding(start = 20.dp, end = 14.dp, top = 14.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Nearest help", Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Row(Modifier.height(42.dp).glassy().raised(21.dp, 3.5.dp, C.stop).tap("Call 999") { runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:999"))) } }.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icn("tel", Color.White, 7.dp, lw = 1.9.dp); Spacer(Modifier.width(7.dp)); Text("Call 999", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp)
            }
        }
        Segments(Help.NAMES, Ui.helpKind, Modifier.padding(horizontal = 14.dp)) { Ui.helpOnly(it) }
        val l = Ui.help.filter { Ui.helpKind == 0 || it.kind == Ui.helpKind }
        if (l.isEmpty()) Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            if (Ui.helpBusy) { CircularProgressIndicator(Modifier.size(20.dp), color = C.main, strokeWidth = 2.5.dp); Spacer(Modifier.width(14.dp)); Dim("Looking around you") } else Dim("The free map has none within 50 km. Call 999.")
        } else LazyColumn(Modifier.heightIn(max = 290.dp), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            itemsIndexed(l) { _, s ->
                Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).raised(20.dp, 3.dp).tap { Ui.open(s.spot) }.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icn(Help.icon(s.kind), Help.color(s.kind), 9.5.dp, lw = 2.dp, box = 32.dp); Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.spot.name, fontSize = 14.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Dim(if (s.minutes > 0) "${s.minutes} min by car" else Kinds.label(s.spot.kind), 12, 1)
                    }
                    Text(distanceText(s.meters), Modifier.padding(horizontal = 8.dp), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Box(Modifier.size(44.dp).clip(CircleShape).tap("Directions to ${s.spot.name}") { Ui.go(s.spot) }, contentAlignment = Alignment.Center) { Icn("go", C.main, 7.5.dp, lw = 2.dp) }
                }
            }
        }
        Foot("Works without internet. Calls only when you touch.", Modifier.padding(bottom = 12.dp, top = 2.dp))
    }
}

// ---------------------------------------------------------------- several stops in one trip
@Composable
fun StopsPanel(askPosition: () -> Unit) {
    val r = Ui.routes.getOrNull(Ui.chosen)
    val all = listOf(Ui.from) + Ui.stops + Ui.to
    val legs = remember(r, Ui.stops) { r?.let { StopMath.legs(it.points, Ui.stops.map { s -> s.at }) } ?: emptyList() }
    val tolls = remember(r) { r?.let { Bridges.tolls(it.points, it.travel) } ?: emptyList() }
    var held by remember { mutableIntStateOf(-1) }
    var pull by remember { mutableFloatStateOf(0f) }
    Sheet {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.Bottom) {
                Text(if (r != null) timeText(r.seconds) else if (Ui.looking) "Finding the best way" else "No way found", Modifier.weight(1f), fontSize = if (r != null) 24.sp else 18.sp, fontWeight = FontWeight.SemiBold)
                if (r != null) Text(distanceText(r.meters), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = C.dim)
            }
            if (Ui.trouble.isNotEmpty()) Dim(Ui.trouble, 13)
            Column(Modifier.fillMaxWidth().raised(22.dp, 3.5.dp).padding(horizontal = 14.dp, vertical = 8.dp)) {
                all.forEachIndexed { i, s ->
                    val stop = i in 1..Ui.stops.size
                    Row(Modifier.fillMaxWidth().height(40.dp).zIndex(if (held == i) 1f else 0f).graphicsLayer { if (held == i) { translationY = pull; scaleX = 1.02f; scaleY = 1.02f } }, verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(12.dp).clip(CircleShape).background(if (i == 0) C.ok else if (stop) C.dim else C.red)); Spacer(Modifier.width(13.dp))
                        Text(s?.name ?: "", Modifier.weight(1f).let { m -> if (!stop) m.tap { Ui.openSearch(if (i == 0) "from" else "to") } else m }, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        legs.getOrNull(i - 1)?.let { Dim(distanceText(it), 13, 1) }
                        if (stop) {
                            Box(Modifier.size(32.dp).clip(CircleShape).tap("Remove ${s?.name}") { Ui.dropStop(i - 1) }, contentAlignment = Alignment.Center) { Icn("close", C.dim, 4.5.dp, lw = 1.7.dp) }
                            Box(Modifier.size(34.dp, 40.dp).semantics { contentDescription = "Drag to another place in the order" }.pointerInput(i, Ui.stops.size) {
                                detectDragGestures({ held = i; pull = 0f }, { val to = (i + Math.round(pull / 40.dp.toPx())).coerceIn(1, Ui.stops.size); held = -1; pull = 0f; if (to != i) Ui.moveStop(i - 1, to - 1) }, { held = -1; pull = 0f }) { c, d -> c.consume(); pull += d.y }
                            }, contentAlignment = Alignment.Center) { Icn("grip", C.dim, 7.dp) }
                        } else Spacer(Modifier.width(66.dp))
                    }
                }
                Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (Ui.stops.size < 5) Row(Modifier.clip(CircleShape).tap { Ui.openSearch("stop") }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Icn("plus", C.main, 6.dp, lw = 2.2.dp, box = 13.dp); Spacer(Modifier.width(12.dp)); Text("Add a stop", color = C.main, fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
                    Spacer(Modifier.weight(1f))
                    if (Ui.stops.size > 1) Text("Best order", Modifier.clip(CircleShape).tap { Ui.bestOrder() }.padding(8.dp), color = C.main, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (tolls.isNotEmpty()) TripCard("taka", C.gold, if (tolls.size == 1) tolls[0].en.substringBefore(" (") + if (r!!.travel == Travel.CAR) ", by car" else ", by motorbike" else "${tolls.size} toll bridges", "Toll Tk ${tolls.sumOf { it.toll(r!!.travel) }}", false, Modifier.weight(1f)) { Ui.open(Spotted.of(tolls[0])) }
                TripCard("share", C.blue, "My exact spot", "Send it to someone", true, Modifier.weight(1f)) { Ui.mySpot(askPosition) }
            }
            if (r != null) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { PlainButton("Steps", null, Modifier.weight(1f)) { Ui.steps = true }; PlainButton("Start", "go", Modifier.weight(1.8f), true) { Ui.begin(); if (Ui.waiting != null) askPosition() } }
        }
    }
}

@Composable
private fun TripCard(icon: String, col: Color, a: String, b: String, first: Boolean, modifier: Modifier, onClick: () -> Unit) = Row(modifier.heightIn(min = 52.dp).raised(20.dp, 3.5.dp).tap(onClick = onClick).padding(horizontal = 13.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    Icn(icon, col, 8.5.dp, lw = 1.8.dp); Spacer(Modifier.width(8.dp))
    Column { Text(a, fontSize = 12.5.sp, lineHeight = 16.sp, fontWeight = if (first) FontWeight.SemiBold else FontWeight.Normal, color = if (first) C.text else C.dim, maxLines = 2); Text(b, fontSize = 12.5.sp, lineHeight = 16.sp, fontWeight = if (first) FontWeight.Normal else FontWeight.SemiBold, color = if (first) C.dim else C.text) }
}
