package bd.shad.seba

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.FiberNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

const val BUS_RATE = 2.70
const val BUS_MIN = 10

fun roundHalfUp(x: Double): Int = floor(x + 0.5 + 1e-9).toInt()
fun kmFare(km: Double): Int = max(BUS_MIN, roundHalfUp(km * BUS_RATE))

/** Fare between two stops of one chart route, the BRTA way: printed fare from the first stop, else km x rate. */
fun chartFare(r: ChartRoute, i: Int, j: Int): Int {
    val a = min(i, j); val b = max(i, j)
    if (a == 0) r.stops[b].fare?.let { return it }
    return kmFare(abs(r.stops[b].km - r.stops[a].km))
}

/** exact = printed on one BRTA chart route. Otherwise worked out from road distance at the BRTA rate. */
data class FareInfo(val tk: Int, val km: Double, val exact: Boolean)

/** A bus that stops at both places. kind: c = company list, r = BRTA chart route, f = new company bus. */
data class BusHit(val kind: Char, val index: Int, val name: String, val nameBn: String, val line: String, val stopsBetween: Int)

private data class StopLine(val en: String, val bn: String, val right: String)
private data class DetailInfo(val title: String, val sub: String, val stops: List<StopLine>)

class BusIndex(val bus: Bus) {
    /** The Bangla name used most often on the chart for each stop. */
    val bn: Map<String, String> = bus.chart.flatMap { it.stops }.filter { it.bn.isNotBlank() }
        .groupBy { it.en }.mapValues { (_, v) -> v.groupingBy { it.bn }.eachCount().maxByOrNull { it.value }!!.key } + bus.names.filterValues { it.isNotBlank() }
    val stops: List<String> = (bus.chart.flatMap { r -> r.stops.map { it.en } } + bus.routes.flatMap { it.stops })
        .map { it.trim() }.filter { it.isNotBlank() }.distinct().sortedBy { it.lowercase() }

    private val graph: Map<String, List<Pair<String, Double>>> = run {
        val g = HashMap<String, MutableList<Pair<String, Double>>>()
        bus.chart.forEach { r ->
            r.stops.zipWithNext().forEach { (a, b) ->
                if (a.en != b.en) {
                    val d = abs(b.km - a.km)
                    g.getOrPut(a.en) { mutableListOf() }.add(b.en to d)
                    g.getOrPut(b.en) { mutableListOf() }.add(a.en to d)
                }
            }
        }
        g
    }

    private fun roadKm(from: String): Map<String, Double> {
        val dist = HashMap<String, Double>()
        if (from !in graph) return dist
        val q = PriorityQueue<Pair<String, Double>>(compareBy { it.second })
        dist[from] = 0.0; q.add(from to 0.0)
        while (q.isNotEmpty()) {
            val (n, d) = q.poll()!!
            if (d > (dist[n] ?: Double.MAX_VALUE)) continue
            graph[n]?.forEach { (m, w) ->
                val nd = d + w
                if (nd < (dist[m] ?: Double.MAX_VALUE)) { dist[m] = nd; q.add(m to nd) }
            }
        }
        return dist
    }

    private val kmCache = HashMap<String, Map<String, Double>>()
    private fun km(from: String) = kmCache.getOrPut(from) { roadKm(from) }

    fun fare(from: String, to: String): FareInfo? {
        if (from == to) return null
        var best: FareInfo? = null
        for (r in bus.chart) {
            val i = r.stops.indexOfFirst { it.en == from }; val j = r.stops.indexOfFirst { it.en == to }
            if (i >= 0 && j >= 0 && i != j) {
                val f = chartFare(r, i, j)
                val cur = best
                if (cur == null || f < cur.tk) best = FareInfo(f, abs(r.stops[j].km - r.stops[i].km), true)
            }
        }
        if (best != null) return best
        val d = km(from)[to] ?: return null
        return FareInfo(kmFare(d), d, false)
    }

    private fun franchiseHas(f: FranchiseRoute, s: String) =
        f.via.any { it.equals(s, true) } || (s.length > 3 && f.name.contains(s, true))

