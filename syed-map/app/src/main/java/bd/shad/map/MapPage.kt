package bd.shad.map

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bd.shad.map.find.Group
import bd.shad.map.find.Kinds
import bd.shad.map.route.Route
import bd.shad.map.route.Step
import bd.shad.map.route.Travel
import bd.shad.map.route.Turn
import bd.shad.map.route.distance
import bd.shad.map.route.say

/** Everything that floats over the map. */
@Composable
fun MapPage(bar: Int, askPosition: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        TopShade()
        when {
            Guide.on -> GuidePanels()
            Ui.trip -> TripPanels(askPosition)
            else -> Explore(bar, askPosition)
        }
        when (Ui.sheet) { "look" -> LookPanel(); "spot" -> Ui.exact?.let { SpotPanel(it) } }
        if (Ui.waiting != null && !Guide.on) Waiting(askPosition)
        if (Engine.error.isNotEmpty()) Box(Modifier.align(Alignment.Center).padding(24.dp)) { Card { Text(Engine.error) } }
    }
}

/** Says why the position is not there yet. The map stays where it is. */
@Composable
private fun BoxScope.Waiting(askPosition: () -> Unit) {
    Column(Modifier.align(Alignment.Center).padding(horizontal = 18.dp).fillMaxWidth().floating(RoundedCornerShape(24.dp), 14.dp).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (Locator.away || Locator.off) Icon(Icons.Rounded.LocationOff, null, tint = C.red, modifier = Modifier.size(26.dp))
            else CircularProgressIndicator(Modifier.size(24.dp), color = C.main, strokeWidth = 3.dp)
            Spacer(Modifier.width(14.dp))
            Text(if (Locator.off) "Location is off on the phone" else if (Locator.away) "This position is outside Bangladesh" else "Finding your position", Modifier.weight(1f), fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
        }
        Dim(when {
            Locator.off -> "Turn it on, then your position shows here."
            Locator.away -> "Some VPN apps give the phone a made-up position. Your VPN can stay on: open the VPN app, look in its settings for \"Override GPS location\" and turn only that off. Then your position shows here."
            else -> "GPS needs no internet. Under the open sky it takes a few seconds, indoors it can take longer."
        }, 14, modifier = Modifier.padding(top = 10.dp, bottom = 14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton("Close", modifier = Modifier.weight(1f)) { Ui.waiting = null }
            if (Locator.off) MainButton("Turn on", modifier = Modifier.weight(1f)) { askPosition() }
        }
    }
}

// ---------------------------------------------------------------- looking around
@Composable
private fun BoxScope.Explore(bar: Int, askPosition: () -> Unit) {
    BackHandler(Ui.picking != null || Ui.place != null || Ui.group != null || Ui.helping) {
        when {
            Ui.picking != null -> Ui.picking = null
            Ui.place != null -> Ui.close()
            else -> Ui.show(null)
        }
    }
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 8.dp).onSizeChanged { Ui.topPx = it.height + 60 }) {
        if (Ui.picking != null) PickHint()
        else {
            Row(
                Modifier.padding(horizontal = 14.dp).fillMaxWidth().height(56.dp).floating(RoundedCornerShape(28.dp)).tap("Search") { Ui.openSearch("") },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(Modifier.width(18.dp))
                Icn("find", C.main, 9.dp, lw = 2.2.dp)
                Spacer(Modifier.width(12.dp))
                Text(if (Ui.helping) "Nearest help" else Ui.group?.label ?: "Search all Bangladesh", fontSize = 16.sp, color = if (Ui.group != null || Ui.helping) C.text else C.dim, modifier = Modifier.weight(1f))
                if (Ui.group != null || Ui.helping) InIcon(Icons.Rounded.Close, "Clear", size = 52.dp) { Ui.show(null) }
                else Mic(Modifier.padding(end = 6.dp))
            }
            if (Pack.have > 0) Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    Modifier.height(38.dp).floating(RoundedCornerShape(19.dp), 4.dp).background(if (Ui.helping) C.fillMain else Color.Transparent).tap { Ui.showHelp(!Ui.helping) }.padding(horizontal = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icn("cross", if (Ui.helping) C.onMain else C.red, 7.5.dp)
                    Spacer(Modifier.width(7.dp))
                    Text("Nearest help", fontSize = 14.sp, color = if (Ui.helping) C.onMain else C.text)
                }
                for (g in Group.entries) if (g != Group.HOSPITAL && g != Group.POLICE) {
                    val on = Ui.group == g
                    Row(
                        Modifier.height(38.dp).floating(RoundedCornerShape(19.dp), 4.dp).background(if (on) C.fillMain else Color.Transparent)
                            .tap { Ui.show(if (on) null else g) }.padding(horizontal = 13.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(groupIcon(g), null, tint = if (on) C.onMain else kindColor(g.kinds.first()), modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(7.dp))
                        Text(g.label, fontSize = 14.sp, color = if (on) C.onMain else C.text)
                    }
                }
            }
        }
    }

    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = with(androidx.compose.ui.platform.LocalDensity.current) { bar.toDp() })) {
        Box(Modifier.fillMaxWidth()) {
          MapCredit(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = 10.dp))
          Column(Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MapButtons(askPosition)
            if (Ui.place == null && !Ui.helping && Pack.have > 0) Row(
                Modifier.height(56.dp).floating(RoundedCornerShape(28.dp)).background(C.fillMain).tap { Ui.go(null) }.padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Directions, null, tint = C.onMain, modifier = Modifier.size(25.dp))
                Spacer(Modifier.width(9.dp))
                Text("From, to", color = C.onMain, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
          }
        }
        val p = Ui.place
        Column(Modifier.onSizeChanged { Ui.bottomPx = it.height + bar }) {
            if (p != null) PlacePanel(p)
            else if (Ui.group != null) NearPanel()
            else if (Ui.helping) HelpPanel()
            else if (Pack.have == 0 || Pack.busy || Pack.phase == Phase.ERROR || Pack.phase == Phase.NO_WIFI)
                Box(Modifier.padding(horizontal = 14.dp).padding(bottom = 6.dp)) {
                    Column(Modifier.fillMaxWidth().floating(RoundedCornerShape(24.dp)).padding(18.dp)) { PackPanel() }
                }
            else if (Updater.card != null) UpdateCard(Updater.card!!)
        }
    }
}

