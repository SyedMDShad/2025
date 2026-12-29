package bd.shad.map

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bd.shad.map.tools.Distances
import bd.shad.map.transit.Ride
import bd.shad.map.transit.Transit
import kotlin.math.roundToInt

/** The rates of BRTA since 22 September 2026: city buses Tk 2.70 a km (never less than Tk 10), long distance Tk 2.40 a km. */
object Fares {
    const val LONG = 2.40
    fun long(km: Double) = (km * LONG).roundToInt()
    /** what they ask for against the right fare; an estimate of a long way gets a tenth of room */
    fun word(asked: Int, right: Int, exact: Boolean): Pair<String, Int> { val room = if (exact) 0 else maxOf(2, right / 10); return if (asked > right + room) "Tk ${asked - right} too much" to 1 else if (asked < right - room) "Tk ${right - asked} less than the fare" to 0 else "That is right" to 0 }
}

/** What the fare check keeps while other pages are looked at. */
object FareState {
    var long by mutableStateOf(false)
    var asked by mutableIntStateOf(0)
    var from by mutableIntStateOf(-1)
    var to by mutableIntStateOf(-1)
}

@Composable
fun FarePage(t: Transit) {
    val ctx = LocalContext.current
    val en = Store.labels == 0
    val towns = remember { Distances.get(ctx) }
    var pick by remember { mutableIntStateOf(0) }
    Paper("Fare check") {
        item { Segments(listOf("In Dhaka", "Long way"), if (FareState.long) 1 else 0) { FareState.long = it == 1; FareState.asked = 0 } }
        if (!FareState.long) {
            val a = Rides.from[0]
            val b = Rides.to[0]
            item { Two(if (a >= 0) t.stops[a].name(en) else null, if (b >= 0) t.stops[b].name(en) else null, "From which stop?", "To which stop?", { Rides.open(RidePage.Pick(Ride.BUS, true)) }, { Rides.open(RidePage.Pick(Ride.BUS, false)) }) { Rides.swap(Ride.BUS) } }
            if (a >= 0 && b >= 0 && a != b) {
                val f = t.busFare(a, b)
                // not on the chart: the way by road on the map of the phone, times the rate
                item {
                    val km by produceState<Double?>(null, a, b) { if (f == null) value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { Atlas.router()?.routes(listOf(t.stops[a].at!!, t.stops[b].at!!), bd.shad.map.route.Travel.CAR, null, 0)?.firstOrNull()?.let { it.meters / 1000 } }.getOrNull() } }
                    val k = km
                    if (f != null) Asked(f.tk, f.exact, "City bus: Tk 2.70 a km, never less than Tk 10")
                    else if (k != null) Asked(maxOf(10, (k * 2.7).roundToInt()), false, "Not on the BRTA chart. %.1f km by road, Tk 2.70 a km".format(java.util.Locale.US, k))
                    else Card { Text("Not on the BRTA chart", fontWeight = FontWeight.SemiBold); Dim(t.busText["fareRule"] ?: "", 13) }
                }
                val m = metro(t, a, b)
                if (m != null) { item { Head("Other ways") }; item { Card { Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(38.dp).hollow(19.dp), contentAlignment = Alignment.Center) { Icn("train", C.ok, 8.5.dp) }; Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) { Text("Metro", fontSize = 15.sp, fontWeight = FontWeight.SemiBold); Dim("${t.stops[m.a].name(en)} to ${t.stops[m.b].name(en)}, ${if (m.n == 1) "1 station" else "${m.n} stations"}, Tk ${"%.1f".format(java.util.Locale.US, m.tk * 0.9).removeSuffix(".0")} with a pass", 12) }
                    Text("Tk ${m.tk}", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) } } } }
            } else item { Foot("Choose two stops, and the right fare shows.") }
        } else {
            val a = FareState.from
            val b = FareState.to
            item { Two(if (a >= 0) towns.towns[a].first else null, if (b >= 0) towns.towns[b].first else null, "From which town?", "To which town?", { pick = 1 }, { pick = 2 }) { FareState.from = b; FareState.to = a } }
            if (a >= 0 && b >= 0 && a != b) {
                val km = towns.km(a, b)
                item { Asked(Fares.long(km), false, "%.0f km by road, Tk 2.40 a km".format(km) + if (towns.ferry(a, b)) ", without the ferry" else "") }
                item { Card { Row(verticalAlignment = Alignment.CenterVertically) { Icn("route", C.gold, 9.dp); Spacer(Modifier.width(12.dp)); Column { Text("Bridge tolls come on top", fontSize = 14.sp, fontWeight = FontWeight.SemiBold); Dim("An estimate for an ordinary bus. AC buses set their own fare.", 12) } } } }
            } else item { Foot("Choose two towns, and the right fare for an ordinary bus shows.") }
        }
        item { Foot("BRTA rates since 22 Sep 2026, on the phone") }
    }
    if (pick > 0) androidx.compose.material3.AlertDialog(onDismissRequest = { pick = 0 }, containerColor = C.card, title = { Text(if (pick == 1) "From which town?" else "To which town?") }, confirmButton = {},
        dismissButton = { androidx.compose.material3.TextButton({ pick = 0 }) { Text("Cancel", color = C.dim) } },
        text = { androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 420.dp)) { items(towns.towns.size) { i -> Text(towns.towns[i].first, Modifier.fillMaxWidth().clickable { if (pick == 1) FareState.from = i else FareState.to = i; pick = 0 }.padding(vertical = 12.dp), fontSize = 16.sp) } } })
}

