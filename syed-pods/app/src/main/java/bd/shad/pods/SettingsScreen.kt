package bd.shad.pods

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SettingsScreen(tick: Int, theme: Int, setTheme: (Int) -> Unit, style: Int, setStyle: (Int) -> Unit, askPerms: () -> Unit, openFind: () -> Unit) {
    val ctx = LocalContext.current
    val s by PodsHub.state.collectAsState()
    val st = remember { Store(ctx) }
    val scope = rememberCoroutineScope()
    val upd = remember { UpdateState() }
    LaunchedEffect(Unit) { upd.check(scope, false) }

    Page {
        BigTitle("Settings")

        Label("Setup")
        Pane(pad = 16.dp) {
            val bt = remember(tick) { Perms.bluetooth(ctx) }
            val nt = remember(tick) { Perms.notifications(ctx) }
            val ov = remember(tick) { Perms.overlay(ctx) }
            val bg = remember(tick) { Perms.background(ctx) }
            CheckRow("Bluetooth access", "Battery, ear detection and controls", bt) { askPerms() }
            Hairline()
            CheckRow("Notifications", "Battery warnings and the status bar", nt) { askPerms() }
            Hairline()
            CheckRow("Case popup", "Allow showing over other apps", ov) { Perms.openOverlay(ctx) }
            Hairline()
            CheckRow("Run in background", "Keeps warnings and ear detection working", bg) { Perms.openBackground(ctx) }
        }

        Label("Your AirPods")
        Pane(pad = 16.dp) {
            var pick by remember { mutableStateOf(false) }
            NavRow("Device", s.deviceName.ifBlank { if (st.deviceAddress.isBlank()) "Automatic" else st.deviceAddress }, icon = Icons.Filled.Headphones) { pick = true }
            if (pick) DevicePicker { pick = false }
            Hairline()
            var info by remember { mutableStateOf(false) }
            NavRow("About", s.model, icon = Icons.Filled.Info) { info = true }
            if (info) InfoDialog("About", "", onDismiss = { info = false }) { InfoRows(s) }
            Hairline()
            var rename by remember { mutableStateOf(false) }
            NavRow("Rename", s.info.name.ifBlank { s.deviceName }.ifBlank { null }, icon = Icons.Filled.Edit, enabled = s.full) { rename = true }
            if (rename) RenameDialog(s.info.name.ifBlank { s.deviceName }) { rename = false }
            Hairline()
            NavRow("Find my AirPods", sub = "Distance, sound and last place seen", icon = Icons.Filled.MyLocation, onClick = openFind)
        }

        Label("Case popup")
        Pane(pad = 16.dp) {
            var pop by remember { mutableStateOf(st.popup) }
            ToggleRow("Show battery when the case opens", on = pop) { pop = it; st.popup = it }
            Hairline()
            NavRow("Show the popup now") {
                if (!Popup.show(ctx)) { Notifier.channels(ctx); Notifier.popupNote(ctx, PodsHub.state.value) }
            }
            if (!Perms.overlay(ctx)) Small("Without “Case popup” permission it shows as a notification instead.", color = P.faint)
        }

        Label("Control channel")
        Pane(pad = 16.dp) {
            val (title, note) = when (s.link) {
                Link.READY -> "Connected" to "Noise control, buttons and all settings are available."
                Link.CONNECTING -> "Connecting…" to s.linkNote
                Link.BLOCKED -> "Blocked by this phone" to "Samsung phones open this channel from One UI 9 (Android 17). On older versions only battery, ear detection, popup and warnings work, unless the phone is rooted. ${s.linkNote}"
                Link.NONE -> (if (s.connected) "Waiting" else "Not connected") to "Connect the AirPods to this phone in Bluetooth settings."
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Dot(when (s.link) { Link.READY -> P.mint; Link.BLOCKED -> P.warn; else -> P.faint })
                Spacer(Modifier.width(8.dp))
                Text(title, color = P.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(4.dp))
            Small(note)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuietButton("Try again", Modifier.weight(1f), enabled = !s.demo) { PodsService.start(ctx); PodsService.instance?.retry() }
                QuietButton("Bluetooth", Modifier.weight(1f)) { runCatching { ctx.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
            }
            var log by remember { mutableStateOf(false) }
            Spacer(Modifier.height(4.dp))
            NavRow("Activity log") { log = true }
            if (log) InfoDialog("Activity log", synchronized(PodsHub.log) { PodsHub.log.joinToString("\n").ifBlank { "Nothing yet." } }, onDismiss = { log = false })
        }

        Label("Not possible without root")
        Pane(pad = 16.dp) {
            Small("Android only lets apps reach these with root, so they are left out: Loud Sound Reduction, Hearing Aid and hearing test, custom Transparency (amplification, tone), case charging sound, multipoint switching, head-tracked Spatial Audio, Find My network and head gestures.")
        }

        Label("App")
        Pane(pad = 16.dp) {
            var demo by remember(s.demo) { mutableStateOf(s.demo) }
            ToggleRow("Demo mode", "Shows sample AirPods so you can look around", on = demo) {
                demo = it
                PodsHub.setDemo(ctx, it)
                if (!it) { PodsService.start(ctx); PodsService.instance?.leaveDemo() }
            }
        }

        Label("Appearance")
        Pane(pad = 16.dp) {
            Small("Style")
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Styles.NAMES.forEachIndexed { i, n -> StyleTile(i, n, Styles.ABOUT[i], i == style, P.dark, Modifier.weight(1f)) { setStyle(i) } }
            }
            Spacer(Modifier.height(14.dp))
            Small("Light or dark")
            Spacer(Modifier.height(6.dp))
            // stored as 0 phone, 1 light, 2 dark; shown Light, Dark, Phone
            val order = listOf(1, 2, 0)
            Pills(listOf("Light", "Dark", "Phone"), order.indexOf(theme).coerceAtLeast(0)) { setTheme(order[it]) }
            Spacer(Modifier.height(4.dp))
        }

        Label("App update")
        Pane(pad = 16.dp) {
            Text("Version ${BuildConfig.VERSION_NAME}", color = P.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            val nr = upd.newRelease
            when {
                upd.progress >= 0f -> { LinearProgressIndicator(progress = { upd.progress }, Modifier.fillMaxWidth().padding(vertical = 8.dp), color = P.mint, trackColor = P.track) }
                nr != null -> {
                    Small("Version 1.0.${nr.build} is ready.")
                    Spacer(Modifier.height(8.dp))
                    MintButton("Update now", Modifier.fillMaxWidth()) { upd.install(ctx, scope) }
                }
                else -> {
                    Spacer(Modifier.height(6.dp))
                    QuietButton(if (upd.busy) "Checking…" else "Check for update", Modifier.fillMaxWidth(), enabled = !upd.busy) { upd.check(scope, true) }
                }
            }
            if (upd.msg.isNotBlank()) { Spacer(Modifier.height(6.dp)); Small(upd.msg) }
            Small("Your settings and battery history stay when you update.", color = P.faint)
        }

        Spacer(Modifier.height(26.dp))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Developed by Syed MD Shad", color = P.sub, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Text("Shad.Linux@Gmail.Com", color = P.faint, fontSize = 12.sp)
            Text("+8801756684429", color = P.faint, fontSize = 12.sp)
        }
    }
}

@Composable
private fun CheckRow(title: String, sub: String, ok: Boolean, onFix: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Dot(if (ok) P.mint else P.warn, 10.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = P.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Small(sub)
        }
        if (ok) Text("On", color = P.mint, fontSize = 14.sp) else QuietButton("Allow") { onFix() }
    }
}

