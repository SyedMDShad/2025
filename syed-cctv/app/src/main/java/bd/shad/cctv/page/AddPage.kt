package bd.shad.cctv

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AddScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var searching by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<List<Found>>(emptyList()) }
    var scanned by remember { mutableStateOf<List<String>>(emptyList()) }
    var manual by remember { mutableStateOf("") }
    var pick by remember { mutableStateOf<Found?>(null) }
    val onWifi = Net.onWifi()

    fun search() {
        searching = true
        scope.launch {
            val f = withContext(Dispatchers.IO) { Sadp.probe(ctx, 3500) }
            found = f
            if (f.isEmpty()) scanned = withContext(Dispatchers.IO) { Sadp.scan() }
            searching = false
        }
    }
    LaunchedEffect(Unit) { if (onWifi) search() }

    PageColumn {
        TopBar("Add recorder", sub = if (onWifi) "Searching this Wi-Fi" else "Not on Wi-Fi", onBack = { Nav.back() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            if (!onWifi) {
                Glass(Modifier.fillMaxWidth()) {
                    RowItem(Icons.Rounded.Wifi, "Join the recorder's Wi-Fi", "This phone isn't on Wi-Fi. At the recorder's place, connect to its Wi-Fi and come back here.")
                }
                Gap(12)
                GhostButton("Add from a sharing phone instead", Modifier.fillMaxWidth(), Icons.Rounded.Link) { Nav.go(Page.AddRemote) }
                return@Column
            }
            SectionTitle("Found on this Wi-Fi")
            Glass(Modifier.fillMaxWidth(), pad = 8) {
                if (searching) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp), color = Lime, strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp)); InfoLine("Looking for Hikvision recorders…")
                    }
                } else if (found.isEmpty() && scanned.isEmpty()) {
                    Box(Modifier.padding(10.dp)) { InfoLine("No recorder answered. Check this phone is on the recorder's Wi-Fi, or type its address below.") }
                }
                for (f in found) {
                    val added = Store.site(f.serial) != null
                    RowItem(Icons.Rounded.Videocam, f.model, "${f.serial} · ${f.ip}" + if (!f.activated) " · not set up yet" else "",
                        onClick = { pick = f }) { if (added) Chip("Added", Lime) }
                }
                for (ip in scanned) RowItem(Icons.Rounded.Videocam, "Device at $ip", "Possible Hikvision device", tint = Cyan, onClick = {
                    pick = Found(ip, "Hikvision", "", "")
                })
            }
            Gap(10)
            GhostButton("Search again", Modifier.fillMaxWidth(), Icons.Rounded.Refresh) { if (!searching) search() }
            SectionTitle("Or type its address")
            Field(manual, { manual = it.trim() }, "Recorder IP, like 192.168.1.64")
            Gap(10)
            SignalButton("Continue", Modifier.fillMaxWidth(), enabled = manual.count { it == '.' } == 3) {
                pick = Found(manual, "Hikvision", "", "")
            }
            Gap(30)
        }
    }
    pick?.let { f ->
        LoginDialog(f.model, f.serial.ifEmpty { f.ip }, Endpoint(f.ip, f.http, 554, Net.wifiFactory(), false), f, null) { pick = null }
    }
}
