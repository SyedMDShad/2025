package bd.shad.cctv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bd.shad.look.Clock
import bd.shad.look.Segments
import bd.shad.look.TabSpace
import bd.shad.look.Tick
import bd.shad.look.Tone
import bd.shad.look.tap

/** The page "Times": what to fetch, camera by camera, with a tick for each line. One tap downloads all that is ticked. */
@Composable
fun TimesScreen() {
    val ctx = LocalContext.current
    val all = Notes.list.toList()
    Column(Modifier.fillMaxSize()) {
        TopBar("Times") { RoundIcon(Icons.Rounded.Add, "Add a time", { Nav.go(Page.TimeEdit(null)) }, fill = true) }
        if (all.isEmpty()) { NoTimes(); return@Column }
        val chosen = Notes.chosen()
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            val free = all.filter { Notes.free(it) && Notes.status(it) != "Done" }
            val on = free.isNotEmpty() && free.all { it.pick }
            Row(Modifier.weight(1f).heightIn(min = 40.dp).tap { free.forEach { Notes.put(it.copy(pick = !on)) } }, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.padding(start = 12.dp)) { Tick(on) }
                Text("${chosen.size} of ${all.size} chosen", color = InkSoft, fontSize = 13.5.sp, modifier = Modifier.padding(start = 12.dp), maxLines = 1)
            }
            ClockSeg()
        }
        Box(Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)) { items(groups(all), key = { it.key }) { g -> TimeGroup(g) } }
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(20.dp).background(Brush.verticalGradient(listOf(Tone.bg.copy(alpha = 0f), Tone.bg))))
        }
        var dest by remember { mutableStateOf(Drive.defaultDest(ctx)) }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            DestRow(dest) { dest = it; Drive.setDefaultDest(ctx, it) }
            Gap(12)
            SignalButton(if (chosen.isEmpty()) "Download" else "Download ${chosen.size} time" + if (chosen.size > 1) "s" else "", Modifier.fillMaxWidth(),
                enabled = chosen.isNotEmpty(), icon = Icons.Outlined.FileDownload) {
                chosen.sortedBy { it.from }.forEach { Notes.download(ctx, it) }; Nav.go(Page.Downloads)
            }
            Text(if (chosen.isEmpty()) "Tap a circle to choose, tap a time to change it" else lengthLong(chosen.sumOf { minutes(it.fromT, it.toT) }) + " of video in all",
                color = InkSoft, fontSize = 12.5.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
        }
        Spacer(Modifier.navigationBarsPadding().height(TabSpace - 16.dp))
    }
}

/** 12 h or 24 h, for the whole app. */
@Composable
fun ClockSeg() {
    val ctx = LocalContext.current
    Segments(listOf("12 h", "24 h"), if (Clock.h24) 1 else 0, Modifier.width(148.dp), 36.dp, 13.sp) { Clock.set(ctx, it == 1) }
}

@Composable
private fun NoTimes() {
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Glass(Modifier.fillMaxWidth(), pad = 22) {
            Text("Your list is empty", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Gap(6)
            InfoLine(if (Store.sites.isEmpty()) "First add your recorder on the page Cameras. Then the times you want can be listed here."
                else "Note the times you want: camera, date, from and to. They wait here until you download them, one, a few or all at once.")
            Gap(18)
            if (Store.sites.isEmpty()) SignalButton("Open Cameras", Modifier.fillMaxWidth()) { Nav.home() }
            else SignalButton("Add a time", Modifier.fillMaxWidth(), icon = Icons.Rounded.Add) { Nav.go(Page.TimeEdit(null)) }
        }
    }
}
