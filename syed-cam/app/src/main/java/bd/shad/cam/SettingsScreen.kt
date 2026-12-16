package bd.shad.cam

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(update: UpdateState, onTheme: (Int) -> Unit, onModeSettings: (Mode) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(Prefs.camName) }
    var pin by remember { mutableStateOf(Prefs.pin) }
    var quality by remember { mutableIntStateOf(Prefs.quality) }
    var orient by remember { mutableIntStateOf(Prefs.orient) }
    var audio by remember { mutableStateOf(Prefs.recordAudio) }
    var limit by remember { mutableIntStateOf(Prefs.limitGb) }
    var dim by remember { mutableStateOf(Prefs.dimAfter) }
    var theme by remember { mutableIntStateOf(Prefs.theme) }
    var newPinAsk by remember { mutableStateOf(false) }
    val running by Live.running.collectAsState()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        LargeTitle("Settings", "SYED Cam")

        SectionLabel("This phone as a camera")
        GlassCard {
            GlassField(name, { name = it.take(40); Prefs.camName = it }, "Camera name", placeholder = "Like Living room")
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                InfoCell("PIN for viewers", pin, Modifier.weight(1f))
                Spacer(Modifier.width(10.dp))
                GhostButton("New PIN", { newPinAsk = true }, Modifier.weight(1f), icon = Icons.Filled.Password)
            }
            SmallNote("Viewers need this PIN. A new PIN locks out every phone that has the old one.", Modifier.padding(top = 8.dp))
        }
        SectionLabel("Video")
        GlassCard {
            Text("Picture quality", style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(8.dp))
            Segmented(listOf("480p", "720p", "1080p"), quality, { quality = it; Prefs.quality = it })
            SmallNote("720p is clear and saves space. 1080p uses about twice the space.", Modifier.padding(top = 6.dp, bottom = 12.dp))
            Text("Picture direction", style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(8.dp))
            Segmented(listOf("Auto", "Portrait", "Landscape"), orient, { orient = it; Prefs.orient = it })
            Spacer(Modifier.height(8.dp))
            SettingRow(Icons.Filled.Mic, "Record sound", "Sound in recordings", trailing = { CamSwitch(audio) { audio = it; Prefs.recordAudio = it } })
            SettingRow(Icons.Filled.DarkMode, "Dim the screen by itself", "After 1 minute, to save battery while the camera runs",
                trailing = { CamSwitch(dim) { dim = it; Prefs.dimAfter = it } })
            if (running) SmallNote("Quality and direction change the next time you start the camera.", Modifier.padding(top = 4.dp))
        }
        SectionLabel("Storage")
        GlassCard {
            Text("Space for recordings: $limit GB", style = MaterialTheme.typography.bodyLarge)
            Slider(value = limit.toFloat(), onValueChange = { limit = it.toInt(); Prefs.limitGb = limit }, valueRange = 1f..64f, steps = 62,
                colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary))
            SmallNote("When recordings reach this size, the oldest ones that are not locked are deleted (loop recording). It also keeps 700 MB free on the phone.")
        }
        SectionLabel("Modes")
        GlassCard(padding = 10.dp) {
            Mode.entries.forEach { m -> SettingRow(modeIcon(m), m.label, modeSummary(m), onClick = { onModeSettings(m) }) }
        }
        SectionLabel("Look")
        GlassCard {
            Segmented(listOf("Phone", "Light", "Dark"), theme, { theme = it; onTheme(it) })
        }

        SectionLabel("App update")
        GlassCard {
            SettingRow(Icons.Filled.SystemUpdate, "SYED Cam", "Version ${BuildConfig.VERSION_NAME}")
            Spacer(Modifier.height(6.dp))
            val nr = update.newRelease
            when {
                update.progress >= 0f -> {
                    LinearProgressIndicator(progress = { update.progress }, modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primary)
                    SmallNote("Downloading… ${(update.progress * 100).toInt()}%", Modifier.padding(top = 6.dp))
                }
                nr != null -> PrimaryButton("Install version 1.0.${nr.build}", { update.install(ctx, scope) }, icon = Icons.Filled.Download)
                else -> GhostButton(if (update.busy) "Checking…" else "Check for update", { update.check(scope, manual = true) }, icon = Icons.Filled.Refresh)
            }
            if (update.msg.isNotBlank()) SmallNote(update.msg, Modifier.padding(top = 8.dp))
            SmallNote("Updates install over this version. Your recordings, cameras and settings stay.", Modifier.padding(top = 8.dp))
        }

        Spacer(Modifier.height(26.dp))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Developed by Syed MD Shad", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
            Text("Shad.Linux@Gmail.Com", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("+8801756684429", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TabBarSpace()
    }
    if (newPinAsk) GlassDialog(onDismiss = { newPinAsk = false }) {
        Text("Make a new PIN?", style = MaterialTheme.typography.titleLarge)
        SmallNote("Phones watching this camera must type the new PIN.")
        Spacer(Modifier.height(16.dp))
        PrimaryButton("New PIN", { Prefs.pin = Prefs.newPin(); pin = Prefs.pin; newPinAsk = false })
        Spacer(Modifier.height(8.dp))
        GhostButton("Cancel", { newPinAsk = false })
    }
}

@Composable
private fun SensSlider(label: String, value: Int, onChange: (Int) -> Unit) {
    Text("$label: $value of 10", style = MaterialTheme.typography.bodyLarge)
    Slider(value = value.toFloat(), onValueChange = { onChange(it.toInt()) }, valueRange = 1f..10f, steps = 8,
        colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary))
}

