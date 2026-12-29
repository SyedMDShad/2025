package bd.shad.cctv

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import bd.shad.look.SoftSwitch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun EditScreen(serial: String) {
    val site = Store.site(serial) ?: run { Nav.back(); return }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(site.name) }
    var relog by remember { mutableStateOf(false) }
    var del by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    PageColumn {
        TopBar(site.name, sub = "${site.model} · ${site.serial}", onBack = { Nav.back() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Field(name, { name = it }, "Recorder name")
            Gap(8)
            GhostButton("Save name", Modifier.fillMaxWidth()) { Store.updateSite(serial) { it.copy(name = name.trim().ifEmpty { it.model }) } }
            SectionTitle("Cameras")
            Glass(Modifier.fillMaxWidth(), pad = 8) {
                for (c in site.cams) {
                    val shown = c.ch !in site.hidden
                    RowItem(Icons.Rounded.Videocam, site.camName(c.ch), "Channel ${c.ch}" + if (c.noVideo) " · no video" else "",
                        tint = if (shown) Lime else InkDim, onClick = {
                            Store.updateSite(serial) { s -> s.copy(hidden = if (shown) s.hidden + c.ch else s.hidden - c.ch) }
                        }) { SoftSwitch(shown) { Store.updateSite(serial) { s -> s.copy(hidden = if (shown) s.hidden + c.ch else s.hidden - c.ch) } } }
                }
            }
            Gap(10)
            GhostButton("Read cameras again", Modifier.fillMaxWidth(), Icons.Rounded.Refresh) {
                refreshing = true; msg = null
                scope.launch {
                    val r = withContext(Dispatchers.IO) { runCatching {
                        val ep = Conn.resolve(ctx, serial) ?: error("Can't reach the recorder right now")
                        Conn.dvr(site, ep).channels()
                    } }
                    refreshing = false
                    r.onSuccess { cams -> Store.updateSite(serial) { it.copy(cams = cams) }; msg = "Updated." }
                        .onFailure { msg = it.message }
                }
            }
            if (refreshing) { Gap(6); InfoLine("Reading…") }
            msg?.let { Gap(6); InfoLine(it) }
            SectionTitle("Login")
            GhostButton("Change saved login", Modifier.fillMaxWidth()) { relog = true }
            Gap(10)
            GhostButton("Remove this recorder", Modifier.fillMaxWidth(), Icons.Rounded.Delete, color = LiveRed) { del = true }
            Gap(30)
        }
    }
    if (relog) {
        var ep by remember { mutableStateOf<Endpoint?>(null) }
        LaunchedEffect(Unit) { ep = withContext(Dispatchers.IO) { runCatching { Conn.resolve(ctx, serial) }.getOrNull() } }
        val e = ep
        if (e != null) LoginDialog(site.name, site.serial, e, Found(site.ip, site.model, site.fullSerial, site.serial, site.http), null) { relog = false }
    }
    if (del) AlertDialog(onDismissRequest = { del = false }, containerColor = NightHi,
        title = { Text("Remove ${site.name}?", color = Ink) },
        text = { InfoLine("Its login and camera names are removed from this phone. Downloaded videos stay.") },
        confirmButton = { TextButton(onClick = { Store.removeSite(serial); Pairing.forget(serial); Conn.forget(serial); Nav.reach.remove(serial); del = false; Nav.home() }) { Text("Remove", color = LiveRed) } },
        dismissButton = { TextButton(onClick = { del = false }) { Text("Cancel", color = InkSoft) } })
}
