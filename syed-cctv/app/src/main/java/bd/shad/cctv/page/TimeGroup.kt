package bd.shad.cctv

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bd.shad.look.Tick
import bd.shad.look.tap

/** All times of one camera. */
internal class CamTimes(val serial: String, val ch: Int, val times: List<TimeNote>) { val key get() = "$serial/$ch" }

/** Camera by camera, in the order of the recorders; the times of a camera from old to new. */
internal fun groups(all: List<TimeNote>): List<CamTimes> {
    val order = Store.sites.map { it.serial }
    return all.groupBy { it.serial to it.ch }.map { (k, v) -> CamTimes(k.first, k.second, v.sortedBy { it.from }) }
        .sortedWith(compareBy({ order.indexOf(it.serial).let { i -> if (i < 0) 99 else i } }, { it.ch }))
}

@Composable
internal fun TimeGroup(g: CamTimes) {
    val site = Store.site(g.serial)
    val free = g.times.filter { Notes.free(it) && Notes.status(it) != "Done" }
    val on = free.isNotEmpty() && free.all { it.pick }
    Glass(Modifier.fillMaxWidth(), pad = 0) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(50.dp, 40.dp).tap { free.forEach { Notes.put(it.copy(pick = !on)) } }, contentAlignment = Alignment.CenterEnd) { Box(Modifier.padding(end = 12.dp)) { Tick(on) } }
            Text(buildAnnotatedString {
                append(site?.camName(g.ch) ?: "Camera ${g.ch}")
                withStyle(SpanStyle(color = InkSoft, fontSize = 13.sp, fontWeight = FontWeight.Normal)) { append("   " + (site?.name ?: "Removed recorder")) }
            }, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            if (site != null) RoundIcon(Icons.Rounded.Add, "Add a time for this camera", {
                val last = g.times.last(); Nav.go(Page.TimeEdit(null, last.copy(id = "", word = "", jobs = emptyList(), done = false, pick = true)))
            }, tint = Lime, size = 34)
        }
        for (n in g.times) TimeLine(n)
        Gap(10)
    }
}

/** One time: tick, date, from, to, how long. The circle chooses it, a tap on the rest opens it. */
@Composable
private fun TimeLine(n: TimeNote) {
    val st = Notes.status(n)
    if (st == "Done" && !n.done) LaunchedEffect(n.id) { Notes.put(n.copy(done = true, pick = false)) }
    val free = Notes.free(n); val gone = !free || (st == "Done" && !n.pick)
    val len = when (st) {
        "Pending" -> lengthShort(minutes(n.fromT, n.toT))
        "Done" -> if (n.pick) lengthShort(minutes(n.fromT, n.toT)) else "Saved"
        "Downloading" -> "${(progress(n) * 100).toInt()}%"
        else -> st
    }
    val tint = when (st) { "Done" -> if (n.pick) InkSoft else Good; "Downloading", "Uploading" -> Lime; "Failed" -> LiveRed; "Paused" -> Amber; else -> InkSoft }
    val c = if (gone) InkSoft else Ink
    val date = @Composable { Text(DATE.format(n.fromT), color = c, fontSize = 13.5.sp, maxLines = 1) }
    val time = @Composable { m: Modifier ->
        Text(buildAnnotatedString {
            append(HM.format(n.fromT)); withStyle(SpanStyle(color = InkSoft, fontSize = 12.5.sp, fontWeight = FontWeight.Normal)) { append("  to  ") }; append(HM.format(n.toT))
        }, color = c, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = m)
    }
    val end = @Composable { Text(len, color = tint, fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(start = 6.dp)) }
    Row(Modifier.fillMaxWidth().heightIn(min = 42.dp).clip(RoundedCornerShape(14.dp)), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(50.dp, 42.dp).tap { if (free) Notes.put(n.copy(pick = !n.pick)) }, contentAlignment = Alignment.CenterEnd) {
            Box(Modifier.padding(end = 12.dp)) {
                when {
                    st == "Done" && !n.pick -> Icon(Icons.Rounded.Check, "Saved", tint = Good, modifier = Modifier.size(22.dp))
                    free -> Tick(n.pick)
                    else -> Spacer(Modifier.width(22.dp))
                }
            }
        }
        BoxWithConstraints(Modifier.weight(1f).tap { Nav.go(Page.TimeEdit(n)) }.padding(end = 16.dp, top = 4.dp, bottom = 4.dp)) {
            // Big letters or a narrow phone: two lines instead of cut words.
            val narrow = maxWidth / LocalDensity.current.fontScale < 300.dp
            Column {
                if (narrow) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f)) { date() }; end() }
                    time(Modifier)
                } else Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.width(88.dp * LocalDensity.current.fontScale)) { date() }; time(Modifier.weight(1f)); end() }
                if (n.word.isNotBlank()) Text(n.word, color = Cyan, fontSize = 12.5.sp, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private fun progress(n: TimeNote): Float {
    val js = Downloads.jobs.filter { it.id in n.jobs }
    return if (js.isEmpty()) 0f else js.map { if (it.state == "done" || it.state == "convert") 1f else it.progress }.average().toFloat()
}
