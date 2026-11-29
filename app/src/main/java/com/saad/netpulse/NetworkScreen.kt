package com.saad.netpulse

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
    val hist = remember { mutableStateListOf<Int>() }

    LaunchedEffect(Unit) {
        var n = 0
        while (true) {
            val s = withContext(Dispatchers.IO) {
                Snap(NetInfo.readCells(ctx), NetInfo.wifiKv(ctx), NetInfo.connKv(ctx), NetInfo.sims(ctx),
                    NetInfo.telephonyKv(ctx), if (n % 4 == 0) NetInfo.wifiScan(ctx) else (snap?.scan ?: emptyList()))
            }
            n++
            snap = s
            s.cells.firstOrNull { it.registered }?.rsrp?.let {
                hist.add(it)
                while (hist.size > 90) hist.removeAt(0)
            }
            delay(2500)
        }
    }

    val s = snap
    LazyColumn(Modifier.fillMaxWidth()) {
        item { PermissionCard() }
        if (s == null) {
            item { NCard { Text(L.t("Reading network…", "নেটওয়ার্ক পড়া হচ্ছে…")) } }
        } else {
            if (s.cells.isEmpty()) {
                item { NCard { Text(L.t("No cell info. Grant Location + Phone permission and make sure mobile data/SIM is active.", "সেল তথ্য নেই। Location + Phone permission দিন এবং SIM সক্রিয় আছে কিনা দেখুন।"), fontSize = 13.sp) } }
            }
            items(s.cells.filter { it.registered }) { CellCard(it) }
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
                                Text("${it.title} ${it.band.ifEmpty { it.tech }}  PCI ${it.pci ?: "-"}", fontSize = 12.sp)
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
                        Title(L.t("Nearby Wi-Fi", "আশেপাশের Wi-Fi"))
                        s.scan.take(30).forEach {
                            Column(Modifier.padding(vertical = 3.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(it.ssid, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                    Text("${it.level} dBm", fontSize = 13.sp, color = rsrpColor(it.level - 0))
                                }
                                Text("ch ${it.chan} · ${it.freq} MHz · ${it.sec} · ${it.bssid}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CellCard(c: CellRow) {
    NCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(c.title.uppercase(), fontSize = 22.sp, fontWeight = FontWeight.Bold)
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
    }
}
