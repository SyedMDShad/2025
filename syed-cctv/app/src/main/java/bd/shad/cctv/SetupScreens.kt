package bd.shad.cctv

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** Names for the owner's two recorders, used the first time each is added. */
private val KNOWN = mapOf("AW5786180" to "Home", "FC0048217" to "Madrasa")

sealed class TryResult {
    data class Ok(val site: Site) : TryResult()
    data class Stop(val msg: String) : TryResult()
}

/**
 * Logs in carefully: one password at a time, with a pause between tries, and it stops well before
 * the recorder's lock-out (Hikvision locks logins after a few wrong tries).
 */
object LoginRunner {
    suspend fun run(ep: Endpoint, found: Found?, user: String, candidates: List<String>, keyHint: String,
                    say: (String) -> Unit): TryResult = withContext(Dispatchers.IO) {
        val key = found?.serial?.ifEmpty { null } ?: keyHint
        if (candidates.isEmpty()) return@withContext TryResult.Stop("Type the recorder's password, or save some passwords in Settings.")
        var tried = 0
        for (pw in candidates.distinct()) {
            val wait = Store.minutesUntilTryAllowed(key)
            if (wait > 0) return@withContext TryResult.Stop("To keep the recorder from locking, the app waits before more tries. Try again in about $wait min.")
            if (tried > 0) { say("Trying the next password…"); delay(5000) } else say("Checking the password…")
            tried++
            when (val r = Dvr(ep, Auth(user, pw)).userCheck()) {
                is bd.shad.cctv.Login.Ok -> {
                    Store.clearWrong(key)
                    say("Reading the cameras…")
                    return@withContext runCatching { build(ep, found, user, pw) }
                        .fold({ TryResult.Ok(it) }, { TryResult.Stop("Logged in, but couldn't read the recorder: ${it.message}") })
                }
                is bd.shad.cctv.Login.Wrong -> {
                    Store.addWrong(key)
                    if (r.lockedMin != null) return@withContext TryResult.Stop("The recorder has locked logins for about ${r.lockedMin} min. Try again after that.")
                    if (r.triesLeft != null && r.triesLeft <= 2) return@withContext TryResult.Stop(
                        "Wrong password. The recorder allows only ${r.triesLeft} more tries before it locks, so the app stopped here.")
                }
                is bd.shad.cctv.Login.Fail -> return@withContext TryResult.Stop(r.msg)
            }
        }
        TryResult.Stop(if (candidates.size > 1) "None of these passwords worked." else "Wrong password.")
    }

    private fun build(ep: Endpoint, found: Found?, user: String, pw: String): Site {
        val d = Dvr(ep, Auth(user, pw))
        val info = d.deviceInfo()
        val serial = info.serial.ifEmpty { found?.serial ?: ep.host }
        val old = Store.site(serial)
        val cams = d.channels()
        val rtsp = if (ep.remote) old?.rtsp ?: 554 else d.rtspPort()
        val name = old?.name ?: KNOWN[serial] ?: info.name.ifBlank { info.model }
        val hidden = old?.hidden ?: cams.filter { it.noVideo }.map { it.ch }.toSet()
        val ip = if (ep.remote) old?.ip ?: "" else ep.host
        return Site(serial, info.fullSerial, info.model.ifEmpty { found?.model ?: "Hikvision" }, name, ip,
            if (ep.remote) old?.http ?: 80 else ep.http, rtsp, user, Vault.enc(pw), cams, hidden, old?.names ?: emptyMap())
    }
}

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

@Composable
fun LoginDialog(title: String, sub: String, ep: Endpoint, found: Found?, preset: SharedDvr?, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var user by remember { mutableStateOf(preset?.user?.ifEmpty { null } ?: Store.site(found?.serial ?: "")?.user ?: "admin") }
    var pw by remember { mutableStateOf("") }
    var useSaved by remember { mutableStateOf(Store.savedPasswords.isNotEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var show by remember { mutableStateOf(false) }
    val hasPreset = !preset?.pass.isNullOrEmpty()
    AlertDialog(onDismissRequest = { if (!busy) onClose() }, containerColor = NightHi,
        title = { Column { Text(title, color = Ink); Text(sub, color = InkSoft, fontSize = 13.sp) } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (hasPreset) { InfoLine("The sharing phone already has this recorder's login. It will be tried first."); Gap(10) }
                Field(user, { user = it.trim() }, "User name")
                Gap(8)
                Box {
                    Field(pw, { pw = it }, "Password", password = !show)
                    Box(Modifier.align(Alignment.CenterEnd).padding(end = 6.dp, top = 6.dp)) {
                        RoundIcon(if (show) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, "Show password", { show = !show }, size = 36)
                    }
                }
                if (Store.savedPasswords.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(useSaved, { useSaved = it }, colors = CheckboxDefaults.colors(checkedColor = Lime, checkmarkColor = Night))
                        Text("Also try my ${Store.savedPasswords.size} saved password${if (Store.savedPasswords.size > 1) "s" else ""}", color = Ink, fontSize = 14.sp)
                    }
                }
                InfoLine("Passwords are tried one at a time with a pause, and the app stops before the recorder locks.", InkDim)
                if (busy) { Gap(10); Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(16.dp), color = Lime, strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)); InfoLine(msg ?: "") } }
                else if (msg != null) { Gap(10); InfoLine(msg!!, Amber) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                val list = buildList {
                    if (hasPreset) add(preset!!.pass)
                    if (pw.isNotEmpty()) add(pw)
                    if (useSaved) addAll(Store.passwords())
                }
                busy = true
                scope.launch {
                    val r = LoginRunner.run(ep, found, user.ifEmpty { "admin" }, list, sub) { m -> scope.launch { msg = m } }
                    busy = false
                    when (r) {
                        is TryResult.Ok -> {
                            if (pw.isNotEmpty()) Store.addPassword(pw)
                            Store.putSite(r.site)
                            Nav.reach[r.site.serial] = Reach(if (ep.remote) ep else Conn.local(r.site), false)
                            onClose(); Nav.home()
                        }
                        is TryResult.Stop -> msg = r.msg
                    }
                }
            }) { Text("Connect", color = Lime) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onClose) { Text("Cancel", color = InkSoft) } })
}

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
                Store.putLink(nl); link = nl
                msg = if (list.isEmpty()) "The sharing phone answered, but it found no recorder on its Wi-Fi yet." else null
            }.onFailure { msg = it.message ?: "No answer" }
        }
    }

    PageColumn {
        TopBar("Add from a sharing phone", sub = "Watch from far away", onBack = { Nav.back() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Glass(Modifier.fillMaxWidth()) {
                InfoLine("On the phone at the recorder's place, open SYED CCTV, Settings, Share this place. Turn sharing on and send its code to yourself. Type that code here.")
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
                        }) { if (added) Chip("Added", Lime) }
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
                        }) { Chip(if (shown) "Shown" else "Hidden", if (shown) Lime else InkDim, dot = false) }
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
        confirmButton = { TextButton(onClick = { Store.removeSite(serial); Conn.forget(serial); Nav.reach.remove(serial); del = false; Nav.home() }) { Text("Remove", color = LiveRed) } },
        dismissButton = { TextButton(onClick = { del = false }) { Text("Cancel", color = InkSoft) } })
}

fun Context.copyText(label: String, text: String) {
    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    cm.setPrimaryClip(android.content.ClipData.newPlainText(label, text))
}