private class MetroWay(val a: Int, val b: Int, val n: Int, val tk: Int)
/** the metro between two bus stops, when both have a station within a walk */
private fun metro(t: Transit, a: Int, b: Int): MetroWay? {
    val p = t.stops[a].at ?: return null
    val q = t.stops[b].at ?: return null
    val x = t.nearest(p, Ride.METRO) ?: return null
    val y = t.nearest(q, Ride.METRO) ?: return null
    if (x.id == y.id || bd.shad.map.route.distance(p, x.at!!) > 1200 || bd.shad.map.route.distance(q, y.at!!) > 1200) return null
    val tk = t.metroFare(x.id, y.id) ?: return null
    return MetroWay(x.id, y.id, kotlin.math.abs(t.metro.stops.indexOf(x.id) - t.metro.stops.indexOf(y.id)), tk)
}

@Composable
private fun Asked(right: Int, exact: Boolean, rule: String) = Card {
    val asked = if (FareState.asked > 0) FareState.asked else right
    val (word, bad) = Fares.word(asked, right, exact)
    val step = if (right >= 300) 10 else if (right >= 100) 5 else 1
    Text("They ask for", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = C.dim)
    Row(Modifier.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Knob("minus", "Less") { FareState.asked = maxOf(1, asked - step) }
        Row(Modifier.width(112.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Text("Tk ", fontSize = 25.sp, fontWeight = FontWeight.SemiBold)
            BasicTextField("$asked", { s -> FareState.asked = s.filter { it.isDigit() }.take(5).toIntOrNull() ?: 0 }, Modifier.width(IntrinsicSize.Min).widthIn(min = 20.dp), singleLine = true, textStyle = TextStyle(color = C.text, fontSize = 27.sp, fontWeight = FontWeight.SemiBold), cursorBrush = SolidColor(C.main), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        }
        Knob("plus", "More") { FareState.asked = asked + step }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) { Dim(if (exact) "Right fare" else "About right", 12); Text("Tk $right", color = C.ok, fontSize = 18.sp, fontWeight = FontWeight.SemiBold) }
    }
    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).let { if (FareState.asked <= 0) it.hollow(18.dp) else it.raised(18.dp, 3.5.dp, if (bad == 1) C.stop else null) }, contentAlignment = Alignment.Center) {
        Text(if (FareState.asked <= 0) "Write what they ask for" else word, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = if (FareState.asked <= 0) C.dim else if (bad == 1) Color.White else C.ok)
    }
    Text(rule, Modifier.fillMaxWidth().padding(top = 13.dp), fontSize = 12.sp, lineHeight = 17.sp, color = C.dim, textAlign = TextAlign.Center)
}

@Composable
private fun Knob(icon: String, what: String, onClick: () -> Unit) = Box(Modifier.size(42.dp).glassy().raised(21.dp, 3.dp).tap(what, onClick), contentAlignment = Alignment.Center) { Icn(icon, C.text, 7.dp, lw = 2.dp) }

/** from and to, with the button that swaps them */
@Composable
private fun Two(a: String?, b: String?, ea: String, eb: String, pa: () -> Unit, pb: () -> Unit, swap: () -> Unit) = Card(pad = 13.dp) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((n, e, x) in listOf(Triple(a, ea, 0), Triple(b, eb, 1))) Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).hollow(15.dp).tap { if (x == 0) pa() else pb() }.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(if (x == 0) C.ok else C.red)); Spacer(Modifier.width(13.dp)); Text(n ?: e, fontSize = 15.sp, color = if (n == null) C.dim else C.text)
            }
        }
        Spacer(Modifier.width(10.dp))
        Box(Modifier.size(42.dp).glassy().raised(21.dp, 3.dp).tap("Swap", swap), contentAlignment = Alignment.Center) { Icn("swap", C.main, 8.dp, lw = 2.dp) }
    }
}
