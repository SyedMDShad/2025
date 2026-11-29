package com.saad.netpulse

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.Arrangement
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
    LaunchedEffect(histTick) { hist = withContext(Dispatchers.IO) { Db.get(ctx).speeds(15) } }
    LazyColumn(Modifier.fillMaxWidth()) {
        item { ToolSettingsCard() }
        item { SpeedTestCard { histTick++ } }
        item { QualityCard(histTick) }
        item { ServicesCard() }
        item { RunnerCard(L.t("Public IP / ISP", "পাবলিক IP / ISP"), null) { _, e -> NetTools.publicIp(e) } }
        item { RunnerCard(L.t("Latency (TCP, jitter, loss)", "ল্যাটেন্সি (TCP)"), "1.1.1.1") { h, e -> NetTools.tcpLatency(h, e) } }
        item { RunnerCard("Ping (ICMP)", "8.8.8.8") { h, e -> NetTools.ping(h, Prefs.i(ctx, "pingN", 5), e) } }
        item { RunnerCard("Traceroute", "google.com") { h, e -> NetTools.traceroute(h, Prefs.i(ctx, "hops", 24), e) } }
        item { RunnerCard("DNS lookup", "google.com") { h, e -> NetTools.dns(h, e) } }
        item { RunnerCard(L.t("Port check (host:port)", "পোর্ট চেক (host:port)"), "google.com:443") { h, e -> NetTools.port(h, e) } }
        item {
            NCard {
                Title(L.t("Speed test history", "স্পিড টেস্ট ইতিহাস"))
                if (hist.isEmpty()) Text(L.t("No tests yet.", "এখনো কোনো টেস্ট নেই।"), fontSize = 13.sp)
                hist.forEach {
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(fmtTime12(it.ts), fontSize = 12.sp)
                        Text("↓ ${String.format(Locale.US, "%.1f", it.down)}  ↑ ${String.format(Locale.US, "%.1f", it.up)} Mbps  ${it.ping} ms  ${it.net}", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun ToolSettingsCard() {
    val ctx = LocalContext.current
    var dur by remember { mutableStateOf(Prefs.i(ctx, "dur", 8)) }
    var streams by remember { mutableStateOf(Prefs.i(ctx, "streams", 4)) }
    var cap by remember { mutableStateOf(Prefs.i(ctx, "capMb", 0)) }
    var pingN by remember { mutableStateOf(Prefs.i(ctx, "pingN", 5)) }
    var hops by remember { mutableStateOf(Prefs.i(ctx, "hops", 24)) }
    NCard {
        Title(L.t("Tool settings", "টুল সেটিংস"))
        Text(L.t("Test duration (seconds)", "টেস্টের সময় (সেকেন্ড)"), fontSize = 12.sp)
        ChipRow(listOf(5, 8, 12, 20).map { "$it" to "${it}s" }, "$dur") { dur = it.toInt(); Prefs.put(ctx, "dur", dur) }
        Text(L.t("Parallel streams", "প্যারালাল স্ট্রিম"), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        ChipRow(listOf(1, 2, 4, 8).map { "$it" to "$it" }, "$streams") { streams = it.toInt(); Prefs.put(ctx, "streams", streams) }
        Text(L.t("Data cap per test direction", "প্রতি টেস্টে ডেটা ক্যাপ"), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        ChipRow(listOf("0" to L.t("No cap", "ক্যাপ নেই"), "25" to "25 MB", "50" to "50 MB", "100" to "100 MB"), "$cap") { cap = it.toInt(); Prefs.put(ctx, "capMb", cap) }
        Text(L.t("Ping count", "Ping সংখ্যা"), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        ChipRow(listOf(4, 10, 20).map { "$it" to "$it" }, "$pingN") { pingN = it.toInt(); Prefs.put(ctx, "pingN", pingN) }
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
    var dl by remember { mutableStateOf(0.0) }
    var ul by remember { mutableStateOf(0.0) }
    var pg by remember { mutableStateOf(0) }
    var used by remember { mutableStateOf(0L) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val handler = remember { Handler(Looper.getMainLooper()) }
    NCard {
        Title(L.t("Speed test", "স্পিড টেস্ট"))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("↓ ${String.format(Locale.US, "%.1f", dl)} Mbps", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("↑ ${String.format(Locale.US, "%.1f", ul)} Mbps", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        Text("${String.format(Locale.US, "%.0f", dl * 1000 / 8)} KB/s  ·  ${String.format(Locale.US, "%.0f", ul * 1000 / 8)} KB/s  ·  ping $pg ms", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(status, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        Text("${L.t("Data used", "ডেটা খরচ")}: ${fmtBytes(used)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(enabled = !busy, modifier = Modifier.padding(top = 6.dp), onClick = {
            busy = true; dl = 0.0; ul = 0.0; used = 0L; pg = 0
            val dur = Prefs.i(ctx, "dur", 8)
            val streams = Prefs.i(ctx, "streams", 4)
            val cap = Prefs.i(ctx, "capMb", 0) * 1_000_000L
            scope.launch {
                var lastPost = 0L
                var base = 0L
                var d = 0.0
                var u = 0.0
                var ping = 0
                try {
                    handler.post { status = L.t("Measuring latency…", "ল্যাটেন্সি মাপা হচ্ছে…") }
                    ping = NetTools.quickPing("1.1.1.1")
                    handler.post { pg = ping; status = L.t("Testing download…", "ডাউনলোড টেস্ট…") }
                    d = NetTools.download(dur, streams, cap) { mbps, b ->
                        val now = System.nanoTime()
                        if (now - lastPost > 200_000_000L) { lastPost = now; handler.post { dl = mbps; used = b } }
                    }
                    base = used
                    handler.post { dl = d; status = L.t("Testing upload…", "আপলোড টেস্ট…") }
                    u = NetTools.upload(dur, streams, cap) { mbps, b ->
                        val now = System.nanoTime()
                        if (now - lastPost > 200_000_000L) { lastPost = now; handler.post { ul = mbps; used = base + b } }
                    }
                    handler.post { ul = u; status = L.t("Done (server: Cloudflare)", "শেষ (সার্ভার: Cloudflare)") }
                    Prefs.put(ctx, "lastDl", (d * 100).toLong())
                    Prefs.put(ctx, "lastUl", (u * 100).toLong())
                    Prefs.put(ctx, "lastPing", ping.toLong())
                    withContext(Dispatchers.IO) {
                        Db.get(ctx).addSpeed(SpeedRow(System.currentTimeMillis(), d, u, ping, used, NetInfo.connKv(ctx).firstOrNull()?.second ?: ""))
                    }
                    handler.post { onSaved() }
                } catch (t: Throwable) {
                    handler.post { status = "Error: ${t.message}" }
                } finally {
                    handler.post { busy = false }
                }
            }
        }) { Text(if (busy) "…" else L.t("Start", "শুরু")) }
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

private val services = listOf(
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
