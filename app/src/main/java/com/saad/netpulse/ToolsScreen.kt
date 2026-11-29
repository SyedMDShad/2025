package com.saad.netpulse

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun ToolsScreen() {
    val ctx = LocalContext.current
    var hist by remember { mutableStateOf(listOf<SpeedRow>()) }
    var histTick by remember { mutableStateOf(0) }
    var more by remember { mutableStateOf(false) }
    LaunchedEffect(histTick) { hist = withContext(Dispatchers.IO) { Db.get(ctx).speeds(40) } }
    LazyColumn(Modifier.fillMaxWidth()) {
        item { IpCard() }
        item { SpeedTestCard { histTick++ } }
        item { ToolSettingsCard() }
        item { QualityCard(histTick) }
        item { HistoryCard(hist) { histTick++ } }
        item { ServicesCard() }
        item {
            NCard(Modifier.clickable { more = !more }) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Title(L.t("More tools (IP, ping, traceroute, DNS, port)", "আরও টুল (IP, ping, traceroute, DNS, port)"))
                    Text(if (more) "▾" else "▸", fontSize = 16.sp)
                }
            }
        }
        if (more) {
            item { RunnerCard(L.t("Public IP / ISP", "পাবলিক IP / ISP"), null) { _, e -> NetTools.publicIp(e) } }
            item { RunnerCard(L.t("Latency (TCP, jitter, loss)", "ল্যাটেন্সি (TCP)"), "1.1.1.1") { h, e -> NetTools.tcpLatency(h, e) } }
            item { RunnerCard("Ping (ICMP)", "8.8.8.8") { h, e -> NetTools.ping(h, Prefs.i(ctx, "pingN", 5), e) } }
            item { RunnerCard("Traceroute", "google.com") { h, e -> NetTools.traceroute(h, Prefs.i(ctx, "hops", 24), e) } }
            item { RunnerCard("DNS lookup", "google.com") { h, e -> NetTools.dns(h, e) } }
            item { RunnerCard(L.t("Port check (host:port)", "পোর্ট চেক (host:port)"), "google.com:443") { h, e -> NetTools.port(h, e) } }
        }
        item { DevFooter() }
    }
}

