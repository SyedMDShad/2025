package bd.shad.cam

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

fun modeIcon(m: Mode): ImageVector = when (m) { Mode.CCTV -> Icons.Filled.Videocam; Mode.BABY -> Icons.Filled.ChildCare; Mode.DASH -> Icons.Filled.DirectionsCar }

fun modeAbout(m: Mode): String = when (m) {
    Mode.CCTV -> "Watches a room or door. Records and alerts you when something moves."
    Mode.BABY -> "Live video and sound. Alerts you when your baby cries. Talk back from your phone."
    Mode.DASH -> "Records the road in short clips that loop. Lock a clip to keep it."
}

fun modeSummary(m: Mode): String = when (m) {
    Mode.CCTV -> listOf(
        when (Prefs.cctvRecord) { 2 -> "Records all the time"; 1 -> "Records when motion is seen"; else -> "Live only, no recording" },
        if (Prefs.motionAlert) "motion alerts on" else "motion alerts off",
        "night boost " + nightWord(Prefs.cctvNight)
    ).joinToString(" · ")
    Mode.BABY -> listOf(
        when (Prefs.babyRecord) { 2 -> "Records all the time"; 1 -> "Records when there is sound"; else -> "Live only, no recording" },
        "crying alerts on",
        "night boost " + nightWord(Prefs.babyNight)
    ).joinToString(" · ")
    Mode.DASH -> listOf(
        "${Prefs.dashSegMin} min clips",
        if (Prefs.dashAutoRec) "records as soon as it starts" else "record by hand",
        if (Prefs.dashSpeed) "speed on video" else "no speed",
        "loop limit ${Prefs.limitGb} GB"
    ).joinToString(" · ")
}

fun nightWord(v: Int) = when (v) { 0 -> "off"; 2 -> "always"; else -> "auto" }

@Composable
fun CameraScreen(act: MainActivity, onModeSettings: (Mode) -> Unit) {
    val running by Live.running.collectAsState()
    val starting by Live.starting.collectAsState()
    val error by Live.error.collectAsState()
    if (running || starting) RunningCamera(act, onModeSettings) else SetupCamera(act, error, onModeSettings)
}

@Composable
private fun SetupCamera(act: MainActivity, error: String, onModeSettings: (Mode) -> Unit) {
    val ctx = LocalContext.current
    var mode by remember { mutableStateOf(Prefs.mode) }
    var note by remember { mutableStateOf("") }
    var batteryOk by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        val pm = ctx.getSystemService(PowerManager::class.java)
        batteryOk = pm.isIgnoringBatteryOptimizations(ctx.packageName)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (ctx.has(Manifest.permission.CAMERA)) {
            note = if (!ctx.has(Manifest.permission.RECORD_AUDIO)) "The microphone is off, so there will be no sound." else ""
            CamService.start(ctx)
        } else note = "SYED Cam needs the camera permission to work as a camera. You can allow it in the phone's app settings."
    }
    fun start() {
        Prefs.mode = mode
        Live.error.value = ""
        val need = mutableListOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) need += Manifest.permission.POST_NOTIFICATIONS
        if (mode == Mode.DASH && Prefs.dashSpeed) need += Manifest.permission.ACCESS_FINE_LOCATION
        val missing = need.filter { !ctx.has(it) }
        if (missing.isEmpty()) CamService.start(ctx) else ask.launch(missing.toTypedArray())
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        LargeTitle("Camera", "Use this phone as a camera")
        Mode.entries.forEach { m ->
            val sel = m == mode
            val shape = RoundedCornerShape(24.dp)
            Row(
                Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(shape)
                    .background(if (sel) Glass.strongFill() else Glass.fill())
                    .border(if (sel) 2.dp else 1.dp, if (sel) Glass.accent() else Glass.edge(), shape)
                    .clickable { mode = m; Prefs.mode = m }.padding(16.dp)
                    .semantics { contentDescription = m.label },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Bubble(modeIcon(m), size = 46.dp, red = sel)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(m.label, style = MaterialTheme.typography.titleMedium)
                    Text(modeAbout(m), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (sel) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
            }
        }
        GlassCard(padding = 14.dp, onClick = { onModeSettings(mode) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Tune, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(modeSummary(mode), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                Text("Change", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(Modifier.height(16.dp))
        PrimaryButton("Start ${mode.short}", ::start, icon = Icons.Filled.PlayArrow)
        SmallNote(note.ifBlank { error }, Modifier.padding(top = 10.dp, start = 4.dp), color = if (note.isNotBlank() || error.isNotBlank()) RecRed else Color.Unspecified)
        SmallNote("The camera only works while you have started it. A red notification shows while it runs.", Modifier.padding(top = 10.dp, start = 4.dp))

        SectionLabel("Watch it from your phone")
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Bubble(Icons.Filled.Wifi, size = 36.dp)
                Spacer(Modifier.width(12.dp))
                Text("Open SYED Cam on your main phone and go to Watch. Both phones must be on the same Wi-Fi. It works with your VPN on.",
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            PairInfo()
        }
        if (!batteryOk) {
            SectionLabel("Keep it running")
            GlassCard(onClick = {
                runCatching {
                    ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + ctx.packageName)))
                }
                batteryOk = true
            }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Bubble(Icons.Filled.BatteryChargingFull, size = 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Let SYED Cam run without battery limits", style = MaterialTheme.typography.bodyLarge)
                        SmallNote("So the camera does not stop when the screen is off for a long time.")
                    }
                }
            }
        }
        TabBarSpace()
    }
}

