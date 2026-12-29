package bd.shad.cctv

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bd.shad.look.well
import kotlinx.coroutines.delay

@SuppressLint("BatteryLife")
@Composable
fun ShareScreen() {
    val ctx = LocalContext.current
    var code by remember { mutableStateOf(Store.shareCode()) }
    var newCode by remember { mutableStateOf(false) }
    val on = Store.shareOn.value
    val pm = ctx.getSystemService(PowerManager::class.java)
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1500); tick++ } }
    val freeToRun = remember(tick) { pm?.isIgnoringBatteryOptimizations(ctx.packageName) == true }
    var shareFlow by remember { mutableStateOf(false) }
    if (shareFlow) KeepAliveFlow(all = true) { shareFlow = false }
    PageColumn {
        TopBar("Share this place", sub = "This phone stays at the recorder", onBack = { Nav.back() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Glass(Modifier.fillMaxWidth()) {
                SwitchRow("Sharing", if (on) "On. Keep this phone on the recorder's Wi-Fi and charging" else "Off", on) { v ->
                    Store.setShare(v)
                    if (v) { ShareService.start(ctx); if (!Store.keepAlive.value) Store.setKeepAlive(true); shareFlow = true } else ShareService.stop(ctx)
                }
            }
            if (on) {
                SectionTitle("Right now")
                Glass(Modifier.fillMaxWidth(), pad = 8) {
                    val d = ShareState.dvrs.value
                    if (d.isEmpty()) Box(Modifier.padding(10.dp)) { InfoLine("Looking for the recorder on this Wi-Fi…") }
                    for (t in d) RowItem(Icons.Rounded.Videocam, t.name.ifBlank { t.model }, "${t.model} · ${t.serial} · ${t.ip}")
                    RowItem(Icons.Rounded.Link, if (ShareState.viewers.intValue > 0) "Your phone is connected" else "No phone connected",
                        when {
                            ShareState.streams.intValue > 0 -> "${ShareState.streams.intValue} open video or data connections"
                            ShareState.viewers.intValue > 0 -> null
                            ShareState.trouble.value.isNotEmpty() -> ShareState.trouble.value + " It tries again by itself."
                            else -> "Ready. It joins when CCTV is open on your phone"
                        }, tint = Cyan)
                }
            }
            SectionTitle("Link code")
            Glass(Modifier.fillMaxWidth()) {
                InfoLine("Type this code on your own phone (Settings, Connection, Pair a sharing phone). Anyone with the code can watch, so send it only to yourself.")
                Gap(12)
                Text(code.split("-").chunked(3).joinToString("\n") { it.joinToString("-") }, color = Lime, fontSize = 20.sp, lineHeight = 30.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().well(18.dp).padding(14.dp))
                Gap(12)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton("Copy", Modifier.weight(1f), Icons.Rounded.ContentCopy) { ctx.copyText("CCTV code", code) }
                    GhostButton("Send", Modifier.weight(1f), Icons.Rounded.Share) {
                        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, code), "Send the code").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
                Gap(10)
                GhostButton("Make a new code", Modifier.fillMaxWidth(), Icons.Rounded.Refresh, color = InkSoft) { newCode = true }
            }
            if (on) {
                SectionTitle("Keep sharing on all day")
                Glass(Modifier.fillMaxWidth(), pad = 8) {
                    Box(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        InfoLine("Sharing keeps running when you leave the app, comes back if the app is swiped away, and turns on again after the phone restarts. Some phones still stop apps to save battery, so allow these once.")
                    }
                    RowItem(Icons.Rounded.BatteryChargingFull, if (freeToRun) "Battery: no limits (done)" else "Battery: allow running in background",
                        if (freeToRun) null else "Tap, then choose Allow", tint = if (freeToRun) Good else Amber, onClick = {
                            runCatching { ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + ctx.packageName))) }
                                .onFailure { KeepAlive.openAppInfo(ctx) }
                        })
                    if (KeepAlive.autoStart(ctx) != null) RowItem(Icons.Rounded.Refresh, "Autostart: turn on for CCTV",
                        "Needed on Xiaomi, Redmi, POCO, Oppo, Realme, Vivo and Huawei phones", tint = Amber, onClick = {
                            runCatching { ctx.startActivity(KeepAlive.autoStart(ctx)!!) }.onFailure { KeepAlive.openAppInfo(ctx) }
                        })
                    RowItem(Icons.Rounded.Link, "App settings", "Battery saver: choose No restrictions or Unrestricted", tint = Cyan, onClick = { KeepAlive.openAppInfo(ctx) })
                }
            }
            Gap(12)
            InfoLine("How it works: this phone only makes outgoing, encrypted connections. Your paired phone and this one meet through a free message service (ntfy.sh) using sealed notes, then the video goes straight between the two phones. When a network blocks that, it goes over the free servers of iroh, sealed from phone to phone (Settings, Connection turns that off). No port forwarding and no account.", InkDim)
            Gap(30)
        }
    }
    if (newCode) AlertDialog(onDismissRequest = { newCode = false }, containerColor = NightHi,
        title = { Text("Make a new code?", color = Ink) },
        text = { InfoLine("Phones paired with the old code stop working until you type the new code on them.") },
        confirmButton = { TextButton(onClick = {
            code = Store.newShareCode(); newCode = false
            if (Store.shareOn.value) ShareService.restart(ctx)
        }) { Text("New code", color = Lime) } },
        dismissButton = { TextButton(onClick = { newCode = false }) { Text("Cancel", color = InkSoft) } })
}
