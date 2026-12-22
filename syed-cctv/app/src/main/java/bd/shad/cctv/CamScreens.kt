package bd.shad.cctv

import android.content.res.Configuration
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private val HM = DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.US)
private val HMS = DateTimeFormatter.ofPattern("h:mm:ss a", java.util.Locale.US)
private val DAY = DateTimeFormatter.ofPattern("EEE, d MMM yyyy")
private val H12 = DateTimeFormatter.ofPattern("h a", java.util.Locale.US)

/** Gets the way to a recorder for a page, waiting if needed. */
@Composable
fun rememberEndpoint(serial: String): Pair<Endpoint?, Boolean> {
    val ctx = LocalContext.current
    var ep by remember { mutableStateOf(Nav.reach[serial]?.ep) }
    var busy by remember { mutableStateOf(ep == null) }
    LaunchedEffect(serial) {
        if (ep == null) {
            busy = true
            ep = withContext(Dispatchers.IO) { runCatching { Conn.resolve(ctx, serial) }.getOrNull() }
            busy = false
            Nav.reach[serial] = Reach(ep, false)
        }
    }
    return ep to busy
}

@Composable
fun KeepScreenOn() {
    val v = LocalView.current
    DisposableEffect(Unit) { v.keepScreenOn = true; onDispose { v.keepScreenOn = false } }
}

