package bd.shad.cam

import android.Manifest
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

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
                        "offline" -> "The camera is offline. Is CCTV started on it, on the same Wi-Fi?"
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
            SettingRow(Icons.Filled.Notifications, "Alerts on this phone", "Motion, crying and other alerts, even when CCTV is closed",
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
