package com.saad.netpulse

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private class Snap(
    val cells: List<CellRow>, val wifi: List<Pair<String, String>>, val conn: List<Pair<String, String>>,
    val sims: List<String>, val tel: List<Pair<String, String>>, val scan: List<WifiRow>
)

fun rsrpColor(v: Int?): Color = when {
    v == null -> Color.Unspecified
    v >= -90 -> Color(0xFF2E9E4F)
    v >= -105 -> Color(0xFFE0A100)
    else -> Color(0xFFE5483B)
}

@Composable
fun NetworkScreen() {
    val ctx = LocalContext.current
    var snap by remember { mutableStateOf<Snap?>(null) }
    var towers by remember { mutableStateOf(mapOf<String, TowerRow>()) }
    var loc by remember { mutableStateOf<android.location.Location?>(null) }
    var events by remember { mutableStateOf(listOf<Pair<Long, String>>()) }
    val hist = remember { mutableStateListOf<Int>() }

    // Fast loop: live radio + Wi-Fi + connection (about once a second)
    LaunchedEffect(Unit) {
        var n = 0
        while (true) {
            val prevScan = snap?.scan ?: emptyList()
            val s = withContext(Dispatchers.IO) {
                Snap(NetInfo.readCells(ctx), NetInfo.wifiKv(ctx), NetInfo.connKv(ctx), NetInfo.sims(ctx),
                    NetInfo.telephonyKv(ctx), if (n % 5 == 0) NetInfo.wifiScan(ctx) else prevScan)
            }
            n++
            snap = s
            s.cells.firstOrNull { it.registered }?.rsrp?.let {
                hist.add(it)
                while (hist.size > 120) hist.removeAt(0)
            }
            delay(600)
        }
    }

    // Slow loop: my location, tower positions, events
    LaunchedEffect(Unit) {
        while (true) {
            val res = withContext(Dispatchers.IO) {
                val l = Towers.myLocation(ctx, true)
                val m = HashMap<String, TowerRow>()
                for (c in (snap?.cells ?: emptyList()).filter { it.registered }) {
                    val known = Towers.lookup(ctx, c)
                    if (known != null) m[Towers.key(c)] = known
                    else {
                        if (l != null) Towers.learn(ctx, c, l)
                        Towers.learned(ctx, c)?.let { m[Towers.key(c)] = it }
                    }
                }
                Triple(l, m, Db.get(ctx).events(25))
            }
            loc = res.first
            towers = res.second
            events = res.third
            delay(15_000)
        }
    }

    val s = snap
    LazyColumn(Modifier.fillMaxWidth()) {
        item { PermissionCard() }
        if (s == null) {
            item { NCard { Text(L.t("Reading network…", "নেটওয়ার্ক পড়া হচ্ছে…")) } }
        } else {
            if (s.cells.isEmpty()) {
                item { NCard { Text(L.t("No cell info. Grant Location + Phone permission and make sure a SIM is active.", "সেল তথ্য নেই। Location + Phone permission দিন এবং SIM সক্রিয় আছে কিনা দেখুন।"), fontSize = 13.sp) } }
            }
            items(s.cells.filter { it.registered }) { c ->
                CellCard(c, towers[Towers.key(c)], loc)
            }
            if (hist.size > 1) {
                item {
                    NCard {
                        Title(L.t("Signal history (RSRP)", "সিগন্যাল হিস্ট্রি (RSRP)"))
                        LineChart(hist.toList(), MaterialTheme.colorScheme.primary)
                        Text("${hist.last()} dBm · ${NetInfo.quality(hist.last())}", fontSize = 13.sp)
                    }
                }
            }
            val neigh = s.cells.filter { !it.registered }
            if (neigh.isNotEmpty()) {
                item {
                    NCard {
                        Title(L.t("Neighbour cells", "পাশের সেল"))
                        neigh.forEach {
                            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${it.sim} ${it.title} ${it.band.ifEmpty { it.tech }}  PCI ${it.pci ?: "-"}", fontSize = 12.sp)
                                Text("${it.rsrp ?: it.rssi ?: "-"} dBm", fontSize = 12.sp, color = rsrpColor(it.rsrp ?: it.rssi))
                            }
                        }
                    }
                }
            }
            if (s.sims.isNotEmpty() || s.tel.isNotEmpty()) {
                item {
                    NCard {
                        Title(L.t("SIM & radio", "SIM ও রেডিও"))
                        s.sims.forEach { Text(it, fontSize = 13.sp, modifier = Modifier.padding(vertical = 2.dp)) }
                        if (s.sims.isNotEmpty()) Spacer(Modifier.height(6.dp))
                        s.tel.forEach { KvRow(it.first, it.second) }
                    }
                }
            }
            item {
                NCard {
                    Title("Wi-Fi")
                    s.wifi.forEach { KvRow(it.first, it.second) }
                }
            }
            item {
                NCard {
                    Title(L.t("Connection", "সংযোগ"))
                    s.conn.forEach { KvRow(it.first, it.second) }
                }
            }
            if (s.scan.isNotEmpty()) {
                item {
                    NCard {
                        Title(L.t("2.4 GHz channel crowding", "২.৪ GHz চ্যানেল ভিড়"))
                        val bk = (1..13).map { ch -> Bk("$ch", 0L, s.scan.count { it.chan == ch && it.freq < 3000 }.toLong()) }
                        StackedBars(bk, fmt = { it.toString() }, small = null)
                        Text(L.t("Fewer networks on a channel = less interference. Pick the emptiest of 1, 6, 11 for your router.", "যে চ্যানেলে কম নেটওয়ার্ক সেটাই ভালো। রাউটারের জন্য ১, ৬, ১১-এর মধ্যে ফাঁকা চ্যানেল বাছুন।"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                item {
                    NCard {
                        Title(L.t("Nearby Wi-Fi", "আশেপাশের Wi-Fi"))
                        s.scan.take(30).forEach {
                            Column(Modifier.padding(vertical = 3.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(it.ssid, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                    Text("${it.level} dBm", fontSize = 13.sp, color = rsrpColor(it.level))
                                }
                                Text("ch ${it.chan} · ${it.freq} MHz · ${it.sec} · ${it.bssid}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            if (events.isNotEmpty()) {
                item {
                    NCard {
                        Title(L.t("Connection events", "সংযোগের ঘটনা"))
                        events.forEach {
                            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(it.second, fontSize = 12.sp)
                                Text(fmtTime12(it.first), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
        item { DevFooter() }
    }
}

@Composable
fun GenChip(tech: String) {
    val (txt, col) = when {
        tech.startsWith("5G") -> "5G" to Color(0xFF9C27B0)
        tech.startsWith("4G") -> "4G" to Color(0xFF2E9E4F)
        tech.startsWith("3G") -> "3G" to Color(0xFFFB8C00)
        tech.startsWith("2G") -> "2G" to Color(0xFFE5483B)
        else -> tech to Color.Gray
    }
    androidx.compose.foundation.layout.Box(
        Modifier.background(col.copy(alpha = 0.18f), androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
            .border(1.dp, col, androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) { Text(txt, color = col, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
}

@Composable
fun CellCard(c: CellRow, tower: TowerRow?, loc: android.location.Location?) {
    NCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GenChip(c.tech)
                Text((if (c.sim.isNotEmpty()) c.sim + " · " else "") + c.title.uppercase(), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Text(c.plmn, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(listOf(c.tech, c.band, c.freq, c.bw).filter { it.isNotEmpty() && it != "-" }.joinToString("  |  "), fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f).padding(end = 10.dp)) {
                KvRow("CI", c.ci)
                KvRow("eNb:CID", c.enb)
                KvRow("TAC", c.tac)
                KvRow("PCI", c.pci?.toString() ?: "-")
                KvRow("BW", c.bw)
            }
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                KvRow("CHAN", c.chan)
                KvRow("RSSI", c.rssi?.let { "$it dBm" } ?: "-")
                KvRow("RSRP", c.rsrp?.let { "$it dBm" } ?: "-", rsrpColor(c.rsrp))
                KvRow("RSRQ", c.rsrq?.let { "$it dB" } ?: "-")
                KvRow("SNR", c.snr?.let { "$it dB" } ?: "-")
            }
        }
        Text(NetInfo.quality(c.rsrp ?: c.rssi), fontSize = 13.sp, color = rsrpColor(c.rsrp ?: c.rssi), fontWeight = FontWeight.Medium)
        val est = Towers.estimateM(c)
        if (tower != null && loc != null) {
            val d = Towers.distanceM(loc.latitude, loc.longitude, tower.lat, tower.lon)
            val dir = Towers.direction(loc.latitude, loc.longitude, tower.lat, tower.lon)
            Text("${L.t("Tower", "টাওয়ার")}: ${Towers.fmtDist(d)} $dir  (${tower.src})", fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 4.dp))
        } else if (c.taM != null) {
            Text("${L.t("Tower", "টাওয়ার")}: ~${Towers.fmtDist(c.taM.toDouble())}  (${L.t("timing advance", "টাইমিং অ্যাডভান্স")})", fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 4.dp))
        } else if (est != null) {
            Text("${L.t("Tower", "টাওয়ার")}: ~${Towers.fmtDist(est)}  (${L.t("from signal, rough", "সিগন্যাল থেকে, মোটামুটি")})", fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 4.dp))
        }
        if (est != null && (tower != null || c.taM != null)) {
            Text("${L.t("Signal-based estimate", "সিগন্যাল অনুযায়ী আনুমানিক")}: ~${Towers.fmtDist(est)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (tower == null) {
            Text(L.t("Moving around teaches the app the exact tower direction automatically.", "ঘোরাফেরা করলে অ্যাপ নিজে টাওয়ারের দিক শিখে নেবে।"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
