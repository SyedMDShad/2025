package bd.shad.cam

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Finds cameras on the Wi-Fi and saves one with its PIN. */
@Composable
fun AddCameraScreen(onBack: () -> Unit, onAdded: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var found by remember { mutableStateOf(listOf<Net.Found>()) }
    var scanning by remember { mutableStateOf(false) }
    var pick by remember { mutableStateOf<Net.Found?>(null) }
    var manualIp by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    val notifyAsk = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    fun add(f: Net.Found) = synchronized(ctx) {
        if (found.none { it.token == f.token }) found = found + f
        Cams.refresh(f)
    }
    DisposableEffect(Unit) {
        val d = Discovery(ctx) { f -> add(f) }
        d.start()
        onDispose { d.stop() }
    }
    fun scan() {
        if (scanning) return
        scanning = true; msg = ""
        scope.launch {
            withContext(Dispatchers.IO) { Net.scan(Prefs.port) { add(it) } }
            scanning = false
            if (found.isEmpty()) msg = if (Net.onWifi()) "No camera found. Make sure CCTV is started on the other phone." else "This phone is not on Wi-Fi."
        }
    }
    LaunchedEffect(Unit) { delay(2500); if (found.isEmpty()) scan() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        PageHeader("Add a camera", "Phones running CCTV on this Wi-Fi", onBack)
        if (found.isEmpty()) GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Text(if (scanning) "Looking at every address on this Wi-Fi…" else "Looking for cameras…", style = MaterialTheme.typography.bodyMedium)
            }
        }
        found.forEach { f ->
            val saved = Data.cams.any { it.id == f.token }
            Spacer(Modifier.height(10.dp))
            GlassCard(onClick = { pick = f }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Bubble(modeIcon(Mode.of(f.mode)), size = 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(f.name, style = MaterialTheme.typography.titleMedium)
                        SmallNote("${Mode.of(f.mode).label} · ${f.host}")
                    }
                    if (saved) Pill("SAVED", LiveMint, dot = false)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        GhostButton(if (scanning) "Searching…" else "Search the whole Wi-Fi", { scan() }, icon = Icons.Filled.Search)
        SmallNote(msg, Modifier.padding(top = 8.dp, start = 4.dp), color = SignalAmber)
        SectionLabel("Or type the address")
        GlassField(manualIp, { manualIp = it.trim() }, "", placeholder = "Like 192.168.0.12 or 192.168.0.12:8765")
        Spacer(Modifier.height(10.dp))
        GhostButton("Connect", {
            val host = manualIp.substringBefore(':')
            val port = manualIp.substringAfter(':', "").toIntOrNull() ?: Prefs.port
            if (host.isBlank()) return@GhostButton
            msg = ""
            scope.launch {
                val f = withContext(Dispatchers.IO) { Net.hello(host, port, 3000) }
                if (f == null) msg = "No camera answered at that address." else { add(f); pick = f }
            }
        }, icon = Icons.Filled.Link)
        SmallNote("The address and PIN are shown on the camera phone, in the Camera tab.", Modifier.padding(top = 10.dp, start = 4.dp))
        Spacer(Modifier.height(40.dp))
    }

    pick?.let { f ->
        var pin by remember(f) { mutableStateOf(Data.cams.firstOrNull { it.id == f.token }?.pin ?: "") }
        var name by remember(f) { mutableStateOf(f.name) }
        var busy by remember { mutableStateOf(false) }
        var err by remember { mutableStateOf("") }
        GlassDialog(onDismiss = { pick = null }) {
            Text("Add ${f.name}", style = MaterialTheme.typography.titleLarge)
            SmallNote("Type the PIN shown on the camera phone.")
            Spacer(Modifier.height(14.dp))
            GlassField(pin, { pin = it.filter(Char::isDigit).take(8) }, "PIN", number = true)
            Spacer(Modifier.height(10.dp))
            GlassField(name, { name = it.take(40) }, "Name", placeholder = "Like Living room")
            SmallNote(err, Modifier.padding(top = 8.dp), color = RecRed)
            Spacer(Modifier.height(16.dp))
            PrimaryButton(if (busy) "Checking…" else "Add camera", {
                if (busy) return@PrimaryButton
                busy = true; err = ""
                val cam = SavedCam(f.token, name.ifBlank { f.name }, f.host, f.port, pin, alerts = true, listen = false)
                scope.launch {
                    val r = withContext(Dispatchers.IO) { runCatching { Net.getJson(cam, "/status") } }
                    busy = false
                    r.onSuccess {
                        val old = Data.cams.firstOrNull { it.id == cam.id }
                        Data.saveCam(if (old != null) old.copy(name = cam.name, host = cam.host, port = cam.port, pin = cam.pin) else cam)
                        if (Build.VERSION.SDK_INT >= 33 && !ctx.has(Manifest.permission.POST_NOTIFICATIONS)) notifyAsk.launch(Manifest.permission.POST_NOTIFICATIONS)
                        ViewerService.sync(ctx)
                        pick = null
                        onAdded(cam.id)
                    }.onFailure { err = if (it is Net.PinException) "Wrong PIN." else "Could not reach the camera." }
                }
            }, enabled = pin.length >= 4)
        }
    }
}