    fun hits(from: String, to: String): List<BusHit> {
        val out = mutableListOf<BusHit>()
        bus.franchise.forEachIndexed { i, f ->
            if (franchiseHas(f, from) && franchiseHas(f, to)) out += BusHit('f', i, cleanCompany(f.company), "", f.name, -1)
        }
        bus.routes.forEachIndexed { i, r ->
            val a = r.stops.indexOf(from); val b = r.stops.indexOf(to)
            if (a >= 0 && b >= 0 && a != b) out += BusHit('c', i, r.name, r.nameBn, "${r.stops.first()} – ${r.stops.last()}", abs(b - a))
        }
        if (out.none { it.kind == 'c' }) bus.chart.forEachIndexed { i, r ->
            val a = r.stops.indexOfFirst { it.en == from }; val b = r.stops.indexOfFirst { it.en == to }
            if (a >= 0 && b >= 0 && a != b) out += BusHit('r', i, "${r.stops.first().en} – ${r.stops.last().en}", r.nameBn, "City bus route", abs(b - a))
        }
        return out.sortedWith(compareBy({ if (it.kind == 'f') 0 else 1 }, { it.stopsBetween }, { it.name }))
    }

    /** Places you can reach from a stop, with the fare. */
    fun reachable(from: String): List<Pair<String, FareInfo>> =
        stops.filter { it != from }.mapNotNull { s -> fare(from, s)?.let { s to it } }
}

fun cleanCompany(s: String): String = s.substringBefore(" (").trim()

private val POPULAR = listOf("Farmgate", "Mohakhali", "Banani", "Mirpur 10", "Motijheel", "Gulistan", "Jatrabari",
    "Gabtoli", "Azimpur", "Tongi", "Gazipur Chourasta", "Badda", "Uttara", "Shahbag", "Sayedabad", "Mohammadpur")

@Composable
fun BusScreen(data: SebaData, pad: PaddingValues, settingsBadge: Boolean, onSettings: () -> Unit) {
    val idx = remember(data) { BusIndex(data.bus) }
    var from by rememberSaveable { mutableStateOf(idx.bus.home) }
    var to by rememberSaveable { mutableStateOf("") }
    var page by rememberSaveable { mutableStateOf("home") }
    var detail by rememberSaveable { mutableStateOf("") }
    var back by rememberSaveable { mutableStateOf("home") }

    if (page != "home") BackHandler { page = if (page == "detail") back else "home" }

    when (page) {
        "results" -> Results(idx, from, to, pad, onBack = { page = "home" }, onOpen = { detail = it; back = "results"; page = "detail" })
        "all" -> AllBuses(idx, pad, onBack = { page = "home" }, onOpen = { detail = it; back = "all"; page = "detail" })
        "new" -> NewBuses(idx.bus, pad, onBack = { page = "home" })
        "detail" -> BusDetail(idx, detail, if (back == "results") from else "", if (back == "results") to else "", pad) { page = back }
        else -> BusHome(idx, from, to, pad, settingsBadge, onSettings,
            setFrom = { from = it }, setTo = { to = it },
            onFind = { page = "results" }, onAll = { page = "all" }, onNew = { page = "new" })
    }
}

