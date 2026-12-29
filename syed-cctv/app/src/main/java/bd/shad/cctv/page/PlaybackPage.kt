package bd.shad.cctv

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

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
    var saveNote by remember { mutableStateOf(false) }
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
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SignalButton("Download", Modifier.weight(1f), enabled = ep != null, icon = Icons.Rounded.CloudDownload) { dl = true }
                GhostButton("Save time", Modifier.weight(1f), Icons.Rounded.Bookmark) { saveNote = true }
            }
            Gap(30)
        }
    }

    if (pickDay) RecCalendar(site, ch, day, { day = it; pickDay = false }) { pickDay = false }
    if (dl) DownloadDialog(site, ch, day, at) { dl = false }
    if (saveNote) {
        val f = if (at.toLocalDate() == day) at.withSecond(0).withNano(0) else day.atTime(12, 0)
        NoteEditor(null, TimeNote("", serial, ch, f.toString(), f.plusMinutes(10).toString())) { saveNote = false }
    }
}
