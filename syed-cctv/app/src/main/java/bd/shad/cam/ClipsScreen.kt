package bd.shad.cam

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Recordings and alerts kept on this phone. */
@Composable
fun ClipsScreen(onPlay: (File) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var view by remember { mutableIntStateOf(0) }
    var filter by remember { mutableIntStateOf(0) }
    var clips by remember { mutableStateOf<List<Clip>?>(null) }
    var used by remember { mutableLongStateOf(0L) }
    var free by remember { mutableLongStateOf(0L) }
    var events by remember { mutableStateOf(Data.events) }
    var reload by remember { mutableIntStateOf(0) }
    var note by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }
    val recording by Live.recording.collectAsState()

    LaunchedEffect(reload, recording) {
        while (true) {
            val l = withContext(Dispatchers.IO) { Clips.list(ctx) }
            clips = l
            used = l.sumOf { it.size }
            free = withContext(Dispatchers.IO) { Clips.freeBytes(ctx) }
            events = Data.events
            delay(5000)
        }
    }
    LaunchedEffect(note) { if (note.isNotEmpty()) { delay(3000); note = "" } }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        item {
            LargeTitle("Recordings", "On this phone")
            HandoverNote()
            Segmented(listOf("Recordings", "Alerts"), view, { view = it })
            Spacer(Modifier.height(12.dp))
        }
        if (view == 0) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("All", "CCTV", "Baby", "Dashcam").forEachIndexed { i, t -> GlassChip(t, filter == i, { filter = i }) }
                }
                SmallNote("Using ${Fmt.size(used)} of ${Prefs.limitGb} GB for loop recording · ${Fmt.size(free)} free on the phone. Locked clips are never deleted.",
                    Modifier.padding(top = 10.dp, start = 4.dp, bottom = 4.dp))
                if (note.isNotEmpty()) SmallNote(note, Modifier.padding(start = 4.dp), color = LiveMint)
            }
            if (recording) item {
                Spacer(Modifier.height(10.dp))
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Pill("REC", RecRed, solid = true)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Recording now", style = MaterialTheme.typography.titleMedium)
                            SmallNote("The clip shows in this list as soon as it is saved.")
                        }
                    }
                }
            }
            val l = clips?.filter { filter == 0 || it.mode.ordinal == filter - 1 }
            if (l != null && l.isEmpty() && !recording) item {
                Spacer(Modifier.height(10.dp))
                GlassCard {
                    Bubble(Icons.Filled.VideoLibrary, size = 44.dp)
                    Spacer(Modifier.height(10.dp))
                    Text("No recordings yet", style = MaterialTheme.typography.titleMedium)
                    SmallNote("When this phone works as a camera, its recordings show here.")
                }
            }
            items(l ?: emptyList(), key = { it.name }) { c ->
                var thumb by remember(c.name) { mutableStateOf<Bitmap?>(null) }
                var dur by remember(c.name) { mutableLongStateOf(0L) }
                LaunchedEffect(c.name) {
                    withContext(Dispatchers.IO) { dur = Clips.durationMs(c.file); thumb = Clips.thumb(ctx, c.file) }
                }
                ClipRow(thumb, c.mode, c.start, dur, c.size, c.locked, onPlay = { onPlay(c.file) }, actions = listOf(
                    (if (c.locked) "Unlock" else "Lock (keep forever)") to { Clips.setLocked(ctx, c, !c.locked); reload++ },
                    "Save to gallery" to {
                        note = "Saving…"
                        scope.launch { note = if (withContext(Dispatchers.IO) { Clips.saveToGallery(ctx, c.file) }) "Saved to Movies/SYED Cam." else "Could not save it." }
                    },
                    "Share" to { shareClip(ctx, c.file) },
                    "Delete" to { Clips.delete(ctx, c); reload++ }
                ))
            }
        } else {
            item {
                if (events.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text("Clear all", color = RecRed, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { confirmClear = true }.padding(8.dp))
                }
            }
            if (events.isEmpty()) item {
                GlassCard {
                    Bubble(Icons.Filled.Notifications, size = 44.dp)
                    Spacer(Modifier.height(10.dp))
                    Text("No alerts yet", style = MaterialTheme.typography.titleMedium)
                    SmallNote("Motion, crying and other alerts from this phone's camera show here with a photo.")
                }
            }
            items(events, key = { it.time.toString() + it.type }) { e ->
                var pic by remember(e) { mutableStateOf<Bitmap?>(null) }
                LaunchedEffect(e) {
                    if (e.snap.isNotEmpty()) pic = withContext(Dispatchers.IO) { runCatching { BitmapFactory.decodeFile(File(Data.eventsDir, e.snap).path) }.getOrNull() }
                }
                EventRow(e, pic)
            }
        }
        item { TabBarSpace() }
    }
    if (confirmClear) GlassDialog(onDismiss = { confirmClear = false }) {
        Text("Clear all alerts?", style = MaterialTheme.typography.titleLarge)
        SmallNote("The alert list and its photos on this phone are removed. Recordings stay.")
        Spacer(Modifier.height(16.dp))
        PrimaryButton("Clear alerts", { Data.clearEvents(); events = Data.events; confirmClear = false })
        Spacer(Modifier.height(8.dp))
        GhostButton("Cancel", { confirmClear = false })
    }
}

