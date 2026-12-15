package bd.shad.seba

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

const val BUS_RATE = 2.70
const val BUS_MIN = 10

fun roundHalfUp(x: Double): Int = floor(x + 0.5 + 1e-9).toInt()

/** Fare between two stops of one chart route, the BRTA way: printed fare from the first stop, else km x rate. */
fun chartFare(r: ChartRoute, i: Int, j: Int): Int {
    val a = min(i, j); val b = max(i, j)
    if (a == 0) r.stops[b].fare?.let { return it }
    return max(BUS_MIN, roundHalfUp(abs(r.stops[b].km - r.stops[a].km) * BUS_RATE))
}

data class BusMatch(val route: ChartRoute, val fare: Int, val km: Double)
data class Reach(val stop: String, val bn: String, val fare: Int, val codes: List<String>)

class BusIndex(val bus: Bus) {
    val bn: Map<String, String> = buildMap { bus.chart.forEach { r -> r.stops.forEach { if (it.bn.isNotBlank()) putIfAbsent(it.en, it.bn) } } }
    val stops: List<String> = (bus.chart.flatMap { r -> r.stops.map { it.en } } + bus.routes.flatMap { it.stops })
        .map { it.trim() }.filter { it.isNotBlank() }.distinct().sortedBy { it.lowercase() }

    fun chartMatches(from: String, to: String): List<BusMatch> = bus.chart.mapNotNull { r ->
        val i = r.stops.indexOfFirst { it.en == from }; val j = r.stops.indexOfFirst { it.en == to }
        if (i < 0 || j < 0 || i == j) null else BusMatch(r, chartFare(r, i, j), abs(r.stops[j].km - r.stops[i].km))
    }.sortedWith(compareBy({ it.fare }, { it.route.code }))

    fun companies(from: String, to: String): List<OpRoute> =
        bus.routes.filter { from in it.stops && to in it.stops }.sortedBy { it.name }

    fun reachable(from: String): List<Reach> {
        val best = HashMap<String, Pair<Int, MutableList<String>>>()
        bus.chart.forEach { r ->
            val i = r.stops.indexOfFirst { it.en == from }
            if (i < 0) return@forEach
            r.stops.forEachIndexed { j, s ->
                if (j == i || s.en == from) return@forEachIndexed
                val f = chartFare(r, i, j)
                val cur = best[s.en]
                if (cur == null || f < cur.first) best[s.en] = f to mutableListOf(r.code)
                else if (f == cur.first && r.code !in cur.second) cur.second += r.code
            }
        }
        return best.map { (k, v) -> Reach(k, bn[k] ?: "", v.first, v.second.sorted()) }.sortedBy { it.stop.lowercase() }
    }
}

@Composable
fun BusScreen(data: SebaData) {
    val idx = remember(data) { BusIndex(data.bus) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tab) {
            listOf("Find bus", "All routes", "New system").forEachIndexed { i, t ->
                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) })
            }
        }
        when (tab) {
            0 -> FindBus(idx)
            1 -> AllRoutes(idx)
            else -> NewSystem(data.bus)
        }
    }
}