@Composable
fun IpCard() {
    val ctx = LocalContext.current
    var info by remember { mutableStateOf<FullTest.IpInfo?>(null) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    NCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Title(L.t("IP & location", "IP ও লোকেশন"))
            Button(enabled = !busy, onClick = {
                busy = true; failed = false
                scope.launch {
                    val r = withContext(Dispatchers.IO) { FullTest.ipInfo(ctx) }
                    info = r; failed = r.ip.isEmpty(); busy = false
                }
            }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
                Text(if (busy) "…" else L.t("Check", "চেক"), fontSize = 13.sp)
            }
        }
        val i = info
        if (i != null && !failed) {
            KvRow("IP", i.ip)
            KvRow("ISP", i.isp.ifEmpty { "-" })
            KvRow(L.t("Location", "লোকেশন"), i.loc.ifEmpty { "-" })
            KvRow("VPN", if (i.link.vpn) L.t("Yes", "হ্যাঁ") else L.t("No", "না"), if (i.link.vpn) Color(0xFFE0A100) else Color(0xFF2E9E4F))
            KvRow(L.t("Connection", "সংযোগ"), i.link.label)
        } else if (failed) {
            Text(L.t("Could not get IP (no internet?)", "IP পাওয়া যায়নি (ইন্টারনেট নেই?)"), fontSize = 13.sp)
        } else {
            Text(L.t("Also runs automatically inside the full speed test.", "ফুল স্পিড টেস্টের ভেতরেও অটো চলে।"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun HistoryCard(hist: List<SpeedRow>, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(-1L) }
    NCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Title(L.t("Speed test history", "স্পিড টেস্ট ইতিহাস"))
            if (hist.isNotEmpty()) {
                Text(L.t("Delete all", "সব মুছুন"), fontSize = 11.sp, color = Color(0xFFE5483B), modifier = Modifier.clickable {
                    scope.launch(Dispatchers.IO) { Db.get(ctx).clearSpeeds(); withContext(Dispatchers.Main) { onChanged() } }
                })
            }
        }
        if (hist.isEmpty()) Text(L.t("No tests yet.", "এখনো কোনো টেস্ট নেই।"), fontSize = 13.sp)
        hist.forEach { r ->
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { open = if (open == r.id) -1L else r.id }) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("↓ ${fmtMbps(r.down)}   ↑ ${fmtMbps(r.up)}   ${r.ping} ms", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text(fmtTime12(r.ts) + "  ·  " + r.link.ifEmpty { r.net } + (if (r.gen.isNotEmpty()) "  ·  ${r.gen}" else ""), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (r.ip.isNotEmpty() || r.loc.isNotEmpty()) {
                            Text(r.loc + "  ·  " + (if (r.vpn) "VPN" else "No VPN"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    androidx.compose.material3.Icon(
                        androidx.compose.material.icons.Icons.Filled.Close, contentDescription = "Delete",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp).clickable {
                            scope.launch(Dispatchers.IO) { Db.get(ctx).deleteSpeed(r.id); withContext(Dispatchers.Main) { onChanged() } }
                        }
                    )
                }
                if (open == r.id) {
                    Column(Modifier.padding(top = 4.dp)) {
                        KvRow("IP", r.ip.ifEmpty { "-" })
                        KvRow("ISP", r.isp.ifEmpty { "-" })
                        KvRow(L.t("Speed", "স্পিড"), "${fmtMBs(r.down)} ↓  ${fmtMBs(r.up)} ↑")
                        KvRow("Jitter / loss", "${r.jitter} ms / ${r.loss}%")
                        KvRow("DNS", "${r.dns} ms")
                        KvRow("Hops", "${r.hops}")
                        KvRow(L.t("Services OK", "সার্ভিস OK"), r.svc.ifEmpty { "-" })
                        KvRow(L.t("Data used", "ডেটা খরচ"), fmtBytes(r.used))
                    }
                }
            }
        }
    }
}

@Composable
fun ToolSettingsCard() {
    val ctx = LocalContext.current
    var openS by remember { mutableStateOf(false) }
    var srv by remember { mutableStateOf(Prefs.s(ctx, "srv", "auto")) }
    var dur by remember { mutableStateOf(Prefs.i(ctx, "dur", 10)) }
    var streams by remember { mutableStateOf(Prefs.i(ctx, "streams", 4)) }
    var cap by remember { mutableStateOf(Prefs.i(ctx, "capMb", 0)) }
    var pingN by remember { mutableStateOf(Prefs.i(ctx, "pingN", 5)) }
    var hops by remember { mutableStateOf(Prefs.i(ctx, "hops", 24)) }
    NCard(Modifier.clickable { openS = !openS }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Title(L.t("Test settings", "টেস্ট সেটিংস"))
            Text(if (openS) "▾" else "▸", fontSize = 16.sp)
        }
        Text("${dur}s · $streams ${L.t("streams", "স্ট্রিম")} · ping $pingN · ${hops} hops · " + if (cap == 0) L.t("no cap", "ক্যাপ নেই") else "$cap MB", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (openS) NCard {
        Text(L.t("Test duration (seconds)", "টেস্টের সময় (সেকেন্ড)"), fontSize = 12.sp)
        ChipRow(listOf(5, 10, 15, 30).map { "$it" to "${it}s" }, "$dur") { dur = it.toInt(); Prefs.put(ctx, "dur", dur) }
        Text(L.t("Test server", "টেস্ট সার্ভার"), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        ChipRow(listOf("auto" to "Auto", "fast" to "Fast.com", "cf" to "Cloudflare", "other" to L.t("Others", "অন্যান্য")), srv) { srv = it; Prefs.put(ctx, "srv", it) }
        Text(L.t("Parallel streams", "প্যারালাল স্ট্রিম"), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        ChipRow(listOf(1, 2, 4, 8).map { "$it" to "$it" }, "$streams") { streams = it.toInt(); Prefs.put(ctx, "streams", streams) }
        Text(L.t("Data cap per test direction", "প্রতি টেস্টে ডেটা ক্যাপ"), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        ChipRow(listOf("0" to L.t("No cap", "ক্যাপ নেই"), "25" to "25 MB", "50" to "50 MB", "100" to "100 MB"), "$cap") { cap = it.toInt(); Prefs.put(ctx, "capMb", cap) }
        Text(L.t("Ping count", "Ping সংখ্যা"), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        ChipRow(listOf(5, 10, 20).map { "$it" to "$it" }, "$pingN") { pingN = it.toInt(); Prefs.put(ctx, "pingN", pingN) }
        Text(L.t("Traceroute max hops", "Traceroute সর্বোচ্চ hop"), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        ChipRow(listOf(15, 24, 30).map { "$it" to "$it" }, "$hops") { hops = it.toInt(); Prefs.put(ctx, "hops", hops) }
    }
}

@Composable
fun RunnerCard(title: String, default: String?, run: suspend (String, (String) -> Unit) -> Unit) {
    var host by remember { mutableStateOf(default ?: "") }
    var out by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val handler = remember { Handler(Looper.getMainLooper()) }
    NCard {
        Title(title)
        if (default != null) {
            OutlinedTextField(value = host, onValueChange = { host = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        Button(enabled = !busy, modifier = Modifier.padding(top = 6.dp), onClick = {
            busy = true
            out = ""
            scope.launch {
                try {
                    run(host.trim()) { line -> handler.post { out += line + "\n" } }
                } finally {
                    handler.post { busy = false }
                }
            }
        }) { Text(if (busy) "…" else L.t("Run", "চালান")) }
        if (out.isNotEmpty()) {
            Text(out.trim(), fontFamily = FontFamily.Monospace, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
fun SpeedTestCard(onSaved: () -> Unit) {
    val ctx = LocalContext.current
    var status by remember { mutableStateOf("") }
    var steps by remember { mutableStateOf(listOf<String>()) }
    var dl by remember { mutableStateOf(0.0) }
    var ul by remember { mutableStateOf(0.0) }
    var pg by remember { mutableStateOf(0) }
    var used by remember { mutableStateOf(0L) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val handler = remember { Handler(Looper.getMainLooper()) }
    NCard {
        Title(L.t("Speed test (runs everything)", "স্পিড টেস্ট (সব কিছু চলবে)"))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("↓ ${fmtMbps(dl)}", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(fmtMBs(dl), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                Text("↑ ${fmtMbps(ul)}", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(fmtMBs(ul), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text("ping $pg ms  ·  ${L.t("Data used", "ডেটা খরচ")}: ${fmtBytes(used)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (status.isNotEmpty()) Text(status, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        steps.forEach { Text("✓ $it", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Button(enabled = !busy, modifier = Modifier.padding(top = 6.dp), onClick = {
            busy = true; dl = 0.0; ul = 0.0; used = 0L; pg = 0; steps = emptyList()
            scope.launch {
                try {
                    val r = FullTest.runAll(ctx,
                        step = { s -> handler.post { status = s } },
                        done = { s -> handler.post { steps = steps + s } },
                        liveDown = { m, b -> handler.post { dl = m; used = b } },
                        liveUp = { m, b -> handler.post { ul = m; used = b } },
                        pingOut = { p -> handler.post { pg = p } })
                    Prefs.put(ctx, "lastDl", (r.down * 100).toLong())
                    Prefs.put(ctx, "lastUl", (r.up * 100).toLong())
                    Prefs.put(ctx, "lastPing", r.ping.toLong())
                    withContext(Dispatchers.IO) { Db.get(ctx).addSpeed(r) }
                    handler.post { status = L.t("Done · saved to history", "শেষ · ইতিহাসে সেভ হয়েছে"); onSaved() }
                } catch (t: Throwable) {
                    handler.post { status = "Error: ${t.message}" }
                } finally {
                    handler.post { busy = false }
                }
            }
        }) { Text(if (busy) "…" else L.t("Start full test", "ফুল টেস্ট শুরু")) }
    }
}

private fun mark(ok: Boolean) = if (ok) "✓" else "✗"

@Composable
fun QualityCard(tick: Int) {
    val ctx = LocalContext.current
    val dl = Prefs.l(ctx, "lastDl", 0L) / 100.0
    val ul = Prefs.l(ctx, "lastUl", 0L) / 100.0
    val ping = Prefs.l(ctx, "lastPing", 0L).toInt()
    NCard {
        Title(L.t("What can your speed do?", "আপনার স্পিডে কী চলবে?"))
        if (dl <= 0.0) {
            Text(L.t("Run the speed test first.", "আগে স্পিড টেস্ট চালান।"), fontSize = 13.sp)
        } else {
            val yt = listOf("144p" to 0.3, "240p" to 0.5, "360p" to 1.0, "480p" to 2.5, "720p" to 5.0, "1080p" to 8.0, "1440p" to 16.0, "4K" to 35.0)
            val best = yt.lastOrNull { it.second <= dl * 0.7 }?.first ?: "—"
            val live = listOf("480p" to 3.0, "720p" to 5.0, "1080p" to 9.0).lastOrNull { it.second <= ul * 0.7 }?.first ?: "—"
            KvRow("YouTube", L.t("up to $best", "সর্বোচ্চ $best"))
            KvRow("Facebook / Instagram video", if (dl >= 5) "HD" else if (dl >= 2) "SD" else L.t("low", "কম"))
            KvRow(L.t("Live streaming (upload)", "লাইভ স্ট্রিমিং (আপলোড)"), live)
            KvRow(L.t("Video call (WhatsApp / Messenger)", "ভিডিও কল (WhatsApp / Messenger)"), mark(dl >= 2 && ul >= 1.5 && ping < 200))
            KvRow(L.t("Online games (ping)", "অনলাইন গেম (ping)"), "$ping ms " + if (ping in 1..60) "✓" else if (ping in 61..120) "~" else "✗")
            Text(L.t("Estimates based on your last test.", "শেষ টেস্টের উপর ভিত্তি করে আনুমানিক।"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

val services = listOf(
    "Facebook" to "www.facebook.com", "Instagram" to "www.instagram.com", "WhatsApp" to "web.whatsapp.com",
    "YouTube" to "www.youtube.com", "YouTube video CDN" to "i.ytimg.com", "TikTok" to "www.tiktok.com",
    "X / Twitter" to "x.com", "Telegram" to "telegram.org", "Google" to "www.google.com",
    "Cloudflare" to "www.cloudflare.com", "GitHub" to "github.com"
)

@Composable
fun ServicesCard() {
    var res by remember { mutableStateOf(listOf<NetTools.SvcResult>()) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    NCard {
        Title(L.t("Facebook / YouTube / app reachability", "Facebook / YouTube / অ্যাপ রিচেবিলিটি"))
        Text(L.t("Checks DNS and HTTPS response time for popular services, so you can see which one is slow or blocked.", "জনপ্রিয় সার্ভিসের DNS ও HTTPS সময় মাপে, কোনটা ধীর বা ব্লক দেখা যায়।"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(enabled = !busy, modifier = Modifier.padding(top = 6.dp), onClick = {
            busy = true
            scope.launch {
                try {
                    res = coroutineScope { services.map { (n, h) -> async { NetTools.checkService(n, h) } }.awaitAll() }
                } finally {
                    busy = false
                }
            }
        }) { Text(if (busy) "…" else L.t("Check now", "এখন চেক করুন")) }
        res.forEach {
            val color = when {
                it.http < 0 -> Color(0xFFE5483B)
                it.http > 1500 -> Color(0xFFE0A100)
                else -> Color(0xFF2E9E4F)
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(it.name, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Text(
                    if (it.http < 0) (if (it.err.isEmpty()) "failed" else it.err) + (if (it.dns >= 0) " · DNS ${it.dns} ms" else "")
                    else "DNS ${it.dns} ms · HTTPS ${it.http} ms",
                    fontSize = 12.sp, color = color
                )
            }
        }
    }
}