@Composable
private fun MapButtons(askPosition: () -> Unit) {
    if (kotlin.math.abs(Engine.bearing) > 2f) {
        Box(Modifier.size(46.dp).floating(CircleShape).tap("North up") { Engine.north() }, contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Navigation, null, tint = C.red, modifier = Modifier.size(24.dp).rotate(Engine.bearing))
        }
    }
    Box(Modifier.size(50.dp).glassy().floating(CircleShape).tap("Map look") { Ui.sheet = "look" }, contentAlignment = Alignment.Center) { Icn("layers", C.main, 10.5.dp, lw = 2.dp) }
    MyPosition(askPosition)
}

@Composable
private fun MyPosition(askPosition: () -> Unit) {
    RoundButton(if (Locator.off || Locator.last == null) Icons.Rounded.LocationSearching else Icons.Rounded.MyLocation, "My position", 50.dp, if (Locator.last != null) C.main else C.text) {
        val h = Locator.here
        if (h != null && !Locator.away) {
            Engine.follow = true
            Engine.goTo(h, 16.4)
        } else {
            Ui.waiting = "map"
            askPosition()
        }
    }
}

@Composable
private fun PickHint() {
    Row(
        Modifier.padding(horizontal = 14.dp).fillMaxWidth().floating(RoundedCornerShape(24.dp)).padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.TouchApp, null, tint = C.main)
        Spacer(Modifier.width(12.dp))
        Text(if (Ui.picking == "add") "Move the map and touch the exact spot of the place" else if (Ui.picking == "from") "Touch the map where the trip starts" else "Touch the map at the place you want", Modifier.weight(1f), fontSize = 15.sp)
        InIcon(Icons.Rounded.Close, "Cancel") {
            Ui.picking = null
        }
    }
}

