package bd.shad.cam

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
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
fun SettingsScreen(onTheme: (Int) -> Unit, onModeSettings: (Mode) -> Unit) {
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
        LargeTitle("Settings", "Phone cameras")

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
internal fun SensSlider(label: String, value: Int, onChange: (Int) -> Unit) {
    Text("$label: $value of 10", style = MaterialTheme.typography.bodyLarge)
    Slider(value = value.toFloat(), onValueChange = { onChange(it.toInt()) }, valueRange = 1f..10f, steps = 8,
        colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary))
}