@Composable
private fun FindBus(idx: BusIndex) {
    val home = idx.bus.home
    var from by rememberSaveable { mutableStateOf(home) }
    var to by rememberSaveable { mutableStateOf("") }
    var picking by remember { mutableStateOf(0) }
    var filter by rememberSaveable { mutableStateOf("") }
    val items = remember(idx) { idx.stops.map { PickItem(it, it, idx.bn[it] ?: "") } }

    fun label(s: String) = if (s.isBlank()) "" else s + (idx.bn[s]?.let { "  ·  $it" } ?: "")

    val matches = remember(from, to, idx) { if (to.isBlank()) emptyList() else idx.chartMatches(from, to) }
    val companies = remember(from, to, idx) { if (to.isBlank()) emptyList() else idx.companies(from, to) }
    val reach = remember(from, idx) { idx.reachable(from) }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    PickBox("From", label(from), "Choose a stop", { picking = 1 })
                    Spacer(Modifier.height(8.dp))
                    PickBox("To", label(to), "Choose where to go", { picking = 2 })
                }
                Column {
                    IconButton(onClick = { if (to.isNotBlank()) { val t = from; from = to; to = t } }) { Icon(Icons.Filled.SwapVert, "Swap") }
                    IconButton(onClick = { from = home; to = "" }) { Icon(Icons.Filled.Home, "From home") }
                }
            }
            Spacer(Modifier.height(8.dp))
            SmallNote(idx.bus.fareRule)
        }
        if (to.isNotBlank()) {
            item { SectionTitle("Official fare (BRTA chart)") }
            if (matches.isEmpty()) {
                item { SmallNote("No route in the official fare chart has both stops. Check the bus companies below, or pick a nearby stop.") }
            }
            items(matches, key = { "m" + it.route.code }) { m ->
                InfoCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Route ${m.route.code}", fontWeight = FontWeight.SemiBold)
                            SmallNote(m.route.name)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Tk ${m.fare}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                            SmallNote(String.format("%.1f km", m.km))
                        }
                    }
                }
            }
            item { SectionTitle("Bus companies that stop at both") }
            if (companies.isEmpty()) item { SmallNote("None found in the company list.") }
            items(companies, key = { "c" + it.name }) { c ->
                InfoCard {
                    Text(c.name + if (c.nameBn.isNotBlank()) "  ·  ${c.nameBn}" else "", fontWeight = FontWeight.SemiBold)
                    SmallNote(c.stops.joinToString("  →  "))
                }
            }
            item { SmallNote("Company list: ${idx.bus.routesSource}. ${idx.bus.notice}", Modifier.padding(vertical = 12.dp)) }
        } else {
            item {
                SectionTitle("From ${from}: ${reach.size} stops with an official fare")
                SearchField(filter, { filter = it }, "Filter stops")
                Spacer(Modifier.height(4.dp))
            }
            val shown = reach.filter { filter.isBlank() || it.stop.contains(filter.trim(), true) || it.bn.contains(filter.trim()) }
            items(shown, key = { "r" + it.stop }) { r ->
                InfoCard(onClick = { to = r.stop }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.stop + if (r.bn.isNotBlank()) "  ·  ${r.bn}" else "")
                            SmallNote("Route " + r.codes.take(4).joinToString(", ") + if (r.codes.size > 4) " +${r.codes.size - 4}" else "")
                        }
                        Text("Tk ${r.fare}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        item { SmallNote("Fares: ${idx.bus.chartSource}", Modifier.padding(vertical = 16.dp)) }
    }

    if (picking != 0) {
        PickerDialog(if (picking == 1) "From" else "To", items, onPick = {
            if (picking == 1) from = it.key else to = it.key
            picking = 0
        }, onDismiss = { picking = 0 })
    }
}

@Composable
private fun AllRoutes(idx: BusIndex) {
    var q by rememberSaveable { mutableStateOf("") }
    var open by rememberSaveable { mutableStateOf("") }
    val list = idx.bus.chart.filter { r ->
        q.isBlank() || r.code.contains(q.trim(), true) || r.name.contains(q.trim(), true) ||
            r.stops.any { it.en.contains(q.trim(), true) || it.bn.contains(q.trim()) }
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            Spacer(Modifier.height(12.dp))
            SearchField(q, { q = it }, "Route number or stop")
            SmallNote("${list.size} routes. Fare shown from the first stop. Tap a route to see every stop.", Modifier.padding(top = 6.dp))
        }
        items(list, key = { it.code }) { r ->
            InfoCard(onClick = { open = if (open == r.code) "" else r.code }) {
                Text("${r.code}  ${r.name}", fontWeight = FontWeight.SemiBold)
                if (r.nameBn.isNotBlank()) SmallNote(r.nameBn)
                if (open == r.code) {
                    Spacer(Modifier.height(6.dp))
                    r.stops.forEachIndexed { i, s ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            Text(s.en + if (s.bn.isNotBlank()) "  ·  ${s.bn}" else "", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Text(String.format("%.1f km", s.km), Modifier.width(70.dp), style = MaterialTheme.typography.bodySmall)
                            Text(if (i == 0) "Start" else "Tk ${chartFare(r, 0, i)}", Modifier.width(64.dp), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
        item { SmallNote(idx.bus.chartSource, Modifier.padding(vertical = 16.dp)) }
    }
}

@Composable
private fun NewSystem(bus: Bus) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            SectionTitle("Company buses since 1 Nov 2026")
            InfoCard { bus.franchiseInfo.forEach { KeyValue(it.label, it.value) } }
            SectionTitle("Routes running now")
        }
        items(bus.franchise, key = { it.name }) { r ->
            InfoCard {
                Text(r.name, fontWeight = FontWeight.SemiBold)
                KeyValue("Company", r.company)
                KeyValue("Bus type", r.type)
                KeyValue("Length", if (r.km.isNotBlank()) "${r.km} km" else "")
                if (r.via.isNotEmpty()) KeyValue("Via", r.via.joinToString(", "))
                SmallNote(r.note)
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}
