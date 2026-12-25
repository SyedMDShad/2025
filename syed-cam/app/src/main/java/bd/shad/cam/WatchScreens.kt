package bd.shad.cam

import android.Manifest
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private fun camOf(id: String): SavedCam? = Data.cams.firstOrNull { it.id == id }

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
        SmallNote("This app is now part of CCTV. Get that one from the Store and open Phone cameras there: your cameras and recordings are copied by themselves.", Modifier.padding(bottom = 12.dp))
        if (cams.isEmpty()) {
            GlassCard {
                Bubble(Icons.Filled.Visibility, size = 46.dp)
                Spacer(Modifier.height(12.dp))
                Text("No cameras yet", style = MaterialTheme.typography.titleMedium)
                SmallNote("Start SYED Cam on a spare phone (Camera tab), then add it here. Both phones must be on the same Wi-Fi.")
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
                            online.containsKey(c.id) -> "Offline. Is SYED Cam started on that phone?"
                            else -> "Checking…"
                        }
                        SmallNote(sub)
                    }
                    if (online.containsKey(c.id)) Pill(if (isOn) "ONLINE" else "OFFLINE", if (isOn) LiveMint else SteelDeep)
                }
            }
        }
        if (vpn) SmallNote("Your VPN is on. SYED Cam talks to your cameras straight over the Wi-Fi, so the VPN can stay on.",
            Modifier.padding(top = 14.dp, start = 4.dp))
        SmallNote("Watching works on the same Wi-Fi only. Watching over the internet from far away is not included, because it needs an online relay server and an account.",
            Modifier.padding(top = 10.dp, start = 4.dp))
        TabBarSpace()
    }
}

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
            if (found.isEmpty()) msg = if (Net.onWifi()) "No camera found. Make sure SYED Cam is started on the other phone." else "This phone is not on Wi-Fi."
        }
    }
    LaunchedEffect(Unit) { delay(2500); if (found.isEmpty()) scan() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        PageHeader("Add a camera", "Phones running SYED Cam on this Wi-Fi", onBack)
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
                if (f == null) msg = "No SYED Cam camera answered at that address." else { add(f); pick = f }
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

/** Live video from one camera, with sound, talk, record and alerts. */
@Composable
fun LiveViewScreen(camId: String, onBack: () -> Unit, onClips: () -> Unit, onEvents: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var cam by remember { mutableStateOf(camOf(camId)) }
    val c0 = cam ?: run { LaunchedEffect(Unit) { onBack() }; return }
    var frame by remember { mutableStateOf<Bitmap?>(null) }
    var linkState by remember { mutableStateOf("connecting") }
    var status by remember { mutableStateOf<JSONObject?>(null) }
    var listen by remember { mutableStateOf(false) }
    var talking by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var fill by remember { mutableStateOf(false) }
    var showPin by remember { mutableStateOf(false) }
    var level by remember { mutableFloatStateOf(0f) }
    val bgListening by Watch.listening.collectAsState()
    val landscape = LocalConfiguration.current.screenWidthDp > LocalConfiguration.current.screenHeightDp

    val reader = remember {
        MjpegReader({ camOf(camId) ?: c0 }, { b ->
            val old = frame
            frame = b
            if (old != null && old !== b) { /* let the old picture go */ }
        }, { s -> linkState = s; if (s == "pin") showPin = true })
    }
    val player = remember { AudioPlayer({ camOf(camId) ?: c0 }) { level = it } }
    var talker by remember { mutableStateOf<TalkSender?>(null) }
    val micAsk = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) note = "Allow the microphone to talk to the camera."
    }

    DisposableEffect(Unit) {
        reader.start()
        onDispose { reader.stop(); player.stop(); talker?.stop() }
    }
    LaunchedEffect(listen, bgListening) {
        // Do not play the same camera twice when it is already playing in the background.
        if (listen && bgListening != camId) player.start() else player.stop()
    }
    LaunchedEffect(Unit) {
        while (true) {
            val c = camOf(camId) ?: break
            val r = withContext(Dispatchers.IO) { runCatching { Net.getJson(c, "/status") } }
            r.onSuccess { status = it }
            if (r.isFailure && linkState == "offline") withContext(Dispatchers.IO) { runCatching { Cams.relocate(Net.app, c) } }
            cam = camOf(camId)
            delay(2000)
        }
    }
    LaunchedEffect(note) { if (note.isNotEmpty()) { delay(3000); note = "" } }

    fun cmd(what: String) {
        val c = camOf(camId) ?: return
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Net.getJson(c, "/cmd?do=$what") } }
            r.onSuccess { status = it; if (what == "lock") note = if (it.optBoolean("ok")) "Clip locked on the camera." else "Nothing to lock yet." }
                .onFailure { note = "Could not reach the camera." }
        }
    }

    val st = status
    val recording = st?.optBoolean("recording") == true
    val mode = Mode.of(st?.optString("mode"))

    Box(Modifier.fillMaxSize().background(Carbon)) {
        Column(Modifier.fillMaxSize().then(if (landscape) Modifier else Modifier.systemBarsPadding())) {
            if (!landscape) Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassCircleButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(cam?.name ?: "", style = MaterialTheme.typography.titleLarge, color = Platinum, maxLines = 1)
                    Text(mode.label + (st?.optInt("battery", -1)?.takeIf { it >= 0 }?.let { " · battery $it%" } ?: ""),
                        style = MaterialTheme.typography.bodySmall, color = Steel)
                }
                GlassCircleButton(Icons.Filled.Notifications, "Alerts on camera", onEvents)
                Spacer(Modifier.width(8.dp))
                GlassCircleButton(Icons.Filled.VideoLibrary, "Recordings on camera", onClips)
            }
            // Video
            Box(Modifier.fillMaxWidth().then(if (landscape) Modifier.fillMaxHeight() else Modifier.weight(1f))
                .pointerInput(Unit) { detectTapGestures(onDoubleTap = { fill = !fill }) }) {
                val f = frame
                if (f != null) Image(f.asImageBitmap(), "Live video", Modifier.fillMaxSize(), contentScale = if (fill) ContentScale.Crop else ContentScale.Fit)
                else Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (linkState != "offline") CircularProgressIndicator(color = Steel, strokeWidth = 2.dp)
                    Spacer(Modifier.height(12.dp))
                    Text(when (linkState) {
                        "offline" -> "The camera is offline. Is SYED Cam started on it, on the same Wi-Fi?"
                        "pin" -> "Wrong PIN."
                        else -> "Connecting…"
                    }, color = Steel, modifier = Modifier.padding(horizontal = 30.dp))
                }
                Row(Modifier.align(Alignment.TopStart).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (landscape) { GlassCircleButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack, size = 38.dp); Spacer(Modifier.width(8.dp)) }
                    if (recording) Pill("REC", RecRed, solid = true) else if (f != null && linkState == "live") Pill("LIVE", LiveMint)
                    if (st?.optBoolean("night") == true) { Spacer(Modifier.width(6.dp)); Pill("NIGHT", Steel, dot = false) }
                    if (linkState == "reconnecting") { Spacer(Modifier.width(6.dp)); Pill("RECONNECTING", SignalAmber) }
                }
                if (note.isNotEmpty()) Pill(note, Platinum, Modifier.align(Alignment.BottomCenter).padding(10.dp), dot = false)
                if (talking) Pill("Talking…", SignalAmber, Modifier.align(Alignment.TopCenter).padding(12.dp))
            }
            if (!landscape) {
                // Levels
                Column(Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
                    if (mode == Mode.BABY || listen) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.GraphicEq, null, tint = Steel, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            LevelBar(if (listen) level * 1.6f else (st?.optDouble("sound", 0.0) ?: 0.0).toFloat(), SignalAmber)
                        }
                    }
                    if (mode == Mode.CCTV) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.DirectionsRun, null, tint = Steel, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            LevelBar((st?.optDouble("motion", 0.0) ?: 0.0).toFloat(), RecRed, mark = 0.5f)
                        }
                    }
                    if (mode == Mode.DASH) {
                        val sp = st?.optDouble("speed", -1.0) ?: -1.0
                        Text(if (sp >= 0) "${sp.toInt()} km/h" else "Speed: waiting for GPS", color = Platinum, style = MaterialTheme.typography.titleMedium)
                    }
                }
                // Controls
                Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    CtrlButtonDark(if (listen) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff, if (listen) "Sound on" else "Listen", active = listen) { listen = !listen }
                    // Hold to talk
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(66.dp)
                        .semantics { contentDescription = "Hold to talk" }
                        .pointerInput(Unit) {
                            detectTapGestures(onPress = {
                                if (!ctx.has(Manifest.permission.RECORD_AUDIO)) { micAsk.launch(Manifest.permission.RECORD_AUDIO); return@detectTapGestures }
                                val c = camOf(camId) ?: return@detectTapGestures
                                val t = TalkSender(c)
                                talker = t; talking = true
                                t.start { e -> note = e }
                                tryAwaitRelease()
                                t.stop(); talking = false
                            })
                        }) {
                        Box(Modifier.size(52.dp).clip(CircleShape).background(if (talking) SolidColor(SignalAmber) else SolidColor(Color.White.copy(alpha = 0.1f)))
                            .border(1.dp, Glass.edge(), CircleShape), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Mic, null, tint = Platinum, modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.height(5.dp))
                        Text("Hold to talk", fontSize = 11.sp, color = Steel, maxLines = 1)
                    }
                    CtrlButtonDark(if (recording) Icons.Filled.Stop else Icons.Filled.FiberManualRecord, if (recording) "Stop rec" else "Record", red = !recording) {
                        cmd(if (recording) "rec_off" else "rec_on")
                    }
                    CtrlButtonDark(Icons.Filled.PhotoCamera, "Photo") {
                        val c = camOf(camId) ?: return@CtrlButtonDark
                        scope.launch {
                            val b = withContext(Dispatchers.IO) { runCatching { Net.get(c, "/snap.jpg", 10_000).bytes() }.getOrNull() }
                            note = if (b != null && b.size > 100 && Clips.savePicture(ctx, b, "SYED_Cam_${Fmt.fileStamp(System.currentTimeMillis())}.jpg"))
                                "Photo saved to your gallery." else "Could not take a photo."
                        }
                    }
                    CtrlButtonDark(Icons.Filled.MoreHoriz, "More") { showPin = false; moreOpen.value = true }
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    if (moreOpen.value) {
        val c = cam ?: c0
        GlassDialog(onDismiss = { moreOpen.value = false }) {
            Text(c.name, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(10.dp))
            SettingRow(Icons.Filled.Notifications, "Alerts on this phone", "Motion, crying and other alerts, even when SYED Cam is closed",
                trailing = { CamSwitch(c.alerts) { v -> Data.saveCam(c.copy(alerts = v)); cam = camOf(camId); ViewerService.sync(ctx); ViewerService.instance?.refresh() } })
            SettingRow(Icons.Filled.Hearing, "Listen in the background", "Keeps playing the camera's sound when you leave the app",
                trailing = { CamSwitch(c.listen) { v ->
                    Data.cams.filter { it.listen && it.id != c.id }.forEach { Data.saveCam(it.copy(listen = false)) }
                    Data.saveCam(c.copy(listen = v)); cam = camOf(camId); ViewerService.sync(ctx); ViewerService.instance?.refresh()
                } })
            SoftDivider()
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                CtrlButton(Icons.Filled.Lock, "Lock clip") { cmd("lock") }
                CtrlButton(if (st?.optBoolean("torch") == true) Icons.Filled.FlashlightOff else Icons.Filled.FlashlightOn, "Light") {
                    cmd(if (st?.optBoolean("torch") == true) "torch_off" else "torch_on")
                }
                CtrlButton(Icons.Filled.Cameraswitch, "Switch") { cmd("switch") }
                CtrlButton(Icons.Filled.NightsStay, when (st?.optString("nightMode")) { "on" -> "Night on"; "off" -> "Night off"; else -> "Night auto" }) {
                    cmd(when (st?.optString("nightMode")) { "on" -> "night_off"; "off" -> "night_auto"; else -> "night_on" })
                }
            }
            if (st?.optString("manual") != "auto") {
                Spacer(Modifier.height(6.dp))
                GhostButton("Let the camera decide when to record", { cmd("rec_auto") }, icon = Icons.Filled.AutoMode)
            }
            Spacer(Modifier.height(10.dp))
            GhostButton("Change PIN", { moreOpen.value = false; showPin = true }, icon = Icons.Filled.Password)
            Spacer(Modifier.height(8.dp))
            GhostButton("Remove this camera", {
                Data.removeCam(c.id); ViewerService.sync(ctx); ViewerService.instance?.refresh(); moreOpen.value = false; onBack()
            }, icon = Icons.Filled.Delete, color = RecRed)
        }
    }
    if (showPin) {
        var pin by remember { mutableStateOf("") }
        GlassDialog(onDismiss = { showPin = false }) {
            Text("Camera PIN", style = MaterialTheme.typography.titleLarge)
            SmallNote("Type the PIN shown on the camera phone, in its Camera tab.")
            Spacer(Modifier.height(12.dp))
            GlassField(pin, { pin = it.filter(Char::isDigit).take(8) }, "PIN", number = true)
            Spacer(Modifier.height(14.dp))
            PrimaryButton("Save", {
                val c = camOf(camId) ?: return@PrimaryButton
                Data.saveCam(c.copy(pin = pin)); cam = camOf(camId); showPin = false
                reader.stop(); reader.start()
            }, enabled = pin.length >= 4)
        }
    }
}

