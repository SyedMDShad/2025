package bd.shad.cctv

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bd.shad.look.TabSpace
import bd.shad.look.tap

/** The page "Downloads": what comes now, what stopped, what is next, and what is done. */
@Composable
fun DownloadsScreen() {
    val ctx = LocalContext.current
    val all = Downloads.jobs.toList()
    val now = all.filter { it.state == "run" || it.state == "convert" }
    val next = all.filter { it.state == "wait" }
    val stopped = all.filter { it.state in setOf("pause", "hold", "fail") }
    val done = all.filter { it.state == "done" }.reversed()
    Column(Modifier.fillMaxSize()) {
        TopBar("Downloads", sub = if (all.isEmpty()) null else "Saved in " + Downloads.folderName(ctx)) {
            if (now.any { it.state == "run" } || next.isNotEmpty()) RoundIcon(Icons.Rounded.Pause, "Pause all", { (next + now.filter { it.state == "run" }).forEach { Downloads.pause(it.id) } })
            else if (stopped.any { it.state != "fail" }) RoundIcon(Icons.Rounded.PlayArrow, "Go on with all", { stopped.filter { it.state != "fail" }.forEach { Downloads.resume(it.id, ctx) } })
        }
        if (all.isEmpty()) {
            Column(Modifier.padding(16.dp)) {
                Glass(Modifier.fillMaxWidth(), pad = 22) {
                    Text("Nothing here yet", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Gap(6)
                    InfoLine("List the times you want on the page Times and download them together, or open a camera, then Playback and download.")
                    Gap(18)
                    SignalButton("Open Times", Modifier.fillMaxWidth()) { Nav.go(Page.Notes) }
                }
            }
            return@Column
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = TabSpace + 40.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)) {
            items(now, key = { it.id }) { RunningCard(it) }
            items(stopped, key = { it.id }) { StoppedCard(it) }
            if (next.isNotEmpty()) item(key = "next") {
                Glass(Modifier.fillMaxWidth()) {
                    Text("Next", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    for (j in next) Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Schedule, null, tint = InkSoft, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(13.dp))
                        JobName(j, Modifier.weight(1f))
                        RoundIcon(Icons.Rounded.Close, "Take off the list", { Downloads.remove(j.id) }, tint = InkSoft, size = 34)
                    }
                }
            }
            if (done.isNotEmpty()) item(key = "done") {
                Glass(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Done", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text("Clear list", color = Lime, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.tap { Downloads.clearDone() }.padding(6.dp))
                    }
                    for (j in done) DoneRow(j)
                }
            }
        }
    }
}

/** "Camera 2, Home" and under it "5 Dec, 14:30 to 15:40". */
@Composable
internal fun JobName(j: Job, modifier: Modifier = Modifier, more: String = "") {
    Column(modifier) {
        Text("${j.camName}, ${j.siteName}", color = Ink, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("${DATE_SHORT.format(j.fromT)}, ${HM.format(j.fromT)} to ${HM.format(j.toT)}", color = InkSoft, fontSize = 12.5.sp, lineHeight = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (more.isNotEmpty()) Text(more, color = InkSoft, fontSize = 12.5.sp, lineHeight = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
