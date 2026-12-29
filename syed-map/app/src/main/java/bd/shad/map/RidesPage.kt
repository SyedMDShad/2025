package bd.shad.map

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bd.shad.map.route.distance
import bd.shad.map.transit.*

private val english get() = Store.labels == 0
private fun Stop.show() = name(english)
private fun Stop.second() = if (english) bn else en
private fun BusLine.show() = if (english || bn.isEmpty()) en else bn

fun rideIcon(r: Ride): ImageVector = when (r) {
    Ride.BUS -> Icons.Rounded.DirectionsBus
    Ride.METRO -> Icons.Rounded.Subway
    Ride.TRAIN -> Icons.Rounded.Train
}

@Composable
private fun Badge(icon: ImageVector, color: Color) = Box(Modifier.size(42.dp).clip(CircleShape).background(color.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
    Icon(icon, null, tint = color, modifier = Modifier.size(22.dp))
}

/** A line with a badge, a name, a few words below it and something at the end. */
@Composable
private fun Entry(icon: ImageVector, color: Color, title: String, below: String, end: String = "", faded: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().tap(onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Badge(icon, if (faded) C.dim else color)
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium, color = if (faded) C.dim else C.text)
            if (below.isNotEmpty()) Dim(below, 13)
        }
        if (end.isNotEmpty()) Text(end, Modifier.padding(start = 10.dp), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (faded) C.dim else C.main)
        else Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = C.dim)
    }
}

// ---------------------------------------------------------------- the tab
@Composable
fun RidesPage(bar: Int) {
    val t = remember { Atlas.transit() }
    val r = Rides.part
    val list = rememberLazyListState()
    LazyColumn(
        Modifier.fillMaxSize().background(C.page).statusBarsPadding(), list,
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = with(LocalDensity.current) { bar.toDp() } + 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { Title("Bus and train") }
        item {
            val ctx = LocalContext.current
            Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Big("taka", C.gold, "Fare check", "What is the right fare?", Modifier.weight(1f)) { Rides.open(RidePage.Fare) }
                Big("bell", C.main, "Arrival alarm", "Rings before your stop", Modifier.weight(1f)) { ctx.startActivity(bd.shad.map.tools.ToolActivity.open(ctx, "alarm")) }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (x in Ride.entries) {
                    val on = r == x
                    Row(
                        Modifier.weight(1f).height(50.dp).picked(18.dp, on).tap { Rides.part = x },
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(rideIcon(x), null, tint = if (on) C.onMain else rideColor(x), modifier = Modifier.size(21.dp))
                        Spacer(Modifier.width(7.dp))
                        Text(when (x) { Ride.BUS -> "Bus"; Ride.METRO -> "Metro"; Ride.TRAIN -> "Train" }, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = if (on) C.onMain else C.text)
                    }
                }
            }
        }
        item { Ends(t, r) }
        when (r) {
            Ride.BUS -> busPart(t)
            Ride.METRO -> metroPart(t)
            Ride.TRAIN -> trainPart(t)
        }
    }
}

