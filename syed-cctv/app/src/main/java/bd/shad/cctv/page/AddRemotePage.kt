package bd.shad.cctv

import android.content.ClipboardManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Pairing with the phone at a recorder's place. Its recorders stand on the page Cameras right after. */
@Composable
fun AddRemoteScreen(code0: String = "", name0: String = "") {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf(code0) }
    var name by remember { mutableStateOf(name0) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var link by remember { mutableStateOf<Link?>(null) }
    var shared by remember { mutableStateOf<List<SharedDvr>>(emptyList()) }

    fun ask(l: Link) {
        busy = true; msg = "Asking the sharing phone…"
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Signal.hello(l) } }
            busy = false
            r.onSuccess { list ->
                shared = list
                Remote.fresh(); link = Pairing.take(l, list); LinkKeeper.sync()
                msg = if (list.isEmpty()) "The sharing phone answered, but it found no recorder on its Wi-Fi yet." else null
            }.onFailure { msg = it.message ?: "No answer" }
        }
    }

    PageColumn {
        TopBar("Add from a sharing phone", sub = "Watch from far away", onBack = { Nav.back() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            if (link == null) {
                Glass(Modifier.fillMaxWidth()) {
                    InfoLine("On the phone at the recorder's place, open CCTV, Settings, Connection, Share this place. Turn sharing on, copy its code and send it to yourself. Paste that code here.")
                }
                Gap(12)
                Field(code, { code = if (Crypto.valid(it)) it else Crypto.find(it) ?: it }, "Link code (24 letters)")
                Gap(8)
                // The code in the wrong box goes to the right one.
                Field(name, { n -> val c = Crypto.find(n); if (c == null) name = n else { name = if (Crypto.valid(code)) name else code.trim(); code = c } }, "Name for that phone, like Home phone")
                Gap(12)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton("Paste the code", Modifier.weight(1f).height(52.dp), Icons.Rounded.ContentPaste) {
                        val t = runCatching { ctx.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString() }.getOrNull().orEmpty()
                        val c = Crypto.find(t)
                        if (c == null) msg = "There is no link code in what you copied last." else { code = c; msg = null }
                    }
                    SignalButton("Connect", Modifier.weight(1f), enabled = Crypto.valid(code) && !busy, busy = busy, icon = Icons.Rounded.Link) {
                        val norm = Crypto.normalize(code)
                        val existing = Store.links.firstOrNull { Crypto.normalize(it.code) == norm }
                        ask(existing ?: Link(UUID.randomUUID().toString(), name.trim().ifEmpty { "Sharing phone" }, Vault.enc(norm)))
                    }
                }
                if (!busy) Crypto.wrong(code)?.let { Gap(10); InfoLine(it, Amber) }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = Lime, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Paired with ${link!!.name}", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
                SectionTitle("Recorders it shares")
                Glass(Modifier.fillMaxWidth(), pad = 8) {
                    if (shared.isEmpty()) Box(Modifier.padding(10.dp)) { InfoLine("None yet.") }
                    for (d in shared) {
                        val r = Nav.reach[d.serial]
                        RowItem(Icons.Rounded.Videocam, Store.site(d.serial)?.name ?: d.name.ifBlank { d.model },
                            if (d.away) "That phone is not at this place now. A phone on this recorder's own Wi-Fi must share it." else Remote.step[d.serial] ?: d.model) {
                            if (!d.away) when { r?.ep != null -> Chip("Linked", Good); r == null || r.busy -> Chip("Connecting", Amber); else -> Chip("Not reached", InkDim) }
                        }
                    }
                }
                Gap(14)
                if (shared.isEmpty()) GhostButton("Ask again", Modifier.fillMaxWidth(), Icons.Rounded.Search) { link?.let { ask(it) } }
                else SignalButton("Open Cameras", Modifier.fillMaxWidth()) { Nav.home() }
            }
            msg?.let { Gap(12); InfoLine(it, if (busy) InkSoft else Amber) }
            Gap(30)
        }
    }
}
