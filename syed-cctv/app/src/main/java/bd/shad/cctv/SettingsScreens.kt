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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SettingsScreen(update: UpdateState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var newPw by remember { mutableStateOf("") }
    var unpair by remember { mutableStateOf<Link?>(null) }
    PageColumn {
        TopBar("Settings", onBack = { Nav.back() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            SectionTitle("Recorders")
            Glass(Modifier.fillMaxWidth(), pad = 8) {
                for (s in Store.sites) RowItem(Icons.Rounded.Videocam, s.name, "${s.model} · ${s.serial} · ${s.shownCams().size} cameras",
                    onClick = { Nav.go(Page.Edit(s.serial)) })
                RowItem(Icons.Rounded.Add, "Add recorder on this Wi-Fi", tint = Cyan, onClick = { Nav.go(Page.Add) })
            }

            SectionTitle("Remote access")
            Glass(Modifier.fillMaxWidth(), pad = 8) {
                for (l in Store.links) RowItem(Icons.Rounded.Link, l.name,
                    if (l.serials.isEmpty()) "Paired" else "Shares " + l.serials.joinToString { Store.site(it)?.name ?: it },
                    tint = Cyan) { RoundIcon(Icons.Rounded.LinkOff, "Unpair", { unpair = l }, tint = InkSoft, size = 36) }
                RowItem(Icons.Rounded.Link, "Pair a sharing phone", "Watch, play back and download from far away", tint = Cyan,
                    onClick = { Nav.go(Page.AddRemote) })
                RowItem(Icons.Rounded.WifiTethering, "Share this place", if (Store.shareOn.value) "On. This phone lets your paired phone reach the recorder here."
                    else "Use this phone as the link at the recorder's place", onClick = { Nav.go(Page.Share) }) {
                    if (Store.shareOn.value) Chip("On", Lime)
                }
            }

            SectionTitle("Saved recorder passwords")
            Glass(Modifier.fillMaxWidth()) {
                InfoLine("When you add a recorder, these are tried one by one, slowly, so the recorder doesn't lock. They stay encrypted on this phone.")
                Gap(8)
                for ((i, _) in Store.savedPasswords.withIndex()) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Key, null, tint = Lime)
                        Spacer(Modifier.width(10.dp))
                        Text("Password ${i + 1}   ••••••••", color = Ink, modifier = Modifier.weight(1f))
                        RoundIcon(Icons.Rounded.Delete, "Delete", { Store.removePassword(i) }, tint = InkSoft, size = 34)
                    }
                }
                Gap(6)
                Field(newPw, { newPw = it }, "Add a password", password = true)
                Gap(8)
                GhostButton("Save password", Modifier.fillMaxWidth(), Icons.Rounded.Add) { Store.addPassword(newPw); newPw = "" }
            }

            SectionTitle("App update")
            Glass(Modifier.fillMaxWidth()) {
                val nr = update.newRelease
                if (nr != null) {
                    InfoLine("A new version is ready (build ${nr.build}). Your recorders, passwords and settings stay.", Lime)
                    Gap(10)
                    if (update.progress >= 0f) LinearProgressIndicator(progress = { update.progress }, Modifier.fillMaxWidth(), color = Lime)
                    else SignalButton("Update now", Modifier.fillMaxWidth(), icon = Icons.Rounded.SystemUpdate) { update.install(ctx, scope) }
                } else {
                    InfoLine("Version ${BuildConfig.VERSION_NAME}")
                    Gap(10)
                    GhostButton("Check for updates", Modifier.fillMaxWidth(), Icons.Rounded.Refresh) { update.check(scope, true) }
                }
                if (update.msg.isNotEmpty()) { Gap(8); InfoLine(update.msg) }
            }

            Gap(30)
            Text("Developed by Syed MD Shad", color = InkSoft, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Text("Shad.Linux@Gmail.Com", color = InkDim, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Text("+8801756684429", color = InkDim, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Gap(30)
        }
    }
    unpair?.let { l ->
        AlertDialog(onDismissRequest = { unpair = null }, containerColor = NightHi,
            title = { Text("Unpair ${l.name}?", color = Ink) },
            text = { InfoLine("This phone stops using it to reach recorders from far away.") },
            confirmButton = { TextButton(onClick = { Store.removeLink(l.id); l.serials.forEach { Conn.forget(it); Nav.reach.remove(it) }; unpair = null }) { Text("Unpair", color = LiveRed) } },
            dismissButton = { TextButton(onClick = { unpair = null }) { Text("Cancel", color = InkSoft) } })
    }
}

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
    PageColumn {
        TopBar("Share this place", sub = "This phone stays at the recorder", onBack = { Nav.back() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Glass(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Sharing", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        InfoLine(if (on) "On. Keep this phone on the recorder's Wi-Fi and charging." else "Off")
                    }
                    Switch(on, { v ->
                        Store.setShare(v)
                        if (v) ShareService.start(ctx) else ShareService.stop(ctx)
                    }, colors = SwitchDefaults.colors(checkedThumbColor = Night, checkedTrackColor = Lime))
                }
            }
            if (on) {
                SectionTitle("Right now")
                Glass(Modifier.fillMaxWidth(), pad = 8) {
                    val d = ShareState.dvrs.value
                    if (d.isEmpty()) Box(Modifier.padding(10.dp)) { InfoLine("Looking for the recorder on this Wi-Fi…") }
                    for (t in d) RowItem(Icons.Rounded.Videocam, t.name.ifBlank { t.model }, "${t.model} · ${t.serial} · ${t.ip}")
                    RowItem(Icons.Rounded.Link, if (ShareState.viewers.intValue > 0) "Your phone is connected" else "No phone connected",
                        if (ShareState.streams.intValue > 0) "${ShareState.streams.intValue} open video or data connections" else null, tint = Cyan)
                }
            }
            SectionTitle("Link code")
            Glass(Modifier.fillMaxWidth()) {
                InfoLine("Type this code on your own phone (Settings, Pair a sharing phone). Anyone with the code can watch, so send it only to yourself.")
                Gap(12)
                Text(code.split("-").chunked(3).joinToString("\n") { it.joinToString("-") }, color = Lime, fontSize = 22.sp, lineHeight = 32.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(GlassFill).padding(14.dp))
                Gap(12)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton("Copy", Modifier.weight(1f), Icons.Rounded.ContentCopy) { ctx.copyText("SYED CCTV code", code) }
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
                        if (freeToRun) null else "Tap, then choose Allow", tint = if (freeToRun) Lime else Amber, onClick = {
                            runCatching { ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + ctx.packageName))) }
                                .onFailure { openAppInfo(ctx) }
                        })
                    if (autoStartIntent(ctx) != null) RowItem(Icons.Rounded.Refresh, "Autostart: turn on for SYED CCTV",
                        "Needed on Xiaomi, Redmi, POCO, Oppo, Realme, Vivo and Huawei phones", tint = Amber, onClick = {
                            runCatching { ctx.startActivity(autoStartIntent(ctx)!!) }.onFailure { openAppInfo(ctx) }
                        })
                    RowItem(Icons.Rounded.Link, "App settings", "Battery saver: choose No restrictions or Unrestricted", tint = Cyan, onClick = { openAppInfo(ctx) })
                }
            }
            Gap(12)
            InfoLine("How it works: this phone only makes outgoing, encrypted connections. Your paired phone and this one meet through a free message service (ntfy.sh) using sealed notes, then the video goes straight between the two phones. No port forwarding and no account.", InkDim)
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