/** Settings for one mode. Most of them work right away, also while the camera runs. */
@Composable
fun ModeSettingsScreen(mode: Mode, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        PageHeader(mode.label, "Settings for this mode", onBack)
        when (mode) {
            Mode.CCTV -> {
                var rec by remember { mutableIntStateOf(Prefs.cctvRecord) }
                var sens by remember { mutableIntStateOf(Prefs.motionSens) }
                var alert by remember { mutableStateOf(Prefs.motionAlert) }
                var night by remember { mutableIntStateOf(Prefs.cctvNight) }
                SectionLabel("Recording")
                GlassCard {
                    Segmented(listOf("Live only", "On motion", "Always"), rec, { rec = it; Prefs.cctvRecord = it })
                    SmallNote(when (rec) {
                        0 -> "Nothing is recorded. You can still watch live and get alerts."
                        1 -> "Records while something moves, and 15 seconds after."
                        else -> "Records all the time in 5 minute clips. Loop recording removes the oldest."
                    }, Modifier.padding(top = 8.dp))
                }
                SectionLabel("Motion")
                GlassCard {
                    SensSlider("Sensitivity", sens) { sens = it; Prefs.motionSens = it }
                    SmallNote("Higher finds smaller movement. Lower if leaves or light changes set it off.")
                    Spacer(Modifier.height(6.dp))
                    SettingRow(Icons.Filled.NotificationsActive, "Motion alerts", "A notification with a photo on your phone",
                        trailing = { CamSwitch(alert) { alert = it; Prefs.motionAlert = it } })
                }
                NightCard(night) { night = it; Prefs.cctvNight = it }
            }
            Mode.BABY -> {
                var rec by remember { mutableIntStateOf(Prefs.babyRecord) }
                var sens by remember { mutableIntStateOf(Prefs.soundSens) }
                var motion by remember { mutableStateOf(Prefs.babyMotion) }
                var night by remember { mutableIntStateOf(Prefs.babyNight) }
                SectionLabel("Crying and sound")
                GlassCard {
                    SensSlider("Sensitivity", sens) { sens = it; Prefs.soundSens = it }
                    SmallNote("Higher hears softer crying. Lower if a fan or TV sets it off. Crying alerts are always on in this mode.")
                    Spacer(Modifier.height(6.dp))
                    SettingRow(Icons.Filled.DirectionsRun, "Movement alerts", "Also tell me when the baby moves",
                        trailing = { CamSwitch(motion) { motion = it; Prefs.babyMotion = it } })
                }
                SectionLabel("Recording")
                GlassCard {
                    Segmented(listOf("Live only", "On sound", "Always"), rec, { rec = it; Prefs.babyRecord = it })
                    SmallNote("Talk back: hold the Talk button on your phone and your voice plays on the camera phone.", Modifier.padding(top = 8.dp))
                }
                NightCard(night) { night = it; Prefs.babyNight = it }
            }
            Mode.DASH -> {
                var seg by remember { mutableIntStateOf(Prefs.dashSegMin) }
                var auto by remember { mutableStateOf(Prefs.dashAutoRec) }
                var open by remember { mutableStateOf(Prefs.dashOpenStart) }
                var speed by remember { mutableStateOf(Prefs.dashSpeed) }
                var bump by remember { mutableStateOf(Prefs.dashBumpLock) }
                var night by remember { mutableIntStateOf(Prefs.dashNight) }
                SectionLabel("Loop recording")
                GlassCard {
                    Text("Clip length", style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(8.dp))
                    val opts = listOf(1, 3, 5, 10)
                    Segmented(opts.map { "$it min" }, opts.indexOf(seg).coerceAtLeast(0), { seg = opts[it]; Prefs.dashSegMin = seg })
                    SmallNote("The oldest clips are deleted when the space for recordings is full (Settings > Storage). Locked clips stay.",
                        Modifier.padding(top = 8.dp))
                }
                SectionLabel("Start")
                GlassCard(padding = 12.dp) {
                    SettingRow(Icons.Filled.FiberManualRecord, "Record as soon as it starts", "", trailing = { CamSwitch(auto) { auto = it; Prefs.dashAutoRec = it } })
                    SettingRow(Icons.Filled.PlayCircle, "Start when I open SYED Cam", "Opens straight into the dashcam",
                        trailing = { CamSwitch(open) { open = it; Prefs.dashOpenStart = it } })
                }
                SectionLabel("On the video")
                GlassCard(padding = 12.dp) {
                    SettingRow(Icons.Filled.Speed, "Speed on the video", "Uses GPS. Date and time are always shown.",
                        trailing = { CamSwitch(speed) { speed = it; Prefs.dashSpeed = it } })
                    SettingRow(Icons.Filled.Lock, "Lock the clip on a hard bump", "Keeps the clip safe after a sudden hit",
                        trailing = { CamSwitch(bump) { bump = it; Prefs.dashBumpLock = it } })
                }
                NightCard(night) { night = it; Prefs.dashNight = it }
            }
        }
        if (Live.running.value && Live.mode.value == mode) SmallNote("Some changes, like speed and bump lock, start the next time you start the camera.",
            Modifier.padding(top = 12.dp, start = 4.dp))
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun NightCard(value: Int, onChange: (Int) -> Unit) {
    SectionLabel("Night boost")
    GlassCard {
        Segmented(listOf("Off", "Auto", "Always"), value, onChange)
        SmallNote("Makes a dark picture brighter. Auto turns it on when the room gets dark.", Modifier.padding(top = 8.dp))
    }
}
