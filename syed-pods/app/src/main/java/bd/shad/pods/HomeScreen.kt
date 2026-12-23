package bd.shad.pods

import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

fun statusLine(s: PodsState): String = when {
    s.demo -> "Demo mode"
    !s.bluetoothOn -> "Bluetooth is off"
    s.connected && s.full -> "Connected · all controls"
    s.connected && s.link == Link.CONNECTING -> "Connected · opening controls…"
    s.connected -> "Connected · battery and ear detection"
    s.nearby && !s.lidOpen && (s.inCaseLeft || s.inCaseRight) -> "In the case, nearby"
    s.nearby && (s.leftInEar || s.rightInEar) -> "Nearby · connect in Bluetooth for controls"
    s.nearby -> "Nearby · not connected to this phone"
    s.hasData -> "Not nearby · showing the last reading"
    else -> "Not connected"
}

@Composable
fun HomeScreen(tick: Int, askPerms: () -> Unit, openFind: () -> Unit, goTo: (Tab) -> Unit) {
    val ctx = LocalContext.current
    val s by PodsHub.state.collectAsState()
    val hasBt = remember(tick) { Perms.bluetooth(ctx) }
    Page {
        BigTitle(s.deviceName.ifBlank { if (s.hasData || s.connected) s.model else "SYED Pods" }, statusLine(s))

        if (!hasBt && !s.demo) {
            Pane {
                Text("Let's find your AirPods", color = P.text, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Small("SYED Pods needs Bluetooth access to read the battery and talk to your AirPods, and notification access for battery warnings.")
                Spacer(Modifier.height(14.dp))
                MintButton("Allow Bluetooth", Modifier.fillMaxWidth(), onClick = askPerms)
                Spacer(Modifier.height(10.dp))
                QuietButton("Try demo", Modifier.fillMaxWidth()) { PodsHub.setDemo(ctx, true) }
            }
            Spacer(Modifier.height(12.dp))
        }

        val bg = remember(tick) { Perms.background(ctx) }
        if (hasBt && !s.demo && !bg) {
            Pane {
                Text("Keep SYED Pods always on", color = P.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Small("Samsung stops apps in the background to save battery. Allow SYED Pods to run so it stays linked to your AirPods, keeps the battery live and warns you on time.")
                Spacer(Modifier.height(10.dp))
                MintButton("Allow running in background", Modifier.fillMaxWidth()) { Perms.openBackground(ctx) }
            }
            Spacer(Modifier.height(12.dp))
        }

        if (hasBt && !s.demo && !s.hasData && !s.connected) {
            Pane {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        BudArt(Modifier.size(54.dp), right = false)
                        CaseArt(Modifier.size(84.dp, 70.dp), open = true)
                        BudArt(Modifier.size(54.dp), right = true)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text("Open the AirPods case near your phone", color = P.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Small(if (!s.bluetoothOn) "Turn Bluetooth on first." else "Battery shows up in a few seconds. For noise control and button settings, connect the AirPods to this phone in Bluetooth settings.")
                Spacer(Modifier.height(12.dp))
                QuietButton("Try demo", Modifier.fillMaxWidth()) { PodsHub.setDemo(ctx, true) }
            }
            Spacer(Modifier.height(12.dp))
            LastSeen()
            Spacer(Modifier.height(12.dp))
            FindCard(s, openFind)
        }

        if (s.hasData || s.connected || s.demo) {
            Pane {
                BatteryTrio(s, 50.dp)
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EarChip("Left", s.leftInEar, s.inCaseLeft); Spacer(Modifier.width(8.dp)); EarChip("Right", s.rightInEar, s.inCaseRight)
                    Spacer(Modifier.weight(1f))
                    Small(if (s.exact) "Exact %" else "10% steps", color = P.faint)
                }
                Spacer(Modifier.height(10.dp))
                LiveLine(s)
                CaseNote(s)
            }
            Spacer(Modifier.height(12.dp))
            NoisePane(s)
            Spacer(Modifier.height(12.dp))
            QuickPane(s)
            Spacer(Modifier.height(12.dp))
            FindCard(s, openFind)
            if (s.connected && s.link == Link.BLOCKED && !s.demo) {
                Spacer(Modifier.height(12.dp))
                BlockedPane(s)
            }
        }
        if (s.demo) {
            Spacer(Modifier.height(12.dp))
            Pane {
                Text("You are looking at demo data", color = P.text, fontWeight = FontWeight.SemiBold)
                Small("Nothing here is your real AirPods. Turn demo off to use your own.")
                Spacer(Modifier.height(10.dp))
                QuietButton("Leave demo", Modifier.fillMaxWidth()) {
                    PodsHub.setDemo(ctx, false); PodsService.start(ctx); PodsService.instance?.leaveDemo()
                }
            }
        }
    }
}

/** "Live" with a beating dot while broadcasts keep coming, and how long ago the last one came. */
@Composable
fun LiveLine(s: PodsState) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1000); now = System.currentTimeMillis() } }
    val last = if (s.demo) now else maxOf(s.nearbySeen, if (s.full) s.updated else 0L)
    val ago = ((now - last) / 1000).coerceAtLeast(0)
    val live = s.demo || ago < 30
    val inf = androidx.compose.animation.core.rememberInfiniteTransition(label = "live")
    val a by inf.animateFloat(0.25f, 1f, androidx.compose.animation.core.infiniteRepeatable(
        androidx.compose.animation.core.tween(800), androidx.compose.animation.core.RepeatMode.Reverse), label = "live")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Dot(if (live) P.mint.copy(alpha = a) else P.faint, 7.dp)
        Spacer(Modifier.width(6.dp))
        val what = when {
            last == 0L -> "Waiting for the AirPods…"
            live && s.anyCharging -> "Live · charging · updated ${ago}s ago"
            live -> "Live · updated ${ago}s ago"
            ago < 3600 -> "Last heard ${ago / 60} min ago"
            else -> "Last heard ${ago / 3600} h ago"
        }
        Small(what, color = if (live) P.sub else P.faint)
    }
}