/** A panel that comes up from the bottom edge. */
@Composable
fun Sheet(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.padding(horizontal = 10.dp).padding(bottom = 6.dp)) {
        Column(Modifier.fillMaxWidth().floating(RoundedCornerShape(26.dp), 14.dp), content = content)
    }
}

@Composable
private fun PlacePanel(p: Spotted) {
    val ctx = LocalContext.current
    val saved = p.saved ?: Store.saved.firstOrNull { distance(it.lat, it.lon, p.at.lat, p.at.lon) < 15 }
    Sheet {
        Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()).padding(top = 16.dp, bottom = 16.dp)) {
            Row(Modifier.padding(start = 18.dp, end = 8.dp), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(saved?.name ?: p.name, fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    if (p.other.isNotEmpty() && saved == null) Dim(p.other, 15, 2)
                    val far = Locator.here?.let { distanceText(distance(it, p.at)) + " away" } ?: ""
                    val kind = saved?.kind?.label ?: Kinds.label(p.kind).takeIf { p.kind != 199 } ?: ""
                    Dim(listOf(kind, p.area.takeIf { it != kind } ?: "", far).filter { it.isNotEmpty() }.joinToString(" · "), 14)
                }
                InIcon(Icons.Rounded.Close, "Close") { Ui.close() }
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MainButton("Directions", Icons.Rounded.Directions, Modifier.weight(1.5f)) { Ui.go(p.copy(name = saved?.name ?: p.name)) }
                SoftButton("Start here", Icons.Rounded.TripOrigin, Modifier.weight(1.35f)) { Ui.startAt(p.copy(name = saved?.name ?: p.name)) }
            }
            Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftButton(if (saved != null) "Edit" else "Save", if (saved != null) Icons.Rounded.Edit else Icons.Rounded.BookmarkBorder, Modifier.weight(1f)) {
                    Ui.edit(if (saved != null) Spotted.of(saved) else p)
                }
                SoftButton("Share", Icons.Rounded.Share, Modifier.weight(1f)) { share(ctx, p) }
            }
            p.bridge?.let { b ->
                if (b.meters > 0) Drawn(b.icon, if (b.kind == 0) C.gold else C.blue, if (b.kind == 0) "${distanceText(b.meters.toDouble())} long" else "Crossing of ${distanceText(b.meters.toDouble())}")
                if (b.car > 0) Drawn("taka", C.gold, "Toll by car Tk ${b.car}" + when { b.bike > 0 -> ", by motorbike Tk ${b.bike}"; b.bike < 0 -> ", motorbikes not allowed"; else -> "" })
                else if (b.kind == 0) Drawn("taka", C.dim, "Toll not known here")
                if (b.kind > 0) Drawn("clock", C.dim, "Ask at the ghat for its times")
            }
            val x = p.extra
            if (x != null) {
                Spacer(Modifier.height(8.dp))
                x.phone?.let { n -> Fact(Icons.Rounded.Call, n, "Call") { open(ctx, Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + n.substringBefore(";").trim()))) } }
                x.hours?.let { Fact(Icons.Rounded.Schedule, hours(it)) }
                x.address?.let { Fact(Icons.Rounded.Place, it) }
                x.web?.let { w ->
                    Fact(Icons.Rounded.Language, w.removePrefix("https://").removePrefix("http://").removePrefix("www.").trimEnd('/')) {
                        open(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(if (w.startsWith("http")) w else "http://$w")))
                    }
                }
            }
            RidesFrom(p)
            val at = "%.6f, %.6f".format(java.util.Locale.US, p.at.lat, p.at.lon)
            Fact(Icons.Rounded.GpsFixed, at, "Exact spot") { Ui.spot(p.copy(name = saved?.name ?: p.name)) }
        }
    }
}

