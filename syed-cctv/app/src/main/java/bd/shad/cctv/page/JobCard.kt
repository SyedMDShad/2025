package bd.shad.cctv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bd.shad.look.Line
import bd.shad.look.Tone
import bd.shad.look.well
import kotlin.math.ceil

/** The clip that comes right now: its parts, the way it comes, and how long it still takes. */
@Composable
internal fun RunningCard(j: Job) {
    val down = j.link == "down"; val saving = j.state == "convert"
    Glass(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${j.camName}, ${j.siteName}", color = Ink, fontSize = 16.5.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${DATE.format(j.fromT)}, ${HM.format(j.fromT)} to ${HM.format(j.toT)}", color = InkSoft, fontSize = 13.sp, lineHeight = 18.sp, maxLines = 2)
            }
            Spacer(Modifier.width(8.dp))
            if (j.progress > 0f || j.parts.isNotEmpty()) Text("${(j.progress * 100).toInt()}%", color = Lime, fontSize = 16.5.sp, fontWeight = FontWeight.SemiBold)
        }
        Gap(14)
        if (saving) { Line(j.progress); Gap(12); InfoLine("All parts are here, saving the video"); return@Glass }
        val here = j.parts.count { it >= 0.999f }
        if (j.parts.size in 1..36) PartWells(j.parts) else Line(j.progress)
        Gap(10)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(when {
                j.parts.isEmpty() -> "Asking the recorder"
                j.parts.size == 1 -> DownloadService.mb(j.bytes) + " here"
                down -> "$here of ${j.parts.size} parts here and kept"
                else -> "$here of ${j.parts.size} parts here" + if (j.active > 1) ", ${j.active} coming at once" else ""
            }, color = InkSoft, fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.weight(1f))
            RoundIcon(Icons.Rounded.Close, "Stop and delete", { Downloads.remove(j.id) }, tint = InkSoft, size = 34)
        }
        Gap(12)
        Row(Modifier.fillMaxWidth().heightIn(min = 42.dp).well(21.dp, 3.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(if (down || j.link.isEmpty()) Tone.gold else Tone.ok))
            Spacer(Modifier.width(9.dp))
            Text(when { down -> "Link dropped, joining again"; j.link == "wifi" -> "On the recorder's Wi-Fi"; j.link == "far" -> "Linked from afar"; else -> "Joining the recorder" },
                color = Ink, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (!down && j.info.isNotEmpty()) Text(j.info, color = InkSoft, fontSize = 13.sp, maxLines = 1)
        }
        if (down) { Gap(10); InfoLine("It goes on by itself where it stopped, nothing starts over.") }
    }
}

/** One small well for each part, filled from below as it comes. */
@Composable
private fun PartWells(parts: List<Float>) {
    val n = if (parts.size <= 12) parts.size.coerceAtLeast(8) else ceil(parts.size / ceil(parts.size / 12f)).toInt()
    for (row in parts.chunked(n)) Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (v in row) Box(Modifier.weight(1f).height(26.dp).well(7.dp, 2.2.dp).padding(2.dp), contentAlignment = Alignment.BottomCenter) {
            if (v > 0f) Box(Modifier.fillMaxWidth().fillMaxHeight(v.coerceIn(0.12f, 1f)).clip(RoundedCornerShape(5.dp)).background(if (v >= 0.999f) Tone.fill else Tone.half))
        }
        repeat(n - row.size) { Spacer(Modifier.weight(1f)) }
    }
}

/** Paused, waiting for the recorder to come back, or failed. */
@Composable
internal fun StoppedCard(j: Job) {
    val ctx = LocalContext.current
    Glass(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            JobName(j, Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            when (j.state) { "pause" -> Chip("Paused", Amber); "hold" -> Chip("Waiting", Amber); else -> Chip("Failed", LiveRed) }
        }
        Gap(10)
        InfoLine(when (j.state) {
            "pause" -> "What is here stays. It goes on from there."
            "hold" -> j.err.ifEmpty { "The recorder can't be reached. What is here stays, and it goes on when you open the app near it or the link is back." }
            else -> j.err.ifEmpty { "It could not be fetched." }
        }, if (j.state == "fail") Amber else InkSoft)
        Gap(14)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (j.state == "fail") GhostButton("Try again", Modifier.weight(1f), Icons.Rounded.Refresh) { Downloads.retry(j.id, ctx) }
            else GhostButton("Go on", Modifier.weight(1f), Icons.Rounded.PlayArrow, color = Lime) { Downloads.resume(j.id, ctx) }
            GhostButton("Remove", Modifier.weight(1f), Icons.Rounded.Delete, color = InkSoft) { Downloads.remove(j.id) }
        }
    }
}