/** Says plainly when the case's number is old, and why: the case only reports with its lid open. */
@Composable
fun CaseNote(s: PodsState) {
    val now = System.currentTimeMillis()
    if (s.demo || !s.case.known || s.case.fresh(now) || s.case.at <= 0) return
    Spacer(Modifier.height(6.dp))
    Small("Case read ${PodsHub.ago(s.case.at, now)}. The case only sends its charge while its lid is open with an AirPod inside, so open the lid to see it live.", color = P.faint)
}

@Composable
fun FindCard(s: PodsState, open: () -> Unit) {
    Pane(pad = 16.dp) {
        NavRow("Find my AirPods", sub = if (s.nearby || s.demo) "Nearby now · see how close" else "Distance, sound and last place seen",
            icon = Icons.Filled.MyLocation, onClick = open)
    }
}

@Composable
private fun LastSeen() {
    val ctx = LocalContext.current
    val last = remember { PodsHub.loadLast(ctx) } ?: return
    val (lv, t, _) = last
    val ago = ((System.currentTimeMillis() - t) / 60_000).let { if (it < 60) "$it min ago" else if (it < 1440) "${it / 60} h ago" else "${it / 1440} days ago" }
    Pane {
        Text("Last reading, $ago", color = P.text, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Small("Left ${lv["l"]?.let { "$it%" } ?: "–"}   ·   Right ${lv["r"]?.let { "$it%" } ?: "–"}   ·   Case ${lv["c"]?.let { "$it%" } ?: "–"}")
    }
}

@Composable
fun EarChip(side: String, inEar: Boolean, inCase: Boolean = false) {
    val c = P
    Row(Modifier.clip(RoundedCornerShape(12.dp)).background(if (inEar) c.mint.copy(alpha = 0.15f) else c.track).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Dot(if (inEar) c.mint else c.faint, 7.dp)
        Spacer(Modifier.width(6.dp))
        Text("$side ${if (inEar) "in ear" else if (inCase) "in case" else "out"}", color = if (inEar) c.text else c.sub, fontSize = 12.sp)
    }
}

@Composable
fun NoisePane(s: PodsState) {
    val ctx = LocalContext.current
    val c = P
    val allowOff = (s.controls[Aap.Id.ALLOW_OFF] ?: 1) == 1
    Pane {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Noise Control", color = c.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (s.full) Small(PodsHub.modeName(s.mode), color = c.mint)
        }
        Spacer(Modifier.height(12.dp))
        val modes = buildList {
            if (allowOff || s.mode == Aap.MODE_OFF) add(Triple(Aap.MODE_OFF, "Off", Icons.Filled.HeadsetOff))
            add(Triple(Aap.MODE_ANC, "Noise\nCancel", Icons.Filled.Hearing))
            add(Triple(Aap.MODE_TRANSPARENCY, "Trans-\nparency", Icons.Filled.Visibility))
            add(Triple(Aap.MODE_ADAPTIVE, "Adaptive", Icons.Filled.AutoAwesome))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            modes.forEach { (m, name, icon) ->
                ModeTile(name, icon, s.mode == m, s.full, Modifier.weight(1f)) { PodsHub.setMode(ctx, m) }
            }
        }
        if (s.full && s.mode == Aap.MODE_ADAPTIVE) {
            Spacer(Modifier.height(14.dp))
            var v by remember(s.controls[Aap.Id.ADAPTIVE_LEVEL]) { mutableFloatStateOf((s.controls[Aap.Id.ADAPTIVE_LEVEL] ?: 50).toFloat()) }
            Row { Small("More noise", Modifier.weight(1f)); Small("Less noise") }
            MintSlider(v, 0f..100f, onChange = { v = it }, onDone = { PodsHub.setControl(ctx, Aap.Id.ADAPTIVE_LEVEL, v.toInt()) })
        }
        if (!s.full) {
            Spacer(Modifier.height(10.dp))
            Small(noControlsReason(s), color = c.faint)
        }
    }
}