@Composable
private fun Drawn(icon: String, col: Color, text: String) = Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
    Icn(icon, col, 8.5.dp, box = 22.dp)
    Spacer(Modifier.width(13.dp))
    Text(text, fontSize = 15.sp, lineHeight = 20.sp)
}

private fun hours(s: String) = s.replace("24/7", "Open day and night").replace(";", "\n").replace("Mo-Su", "Every day").replace("  ", " ")

@Composable
fun Fact(icon: ImageVector, text: String, end: String = "", onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().let { if (onClick != null) it.tap(onClick = onClick) else it }.padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = C.main, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
        Text(text, Modifier.weight(1f), fontSize = 15.sp, lineHeight = 20.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
        if (end.isNotEmpty()) Text(end, color = C.main, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

private fun open(ctx: Context, i: Intent) = runCatching { ctx.startActivity(i) }
    .onFailure { Toast.makeText(ctx, "No app for this on the phone", Toast.LENGTH_SHORT).show() }

fun share(ctx: Context, p: Spotted) {
    val at = "%.6f,%.6f".format(java.util.Locale.US, p.at.lat, p.at.lon)
    val text = listOf(p.saved?.name ?: p.name, p.area, "https://www.google.com/maps/search/?api=1&query=$at").filter { it.isNotEmpty() }.joinToString("\n")
    open(ctx, Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Share place"))
}

@Composable
private fun NearPanel() {
    val g = Ui.group ?: return
    Sheet {
        if (Ui.near.isEmpty()) Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Dim("Nothing found near here for ${g.label.lowercase()}. The free map data may not have it yet.")
        } else LazyColumn(Modifier.heightIn(max = 270.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
            itemsIndexed(Ui.near) { _, s ->
                val far = distanceText(distance(Locator.here ?: Engine.center() ?: s.at, s.at))
                Line(s.kind, s.name, listOf(far, s.area).filter { it.isNotEmpty() }.joinToString(" · "), end = {
                    InIcon(Icons.Rounded.Directions, "Directions to ${s.name}", C.main) { Ui.go(s) }
                }) { Ui.open(s) }
            }
        }
    }
}

// ---------------------------------------------------------------- the offline map: size, download, progress
@Composable
fun PackPanel() {
    val ctx = LocalContext.current
    val i = Pack.info
    LaunchedEffect(Unit) { if (i == null) Thread { Pack.refresh() }.start() }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(46.dp).tinted(15.dp), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Map, null, tint = C.main)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(if (Pack.have > 0) "New map of Bangladesh" else "All Bangladesh, offline", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Dim(when {
                Pack.busy -> if (Pack.total > 0) "${sizeText(Pack.done)} of ${sizeText(Pack.total)}" else "Starting"
                i != null -> "${sizeText(i.size)} to download, ${sizeText(i.raw)} on the phone. Once only."
                Pack.infoError -> "The internet is needed once, to get the map."
                else -> "Asking for the size"
            })
        }
    }
    if (!Pack.busy && Pack.have == 0) Dim("Roads, places, search and directions then work with no internet.", modifier = Modifier.padding(top = 10.dp))
    if (Pack.phase == Phase.ERROR) Text(Pack.error, color = C.red, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
    if (Pack.phase == Phase.NO_WIFI) Text("Waiting for Wi-Fi. It goes on when the app is open on Wi-Fi.", color = C.red, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
    Spacer(Modifier.height(10.dp))
    if (Pack.busy) {
        val part = if (Pack.total > 0) (Pack.done.toFloat() / Pack.total).coerceIn(0f, 1f) else 0f
        Progress { part }
        Spacer(Modifier.height(12.dp))
        SoftButton("Stop", Icons.Rounded.Close, Modifier.fillMaxWidth()) { Pack.cancel() }
    } else {
        SwitchLine("Only on Wi-Fi", "", Pack.wifiOnly) { Pack.chooseWifi(it) }
        Spacer(Modifier.height(10.dp))
        MainButton(
            when { i == null && Pack.infoError -> "Try again"; Pack.phase == Phase.ERROR || Pack.phase == Phase.NO_WIFI -> "Go on"; else -> "Download" + (i?.let { " " + sizeText(it.size) } ?: "") },
            Icons.Rounded.Download, Modifier.fillMaxWidth()
        ) { if (i == null) Thread { Pack.refresh() }.start() else Pack.start(ctx) }
        if (Pack.have == 0) SoftButton("Only some divisions", null, Modifier.fillMaxWidth().padding(top = 10.dp)) { Ui.search = null; Rides.open(RidePage.Offline) }
    }
}

// ---------------------------------------------------------------- planning a trip
private fun icon(t: Travel) = when (t) {
    Travel.CAR -> Icons.Rounded.DirectionsCar
    Travel.BIKE -> Icons.Rounded.TwoWheeler
    Travel.CYCLE -> Icons.AutoMirrored.Rounded.DirectionsBike
    Travel.WALK -> Icons.AutoMirrored.Rounded.DirectionsWalk
}

private fun word(t: Travel) = when (t) { Travel.CAR -> "Car"; Travel.BIKE -> "Motorbike"; Travel.CYCLE -> "Cycle"; Travel.WALK -> "Walk" }

@Composable
private fun BoxScope.TripPanels(askPosition: () -> Unit) {
    BackHandler {
        when {
            Ui.picking != null -> Ui.picking = null
            Ui.steps -> Ui.steps = false
            else -> Ui.endTrip()
        }
    }
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 6.dp).onSizeChanged { Ui.topPx = it.height + 60 }) {
        val many = Ui.stops.isNotEmpty() && Ui.to != null && !Ui.byBus
        if (Ui.picking != null) PickHint()
        else Column(Modifier.padding(horizontal = 10.dp).fillMaxWidth().floating(RoundedCornerShape(26.dp), 12.dp).padding(8.dp)) {
            // with stops, the places stand in the sheet below, where their order can be changed
            if (!many) Row(verticalAlignment = Alignment.CenterVertically) {
                InIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { Ui.endTrip() }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    End(Ui.from?.name, "From: choose the start", C.main) { Ui.openSearch("from") }
                    Ui.stops.forEachIndexed { i, s ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { End(s.name, "", C.dim) {} }
                            InIcon(Icons.Rounded.Close, "Remove stop", size = 36.dp) { Ui.dropStop(i) }
                        }
                    }
                    End(Ui.to?.name, "To: choose the goal", C.red) { Ui.openSearch("to") }
                }
                Column {
                    InIcon(Icons.Rounded.SwapVert, "Swap") { Ui.swap() }
                    if (Ui.to != null && Ui.stops.size < 5 && !Ui.byBus) InIcon(Icons.Rounded.AddLocationAlt, "Add a stop") { Ui.openSearch("stop") }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = if (many) 0.dp else 8.dp), horizontalArrangement = Arrangement.spacedBy(if (many) 2.dp else 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (many) InIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", size = 40.dp) { Ui.endTrip() }
                for (t in Travel.entries) {
                    val on = Ui.travel == t && !Ui.byBus
                    Column(
                        Modifier.weight(1f).tinted(16.dp, on).tap(word(t)) { Ui.by(t) }.padding(vertical = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(icon(t), null, tint = if (on) C.main else C.dim, modifier = Modifier.size(23.dp))
                        Text(word(t), fontSize = tight(if (many) 11 else 12), color = if (on) C.onSoft else C.dim, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
                    }
                    if (t == Travel.CAR) Column(
                        Modifier.weight(1f).tinted(16.dp, Ui.byBus).tap("Bus and train") { Ui.byBus() }.padding(vertical = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Rounded.DirectionsBus, null, tint = if (Ui.byBus) C.main else C.dim, modifier = Modifier.size(23.dp))
                        Text("Bus, train", fontSize = tight(if (many) 11 else 12), color = if (Ui.byBus) C.onSoft else C.dim, fontWeight = if (Ui.byBus) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
                    }
                }
            }
        }
    }
    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().onSizeChanged { Ui.bottomPx = it.height + 40 }) {
        if (Ui.picking != null) Box(Modifier.align(Alignment.End).padding(16.dp)) { MyPosition(askPosition) }
        when {
            Ui.picking != null -> {}
            Ui.stops.isNotEmpty() && Ui.to != null && !Ui.byBus && !Ui.steps -> StopsPanel(askPosition)
            Ui.looking -> Sheet {
                Row(Modifier.padding(22.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(24.dp), color = C.main, strokeWidth = 3.dp)
                    Spacer(Modifier.width(16.dp))
                    Text("Finding the best way", fontSize = 16.sp)
                }
            }
            Ui.trouble.isNotEmpty() -> Sheet { Text(Ui.trouble, Modifier.padding(20.dp), fontSize = 15.sp, lineHeight = 21.sp) }
            Ui.trips.isNotEmpty() -> RideTrips()
            Ui.routes.isNotEmpty() -> WaysPanel(askPosition)
            Ui.from == null || Ui.to == null -> Sheet {
                Dim(if (Ui.to == null) "Touch From and To above. Search a place, take a saved one, your position, or a spot on the map." else "Choose where the trip starts.", modifier = Modifier.padding(20.dp))
            }
        }
    }
}

@Composable
private fun End(name: String?, empty: String, dot: Color, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(44.dp).hollow(14.dp).tap(onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(12.dp))
        Text(name ?: empty, fontSize = 15.sp, color = if (name == null) C.dim else C.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun WaysPanel(askPosition: () -> Unit) {
    val r = Ui.routes.getOrNull(Ui.chosen) ?: return
    Sheet {
        if (Ui.steps) {
            Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${timeText(r.seconds)}, ${distanceText(r.meters)}", Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                InIcon(Icons.Rounded.KeyboardArrowDown, "Close the list") { Ui.steps = false }
            }
            LazyColumn(Modifier.heightIn(max = 340.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
                itemsIndexed(r.steps) { _, s -> StepLine(s) { Engine.goTo(s.at, 17.0) } }
            }
            return@Sheet
        }
        Column(Modifier.padding(vertical = 10.dp)) {
            Ui.routes.forEachIndexed { i, w -> Way(w, i == Ui.chosen, i == 0) { Ui.choose(i) } }
        }
        val notes = listOfNotNull(
            "This trip takes a ferry. Ask at the ghat for its times.".takeIf { r.ferry },
            "The last ${distanceText(r.walkEnd)} has no road on the map.".takeIf { r.walkEnd > 150 }
        )
        val tolls = remember(r) { Bridges.tolls(r.points, r.travel) }
        if (tolls.isNotEmpty()) Dim("Toll: " + tolls.joinToString(", ") { "${it.en.substringBefore(" (")} Tk ${it.toll(r.travel)}" }, 13, modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 6.dp))
        for (n in notes) Dim(n, 13, modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 6.dp))
        Row(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp, top = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton("Steps", null, Modifier.weight(1f)) { Ui.steps = true }
            SoftButton("My spot", null, Modifier.weight(1f)) { Ui.mySpot(askPosition) }
            MainButton("Start", Icons.Rounded.Navigation, Modifier.weight(1.4f)) { Ui.begin(); if (Ui.waiting != null) askPosition() }
        }
        if (Ui.fromHere) Ask(
            "Start from where you are?", "This trip starts at ${Ui.from?.name ?: "another place"}. The guide follows your position, so it finds the way from here to ${Ui.to?.name ?: "the goal"}.",
            "Start from here", { Ui.fromHere = false }, danger = false
        ) { Ui.beginHere() }
    }
}

@Composable
private fun Way(r: Route, on: Boolean, first: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.padding(horizontal = 10.dp).fillMaxWidth().tinted(18.dp, on)
            .tap(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(timeText(r.seconds), fontSize = 19.sp, fontWeight = FontWeight.Bold, color = if (on) C.onSoft else C.text)
            val via = r.via?.let { if (Store.labels == 0) it.english else it.bangla }
            Dim(listOfNotNull(via?.let { "By $it" }, "with ferry".takeIf { r.ferry }, "Quickest".takeIf { first && Ui.routes.size > 1 }).joinToString(" · "), 13, 1)
        }
        Text(distanceText(r.meters), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = if (on) C.onSoft else C.dim)
    }
}

@Composable
private fun StepLine(s: Step, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().tap(onClick = onClick).padding(horizontal = 18.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).hollow(19.dp), contentAlignment = Alignment.Center) {
            Icon(turnIcon(s.turn), null, tint = if (s.turn == Turn.ARRIVE) C.red else C.main, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(14.dp))
        Text(s.say(Store.labels == 1), Modifier.weight(1f), fontSize = 15.sp, lineHeight = 20.sp)
        if (s.meters > 0) Dim(distanceText(s.meters), 13)
    }
}

fun turnIcon(t: Turn): ImageVector = when (t) {
    Turn.START -> Icons.Rounded.Navigation
    Turn.STRAIGHT -> Icons.Rounded.Straight
    Turn.SLIGHT_LEFT -> Icons.Rounded.TurnSlightLeft
    Turn.LEFT -> Icons.Rounded.TurnLeft
    Turn.SHARP_LEFT -> Icons.Rounded.TurnSharpLeft
    Turn.SLIGHT_RIGHT -> Icons.Rounded.TurnSlightRight
    Turn.RIGHT -> Icons.Rounded.TurnRight
    Turn.SHARP_RIGHT -> Icons.Rounded.TurnSharpRight
    Turn.UTURN -> Icons.Rounded.UTurnLeft
    Turn.ROUNDABOUT -> Icons.Rounded.RoundaboutLeft
    Turn.FERRY -> Icons.Rounded.DirectionsBoat
    Turn.ARRIVE -> Icons.Rounded.Flag
}

// ---------------------------------------------------------------- on the way
@Composable
private fun BoxScope.GuidePanels() {
    var ask by remember { mutableStateOf(false) }
    BackHandler { ask = true }
    val s = Guide.spot
    val r = Guide.route
    val bangla = Store.labels == 1
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 10.dp, vertical = 6.dp)) {
        Row(
            Modifier.fillMaxWidth().floating(RoundedCornerShape(26.dp), 14.dp).background(C.way).padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val n = s?.next
            when {
                Guide.arrived -> Big(Icons.Rounded.Flag, "You have arrived", Guide.goal)
                Guide.searching -> Big(Icons.Rounded.Sync, "Finding a new way", "")
                n != null -> Big(turnIcon(n.turn), distanceText(s.toNext), n.say(bangla))
                Locator.away -> Big(Icons.Rounded.LocationOff, "Position outside Bangladesh", "Turn off \"Override GPS location\" in the VPN app")
                else -> Big(Icons.Rounded.Navigation, "Waiting for the position", "Go where the sky can be seen")
            }
        }
        // The turn right after the next one, when it comes quickly
        val after = r?.steps?.getOrNull((s?.nextNo ?: -2) + 1)
        if (after != null && s?.next != null && s.next.meters < 150 && !Guide.arrived) Row(
            Modifier.padding(top = 6.dp).clip(RoundedCornerShape(14.dp)).background(C.wayNext).padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Then", color = Color.White, fontSize = 14.sp)
            Spacer(Modifier.width(8.dp))
            Icon(turnIcon(after.turn), null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(bottom = 12.dp), verticalAlignment = Alignment.Bottom) {
            val v = Locator.last
            if (v != null && v.hasSpeed() && r?.travel != Travel.WALK) Column(
                Modifier.size(62.dp).floating(CircleShape), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
            ) {
                Text("${Math.round(v.speed * 3.6)}", fontSize = 20.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold)
                Text("km/h", fontSize = 10.sp, lineHeight = 12.sp, color = C.dim)
            }
            Spacer(Modifier.weight(1f))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                RoundButton(if (Store.speak) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff, "Voice", tint = if (Store.speak) C.main else C.dim) { Store.chooseSpeak(!Store.speak) }
                if (Engine.follow) RoundButton(Icons.Rounded.ZoomOutMap, "Whole trip") {
                    Engine.follow = false
                    r?.let { Engine.fit(it.points, 500, 500) }
                } else MainButton("Back to me", Icons.Rounded.MyLocation) { Engine.backToMe() }
            }
        }
        Sheet {
            Row(Modifier.padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    val left = s?.secondsLeft ?: r?.seconds ?: 0.0
                    Text(if (Guide.arrived) "Trip done" else timeText(left), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = C.main)
                    val clock = android.text.format.DateFormat.getTimeFormat(LocalContext.current).format(System.currentTimeMillis() + (left * 1000).toLong())
                    if (!Guide.arrived) Dim("${distanceText(s?.left ?: r?.meters ?: 0.0)} · there at $clock", 14, 1)
                }
                MainButton(if (Guide.arrived) "Done" else "End", Icons.Rounded.Close, color = if (Guide.arrived) C.fillMain else C.stop, on = Color.White) { Ui.stopGuide() }
            }
        }
    }
    if (ask) Ask("End the trip?", "The guide stops.", "End", { ask = false }) { Ui.stopGuide() }
}