@Composable
private fun Big(icon: String, col: Color, name: String, below: String, modifier: Modifier, onClick: () -> Unit) = Column(modifier.fillMaxHeight().heightIn(min = 104.dp).glassy().sheet(24.dp).tap(onClick = onClick).padding(16.dp)) {
    Icn(icon, col, 11.dp, lw = 2.dp)
    Spacer(Modifier.height(12.dp))
    Text(name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    Dim(below, 12, modifier = Modifier.padding(top = 3.dp))
}

@Composable
private fun Ends(t: Transit, r: Ride) {
    val a = Rides.from[r.ordinal]
    val b = Rides.to[r.ordinal]
    val what = if (r == Ride.BUS) "stop" else "station"
    Card(pad = 10.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                One(if (a >= 0) t.stops[a].show() else null, "From which $what?", C.main) { Rides.open(RidePage.Pick(r, true)) }
                One(if (b >= 0) t.stops[b].show() else null, "To which $what?", C.red) { Rides.open(RidePage.Pick(r, false)) }
            }
            InIcon(Icons.Rounded.SwapVert, "Swap") { Rides.swap(r) }
        }
        if (a < 0) Locator.here?.let { me ->
            val s = remember(me, r) { t.nearest(me, r) }
            if (s?.at != null) {
                val far = distance(me, s.at)
                if (far < 60_000) Row(
                    Modifier.padding(top = 8.dp).clip(RoundedCornerShape(12.dp)).tap { Rides.choose(r, true, s.id) }.padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.MyLocation, null, tint = C.main, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Nearest: ${s.show()}, ${distanceText(far)}", fontSize = 14.sp, color = C.main, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun One(name: String?, empty: String, dot: Color, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 48.dp).hollow(14.dp).tap(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
    Spacer(Modifier.width(12.dp))
    Text(name ?: empty, fontSize = 16.sp, lineHeight = 20.sp, color = if (name == null) C.dim else C.text)
}

private fun LazyListScope.note(text: String) = item { Dim(text, 13, modifier = Modifier.padding(horizontal = 6.dp)) }

// ---------------------------------------------------------------- bus
private fun LazyListScope.busPart(t: Transit) {
    val a = Rides.from[0]
    val b = Rides.to[0]
    if (a >= 0 && b >= 0 && a != b) {
        val fare = t.busFare(a, b)
        val new = t.newBusesBetween(a, b)
        val own = t.busesBetween(a, b)
        val chart = if (own.isEmpty()) t.chartBetween(a, b) else emptyList()
        item {
            Card {
                if (fare == null) {
                    Text("Fare not on the BRTA chart", fontWeight = FontWeight.SemiBold)
                    Dim(t.busText["fareRule"] ?: "", 13)
                } else Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text((if (fare.exact) "" else "About ") + "Tk ${fare.tk}", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = C.main)
                        Dim(if (fare.exact) "BRTA chart fare since 22 Sep 2026" else "Worked out from the distance at the BRTA rate", 13)
                    }
                    Text("%.1f km".format(java.util.Locale.US, fare.km), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = C.dim)
                }
            }
        }
        if (new.isEmpty() && own.isEmpty() && chart.isEmpty()) item {
            Card {
                Text("No bus goes there without a change", fontWeight = FontWeight.SemiBold)
                Dim("Directions on the map also looks for a trip with one change.", 13, modifier = Modifier.padding(top = 2.dp, bottom = 12.dp))
                val x = t.stops[a]
                val y = t.stops[b]
                if (x.at != null && y.at != null) MainButton("Look for a change", Icons.Rounded.Directions) { directions(x, y) }
            }
        }
        if (new.isNotEmpty()) {
            item { Head("New company buses") }
            item { Card(pad = 4.dp) { for (n in new) Entry(Icons.Rounded.DirectionsBus, C.main, n.company, n.name) { Rides.open(RidePage.NewBuses) } } }
        }
        if (own.isNotEmpty()) {
            item { Head("${own.size} ${if (own.size == 1) "bus" else "buses"}") }
            item {
                Card(pad = 4.dp) {
                    for ((l, n) in own) Entry(Icons.Rounded.DirectionsBus, rideColor(Ride.BUS), l.show(), ends(t, l), stopsText(n)) { Rides.open(RidePage.Bus(l.no, a, b)) }
                }
            }
        }
        if (chart.isNotEmpty()) {
            item { Head("Routes of the BRTA chart") }
            item { Card(pad = 4.dp) { for (c in chart) Entry(Icons.Rounded.Route, rideColor(Ride.BUS), c.name, "Route ${c.code}") { Rides.open(RidePage.Chart(t.chart.indexOf(c), a, b)) } } }
        }
    } else if (a >= 0) {
        val l = t.busesAt(a)
        item { Head(if (l.isEmpty()) "Only on the BRTA chart" else "${l.size} ${if (l.size == 1) "bus stops" else "buses stop"} here") }
        if (l.isNotEmpty()) item { Card(pad = 4.dp) { for (x in l) Entry(Icons.Rounded.DirectionsBus, rideColor(Ride.BUS), x.show(), ends(t, x)) { Rides.open(RidePage.Bus(x.no, a)) } } }
        else note("Choose where to go, and the fare shows.")
    } else item {
        Card(pad = 4.dp) {
            Entry(Icons.Rounded.DirectionsBus, rideColor(Ride.BUS), "All ${t.buses.size} buses", "Every company and its stops") { Rides.open(RidePage.AllBuses) }
            Entry(Icons.Rounded.NewReleases, C.main, "New company buses", "7 routes run since 1 Nov 2026") { Rides.open(RidePage.NewBuses) }
        }
    }
    if (a < 0 || b < 0) {
        item { Head("News about the buses") }
        item { NewsCard(t.busNews) }
    }
    note("Dhaka city only. ${t.busText["notice"]}")
    note("Stops: ${t.busText["routesSource"]}. Fares: ${t.busText["chartSource"]}.")
}

private fun stopsText(n: Int) = if (n == 1) "1 stop" else "$n stops"
private fun ends(t: Transit, l: BusLine) = t.stops[l.stops.first()].show() + " to " + t.stops[l.stops.last()].show()

private fun directions(a: Stop, b: Stop) {
    Rides.back()
    Ui.from = spot(a)
    Ui.go(spot(b))
    Ui.byBus()
}

private fun spot(s: Stop) = Spotted(s.show(), s.second(), when (s.ride) { Ride.BUS -> 100; Ride.METRO -> 103; Ride.TRAIN -> 102 }, s.at!!, "")

// ---------------------------------------------------------------- metro
private fun LazyListScope.metroPart(t: Transit) {
    val m = t.metro
    val a = Rides.from[1]
    val b = Rides.to[1]
    if (a >= 0 && b >= 0 && a != b) item {
        val fare = t.metroFare(a, b)
        val i = m.stops.indexOf(a)
        val j = m.stops.indexOf(b)
        Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (fare != null) "Tk $fare" else "Fare not sure", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = if (fare != null) C.main else C.text)
                    Dim(if (fare != null) "Tk ${"%.1f".format(java.util.Locale.US, fare * 0.9).removeSuffix(".0")} with MRT Pass or Rapid Pass" else m.fareMissing, 13)
                }
                Spacer(Modifier.width(12.dp))
                Text(stopsText(kotlin.math.abs(i - j)), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = C.dim)
            }
            Dim("Take the train toward ${t.stops[if (j > i) m.stops.last() else m.stops.first()].show()}.", 14, modifier = Modifier.padding(top = 8.dp))
        }
    }
    item { Head("Stations") }
    item {
        Card(pad = 8.dp) {
            m.stops.forEachIndexed { i, s ->
                val x = t.stops[s]
                val lo = minOf(m.stops.indexOf(a), m.stops.indexOf(b))
                val hi = maxOf(m.stops.indexOf(a), m.stops.indexOf(b))
                val end = if (a >= 0 && a != s) t.metroFare(a, s)?.let { "Tk $it" } ?: "not sure" else ""
                StopRow(x.show(), x.second(), i == 0, i == m.stops.size - 1, s == a || s == b, lo >= 0 && i in lo..hi, rideColor(Ride.METRO), end) {
                    when {
                        a < 0 -> Rides.choose(Ride.METRO, true, s)
                        a == s -> Rides.choose(Ride.METRO, true, -1)
                        b == s -> Rides.choose(Ride.METRO, false, -1)
                        else -> Rides.choose(Ride.METRO, false, s)
                    }
                }
            }
        }
    }
    item { Head("Times") }
    item { MetroTimes(t) }
    item { Head("Good to know") }
    item { Card { for (x in m.rules) Dim(x, 14, modifier = Modifier.padding(vertical = 4.dp)) } }
    note("Times: ${m.hoursSource}. Only the two end stations have times there, the stations between have none.")
    note(m.fareRule)
}