@Composable
fun DownloadsScreen() {
    val ctx = LocalContext.current
    val list = Downloads.jobs.toList().reversed()
    PageColumn {
        TopBar("Downloads", sub = "Saved in Movies/SYED CCTV", onBack = { Nav.back() }) {
            if (list.any { it.state == "done" }) RoundIcon(Icons.Rounded.Close, "Clear finished", { Downloads.clearDone() }, tint = InkSoft)
        }
        if (list.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                InfoLine("No downloads yet. Open a camera, then Playback and download.")
            }
            return@PageColumn
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(list, key = { it.id }) { j -> JobCard(j, ctx) }
        }
    }
}

private val JT = java.time.format.DateTimeFormatter.ofPattern("d MMM, h:mm a", java.util.Locale.US)
private val JE = java.time.format.DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.US)

@Composable
private fun JobCard(j: Job, ctx: android.content.Context) {
    Glass(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${j.siteName} · ${j.camName}", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text("${JT.format(j.fromT)} to ${JE.format(j.toT)}", color = InkSoft, fontSize = 13.sp)
            }
            when (j.state) {
                "done" -> Chip("Saved", Lime)
                "fail" -> Chip("Failed", LiveRed)
                "run" -> Chip("Downloading", Cyan)
                "convert" -> Chip("Saving", Cyan)
                else -> Chip("Waiting", InkDim)
            }
        }
        when (j.state) {
            "run" -> {
                Gap(10)
                if (j.total > 0) LinearProgressIndicator(progress = { (j.bytes.toFloat() / j.total).coerceIn(0f, 1f) }, Modifier.fillMaxWidth(), color = Lime)
                else LinearProgressIndicator(Modifier.fillMaxWidth(), color = Lime)
                Gap(6)
                InfoLine(DownloadService.mb(j.bytes) + if (j.total > 0) " of " + DownloadService.mb(j.total) else "")
            }
            "convert" -> { Gap(10); LinearProgressIndicator(progress = { j.progress.coerceIn(0f, 1f) }, Modifier.fillMaxWidth(), color = Cyan) }
            "done" -> {
                if (j.err.isNotEmpty()) { Gap(6); InfoLine(j.err, Amber) }
                Gap(10)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton("Play", Modifier.weight(1f), Icons.Rounded.Movie) {
                        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(j.uri), if (j.file.endsWith(".mp4")) "video/mp4" else "video/*")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }
                    GhostButton("Share", Modifier.weight(1f), Icons.Rounded.Share) {
                        runCatching { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("video/*")
                            .putExtra(Intent.EXTRA_STREAM, Uri.parse(j.uri)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share video")
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }
                }
            }
            "fail" -> {
                Gap(6); InfoLine(j.err, Amber); Gap(10)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton("Try again", Modifier.weight(1f), Icons.Rounded.Refresh) { Downloads.retry(j.id, ctx) }
                    GhostButton("Remove", Modifier.weight(1f), Icons.Rounded.Delete, color = InkSoft) { Downloads.remove(j.id) }
                }
            }
            else -> { Gap(8); GhostButton("Remove", Modifier.fillMaxWidth().height(40.dp), Icons.Rounded.Delete, color = InkSoft) { Downloads.remove(j.id) } }
        }
    }
}


private fun openAppInfo(ctx: android.content.Context) {
    runCatching {
        ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** The phone maker's own "autostart" page, where one exists on this phone. */
private fun autoStartIntent(ctx: android.content.Context): Intent? {
    val pages = listOf(
        "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity",
        "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity",
        "com.coloros.safecenter" to "com.coloros.safecenter.startupapp.StartupAppListActivity",
        "com.oplus.safecenter" to "com.oplus.safecenter.permission.startup.StartupAppListActivity",
        "com.oppo.safe" to "com.oppo.safe.permission.startup.StartupAppListActivity",
        "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
        "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity",
        "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
        "com.huawei.systemmanager" to "com.huawei.systemmanager.optimize.process.ProtectActivity",
        "com.asus.mobilemanager" to "com.asus.mobilemanager.entry.FunctionActivity",
        "com.letv.android.letvsafe" to "com.letv.android.letvsafe.AutobootManageActivity",
    )
    for ((pkg, cls) in pages) {
        val i = Intent().setComponent(android.content.ComponentName(pkg, cls)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val ok = runCatching { ctx.packageManager.resolveActivity(i, 0) != null }.getOrDefault(false)
        if (ok) return i
    }
    return null
}