/** The address and PIN the viewer phone needs. */
@Composable
fun PairInfo() {
    var ip by remember { mutableStateOf(Net.myIp()) }
    val running by Live.running.collectAsState()
    LaunchedEffect(running) { while (true) { ip = Net.myIp(); delay(5000) } }
    val port = CamService.instance?.serverPort?.takeIf { it > 0 } ?: Prefs.port
    Row(Modifier.fillMaxWidth()) {
        InfoCell("Wi-Fi address", if (ip != null) "$ip:$port" else "Not on Wi-Fi", Modifier.weight(1.4f))
        Spacer(Modifier.width(10.dp))
        InfoCell("PIN", Prefs.pin, Modifier.weight(1f))
    }
}

@Composable
fun InfoCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(Glass.strongFill()).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp), maxLines = 1)
    }
}

@Composable
private fun RunningCamera(act: MainActivity, onModeSettings: (Mode) -> Unit) {
    val ctx = LocalContext.current
    val mode by Live.mode.collectAsState()
    val preview by Live.preview.collectAsState()
    val recording by Live.recording.collectAsState()
    val recSince by Live.recSince.collectAsState()
    val motion by Live.motion.collectAsState()
    val sound by Live.sound.collectAsState()
    val viewers by Live.viewers.collectAsState()
    val night by Live.night.collectAsState()
    val nightOv by Live.nightOverride.collectAsState()
    val torch by Live.torch.collectAsState()
    val speed by Live.speedKmh.collectAsState()
    val error by Live.error.collectAsState()
    val last by Live.lastEvent.collectAsState()
    val starting by Live.starting.collectAsState()
    val talking by Live.talking.collectAsState()
    val battery by Live.battery.collectAsState()
    var dimmed by CamUi.dimmed
    var lastTouch by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var lockedNote by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        Live.previewWanted = true
        onDispose { Live.previewWanted = false; CamUi.dimmed.value = false; act.dim(false); act.keepAwake(false) }
    }
    LaunchedEffect(dimmed) {
        act.dim(dimmed); act.keepAwake(dimmed)
        Live.previewWanted = !dimmed
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            now = System.currentTimeMillis()
            if (Prefs.dimAfter && !dimmed && now - lastTouch > 60_000 && Live.running.value) dimmed = true
        }
    }
    LaunchedEffect(lockedNote) { if (lockedNote.isNotEmpty()) { delay(2500); lockedNote = "" } }

    Box(Modifier.fillMaxSize().pointerInput(Unit) {
        awaitPointerEventScope { while (true) { awaitPointerEvent(PointerEventPass.Initial); lastTouch = System.currentTimeMillis() } }
    }) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            LargeTitle(mode.label, if (starting) "Starting" else "This phone is the camera") {
                GlassCircleButton(Icons.Filled.Tune, "Mode settings", { onModeSettings(mode) })
            }
            // Live picture
            val shape = RoundedCornerShape(26.dp)
            val p = preview
            val ratio = if (p != null && p.height > 0) p.width.toFloat() / p.height else 16f / 9f
            // Keep the picture to about half the screen so the controls, address and PIN stay in view.
            val maxH = (LocalConfiguration.current.screenHeightDp * 0.46f).dp
            val picH = with(LocalConfiguration.current) { (screenWidthDp - 36).dp } / ratio.coerceIn(0.5f, 2.2f)
            Box(Modifier.fillMaxWidth().height(if (picH < maxH) picH else maxH).clip(shape).background(HeroBrush).border(1.dp, Glass.edge(), shape)) {
                if (p != null) Image(p.asImageBitmap(), "Camera picture", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                else Text("Starting the camera…", color = Steel, modifier = Modifier.align(Alignment.Center))
                Row(Modifier.align(Alignment.TopStart).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (recording) RecPill(now - recSince) else Pill("LIVE", LiveMint, solid = false)
                    if (night) { Spacer(Modifier.width(6.dp)); Pill("NIGHT", Steel, dot = false) }
                }
                Row(Modifier.align(Alignment.TopEnd).padding(12.dp)) {
                    if (viewers > 0) Pill("$viewers watching", Platinum, dot = false)
                }
                if (talking) Pill("Your phone is talking", SignalAmber, Modifier.align(Alignment.BottomCenter).padding(10.dp))
            }
            if (lockedNote.isNotEmpty()) SmallNote(lockedNote, Modifier.padding(top = 8.dp, start = 4.dp), color = LiveMint)
            if (error.isNotBlank()) SmallNote(error, Modifier.padding(top = 8.dp, start = 4.dp), color = RecRed)
            Spacer(Modifier.height(14.dp))

            // Controls
            val svc = CamService.instance
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                CtrlButton(if (recording) Icons.Filled.Stop else Icons.Filled.FiberManualRecord, if (recording) "Stop rec" else "Record", red = !recording) {
                    svc?.setManual(!recording)
                }
                CtrlButton(Icons.Filled.Lock, "Lock clip") {
                    lockedNote = if (svc?.lockClip() == true) "Clip locked. Loop recording will not delete it." else "Nothing to lock yet."
                }
                CtrlButton(if (torch) Icons.Filled.FlashlightOff else Icons.Filled.FlashlightOn, if (torch) "Light off" else "Light") { svc?.setTorch(!torch) }
                CtrlButton(Icons.Filled.Cameraswitch, "Switch") { svc?.switchCamera() }
                CtrlButton(Icons.Filled.NightsStay, when (nightOv) { true -> "Night on"; false -> "Night off"; null -> "Night auto" }) {
                    Live.nightOverride.value = when (nightOv) { null -> true; true -> false; false -> null }
                }
            }
            if (svc?.manual != null) {
                SmallNote(if (svc.manual == true) "Recording turned on by hand." else "Recording turned off by hand, so it will not start by itself.",
                    Modifier.padding(top = 8.dp, start = 4.dp))
                GhostButton("Let the camera decide when to record", { svc.manual = null }, Modifier.padding(top = 6.dp), icon = Icons.Filled.AutoMode)
            }

            // Levels
            if (mode == Mode.CCTV || (mode == Mode.BABY && Prefs.babyMotion)) {
                SectionLabel("Motion")
                LevelBar(motion, if (motion >= 0.5f) RecRed else Steel, mark = 0.5f)
            }
            if (mode == Mode.BABY || sound > 0f) {
                SectionLabel("Sound")
                LevelBar(sound, if (mode == Mode.BABY && sound > 0.6f) SignalAmber else Steel)
            }
            if (mode == Mode.DASH) {
                SectionLabel("Speed")
                Text(if (speed >= 0) "${speed.toInt()} km/h" else "Waiting for GPS", style = MaterialTheme.typography.headlineMedium)
            }

            SectionLabel("Watch from your phone")
            GlassCard(padding = 14.dp) { PairInfo() }

            last?.let { e ->
                SectionLabel("Last alert")
                GlassCard(padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Bubble(eventIcon(e.type), size = 34.dp, red = e.type == "motion" || e.type == "cry")
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(e.text, style = MaterialTheme.typography.bodyLarge)
                            SmallNote(Fmt.ago(e.time))
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row {
                GhostButton("Dim screen", { dimmed = true }, Modifier.weight(1f), icon = Icons.Filled.DarkMode)
                Spacer(Modifier.width(10.dp))
                GhostButton("Stop camera", { CamService.stop(ctx) }, Modifier.weight(1f), icon = Icons.Filled.PowerSettingsNew, color = RecRed)
            }
            if (battery in 0..20) SmallNote("Battery is at $battery%. Keep the camera phone on the charger.", Modifier.padding(top = 10.dp, start = 4.dp), color = SignalAmber)
            TabBarSpace()
        }
        if (dimmed) {
            Box(Modifier.fillMaxSize().background(Color.Black).clickable { dimmed = false; lastTouch = System.currentTimeMillis() }
                .semantics { contentDescription = "Tap to wake" }) {
                Column(Modifier.align(Alignment.Center).alpha(0.45f), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (recording) RecPill(now - recSince) else Pill("LIVE", LiveMint)
                    Spacer(Modifier.height(10.dp))
                    Text("SYED Cam ${mode.short} is on. Tap to wake.", color = Color(0xFF8E99A7), fontSize = 13.sp, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
fun RecPill(ms: Long) {
    val t = rememberInfiniteTransition(label = "rec")
    val a by t.animateFloat(1f, 0.35f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "blink")
    Row(Modifier.clip(RoundedCornerShape(50)).background(RecRed).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).alpha(a).clip(CircleShape).background(Color.White))
        Spacer(Modifier.width(6.dp))
        Text("REC ${Fmt.duration(ms.coerceAtLeast(0))}", color = Color.White, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
    }
}

@Composable
fun CtrlButton(icon: ImageVector, label: String, red: Boolean = false, active: Boolean = false, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(64.dp).clip(RoundedCornerShape(16.dp))
        .clickable(onClick = onClick).padding(vertical = 4.dp).semantics { contentDescription = label }) {
        Box(Modifier.size(52.dp).clip(CircleShape)
            .background(if (red) RecBrush else if (active) Glass.accent() else SolidColor(Glass.strongFill()))
            .border(1.dp, Glass.edge(), CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (red) Color.White else if (active) Glass.onAccent() else MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(5.dp))
        Text(label, fontSize = 11.sp, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

fun eventIcon(type: String): ImageVector = when (type) {
    "motion" -> Icons.Filled.DirectionsRun
    "cry" -> Icons.Filled.ChildCare
    "sound" -> Icons.Filled.GraphicEq
    "battery" -> Icons.Filled.BatteryAlert
    "storage" -> Icons.Filled.SdCardAlert
    "lock", "bump" -> Icons.Filled.Lock
    "offline" -> Icons.Filled.WifiOff
    else -> Icons.Filled.Notifications
}