@Composable
private fun MetroTimes(t: Transit) {
    val m = t.metro
    val (now, today) = Rides.clock()
    var pick by remember { mutableIntStateOf(m.timetable.indexOfFirst { today in it.on }.coerceAtLeast(0)) }
    val d = m.timetable[pick]
    val isToday = today in d.on
    Card {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            m.timetable.forEachIndexed { i, x -> Choice(x.label, i == pick) { pick = i } }
        }
        for ((s, l) in listOf(m.stops.first() to d.down, m.stops.last() to d.up)) {
            Text("From ${t.stops[s].show()}", Modifier.padding(top = 16.dp), fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Dim("First ${Rides.time(l.first().from)}, last ${Rides.time(l.last().to)}", 14)
            if (isToday) {
                val e = l.firstOrNull { now in it.from..it.to }
                Text(
                    when {
                        e != null -> "Now a train about every ${e.gap} minutes"
                        now < l.first().from -> "The first train today leaves at ${Rides.time(l.first().from)}"
                        else -> "The last train of today has left"
                    }, Modifier.padding(top = 4.dp), color = if (e != null) C.main else C.red, fontWeight = FontWeight.SemiBold, fontSize = 14.sp
                )
            }
            Spacer(Modifier.height(6.dp))
            for (e in l) {
                val on = isToday && now in e.from..e.to
                Row(Modifier.fillMaxWidth().tinted(10.dp, on).padding(horizontal = 10.dp, vertical = 5.dp)) {
                    Text("${Rides.time(e.from)} to ${Rides.time(e.to)}", Modifier.weight(1f), fontSize = 14.sp, color = if (on) C.onSoft else C.text)
                    Text("every ${e.gap} min", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (on) C.onSoft else C.dim)
                }
            }
        }
        for ((k, v) in m.hours) Row(Modifier.padding(top = 12.dp)) {
            Text(k, Modifier.weight(1f), fontSize = 14.sp)
            Text(v, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** What is new, and who says it. */
@Composable
private fun NewsCard(l: List<News>) = Card {
    l.forEachIndexed { i, n ->
        if (i > 0) Spacer(Modifier.height(16.dp))
        Text(n.title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp)
        Text(n.text, Modifier.padding(top = 3.dp), fontSize = 14.sp, lineHeight = 20.sp)
        Dim(n.source, 12, modifier = Modifier.padding(top = 3.dp))
    }
}

/** One stop of a line, with the line drawn beside it. */
@Composable
private fun StopRow(name: String, second: String, first: Boolean, last: Boolean, mark: Boolean, on: Boolean, color: Color, end: String = "", onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).let { if (onClick != null) it.clip(RoundedCornerShape(12.dp)).tap(onClick = onClick) else it }.padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(22.dp).fillMaxHeight().heightIn(min = 46.dp), contentAlignment = Alignment.Center) {
            val c = if (on) color else color.copy(alpha = 0.35f)
            Column(Modifier.fillMaxHeight()) {
                Box(Modifier.width(4.dp).weight(1f).background(if (first) Color.Transparent else c))
                Box(Modifier.width(4.dp).weight(1f).background(if (last) Color.Transparent else c))
            }
            Box(Modifier.size(if (mark) 18.dp else 12.dp).clip(CircleShape).background(if (mark || on) color else C.dim), contentAlignment = Alignment.Center) {
                Box(Modifier.size(if (mark) 8.dp else 6.dp).clip(CircleShape).background(C.card))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(vertical = 7.dp)) {
            Text(name, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = if (mark) FontWeight.Bold else FontWeight.Medium, color = if (on || mark) C.text else C.dim)
            if (second.isNotEmpty() && second != name) Dim(second, 12)
        }
        if (end.isNotEmpty()) Text(end, Modifier.padding(start = 8.dp), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (on || mark) C.main else C.dim)
    }
}

// ---------------------------------------------------------------- train
private fun LazyListScope.trainPart(t: Transit) {
    val a = Rides.from[2]
    val b = Rides.to[2]
    val (now, today) = Rides.clock()
    if (a >= 0) item {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (d in 0..6) Choice(when (d) { 0 -> "Today"; 1 -> "Tomorrow"; else -> Transit.DAYS[(today + d) % 7] }, Rides.day == d) { Rides.day = d }
        }
    }
    if (a >= 0 && a != b) {
        val at = if (Rides.day == 0) now else 0
        val day = (today + Rides.day) % 7
        val l = if (b >= 0) t.trainsBetween(a, b, at, day) else t.trainsFrom(a, at, day)
        val runs = l.filter { it.runs }
        val gone = { d: Departure -> Rides.day == 0 && d.leaves % 1440 < now }
        val coming = runs.filterNot(gone)
        val rest = runs.filter(gone).sortedBy { it.leaves % 1440 }
        val off = l.filterNot { it.runs }
        if (l.isEmpty()) item {
            Card {
                Text(if (b >= 0) "No train goes there without a change" else "No train on the list leaves from here", fontWeight = FontWeight.SemiBold)
                val x = t.stops[a]
                val y = if (b >= 0) t.stops[b] else null
                if (y?.at != null && x.at != null) {
                    Spacer(Modifier.height(12.dp))
                    MainButton("Look for a change", Icons.Rounded.Directions) { directions(x, y) }
                }
            }
        }
        @Composable fun group(title: String, d: List<Departure>, faded: Boolean) {
            Column {
                Head(title)
                Spacer(Modifier.height(6.dp))
                Card(pad = 4.dp) { for (x in d) TrainRow(x, b >= 0, faded) }
            }
        }
        if (coming.isNotEmpty()) item { group(if (Rides.day == 0) "Still to come today" else "Trains of the day", coming, false) }
        if (rest.isNotEmpty()) item { group("Left earlier today", rest, true) }
        if (off.isNotEmpty()) item { group("Not on this day", off, true) }
    } else if (a < 0) item {
        Card {
            Text("${t.trains.size / 2} trains, both ways", fontWeight = FontWeight.SemiBold)
            Dim("Choose a station to see what leaves from it. Then choose where to go for the times.", 14, modifier = Modifier.padding(top = 2.dp))
        }
    }
    if (a < 0 && t.trainNews.isNotEmpty()) {
        item { Head("News about the trains") }
        item { NewsCard(t.trainNews) }
    }
    note(t.trainText)
}

@Composable
private fun TrainRow(d: Departure, both: Boolean, faded: Boolean) {
    val start = Rides.time(d.leaves)
    Entry(
        Icons.Rounded.Train, rideColor(Ride.TRAIN), "${d.train.name} ${d.train.number}",
        if (both) "$start to ${if (d.arrives >= 0) Rides.time(d.arrives) + (if (d.arrives / 1440 > d.leaves / 1440) " next day" else "") else "time not known"}" + (if (d.arrives >= 0) " · ${Rides.length(d.arrives - d.leaves)}" else "")
        else "To ${d.to.show()}" + offText(d.train),
        if (both) (if (!d.runs) "Off" else "") else start, faded
    ) { Rides.open(RidePage.Train(d.train.number, d.from.id, if (both) d.to.id else -1)) }
}

private fun offText(t: bd.shad.map.transit.Train) = if (t.off.isEmpty()) "" else " · not on ${long(t.off)}"
private fun long(d: String) = when (d) { "Sun" -> "Sunday"; "Mon" -> "Monday"; "Tue" -> "Tuesday"; "Wed" -> "Wednesday"; "Thu" -> "Thursday"; "Fri" -> "Friday"; "Sat" -> "Saturday"; else -> d }

// ---------------------------------------------------------------- pages on top
@Composable
fun RidePages() {
    val p = Rides.pages.lastOrNull() ?: return
    val t = remember { Atlas.transit() }
    BackHandler { Rides.back() }
    key(p) {
        when (p) {
            is RidePage.Pick -> PickPage(t, p)
            is RidePage.Bus -> BusPage(t, p)
            is RidePage.Chart -> ChartPage(t, p)
            is RidePage.Train -> TrainPage(t, p)
            RidePage.AllBuses -> AllBusesPage(t)
            RidePage.NewBuses -> NewBusesPage(t)
            RidePage.Services -> ServicesPage(t)
            is RidePage.Service -> ServicePage(t.services.first { it.id == p.id })
            RidePage.Helplines -> HelplinesPage(t)
            RidePage.Fare -> FarePage(t)
            RidePage.Offline -> OfflinePage()
        }
    }
}

@Composable
fun Paper(title: String, below: String = "", content: LazyListScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(C.page).pointerInput(Unit) { detectTapGestures {} }.statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 16.dp, top = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            InIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", C.text) { Rides.back() }
            Spacer(Modifier.width(4.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
                if (below.isNotEmpty()) Dim(below, 14)
            }
        }
        LazyColumn(Modifier.fillMaxSize().navigationBarsPadding().imePadding(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
private fun Field(text: String, hint: String, change: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().height(54.dp).sheet(27.dp).padding(start = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Search, null, tint = C.main)
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (text.isEmpty()) Text(hint, color = C.dim, fontSize = 16.sp, maxLines = 1)
            BasicTextField(text, change, Modifier.fillMaxWidth(), singleLine = true, textStyle = TextStyle(color = C.text, fontSize = 17.sp), cursorBrush = SolidColor(C.main))
        }
        if (text.isNotEmpty()) InIcon(Icons.Rounded.Close, "Clear", size = 52.dp) { change("") }
    }
}

@Composable
private fun PickPage(t: Transit, p: RidePage.Pick) {
    var text by remember { mutableStateOf("") }
    val me = Locator.here
    val found = remember(text) { t.find(text, p.ride) }
    val near = remember(me) {
        if (me == null) emptyList() else t.find("", p.ride).filter { it.at != null }.map { it to distance(me, it.at!!) }.sortedBy { it.second }.take(5).filter { it.second < 60_000 }
    }
    val kind = when (p.ride) { Ride.BUS -> "bus stop"; Ride.METRO -> "metro station"; Ride.TRAIN -> "railway station" }
    val take = { s: Stop -> Rides.choose(p.ride, p.start, s.id); Rides.back() }
    Paper(if (p.start) "From which $kind?" else "To which $kind?") {
        item { Field(text, "Name in English or বাংলা") { text = it } }
        if (text.isBlank() && near.isNotEmpty()) {
            item { Head("Near you") }
            item { Card(pad = 4.dp) { for ((s, d) in near) Entry(rideIcon(p.ride), rideColor(p.ride), s.show(), s.second(), distanceText(d)) { take(s) } } }
            item { Head("All") }
        }
        items(found, { it.id }) { s ->
            Row(Modifier.fillMaxWidth().sheet(16.dp).tap { take(s) }.padding(horizontal = 16.dp, vertical = 11.dp)) {
                Column { Text(s.show(), fontSize = 16.sp, fontWeight = FontWeight.Medium); if (s.second().isNotEmpty()) Dim(s.second(), 13) }
            }
        }
        if (found.isEmpty()) item {
            Card {
                Text("No $kind with this name", fontWeight = FontWeight.SemiBold)
                Dim(if (p.ride == Ride.BUS) "This list has Dhaka's city bus stops. Try a shorter word, or a big stop near it." else "Try a shorter word, or a bigger station near it.", 14, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

@Composable
private fun BusPage(t: Transit, p: RidePage.Bus) {
    val l = t.buses[p.no]
    val i = l.stops.indexOf(p.from)
    val j = l.stops.indexOf(p.to)
    val all = i < 0 || j < 0
    Paper(l.en, l.bn) {
        item {
            Card(pad = 8.dp) {
                l.stops.forEachIndexed { n, s ->
                    val x = t.stops[s]
                    StopRow(x.show(), x.second(), n == 0, n == l.stops.size - 1, n == i || n == j, all || n in minOf(i, j)..maxOf(i, j), rideColor(Ride.BUS)) { look(x) }
                }
            }
        }
        note("Touch a stop to see it on the map. The bus goes both ways. ${t.busText["notice"]}")
        note("Source: ${t.busText["routesSource"]}.")
    }
}

private fun look(s: Stop) {
    if (s.at == null) Toast.makeText(MapApp.app, "The place of this stop is not known for sure", Toast.LENGTH_SHORT).show()
    else {
        while (Rides.pages.isNotEmpty()) Rides.back()
        if (Ui.trip) Ui.endTrip()
        Ui.open(spot(s))
    }
}

@Composable
private fun ChartPage(t: Transit, p: RidePage.Chart) {
    val c = t.chart[p.no]
    val i = c.stops.indexOf(p.from)
    val j = c.stops.indexOf(p.to)
    Paper(c.name, "BRTA route ${c.code}") {
        item {
            Card(pad = 8.dp) {
                c.stops.forEachIndexed { n, s ->
                    val x = t.stops[s]
                    StopRow(x.show(), x.second(), n == 0, n == c.stops.size - 1, n == i || n == j, i < 0 || j < 0 || n in minOf(i, j)..maxOf(i, j), rideColor(Ride.BUS), if (c.fare[n] > 0) "Tk ${c.fare[n]}" else "") { look(x) }
                }
            }
        }
        note("The fares count from the first stop. ${t.busText["chartSource"]}.")
    }
}

@Composable
private fun TrainPage(t: Transit, p: RidePage.Train) {
    val x = t.trains.first { it.number == p.number }
    val i = x.stops.indexOf(p.from)
    val j = x.stops.indexOf(p.to)
    val from = maxOf(i, 0)
    val to = if (j < 0) x.stops.size - 1 else j
    Paper("${x.name} ${x.number}", if (x.off.isEmpty()) "Every day" else "Every day but ${long(x.off)}") {
        item {
            Card(pad = 8.dp) {
                x.stops.forEachIndexed { n, s ->
                    val st = t.stops[s]
                    StopRow(st.show(), st.second(), n == 0, n == x.stops.size - 1, n == i || n == j, n in from..to, rideColor(Ride.TRAIN), if (x.times[n] >= 0) Rides.time(x.times[n]) else "") { look(st) }
                }
            }
        }
        note("The time is when the train leaves the station, at the last one when it arrives. Touch a station to see it on the map.")
        note(t.trainText)
    }
}

@Composable
private fun AllBusesPage(t: Transit) {
    var text by remember { mutableStateOf("") }
    val q = text.trim().lowercase()
    val l = t.buses.filter { q.isEmpty() || it.en.lowercase().contains(q) || it.bn.contains(q) }
    Paper("All buses", "Dhaka city") {
        item { Field(text, "Name of the bus") { text = it } }
        items(l, { it.no }) { b ->
            Row(Modifier.sheet(18.dp)) {
                Entry(Icons.Rounded.DirectionsBus, rideColor(Ride.BUS), b.show(), (if (english) b.bn else b.en) + "\n" + ends(t, b)) { Rides.open(RidePage.Bus(b.no)) }
            }
        }
        if (l.isEmpty()) item { Card { Text("No bus with this name", fontWeight = FontWeight.SemiBold); Dim("The list is from Nov 2024, so a newer bus can be missing.") } }
        note("Source: ${t.busText["routesSource"]}.")
    }
}

@Composable
private fun NewBusesPage(t: Transit) = Paper("New company buses", "One route, one company") {
    item { NewsCard(t.busNews.take(2)) }
    items(t.newBuses) { n ->
        Card {
            Text(n.company, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Dim(n.name, 14)
            Text(n.stops.joinToString(" → ") { if (it.stop >= 0) t.stops[it.stop].show() else it.name }, Modifier.padding(top = 8.dp), fontSize = 14.sp, lineHeight = 21.sp)
            val x = listOfNotNull(n.type.takeIf { it.isNotEmpty() }, "%.1f km".format(java.util.Locale.US, n.km).takeIf { n.km > 0 }).joinToString(" · ")
            if (x.isNotEmpty()) Dim(x, 13, modifier = Modifier.padding(top = 6.dp))
        }
    }
    note("Main stops only, from the news of 31 Oct to 2 Nov 2026 (Jugantor, Prothom Alo, Dhaka Tribune, TBS, bdnews24). Fares follow the same BRTA chart. Checked ${t.checked}.")
}

// ---------------------------------------------------------------- services and helplines
@Composable
private fun ServicesPage(t: Transit) {
    var text by remember { mutableStateOf("") }
    val q = text.trim().lowercase()
    val l = t.services.filter { q.isEmpty() || (it.title + " " + it.about + " " + it.category).lowercase().contains(q) }
    Paper("Government services", "Steps, papers and fees") {
        item { Field(text, "NID, passport, land, tax") { text = it } }
        for ((k, s) in l.groupBy { it.category }) {
            item { Head(k) }
            item { Card(pad = 4.dp) { for (x in s) Entry(serviceIcon(k), C.main, x.title, "") { Rides.open(RidePage.Service(x.id)) } } }
        }
        if (l.isEmpty()) item { Card { Text("Nothing with this word", fontWeight = FontWeight.SemiBold); Dim("Try NID, passport, birth, land, licence or tax.") } }
        note("Checked ${t.checked}. The steps work offline, the websites need the internet.")
    }
}

private fun serviceIcon(k: String) = when (k) {
    "Identity" -> Icons.Rounded.Badge
    "Travel" -> Icons.Rounded.FlightTakeoff
    "Land" -> Icons.Rounded.Landscape
    "Vehicle" -> Icons.Rounded.DirectionsCar
    "Legal" -> Icons.Rounded.Gavel
    "Tax" -> Icons.Rounded.ReceiptLong
    else -> Icons.Rounded.AccountBalance
}

private fun start(ctx: Context, i: Intent) = runCatching { ctx.startActivity(i) }.onFailure { Toast.makeText(ctx, "No app for this on the phone", Toast.LENGTH_SHORT).show() }

@Composable
private fun ServicePage(s: Service) {
    val ctx = LocalContext.current
    Paper(s.title) {
        item { Dim(s.about, 15, modifier = Modifier.padding(horizontal = 6.dp)) }
        if (s.steps.isNotEmpty()) item {
            Head("Steps")
            Spacer(Modifier.height(6.dp))
            Card {
                s.steps.forEachIndexed { i, x ->
                    Row(Modifier.padding(vertical = 5.dp)) {
                        Text("${i + 1}", Modifier.width(26.dp), fontWeight = FontWeight.Bold, color = C.main, fontSize = 15.sp, lineHeight = 21.sp)
                        Text(x, fontSize = 15.sp, lineHeight = 21.sp)
                    }
                }
            }
        }
        if (s.papers.isNotEmpty()) item {
            Head("Papers")
            Spacer(Modifier.height(6.dp))
            Card { for (x in s.papers) Text("• $x", fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(vertical = 3.dp)) }
        }
        if (s.fees.isNotEmpty()) item {
            Head("Fees")
            Spacer(Modifier.height(6.dp))
            Card {
                for ((k, v) in s.fees) Row(Modifier.padding(vertical = 5.dp)) {
                    Text(k, Modifier.weight(1.4f), fontSize = 15.sp, lineHeight = 20.sp)
                    Spacer(Modifier.width(10.dp))
                    Text(if (v.firstOrNull()?.isDigit() == true) "Tk $v" else v, Modifier.weight(1f), fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (s.url.isNotEmpty()) MainButton("Website", Icons.Rounded.Language, Modifier.weight(1f)) { start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(s.url))) }
                val n = s.helpline.takeWhile { it.isDigit() || it == '+' }
                if (n.isNotEmpty()) SoftButton("Call $n", Icons.Rounded.Call, Modifier.weight(1f)) { start(ctx, Intent(Intent.ACTION_DIAL, Uri.parse("tel:$n"))) }
            }
        }
        if (s.source.isNotEmpty()) note("Source: ${s.source}. A fee can change, so look at the website before you pay.")
    }
}

@Composable
private fun HelplinesPage(t: Transit) {
    val ctx = LocalContext.current
    Paper("Helplines") {
        item { Card(pad = 4.dp) { for ((n, what) in t.helplines) Entry(Icons.Rounded.Call, if (n == "999") C.red else C.main, n, what, "Call") { start(ctx, Intent(Intent.ACTION_DIAL, Uri.parse("tel:$n"))) } } }
        note("The number opens in the phone app, it is not called by itself. Checked ${t.checked}.")
    }
}

// ---------------------------------------------------------------- on the map
/** What leaves from a stop or station that was touched on the map. */
@Composable
fun RidesFrom(p: Spotted) {
    val r = when (p.kind) { 100, 101 -> Ride.BUS; 102 -> Ride.TRAIN; 103 -> Ride.METRO; else -> return }
    val s = remember(p) { Atlas.transit().nearest(p.at, r)?.takeIf { distance(p.at, it.at!!) < if (r == Ride.TRAIN) 500.0 else 200.0 } } ?: return
    Fact(rideIcon(r), when (r) { Ride.BUS -> "City buses that stop at ${s.show()}"; Ride.TRAIN -> "Trains from ${s.show()}"; Ride.METRO -> "Metro from ${s.show()}" }, "See") { Rides.leaveFrom(s) }
}

/** The trips by bus, metro and train that Directions found. */
@Composable
fun RideTrips() {
    val t = remember { Atlas.transit() }
    val chosen = Ui.trips.getOrNull(Ui.chosen) ?: return
    val today = Rides.clock().second
    Sheet {
        if (Ui.steps) {
            Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Your trip", Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                InIcon(Icons.Rounded.KeyboardArrowDown, "Close the list") { Ui.steps = false }
            }
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, bottom = 16.dp)) {
                WalkRow(chosen.walkTo, chosen.legs[0].from.show())
                chosen.legs.forEachIndexed { n, l ->
                    if (n > 0) {
                        val before = chosen.legs[n - 1].to
                        if (before.id != l.from.id && before.at != null && l.from.at != null) WalkRow(distance(before.at, l.from.at), l.from.show())
                    }
                    LegBlock(t, l)
                }
                WalkRow(chosen.walkFrom, Ui.to?.name ?: "the place")
                Dim(if (chosen.legs.any { it.ride == Ride.TRAIN }) t.trainText else "The line on the map joins the stops. It is not the exact road of the bus.", 13, modifier = Modifier.padding(top = 10.dp))
            }
            return@Sheet
        }
        LazyColumn(Modifier.heightIn(max = 300.dp), contentPadding = PaddingValues(vertical = 10.dp)) {
            itemsIndexed(Ui.trips) { i, x -> TripRow(x, i == Ui.chosen, today) { if (i == Ui.chosen) Ui.steps = true else Ui.choose(i) } }
        }
        Row(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp, top = 2.dp)) {
            MainButton("Stops and details", Icons.Rounded.Route, Modifier.fillMaxWidth()) { Ui.steps = true }
        }
    }
}

@Composable
private fun TripRow(x: Trip, on: Boolean, today: Int, onClick: () -> Unit) {
    Row(
        Modifier.padding(horizontal = 10.dp).fillMaxWidth().tinted(18.dp, on).tap(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            for (l in x.legs) Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(rideIcon(l.ride), null, tint = rideColor(l.ride), modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(8.dp))
                val more = l.names.size - 1
                Text(if (l.ride == Ride.TRAIN) "${l.names[0]} ${l.train?.number}" else l.names[0] + if (more > 0) " and $more more" else "", fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = if (on) C.onSoft else C.text)
            }
            val a = x.legs.first()
            val b = x.legs.last()
            val off = x.legs.mapNotNull { it.train }.firstOrNull { it.off.isNotEmpty() }
            Dim(
                if (a.ride == Ride.TRAIN) "${a.from.show()} ${Rides.time(a.leaves)}, ${b.to.show()} ${Rides.time(b.arrives)}" + (off?.let { offText(it) } ?: "")
                else "${a.from.show()} to ${b.to.show()} · walk ${distanceText(x.walkTo + x.walkFrom)}", 13
            )
        }
        val tk = x.legs.map { it.fare }
        if (tk.none { it == null }) Text((if (tk.any { !it!!.exact }) "~" else "") + "Tk ${tk.sumOf { it!!.tk }}", Modifier.padding(start = 10.dp), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = if (on) C.onSoft else C.dim)
    }
}

@Composable
private fun WalkRow(m: Double, to: String) {
    if (m < 40) return
    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (m > 3000) Icons.Rounded.DirectionsCar else Icons.AutoMirrored.Rounded.DirectionsWalk, null, tint = C.dim, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Dim(if (m > 3000) "Go to $to, ${distanceText(m)} away" else "Walk to $to, ${distanceText(m)}", 14)
    }
}

@Composable
private fun LegBlock(t: Transit, l: Leg) {
    var open by remember(l) { mutableStateOf(false) }
    Column(Modifier.padding(vertical = 4.dp).fillMaxWidth().hollow(18.dp).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(rideIcon(l.ride), null, tint = rideColor(l.ride), modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(if (l.train != null) "${l.train.name} ${l.train.number}" else if (l.ride == Ride.METRO) "Metro" else "Any of these buses".takeIf { l.names.size > 1 } ?: l.names[0], fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                if (l.names.size > 1) Text(l.names.joinToString(", "), fontSize = 14.sp, lineHeight = 20.sp)
                if (l.train != null && l.train.off.isNotEmpty()) Dim("Not on ${long(l.train.off)}", 13)
            }
            val f = l.fare
            if (f != null) Text((if (f.exact) "" else "~") + "Tk ${f.tk}", fontWeight = FontWeight.SemiBold, color = C.main)
        }
        Spacer(Modifier.height(6.dp))
        val all = if (open) l.path else listOf(l.from, l.to)
        all.forEachIndexed { i, s ->
            val time = if (l.train == null) "" else {
                val n = l.train.stops.indexOf(s.id)
                if (n >= 0 && l.train.times[n] >= 0) Rides.time(l.train.times[n]) else ""
            }
            StopRow(s.show(), s.second(), i == 0, i == all.size - 1, i == 0 || i == all.size - 1, true, rideColor(l.ride), time) { s.at?.let { Engine.goTo(it, 16.5) } }
        }
        if (l.path.size > 2) Text(if (open) "Hide the stops" else "Show ${l.path.size - 2} ${if (l.path.size == 3) "stop" else "stops"} between", Modifier.clip(RoundedCornerShape(10.dp)).tap { open = !open }.padding(8.dp), fontSize = 14.sp, color = C.main, fontWeight = FontWeight.SemiBold)
    }
}