@Composable
private fun BusHome(
    idx: BusIndex, from: String, to: String, pad: PaddingValues, badge: Boolean, onSettings: () -> Unit,
    setFrom: (String) -> Unit, setTo: (String) -> Unit, onFind: () -> Unit, onAll: () -> Unit, onNew: () -> Unit
) {
    val picker = LocalPicker.current
    val items = remember(idx) { idx.stops.map { PickItem(it, it, idx.bn[it] ?: "") } }
    val popular = remember(idx, from) {
        POPULAR.filter { it != from && it in idx.stops }.mapNotNull { s -> idx.fare(from, s)?.let { s to it } }.take(8)
    }
    val reachCount = remember(idx, from) { idx.reachable(from).size }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = pad) {
        item {
            LargeTitle("Where to?", "Dhaka city bus", Modifier.padding(horizontal = 20.dp)) {
                GlassCircleButton(Icons.Filled.Settings, "Settings", onSettings, badge = badge)
            }
            Box(Modifier.padding(horizontal = 20.dp)) {
                RouteFields(from, idx.bn[from] ?: "", to, idx.bn[to] ?: "", "Choose where to go",
                    onFrom = { picker.open("From", items) { setFrom(it.key) } },
                    onTo = { picker.open("To", items) { setTo(it.key) } },
                    onSwap = { if (to.isNotBlank()) { val t = from; setFrom(to); setTo(t) } }) {
                    Spacer(Modifier.height(4.dp))
                    PrimaryButton("Find buses", onFind, enabled = to.isNotBlank() && to != from, icon = Icons.Filled.Search)
                }
            }
        }
        if (popular.isNotEmpty()) item {
            SectionLabel("Popular from $from", Modifier.padding(horizontal = 20.dp))
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                popular.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { (s, f) ->
                            GlassCard(Modifier.weight(1f), padding = 16.dp, onClick = { setTo(s); onFind() }) {
                                Text(s, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(idx.bn[s] ?: " ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                Spacer(Modifier.height(10.dp))
                                Text(if (f.exact) "Tk ${f.tk}" else "about Tk ${f.tk}", style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        item {
            SectionLabel("Explore", Modifier.padding(horizontal = 20.dp))
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ExploreRow(Icons.Filled.FiberNew, "New company buses", "${idx.bus.franchise.size} routes running since 1 Nov 2026", onNew)
                ExploreRow(Icons.Filled.DirectionsBus, "All buses", "${idx.bus.routes.size} bus companies and their stops", onAll)
            }
            SmallNote("From $from you can check the fare to $reachCount places. Fares follow the BRTA chart of 22 Sep 2026.",
                Modifier.padding(start = 24.dp, end = 24.dp, top = 18.dp))
        }
    }

}

@Composable
private fun ExploreRow(icon: ImageVector, title: String, sub: String, onClick: () -> Unit) {
    GlassCard(padding = 16.dp, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Bubble(icon)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Results(idx: BusIndex, from: String, to: String, pad: PaddingValues, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val fare = remember(idx, from, to) { idx.fare(from, to) }
    val hits = remember(idx, from, to) { idx.hits(from, to) }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), contentPadding = pad) {
        item {
            PageHeader("$from → $to", listOfNotNull(idx.bn[from], idx.bn[to]).joinToString(" → "), onBack)
            GlassCard(strong = true) {
                if (fare == null) {
                    Text("Fare not listed", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    SmallNote("These two stops are not on the BRTA fare chart. The rate is Tk 2.70 per km, minimum Tk 10.")
                } else {
                    Text(if (fare.exact) "BRTA FARE" else "FARE BY DISTANCE", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.Bottom) {
                        if (!fare.exact) Text("about ", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(bottom = 8.dp))
                        FareText(fare.tk.toString(), big = true)
                        Spacer(Modifier.weight(1f))
                        Text(String.format("%.1f km", fare.km), style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
                    }
                    SmallNote(if (fare.exact) "Official chart fare, Tk 2.70 per km, minimum Tk 10."
                    else "No single chart route has both stops, so this is the road distance at the BRTA rate of Tk 2.70 per km.")
                }
            }
            SectionLabel(when {
                hits.isEmpty() -> "No direct bus found"
                hits.size == 1 -> "1 bus goes there"
                else -> "${hits.size} buses go there"
            })
            if (hits.isEmpty()) SmallNote("No bus in the list stops at both places. Try a bigger stop nearby, like Farmgate, Mohakhali or Gulistan.",
                Modifier.padding(horizontal = 4.dp))
        }
        itemsIndexed(hits, key = { _, h -> "${h.kind}${h.index}" }) { _, h ->
            Column(Modifier.padding(bottom = 12.dp)) {
                GlassCard(padding = 16.dp, onClick = { onOpen("${h.kind}${h.index}") }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Bubble(if (h.kind == 'f') Icons.Filled.FiberNew else Icons.Filled.DirectionsBus,
                            tint = if (h.kind == 'f') Coral else MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(h.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            if (h.nameBn.isNotBlank()) Text(h.nameBn, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                if (h.kind == 'f') "New company bus · ${h.line}"
                                else h.line + if (h.stopsBetween > 0) " · ${h.stopsBetween} stops apart" else "",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item {
            SmallNote("Bus names from the newest public list (Nov 2024). New company buses started 1 Nov 2026, so some names may have changed.",
                Modifier.padding(horizontal = 4.dp, vertical = 8.dp))
        }
    }
}

@Composable
private fun BusDetail(idx: BusIndex, key: String, from: String, to: String, pad: PaddingValues, onBack: () -> Unit) {
    val kind = key.firstOrNull() ?: 'c'
    val i = key.drop(1).toIntOrNull() ?: 0
    val info = remember(key, idx) {
        when (kind) {
            'r' -> {
                val r = idx.bus.chart[i]
                DetailInfo("${r.stops.first().en} – ${r.stops.last().en}", r.nameBn,
                    r.stops.mapIndexed { j, s -> StopLine(s.en, s.bn, if (j == 0) "Start" else "Tk ${chartFare(r, 0, j)}") })
            }
            'f' -> {
                val f = idx.bus.franchise[i]
                DetailInfo(cleanCompany(f.company), f.name, f.via.map { StopLine(it, idx.bn[it] ?: "", "") })
            }
            else -> {
                val r = idx.bus.routes[i]
                DetailInfo(r.name, r.nameBn.ifBlank { "${r.stops.first()} – ${r.stops.last()}" }, r.stops.map { StopLine(it, idx.bn[it] ?: "", "") })
            }
        }
    }
    val stops = info.stops
    val a = stops.indexOfFirst { it.en == from }; val b = stops.indexOfFirst { it.en == to }
    val lo = if (a >= 0 && b >= 0) min(a, b) else -1
    val hi = if (a >= 0 && b >= 0) max(a, b) else -1
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), contentPadding = pad) {
        item {
            PageHeader(info.title, info.sub, onBack)
            if (kind == 'f') {
                val f = idx.bus.franchise[i]
                GlassCard(padding = 16.dp) {
                    KeyValue("Company", f.company)
                    KeyValue("Bus type", f.type)
                    KeyValue("Length", if (f.km.isNotBlank()) "${f.km} km" else "")
                    SmallNote(f.note)
                }
                Spacer(Modifier.height(12.dp))
            }
            Text(if (kind == 'f') "MAIN STOPS" else "${stops.size} STOPS", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
            GlassCard(padding = 0.dp) {
                Spacer(Modifier.height(6.dp))
                stops.forEachIndexed { j, s -> StopRow(s.en, s.bn, j, stops.lastIndex, lo, hi, s.right) }
                Spacer(Modifier.height(6.dp))
            }
            SmallNote(when (kind) {
                'r' -> "Fares from the first stop, BRTA chart of 22 Sep 2026."
                'f' -> "Main stops as reported in the news when this company bus started in Nov 2026. Fare is the BRTA chart fare."
                else -> "Stops from the newest public bus list (Nov 2024)."
            },
                Modifier.padding(horizontal = 4.dp, vertical = 12.dp))
        }
    }
}

/** "4 No." sorts before "13 No.": names that start with a number sort by that number, the rest after them. */
private fun leadNumber(name: String): Int = Regex("^(\\d+)").find(name.trim())?.groupValues?.get(1)?.toIntOrNull() ?: Int.MAX_VALUE

@Composable
private fun AllBuses(idx: BusIndex, pad: PaddingValues, onBack: () -> Unit, onOpen: (String) -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    val list = remember(q, idx) {
        val t = q.trim()
        idx.bus.routes.withIndex().filter { (_, r) ->
            t.isEmpty() || r.name.contains(t, true) || r.nameBn.contains(t) || r.stops.any { it.contains(t, true) }
        }.sortedWith(compareBy({ leadNumber(it.value.name) }, { it.value.name.lowercase() }))
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), contentPadding = pad) {
        item {
            PageHeader("All buses", "${idx.bus.routes.size} bus companies", onBack)
            GlassSearch(q, { q = it }, "Bus name or stop")
            Spacer(Modifier.height(14.dp))
            if (list.isEmpty()) EmptyState("No bus found", "Try a bus name or a stop, like Bikash or Mirpur.")
        }
        itemsIndexed(list, key = { _, v -> v.index }) { _, v ->
            val r = v.value
            Column(Modifier.padding(bottom = 10.dp)) {
                GlassCard(padding = 14.dp, onClick = { onOpen("c${v.index}") }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            if (r.nameBn.isNotBlank()) Text(r.nameBn, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${r.stops.first()} – ${r.stops.last()} · ${r.stops.size} stops", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun NewBuses(bus: Bus, pad: PaddingValues, onBack: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), contentPadding = pad) {
        item {
            PageHeader("New company buses", "One route, one company · since 1 Nov 2026", onBack)
            GlassCard(padding = 16.dp) {
                FactRow(Icons.Filled.Event, "Started", "1 Nov 2026")
                SoftDivider(Modifier.padding(vertical = 8.dp))
                FactRow(Icons.Filled.Payments, "Fare", "Same BRTA chart fare")
                SoftDivider(Modifier.padding(vertical = 8.dp))
                FactRow(Icons.Filled.Palette, "Numbers and colours", "Not announced yet")
            }
            SectionLabel("Running now")
        }
        itemsIndexed(bus.franchise, key = { i, _ -> i }) { _, r ->
            Column(Modifier.padding(bottom = 12.dp)) {
                GlassCard(padding = 16.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Bubble(Icons.Filled.FiberNew, tint = Coral)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(cleanCompany(r.company), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text(r.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (r.via.isNotEmpty()) Text("Via " + r.via.joinToString(" · "), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 10.dp))
                    val meta = listOfNotNull(
                        r.type.ifBlank { null }?.let { if (it == "AC") "AC bus" else "Non-AC bus" },
                        r.km.ifBlank { null }?.let { "$it km" }
                    ).joinToString(" · ")
                    if (meta.isNotBlank()) SmallNote(meta, Modifier.padding(top = 4.dp))
                    SmallNote(r.note, Modifier.padding(top = 2.dp))
                }
            }
        }
    }
}

@Composable
private fun FactRow(icon: ImageVector, label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Bubble(icon, size = 34.dp)
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
    }
}