@Composable
private fun InfoRows(s: PodsState) {
    @Composable fun row(k: String, v: String) {
        if (v.isBlank()) return
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
            Text(k, color = P.sub, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text(v, color = P.text, fontSize = 14.sp)
        }
    }
    row("Model", s.model)
    row("Name", s.info.name.ifBlank { s.deviceName })
    row("Model number", s.info.modelNumber)
    row("Serial number", s.info.serial)
    row("Left serial", s.info.serialLeft)
    row("Right serial", s.info.serialRight)
    row("Firmware", s.info.firmware)
    row("Bluetooth address", s.deviceAddress.takeIf { it != "DEMO" }.orEmpty())
    if (s.info.firmware.isBlank()) Small("Firmware and serial numbers appear once the control channel is open.", color = P.faint)
}

@Composable
private fun RenameDialog(current: String, onDone: () -> Unit) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(current) }
    InfoDialog("Rename AirPods", "The new name is saved inside the AirPods. Android may keep showing the old name until you reconnect them.", "Save", onDismiss = onDone, onConfirm = {
        val n = name.trim()
        if (n.isNotEmpty() && n != current) {
            PodsHub.send(Aap.rename(n))
            PodsHub.update { it.copy(info = it.info.copy(name = n), deviceName = n) }
        }
        onDone()
    }) {
        OutlinedTextField(name, { if (it.length <= 32) name = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = P.mint, focusedTextColor = P.text, unfocusedTextColor = P.text, cursorColor = P.mint))
    }
}