@Composable
fun LiveScreen(serial: String, ch: Int) {
    val site = Store.site(serial) ?: run { Nav.back(); return }
    KeepScreenOn()
    val (ep, busy) = rememberEndpoint(serial)
    var hd by remember { mutableStateOf(false) }
    val url = ep?.let { Conn.liveUrl(site, it, ch, hd) }
    val p = rememberRtsp(url, ep)
    val land = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        VideoView(p, Modifier.fillMaxSize(), zoom = true)
        // If the video stream fails, keep showing fresh pictures so the camera is still visible.
        if (ep != null && p?.error != null) SnapView(rememberSnaps(site, ep, ch, if (ep.remote) 2000 else 800, 1600), Modifier.fillMaxSize(), crop = false)
        when {
            busy -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Lime)
            ep == null -> Text("Can't reach ${site.name} right now", color = InkSoft, modifier = Modifier.align(Alignment.Center))
            p?.error != null -> Column(Modifier.align(Alignment.BottomCenter).padding(bottom = if (land) 16.dp else 150.dp).padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Video: ${p.error}. Showing pictures instead.", color = InkSoft, fontSize = 13.sp,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0x99000000)).padding(horizontal = 10.dp, vertical = 6.dp))
                Gap(8)
                GhostButton("Try video again", icon = Icons.Rounded.Refresh) { p.retry() }
            }
            p?.playing != true -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Lime)
        }
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", { Nav.back() })
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(site.camName(ch), color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(site.name + if (ep?.remote == true) " · remote" else "", color = InkSoft, fontSize = 12.sp, maxLines = 1)
            }
            Row(Modifier.clip(RoundedCornerShape(50)).background(Color(0x66000000)).padding(3.dp)) {
                for ((label, v) in listOf("SD" to false, "HD" to true)) {
                    Box(Modifier.clip(RoundedCornerShape(50)).background(if (hd == v) Lime else Color.Transparent)
                        .clickable { hd = v }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Text(label, color = if (hd == v) Night else Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        if (!land) {
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(16.dp)) {
                InfoLine("Pinch to zoom, double-tap to reset.", InkDim)
                Gap(10)
                SignalButton("Playback and download", Modifier.fillMaxWidth(), icon = Icons.Rounded.History) { Nav.go(Page.Playback(serial, ch)) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackScreen(serial: String, ch: Int) {
    val site = Store.site(serial) ?: run { Nav.back(); return }
    KeepScreenOn()
    val (ep, busy) = rememberEndpoint(serial)
    var day by remember { mutableStateOf(LocalDate.now()) }
    var segs by remember { mutableStateOf<List<Seg>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var searchErr by remember { mutableStateOf<String?>(null) }
    var at by remember { mutableStateOf(LocalDateTime.now().minusMinutes(30).withSecond(0).withNano(0)) }
    var playFrom by remember { mutableStateOf<LocalDateTime?>(null) }
    var pickDay by remember { mutableStateOf(false) }
    var dl by remember { mutableStateOf(false) }
    var minuteDrag by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(ep, day) {
        val e = ep ?: return@LaunchedEffect
        loading = true; searchErr = null
        val r = withContext(Dispatchers.IO) { runCatching { Conn.dvr(site, e).search(ch, day.atStartOfDay(), day.atTime(23, 59, 59)) } }
        loading = false
        segs = r.getOrDefault(emptyList())
        searchErr = r.exceptionOrNull()?.let { if (it is Dvr.LoginError) "The recorder refused the saved password" else "Couldn't read recordings" }
        if (at.toLocalDate() != day) {
            at = segs.lastOrNull()?.start?.withSecond(0) ?: day.atTime(12, 0)
        }
    }

    // Over the far-away link the smaller recording plays much faster; it falls back to full quality if not recorded.
    var hd by remember(ep?.remote) { mutableStateOf(ep?.remote != true) }
    var triedSd by remember { mutableStateOf(false) }
    val url = if (ep != null && playFrom != null) Conn.playbackUrl(site, ep, ch, playFrom!!, playFrom!!.toLocalDate().atTime(23, 59, 59), hd) else null
    val p = rememberRtsp(url, ep, live = false)
    val nowShown = p?.positionMs ?: 0L
    LaunchedEffect(p?.error) { if (p?.error != null && !hd && !p.playing) { triedSd = true; hd = true } }
    val shownAt: LocalDateTime? = playFrom?.let { if (p?.playing == true) it.plusNanos(nowShown * 1_000_000) else it }
    var dragAt by remember { mutableStateOf<LocalDateTime?>(null) }
    var hour by remember { mutableStateOf(at.hour) }

    fun play(t: LocalDateTime) { at = t.withSecond(0).withNano(0); hour = at.hour; playFrom = at; dragAt = null }

    PageColumn {
        TopBar(site.camName(ch), sub = "${site.name} · playback", onBack = { Nav.back() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(18.dp)).background(Color.Black)) {
                VideoView(p, Modifier.fillMaxSize(), zoom = true)
                when {
                    busy -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Lime)
                    ep == null -> Text("Can't reach ${site.name} right now", color = InkSoft, modifier = Modifier.align(Alignment.Center))
                    playFrom == null -> Text("Pick a time below", color = InkSoft, modifier = Modifier.align(Alignment.Center))
                    p?.error != null -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(p.error ?: "No video at this time", color = InkSoft, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp)); Gap(8)
                        GhostButton("Try again", icon = Icons.Rounded.Refresh) { p.retry() }
                    }
                    p?.playing != true -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Lime)
                }
                if (shownAt != null && p?.playing == true) {
                    Text(HMS.format(shownAt), color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).clip(RoundedCornerShape(50))
                            .background(Color(0x99000000)).padding(horizontal = 10.dp, vertical = 4.dp))
                }
                Row(Modifier.align(Alignment.TopStart).padding(8.dp).clip(RoundedCornerShape(50)).background(Color(0x66000000)).padding(3.dp)) {
                    for ((label, v) in listOf("SD" to false, "HD" to true)) {
                        Box(Modifier.clip(RoundedCornerShape(50)).background(if (hd == v) Lime else Color.Transparent)
                            .clickable { hd = v }.padding(horizontal = 10.dp, vertical = 4.dp)) {
                            Text(label, color = if (hd == v) Night else Ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            if (triedSd && hd && ep?.remote == true) { Gap(6); InfoLine("This camera records only in full quality, so playback from far away may be slower.", InkDim) }
            Gap(14)
            Glass(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RoundIcon(Icons.Rounded.ChevronLeft, "Previous day", { day = day.minusDays(1) }, size = 38)
                    Row(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { pickDay = true }.padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CalendarMonth, null, tint = Lime, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(DAY.format(day), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                    RoundIcon(Icons.Rounded.ChevronRight, "Next day", { if (day.isBefore(LocalDate.now())) day = day.plusDays(1) }, size = 38)
                }
                Gap(12)
                Text(dragAt?.let { "Let go to play from ${HM.format(it)}" } ?: "Drag along the day", color = if (dragAt != null) Lime else InkSoft,
                    fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Gap(6)
                Timeline(day, segs, dragAt ?: shownAt ?: at, onDrag = { dragAt = it }, onPick = { play(it) })
                Gap(6)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    for (h in listOf("12 AM", "6 AM", "12 PM", "6 PM", "12 AM")) Text(h, color = InkDim, fontSize = 10.sp)
                }
                Gap(10)
                InfoLine(when {
                    loading -> "Reading recordings…"
                    searchErr != null -> searchErr!!
                    segs.isEmpty() -> "No recordings found on this day."
                    else -> "Green shows recorded time."
                }, if (searchErr != null) Amber else InkSoft)
            }
            Gap(12)
            Glass(Modifier.fillMaxWidth()) {
                Text("Pick an hour", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Gap(10)
                val hourState = rememberLazyListState(initialFirstVisibleItemIndex = (hour - 2).coerceAtLeast(0))
                LazyRow(state = hourState, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(24) { h ->
                        val has = segs.any { !it.end.isBefore(day.atTime(h, 0)) && it.start.isBefore(day.atTime(h, 59, 59)) }
                        val sel = h == hour
                        Box(Modifier.clip(RoundedCornerShape(12.dp)).background(if (sel) Lime else if (has) GlassFill2 else GlassFill)
                            .clickable { play(day.atTime(h, 0)) }.padding(horizontal = 12.dp, vertical = 10.dp)) {
                            Text(H12.format(java.time.LocalTime.of(h, 0)), color = if (sel) Night else if (has) Ink else InkDim,
                                fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
                Gap(14)
                Text("Minute in ${H12.format(java.time.LocalTime.of(hour, 0))}: ${HM.format(day.atTime(hour, minuteDrag ?: at.minute.takeIf { at.hour == hour } ?: 0))}",
                    color = InkSoft, fontSize = 13.sp)
                Slider(
                    value = (minuteDrag ?: (if (at.hour == hour) at.minute else 0)).toFloat(),
                    onValueChange = { minuteDrag = it.toInt() },
                    onValueChangeFinished = { minuteDrag?.let { m -> play(day.atTime(hour, m)) }; minuteDrag = null },
                    valueRange = 0f..59f,
                    colors = SliderDefaults.colors(thumbColor = Lime, activeTrackColor = Lime, inactiveTrackColor = GlassFill2),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((lbl, d) in listOf("−10m" to -10L, "−1m" to -1L, "+1m" to 1L, "+10m" to 10L)) {
                        GhostButton(lbl, Modifier.weight(1f)) { play((shownAt ?: at).plusMinutes(d)) }
                    }
                }
            }
            Gap(12)
            SignalButton("Download a clip", Modifier.fillMaxWidth(), enabled = ep != null, icon = Icons.Rounded.CloudDownload) { dl = true }
            Gap(30)
        }
    }

    if (pickDay) {
        val st = rememberDatePickerState(initialSelectedDateMillis = day.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog(onDismissRequest = { pickDay = false },
            confirmButton = { TextButton(onClick = {
                st.selectedDateMillis?.let { day = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                pickDay = false
            }) { Text("OK", color = Lime) } },
            dismissButton = { TextButton(onClick = { pickDay = false }) { Text("Cancel", color = InkSoft) } }) {
            DatePicker(st)
        }
    }
    if (dl) DownloadDialog(site, ch, day, at) { dl = false }
}

@Composable
private fun Timeline(day: LocalDate, segs: List<Seg>, at: LocalDateTime, onDrag: (LocalDateTime) -> Unit, onPick: (LocalDateTime) -> Unit) {
    val start = day.atStartOfDay()
    fun frac(t: LocalDateTime) = (java.time.Duration.between(start, t).seconds / 86400f).coerceIn(0f, 1f)
    fun timeAt(x: Float, w: Int) = start.plusSeconds(((x / w).coerceIn(0f, 1f) * 86399).toLong()).withSecond(0)
    var last by remember { mutableStateOf<LocalDateTime?>(null) }
    Canvas(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x22FFFFFF))
        .pointerInput(day) { detectTapGestures { o -> onPick(timeAt(o.x, size.width)) } }
        .pointerInput(day) {
            detectHorizontalDragGestures(
                onDragStart = { o -> timeAt(o.x, size.width).also { last = it; onDrag(it) } },
                onHorizontalDrag = { ch, _ -> timeAt(ch.position.x, size.width).also { last = it; onDrag(it) } },
                onDragEnd = { last?.let(onPick); last = null },
                onDragCancel = { last?.let(onPick); last = null },
            )
        }) {
        for (h in 1 until 24) {
            val x = size.width * h / 24f
            drawLine(Color(0x22FFFFFF), Offset(x, if (h % 6 == 0) 0f else size.height * 0.6f), Offset(x, size.height), 1f)
        }
        for (s in segs) {
            val a = frac(s.start) * size.width; val b = frac(s.end) * size.width
            drawRoundRect(Lime.copy(alpha = 0.85f), Offset(a, size.height * 0.28f), Size((b - a).coerceAtLeast(2f), size.height * 0.44f), CornerRadius(4f, 4f))
        }
        if (at.toLocalDate() == day) {
            val x = frac(at) * size.width
            drawRect(Cyan, Offset(x - 2f, 0f), Size(4f, size.height))
            drawCircle(Cyan, 9f, Offset(x, size.height / 2f))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadDialog(site: Site, ch: Int, day: LocalDate, at: LocalDateTime, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val base = if (at.toLocalDate() == day) at.toLocalTime() else LocalTime.of(12, 0)
    val fromSt = rememberTimePickerState(base.hour, (base.minute / 5) * 5, is24Hour = false)
    val end0 = base.plusMinutes(30)
    val toSt = rememberTimePickerState(end0.hour, (end0.minute / 5) * 5, is24Hour = false)
    var step by remember { mutableStateOf(0) }
    val from = day.atTime(fromSt.hour, fromSt.minute)
    var to = day.atTime(toSt.hour, toSt.minute)
    if (!to.isAfter(from)) to = to.plusDays(1)
    val mins = java.time.Duration.between(from, to).toMinutes()
    var est by remember { mutableStateOf("Working out the size…") }
    LaunchedEffect(from, to) {
        est = "Working out the size…"
        delay(500)
        val b = withContext(Dispatchers.IO) { runCatching { Downloads.estimate(ctx, site, ch, from, to) }.getOrNull() }
        est = if (b == null) "Size not known yet" else if (b < 1024) "No recording in this time" else "About ${DownloadService.mb(b)}"
    }
    var folder by remember { mutableStateOf(Downloads.folderName(ctx)) }
    val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()) { u ->
        if (u != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(u, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            Downloads.folder = u.toString(); folder = Downloads.folderName(ctx)
        }
    }
    AlertDialog(onDismissRequest = onClose, containerColor = NightHi,
        title = { Text("Download a clip", color = Ink) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(site.camName(ch) + " · " + DAY.format(day), color = InkSoft, fontSize = 13.sp)
                Gap(10)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((i, l) in listOf("From", "To").withIndex()) {
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (step == i) Lime.copy(alpha = 0.18f) else GlassFill)
                            .clickable { step = i }.padding(10.dp), contentAlignment = Alignment.Center) {
                            Text("$l  ${HM.format(if (i == 0) from else to)}", color = if (step == i) Lime else Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
                Gap(10)
                if (step == 0) TimeInput(fromSt) else TimeInput(toSt)
                Gap(10)
                val n = if (mins <= 180) 1L else (mins + 59) / 60
                InfoLine("${HM.format(from)} to ${HM.format(to)} (${if (mins >= 60) "${mins / 60} h " else ""}${mins % 60} min). " +
                    (if (n == 1L) "Saved as one MP4, same quality as the recorder." else "Longer than 3 hours, so it is saved as $n one-hour MP4 files, same quality as the recorder."))
                Gap(6)
                Text(est, color = Lime, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Gap(12)
                Text("Save to", color = InkSoft, fontSize = 13.sp)
                Text(folder, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Gap(6)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(GlassFill2).clickable { runCatching { pick.launch(null) } }
                        .padding(vertical = 10.dp), contentAlignment = Alignment.Center) { Text("Choose folder", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                    if (Downloads.folder.isNotEmpty()) Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(GlassFill2)
                        .clickable { Downloads.folder = ""; folder = Downloads.folderName(ctx) }
                        .padding(vertical = 10.dp), contentAlignment = Alignment.Center) { Text("Use Download", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                }
            }
        },
        confirmButton = { TextButton(enabled = mins in 1..(24 * 60), onClick = {
            Downloads.add(ctx, site, ch, from, to, if (mins <= 180) 180 else 60); onClose(); Nav.go(Page.Downloads)
        }) { Text("Download", color = Lime) } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel", color = InkSoft) } })
}