fun shareClip(ctx: android.content.Context, f: File) {
    runCatching {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share clip").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

@Composable
fun ClipRow(thumb: Bitmap?, mode: Mode, start: Long, dur: Long, size: Long, locked: Boolean, onPlay: () -> Unit, actions: List<Pair<String, () -> Unit>>) {
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<(() -> Unit)?>(null) }
    Spacer(Modifier.height(10.dp))
    GlassCard(padding = 10.dp, onClick = onPlay) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(112.dp).height(68.dp).clip(RoundedCornerShape(14.dp)).background(HeroBrush)) {
                if (thumb != null) Image(thumb.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Icon(Icons.Filled.PlayArrow, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.align(Alignment.Center).size(26.dp))
                if (dur > 0) Text(Fmt.duration(dur), color = Color.White, style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp).clip(RoundedCornerShape(6.dp)).background(Color(0x99000000)).padding(horizontal = 5.dp, vertical = 1.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(mode.short, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
                    if (locked) { Spacer(Modifier.width(6.dp)); Icon(Icons.Filled.Lock, "Locked", tint = SignalAmber, modifier = Modifier.size(15.dp)) }
                }
                SmallNote(Fmt.day(start))
                SmallNote("${Fmt.clockSec(start)} · ${Fmt.size(size)}")
            }
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).clickable { menu = true }.semantics { contentDescription = "Clip options" },
                contentAlignment = Alignment.Center) { Icon(Icons.Filled.MoreVert, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
    if (menu) GlassDialog(onDismiss = { menu = false }) {
        Text("${mode.short} · ${Fmt.clockSec(start)}", style = MaterialTheme.typography.titleLarge)
        SmallNote(Fmt.day(start))
        Spacer(Modifier.height(12.dp))
        GhostButton("Play", { menu = false; onPlay() }, icon = Icons.Filled.PlayArrow)
        actions.forEach { (label, run) ->
            Spacer(Modifier.height(8.dp))
            if (label == "Delete") GhostButton("Delete", { menu = false; confirmDelete = run }, icon = Icons.Filled.Delete, color = RecRed)
            else GhostButton(label, { menu = false; run() }, icon = when {
                label.startsWith("Lock") -> Icons.Filled.Lock
                label.startsWith("Unlock") -> Icons.Filled.LockOpen
                label.startsWith("Share") -> Icons.Filled.Share
                else -> Icons.Filled.Download
            })
        }
    }
    confirmDelete?.let { run ->
        GlassDialog(onDismiss = { confirmDelete = null }) {
            Text("Delete this clip?", style = MaterialTheme.typography.titleLarge)
            SmallNote("It cannot be brought back.")
            Spacer(Modifier.height(16.dp))
            PrimaryButton("Delete", { confirmDelete = null; run() })
            Spacer(Modifier.height(8.dp))
            GhostButton("Cancel", { confirmDelete = null })
        }
    }
}

/** Plays a clip on this phone, or a clip on a camera phone over the Wi-Fi. */
@Composable
fun PlayerScreen(file: File?, camId: String?, name: String?, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val cam = camId?.let { id -> Data.cams.firstOrNull { it.id == id } }
    var err by remember { mutableStateOf("") }
    val title = file?.name ?: name ?: ""
    val parsed = remember(title) { Clips.parse(File(title)) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(factory = { c ->
            VideoView(c).apply {
                val mc = MediaController(c)
                mc.setAnchorView(this)
                setMediaController(mc)
                setOnErrorListener { _, _, _ -> err = "This clip could not be played."; true }
                setOnPreparedListener { it.start(); mc.show(3000) }
                if (file != null) setVideoPath(file.path)
                else if (cam != null && name != null) setVideoURI(Uri.parse(LocalProxy.url(cam, "/clip/" + Uri.encode(name))))
            }
        }, modifier = Modifier.align(Alignment.Center).fillMaxWidth(), onRelease = { it.stopPlayback() })
        Row(Modifier.align(Alignment.TopStart).fillMaxWidth().statusBarsPadding().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassCircleButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(parsed?.mode?.short ?: "Clip", color = Platinum, style = MaterialTheme.typography.titleMedium)
                if (parsed != null) Text("${Fmt.day(parsed.start)} · ${Fmt.clockSec(parsed.start)}", color = Steel, style = MaterialTheme.typography.bodySmall)
            }
            if (file != null) GlassCircleButton(Icons.Filled.Share, "Share", { shareClip(ctx, file) })
        }
        if (err.isNotEmpty()) Text(err, color = RecRed, modifier = Modifier.align(Alignment.Center))
    }
}
