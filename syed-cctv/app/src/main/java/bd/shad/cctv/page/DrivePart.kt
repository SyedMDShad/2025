package bd.shad.cctv

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Composable
internal fun DriveSettings() {
    val ctx = LocalContext.current
    val act = ctx as? android.app.Activity
    var connected by remember { mutableStateOf(Drive.connected(ctx)) }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var wifiOnly by remember { mutableStateOf(Drive.wifiOnly(ctx)) }
    val consent = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult()) { r ->
        connected = Drive.finishConnect(ctx, r.data)
        msg = if (connected) "Connected. Clips sent to Drive go to the CCTV folder." else "Not connected."
        if (connected) DownloadService.start(ctx)
    }
    Glass(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (connected) "Connected" else "Not connected", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                InfoLine("The app can see only the files it puts in your Drive, nothing else.")
            }
            if (connected) Chip("On", Lime)
        }
        Gap(10)
        if (!connected) SignalButton("Connect Google Drive", Modifier.fillMaxWidth(), busy = busy, icon = Icons.Rounded.CloudUpload) {
            if (act == null) return@SignalButton
            busy = true; msg = ""
            Thread {
                val r = runCatching { Drive.connect(act) }
                act.runOnUiThread {
                    busy = false
                    r.onSuccess { pi ->
                        if (pi == null) { connected = true; msg = "Connected."; DownloadService.start(ctx) }
                        else runCatching { consent.launch(androidx.activity.result.IntentSenderRequest.Builder(pi.intentSender).build()) }
                    }.onFailure { e -> msg = "Google said: " + (e.cause?.message ?: e.message ?: "no answer") + ". The one-time Google setup may not be done yet." }
                }
            }.start()
        } else GhostButton("Disconnect", Modifier.fillMaxWidth(), Icons.Rounded.LinkOff, color = InkSoft) { Drive.disconnect(ctx); connected = false }
        Gap(10)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Upload only on Wi-Fi", color = Ink, fontSize = 15.sp)
                InfoLine("Off: also uses mobile data.")
            }
            Switch(wifiOnly, { v -> wifiOnly = v; Drive.setWifiOnly(ctx, v); if (!v) DownloadService.start(ctx) },
                colors = SwitchDefaults.colors(checkedThumbColor = Night, checkedTrackColor = Lime))
        }
        if (msg.isNotEmpty()) { Gap(8); InfoLine(msg, if (connected) Lime else Amber) }
    }
}
