package com.saad.netpulse

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
    var editCell by remember { mutableStateOf<CellRow?>(null) }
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
                    Towers.lookup(ctx, c)?.let { m[Towers.key(c)] = it }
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
                CellCard(c, towers[Towers.key(c)], loc) { editCell = c }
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
                        StackedBars(bk, fmt = { it.toString() })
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
    }

    editCell?.let { c ->
        var text by remember(c) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { editCell = null },
            title = { Text(L.t("Set tower location", "টাওয়ারের অবস্থান দিন")) },
            text = {
                Column {
                    Text(L.t("Paste coordinates as: lat, lon (e.g. copy from Google Maps).", "এভাবে দিন: lat, lon (Google Maps থেকে কপি করা যায়)।"), fontSize = 12.sp)
                    OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val p = text.split(",", " ").filter { it.isNotBlank() }
                    val la = p.getOrNull(0)?.toDoubleOrNull()
                    val lo = p.getOrNull(1)?.toDoubleOrNull()
                    if (la != null && lo != null) {
                        Db.get(ctx).putTower(Towers.key(c), la, lo, "manual")
                        towers = towers + (Towers.key(c) to TowerRow(la, lo, "manual", System.currentTimeMillis()))
                    }
                    editCell = null
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { editCell = null }) { Text(L.t("Cancel", "বাতিল")) } }
        )
    }
}

@Composable
fun CellCard(c: CellRow, tower: TowerRow?, loc: android.location.Location?, onTap: () -> Unit) {
    NCard(Modifier.clickable { onTap() }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text((if (c.sim.isNotEmpty()) c.sim + " · " else "") + c.title.uppercase(), fontSize = 20.sp, fontWeight = FontWeight.Bold)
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
        if (tower != null && loc != null) {
            val d = Towers.distanceM(loc.latitude, loc.longitude, tower.lat, tower.lon)
            val dir = Towers.direction(loc.latitude, loc.longitude, tower.lat, tower.lon)
            Text("${L.t("Tower", "টাওয়ার")}: ${Towers.fmtDist(d)} $dir  (${tower.src})", fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 4.dp))
        } else if (tower != null) {
            Text(L.t("Tower position known, waiting for your location fix…", "টাওয়ারের অবস্থান জানা, আপনার লোকেশন ফিক্সের অপেক্ষা…"), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        } else {
            Text(L.t("Tower distance: tap to enter lat,lon, or add a free OpenCellID key in Settings.", "টাওয়ারের দূরত্ব: ট্যাপ করে lat,lon দিন, অথবা Settings-এ বিনামূল্যের OpenCellID key দিন।"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        }
        c.taM?.let {
            Text("${L.t("Timing-advance distance", "Timing-advance দূরত্ব")}: ~${Towers.fmtDist(it.toDouble())}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