private val moreOpen = mutableStateOf(false)

@Composable
fun CtrlButtonDark(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, red: Boolean = false, active: Boolean = false, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(66.dp).clip(RoundedCornerShape(16.dp))
        .clickable(onClick = onClick).padding(vertical = 4.dp).semantics { contentDescription = label }) {
        Box(Modifier.size(52.dp).clip(CircleShape)
            .background(if (red) RecBrush else if (active) AccentBrushH else SolidColor(Color.White.copy(alpha = 0.1f)))
            .border(1.dp, Glass.edge(), CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (active) OnAccent else Platinum, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(5.dp))
        Text(label, fontSize = 11.sp, color = Steel, maxLines = 1)
    }
}

/** Recordings that are on a camera phone. */
@Composable
fun RemoteClipsScreen(camId: String, onBack: () -> Unit, onPlay: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<JSONObject>?>(null) }
    var err by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) {
        val c = camOf(camId) ?: return@LaunchedEffect
        val r = withContext(Dispatchers.IO) { runCatching { JSONArray(Net.get(c, "/clips", 20_000).text()) } }
        r.onSuccess { a -> list = (0 until a.length()).map { a.getJSONObject(it) }; err = "" }.onFailure { err = "Could not reach the camera." }
    }
    fun act(what: String, name: String) {
        val c = camOf(camId) ?: return
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { Net.getJson(c, "/cmd?do=$what&name=${Net.enc(name)}") } }
            reload++
        }
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        item { PageHeader("Recordings on camera", camOf(camId)?.name ?: "", onBack) }
        if (err.isNotEmpty()) item { SmallNote(err, color = RecRed) }
        if (note.isNotEmpty()) item { SmallNote(note, Modifier.padding(bottom = 8.dp), color = LiveMint) }
        val l = list
        if (l == null && err.isEmpty()) item { CircularProgressIndicator(Modifier.padding(20.dp), color = MaterialTheme.colorScheme.primary) }
        if (l != null && l.isEmpty()) item { GlassCard { Text("No recordings on this camera yet.") } }
        items(l ?: emptyList(), key = { it.optString("name") }) { o ->
            val name = o.optString("name")
            var thumb by remember(name) { mutableStateOf<Bitmap?>(null) }
            LaunchedEffect(name) {
                val c = camOf(camId) ?: return@LaunchedEffect
                thumb = withContext(Dispatchers.IO) { runCatching { val b = Net.get(c, "/thumb/${Net.enc(name)}").bytes(); BitmapFactory.decodeByteArray(b, 0, b.size) }.getOrNull() }
            }
            ClipRow(thumb, Mode.of(o.optString("mode")), o.optLong("start"), o.optLong("dur"), o.optLong("size"), o.optBoolean("locked"),
                onPlay = { onPlay(name) },
                actions = listOf(
                    (if (o.optBoolean("locked")) "Unlock" else "Lock") to { act(if (o.optBoolean("locked")) "unlockclip" else "lockclip", name) },
                    "Save to this phone" to {
                        note = "Saving…"
                        scope.launch {
                            val c = camOf(camId)
                            val ok = c != null && withContext(Dispatchers.IO) { runCatching { Clips.saveStream(ctx, name) { Net.get(c, "/clip/${Net.enc(name)}", 30_000) } }.getOrDefault(false) }
                            note = if (ok) "Saved to your gallery (Movies/SYED Cam)." else "Could not save it."
                        }
                    },
                    "Delete" to { act("delete", name) }
                ))
        }
        item { Spacer(Modifier.height(40.dp)) }
    }
}