@Composable
private fun Big(icon: ImageVector, top: String, below: String) {
    Icon(icon, null, tint = Color.White, modifier = Modifier.size(50.dp))
    Spacer(Modifier.width(16.dp))
    Column {
        Text(top, color = Color.White, fontSize = 27.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold)
        if (below.isNotEmpty()) Text(below, color = Color(0xFFDDE2EC), fontSize = 17.sp, lineHeight = 23.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

// ---------------------------------------------------------------- a newer app
@Composable
private fun UpdateCard(r: AppRelease) {
    val ctx = LocalContext.current
    Box(Modifier.padding(horizontal = 14.dp).padding(bottom = 6.dp)) {
        Column(Modifier.fillMaxWidth().floating(RoundedCornerShape(24.dp)).padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(46.dp).tinted(15.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.SystemUpdate, null, tint = C.main)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("BD Map ${r.name} is here", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Dim(if (Updater.msg.isNotEmpty()) Updater.msg else "${sizeText(r.size)}. Your places and the map stay.", 13)
                }
            }
            Spacer(Modifier.height(14.dp))
            if (Updater.progress >= 0f) UpdateBar()
            else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SoftButton("Later", modifier = Modifier.weight(1f)) { Updater.notNow() }
                MainButton("Update", modifier = Modifier.weight(1.4f)) { Updater.install(ctx) }
            }
        }
    }
}

/** Search by voice: the phone's own speech service hears it, in Bangla or English. */
@Composable
fun Mic(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val hear = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
        val said = r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!said.isNullOrBlank()) { if (Ui.search == null) Ui.openSearch(""); Ui.type(said) }
    }
    Box(modifier.size(46.dp, 44.dp).glassy().raised(22.dp, 2.5.dp).tap("Search by voice") {
        val lang = if (Store.speakBangla) "bn-BD" else "en-US"
        runCatching {
            hear.launch(Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH)
                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, lang).putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", arrayOf("bn-BD", "en-US")).putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Say a place"))
        }.onFailure { Toast.makeText(ctx, "This phone has no voice typing", Toast.LENGTH_SHORT).show() }
    }, contentAlignment = Alignment.Center) { Icn("mic", C.main, 9.dp, lw = 2.dp) }
}