fun noControlsReason(s: PodsState) = when {
    !s.connected -> "Connect the AirPods to this phone to change noise control."
    s.link == Link.CONNECTING -> "Opening the control channel…"
    else -> "This phone's Bluetooth is blocking the AirPods control channel. See Settings › Control channel."
}

@Composable
fun ModeTile(name: String, icon: ImageVector, on: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = P
    Column(
        modifier.height(92.dp).clip(RoundedCornerShape(20.dp))
            .background(if (on) c.jade else c.track)
            .border(1.dp, if (on) c.mint else Color.Transparent, RoundedCornerShape(20.dp))
            .clickable(enabled = enabled, onClick = onClick).padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, null, tint = if (on) Color.White else if (enabled) c.text else c.faint, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(6.dp))
        Text(name, color = if (on) Color.White else if (enabled) c.sub else c.faint, fontSize = 11.sp, lineHeight = 13.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
fun QuickPane(s: PodsState) {
    val ctx = LocalContext.current
    Pane(pad = 16.dp) {
        ToggleRow("Conversation Awareness", "Lowers media and lets voices in when you start speaking",
            on = (s.controls[Aap.Id.CONVERSATION] ?: Store(ctx).control(Aap.Id.CONVERSATION, 1)) == 1, enabled = s.full) {
            PodsHub.setControl(ctx, Aap.Id.CONVERSATION, if (it) 1 else 2)
        }
        Hairline()
        ToggleRow("Personalized Volume", "Adjusts volume to your surroundings",
            on = (s.controls[Aap.Id.PERSONAL_VOLUME] ?: Store(ctx).control(Aap.Id.PERSONAL_VOLUME, 1)) == 1, enabled = s.full) {
            PodsHub.setControl(ctx, Aap.Id.PERSONAL_VOLUME, if (it) 1 else 2)
        }
        Hairline()
        var auto by remember { mutableStateOf(Store(ctx).autoPause) }
        ToggleRow("Pause when taken out", "Works with battery-only mode too", on = auto) { auto = it; Store(ctx).autoPause = it }
    }
}

@Composable
fun BlockedPane(s: PodsState) {
    Pane {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Info, null, tint = P.warn, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Controls are blocked on this phone", color = P.text, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(6.dp))
        Small("Battery, ear detection, the case popup and warnings still work. Noise control and button settings need One UI 9 (Android 17) on Samsung phones, or root on older versions.")
        if (s.linkNote.isNotBlank()) { Spacer(Modifier.height(6.dp)); Small(s.linkNote, color = P.faint) }
        Spacer(Modifier.height(10.dp))
        QuietButton("Try again", Modifier.fillMaxWidth()) { PodsService.instance?.retry() }
    }
}
