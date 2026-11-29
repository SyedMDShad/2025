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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun ToolsScreen() {
    LazyColumn(Modifier.fillMaxWidth()) {
        item { SpeedTestCard() }
        item { RunnerCard(L.t("Public IP / ISP", "পাবলিক IP / ISP"), null) { _, e -> NetTools.publicIp(e) } }
        item { RunnerCard(L.t("Latency (TCP, jitter, loss)", "ল্যাটেন্সি (TCP)"), "1.1.1.1") { h, e -> NetTools.tcpLatency(h, e) } }
        item { RunnerCard("Ping (ICMP)", "8.8.8.8") { h, e -> NetTools.ping(h, e) } }
        item { RunnerCard("Traceroute", "google.com") { h, e -> NetTools.traceroute(h, e) } }
        item { RunnerCard("DNS lookup", "google.com") { h, e -> NetTools.dns(h, e) } }
        item { RunnerCard(L.t("Port check (host:port)", "পোর্ট চেক (host:port)"), "google.com:443") { h, e -> NetTools.port(h, e) } }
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
fun SpeedTestCard() {
    var dur by remember { mutableIntStateOf(8) }
    var status by remember { mutableStateOf("") }
    var dl by remember { mutableStateOf(0.0) }
    var ul by remember { mutableStateOf(0.0) }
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
        Text("${String.format(Locale.US, "%.2f", dl / 8)} MB/s  ·  ${String.format(Locale.US, "%.2f", ul / 8)} MB/s", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(status, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        Text("${L.t("Data used", "ডেটা খরচ")}: ${fmtBytes(used)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(5, 8, 12).forEach { SelChip("${it}s", dur == it) { dur = it } }
        }
        Button(enabled = !busy, modifier = Modifier.padding(top = 6.dp), onClick = {
            busy = true; dl = 0.0; ul = 0.0; used = 0L
            scope.launch {
                var lastPost = 0L
                var base = 0L
                try {
                    handler.post { status = L.t("Testing download…", "ডাউনলোড টেস্ট…") }
                    val d = NetTools.download(dur) { mbps, b ->
                        val now = System.nanoTime()
                        if (now - lastPost > 200_000_000L) { lastPost = now; handler.post { dl = mbps; used = b } }
                    }
                    base = used
                    handler.post { dl = d; status = L.t("Testing upload…", "আপলোড টেস্ট…") }
                    val u = NetTools.upload(dur) { mbps, b ->
                        val now = System.nanoTime()
                        if (now - lastPost > 200_000_000L) { lastPost = now; handler.post { ul = mbps; used = base + b } }
                    }
                    handler.post { ul = u; status = L.t("Done (server: Cloudflare)", "শেষ (সার্ভার: Cloudflare)") }
                } catch (t: Throwable) {
                    handler.post { status = "Error: ${t.message}" }
                } finally {
                    handler.post { busy = false }
                }
            }
        }) { Text(if (busy) "…" else L.t("Start", "শুরু")) }
    }
}
