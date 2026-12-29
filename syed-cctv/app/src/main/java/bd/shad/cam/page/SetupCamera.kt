package bd.shad.cam

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
internal fun SetupCamera(act: MainActivity, error: String, onModeSettings: (Mode) -> Unit) {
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
        } else note = "CCTV needs the camera permission to work as a camera. You can allow it in the phone's app settings."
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
                Text("Open CCTV on your main phone and go to Watch. Both phones must be on the same Wi-Fi. It works with your VPN on.",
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
                        Text("Let CCTV run without battery limits", style = MaterialTheme.typography.bodyLarge)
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