/** Alerts saved on a camera phone. */
@Composable
fun RemoteEventsScreen(camId: String, onBack: () -> Unit) {
    var list by remember { mutableStateOf<List<CamEvent>?>(null) }
    var err by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val c = camOf(camId) ?: return@LaunchedEffect
        val r = withContext(Dispatchers.IO) { runCatching { JSONArray(Net.get(c, "/events/list", 20_000).text()) } }
        r.onSuccess { a -> list = (0 until a.length()).map { CamEvent.from(a.getJSONObject(it)) } }.onFailure { err = "Could not reach the camera." }
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        item { PageHeader("Alerts", camOf(camId)?.name ?: "", onBack) }
        if (err.isNotEmpty()) item { SmallNote(err, color = RecRed) }
        val l = list
        if (l == null && err.isEmpty()) item { CircularProgressIndicator(Modifier.padding(20.dp), color = MaterialTheme.colorScheme.primary) }
        if (l != null && l.isEmpty()) item { GlassCard { Text("No alerts yet.") } }
        items(l ?: emptyList(), key = { it.time.toString() + it.type }) { e ->
            var pic by remember(e) { mutableStateOf<Bitmap?>(null) }
            LaunchedEffect(e) {
                val c = camOf(camId) ?: return@LaunchedEffect
                if (e.snap.isNotEmpty()) pic = withContext(Dispatchers.IO) { runCatching { val b = Net.get(c, "/event/${e.snap}").bytes(); BitmapFactory.decodeByteArray(b, 0, b.size) }.getOrNull() }
            }
            EventRow(e, pic)
        }
        item { Spacer(Modifier.height(40.dp)) }
    }
}

@Composable
fun EventRow(e: CamEvent, pic: Bitmap?) {
    Spacer(Modifier.height(10.dp))
    GlassCard(padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (pic != null) Image(pic.asImageBitmap(), null, Modifier.width(96.dp).height(64.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
            else Bubble(eventIcon(e.type), size = 44.dp, red = e.type == "motion" || e.type == "cry")
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(e.text, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
                SmallNote("${Fmt.day(e.time)} · ${Fmt.clockSec(e.time)}")
            }
        }
    }
}
