package bd.shad.cam

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Monitor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal fun camOf(id: String): SavedCam? = Data.cams.firstOrNull { it.id == id }

/** Saved cameras, with their state. */
@Composable
fun WatchScreen(onOpen: (String) -> Unit, onAdd: () -> Unit) {
    var cams by remember { mutableStateOf(Data.cams) }
    val state by Watch.state.collectAsState()
    var online by remember { mutableStateOf(mapOf<String, JSONObject?>()) }
    var vpn by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            cams = Data.cams
            vpn = Net.vpnOn()
            val res = withContext(Dispatchers.IO) {
                cams.associate { c -> c.id to runCatching { Net.getJson(c, "/status") }.getOrNull() }
            }
            online = res
            // A camera that moved to a new Wi-Fi address is found again by its id.
            withContext(Dispatchers.IO) { res.filterValues { it == null }.keys.forEach { id -> camOf(id)?.let { runCatching { Cams.relocate(Net.app, it) } } } }
            cams = Data.cams
            delay(6000)
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        LargeTitle("Watch", "Your cameras") {
            GlassCircleButton(Icons.Filled.Add, "Add camera", onAdd)
        }
        HandoverNote()
        if (cams.isEmpty()) {
            GlassCard {
                Bubble(Icons.Outlined.Monitor, size = 46.dp)
                Spacer(Modifier.height(12.dp))
                Text("No cameras yet", style = MaterialTheme.typography.titleMedium)
                SmallNote("Start CCTV on a spare phone (Camera tab), then add it here. Both phones must be on the same Wi-Fi.")
                Spacer(Modifier.height(14.dp))
                PrimaryButton("Add a camera", onAdd, icon = Icons.Filled.Add)
            }
        }
        cams.forEach { c ->
            val st = online[c.id]
            val isOn = st != null && st.optBoolean("running", true)
            Spacer(Modifier.height(10.dp))
            GlassCard(onClick = { onOpen(c.id) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Bubble(modeIcon(Mode.of(st?.optString("mode"))), size = 44.dp, red = st?.optBoolean("recording") == true)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        val sub = when {
                            st != null -> buildString {
                                append(Mode.of(st.optString("mode")).label)
                                if (st.optBoolean("recording")) append(" · recording")
                                val b = st.optInt("battery", -1); if (b >= 0) append(" · battery $b%")
                            }
                            state[c.id] == "pin" -> "The PIN has changed. Open to enter it again."
                            online.containsKey(c.id) -> "Offline. Is CCTV started on that phone?"
                            else -> "Checking…"
                        }
                        SmallNote(sub)
                    }
                    if (online.containsKey(c.id)) Pill(if (isOn) "ONLINE" else "OFFLINE", if (isOn) LiveMint else SteelDeep)
                }
            }
        }
        if (vpn) SmallNote("Your VPN is on. CCTV talks to your cameras straight over the Wi-Fi, so the VPN can stay on.",
            Modifier.padding(top = 14.dp, start = 4.dp))
        SmallNote("Watching works on the same Wi-Fi only. Watching over the internet from far away is not included, because it needs an online relay server and an account.",
            Modifier.padding(top = 10.dp, start = 4.dp))
        TabBarSpace()
    }
}