@SuppressLint("MissingPermission")
@Composable
private fun DevicePicker(onDone: () -> Unit) {
    val ctx = LocalContext.current
    val st = remember { Store(ctx) }
    val devices = remember {
        if (!Perms.bluetooth(ctx)) emptyList()
        else runCatching { ctx.getSystemService(BluetoothManager::class.java).adapter.bondedDevices.toList() }.getOrDefault(emptyList())
            .sortedByDescending { PodsService.isAirPods(it) }
    }
    val names = listOf("Automatic (any AirPods)") + devices.map { d -> runCatching { d.name }.getOrNull().orEmpty().ifBlank { d.address } }
    val sel = devices.indexOfFirst { it.address == st.deviceAddress }.let { if (it < 0) 0 else it + 1 }
    ChoiceDialog("Which AirPods?", names, sel, onPick = { i ->
        st.deviceAddress = if (i == 0) "" else devices[i - 1].address
        PodsService.instance?.refind()
    }, onDismiss = onDone)
}


/** A small drawing of one style, in the colours it would use, to pick from. */
@Composable
private fun StyleTile(style: Int, name: String, about: String, on: Boolean, dark: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val l = podsColors(style, dark)
    val c = P
    Column(modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
        .border(if (on) 2.dp else 1.dp, if (on) c.mint else c.track, androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
        .clickable(onClick = onClick).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(70.dp)) {
            val r = androidx.compose.ui.geometry.CornerRadius(10f, 10f)
            drawRoundRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(l.bg, l.bg2)), cornerRadius = androidx.compose.ui.geometry.CornerRadius(14f, 14f))
            val w = size.width; val h = size.height; val m = 6f
            fun box(x: Float, y: Float, x2: Float, y2: Float, i: Int?) {
                drawRoundRect(l.block(i), androidx.compose.ui.geometry.Offset(x, y), androidx.compose.ui.geometry.Size(x2 - x, y2 - y), r)
                if (l.edgeW > 0.dp) drawRoundRect(l.edge, androidx.compose.ui.geometry.Offset(x, y), androidx.compose.ui.geometry.Size(x2 - x, y2 - y), r,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
            }
            box(m, m, w - m, h * 0.55f, 0)
            box(m, h * 0.55f + m, w / 2 - m / 2, h - m, 1)
            box(w / 2 + m / 2, h * 0.55f + m, w - m, h - m, 2)
            drawRoundRect(if (style == Styles.DASH) l.mint else l.text, androidx.compose.ui.geometry.Offset(m * 2.5f, m * 2.4f),
                androidx.compose.ui.geometry.Size(w * (if (style == Styles.DASH) 0.45f else 0.35f), if (style == Styles.DASH) 9f else 6f), r)
            drawRoundRect(l.fill, androidx.compose.ui.geometry.Offset(w - m * 2.5f - 22f, h * 0.55f - m - 12f), androidx.compose.ui.geometry.Size(22f, 9f), r)
        }
        Spacer(Modifier.height(6.dp))
        Text(name, color = c.text, fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
        Text(about, color = c.sub, fontSize = 10.sp, maxLines = 1)
    }
}
