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
import androidx.compose.material.icons.rounded.CheckCircle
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

@Composable
fun AddRemoteScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var link by remember { mutableStateOf<Link?>(null) }
    var shared by remember { mutableStateOf<List<SharedDvr>>(emptyList()) }
    var adding by remember { mutableStateOf<SharedDvr?>(null) }
    var addEp by remember { mutableStateOf<Endpoint?>(null) }

    fun ask(l: Link) {
        busy = true; msg = "Asking the sharing phone…"
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Signal.hello(l) } }
            busy = false
            r.onSuccess { list ->
                shared = list
                val nl = l.copy(serials = list.map { it.serial })
                Store.putLink(nl); link = nl; Remote.fresh()
                msg = if (list.isEmpty()) "The sharing phone answered, but it found no recorder on its Wi-Fi yet." else null
            }.onFailure { msg = it.message ?: "No answer" }
        }
    }

    PageColumn {
        TopBar("Add from a sharing phone", sub = "Watch from far away", onBack = { Nav.back() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Glass(Modifier.fillMaxWidth()) {
                InfoLine("On the phone at the recorder's place, open CCTV, Settings, Connection, Share this place. Turn sharing on and send its code to yourself. Type that code here.")
            }
            Gap(12)
            if (link == null) {
                Field(code, { code = it }, "Link code (24 letters)")
                Gap(8)
                Field(name, { name = it }, "Name for that phone, like Home phone")
                Gap(12)
                SignalButton("Connect", Modifier.fillMaxWidth(), enabled = Crypto.valid(code) && !busy, busy = busy, icon = Icons.Rounded.Link) {
                    val norm = Crypto.normalize(code)
                    val existing = Store.links.firstOrNull { Crypto.normalize(it.code) == norm }
                    val l = existing ?: Link(UUID.randomUUID().toString(), name.trim().ifEmpty { "Sharing phone" }, Vault.enc(norm))
                    ask(l)
                }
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
                        val added = Store.site(d.serial) != null
                        RowItem(Icons.Rounded.Videocam, d.name.ifBlank { d.model }, "${d.model} · ${d.serial}", onClick = {
                            adding = d; addEp = null; busy = true; msg = "Opening the encrypted link…"
                            scope.launch {
                                val ep = withContext(Dispatchers.IO) {
                                    runCatching { Remote.drop(d.serial); Tunnel(ctx, link!!, d.serial).also { it.open() } }
                                }
                                busy = false
                                ep.onSuccess { t -> addEp = t.endpoint; msg = null; keepTunnel(t) }
                                    .onFailure { msg = it.message; adding = null }
                            }
                        }) { if (added) Chip("Added", Good) }
                    }
                }
                Gap(10)
                GhostButton("Ask again", Modifier.fillMaxWidth(), Icons.Rounded.Search) { link?.let { ask(it) } }
            }
            msg?.let { Gap(12); InfoLine(it, if (busy) InkSoft else Amber) }
            Gap(30)
        }
    }
    val a = adding; val e = addEp
    if (a != null && e != null) {
        LoginDialog(a.name.ifBlank { a.model }, a.serial, e, Found("", a.model, "", a.serial), a) { adding = null; addEp = null }
    }
}

/** Keeps a link opened during set-up so the home screen can use it straight away. */
private fun keepTunnel(t: Tunnel) = Remote.adopt(t)
