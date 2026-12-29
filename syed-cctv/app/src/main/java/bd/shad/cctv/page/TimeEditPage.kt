package bd.shad.cctv

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bd.shad.look.Choice
import bd.shad.look.Segments
import java.time.LocalDateTime
import java.util.UUID

/** "New time" and "Change time": recorder, camera, date, from and to, all by tapping. */
@Composable
fun TimeEditScreen(old: TimeNote?, seed0: TimeNote?) {
    val seed = old ?: seed0
    val sites = Store.sites.toList()
    var serial by remember { mutableStateOf(seed?.serial ?: Notes.list.firstOrNull()?.serial?.takeIf { Store.site(it) != null } ?: sites.firstOrNull()?.serial ?: "") }
    val site = Store.site(serial)
    val cams = site?.shownCams() ?: emptyList()
    var ch by remember { mutableIntStateOf(seed?.ch ?: cams.firstOrNull()?.ch ?: 1) }
    val now = remember { LocalDateTime.now().withSecond(0).withNano(0) }
    var from by remember { mutableStateOf(seed?.fromT ?: now.minusMinutes(now.minute % 5 + 30L)) }
    var to by remember { mutableStateOf(seed?.toT ?: from.plusMinutes(30)) }
    var word by remember { mutableStateOf(old?.word ?: "") }
    var saved by remember { mutableIntStateOf(0) }
    val mins = minutes(from, to)
    // To before From means the next day. A whole night is fine, nearly a whole day is a slip.
    val odd = overDay(from, to)

    val good = site != null && cams.isNotEmpty() && mins > 0 && !odd

    fun save() {
        val same = old != null && old.from == from.toString() && old.to == to.toString() && old.ch == ch && old.serial == serial
        Notes.put(TimeNote(old?.id ?: UUID.randomUUID().toString(), serial, ch, from.toString(), to.toString(), word.trim(),
            if (same) old!!.jobs else emptyList(), same && old!!.done, if (same) old!!.pick else true))
    }

    PageColumn {
        TopBar(if (old == null) "New time" else "Change time", onBack = { Nav.back() }) { ClockSeg() }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            if (sites.size > 1) {
                Label("Recorder", 2)
                Segments(sites.map { it.name }, sites.indexOfFirst { it.serial == serial }, Modifier.fillMaxWidth(), 46.dp, 14.sp) {
                    if (sites[it].serial != serial) { serial = sites[it].serial; ch = sites[it].shownCams().let { l -> l.firstOrNull { c -> c.ch == ch } ?: l.firstOrNull() }?.ch ?: 1 }
                }
            }
            Label("Camera")
            CamGrid(site, cams, ch) { ch = it }
            Label("Date", 6)
            DateRow(site, ch, from.toLocalDate()) { d -> val len = minutes(from, to); from = d.atTime(from.toLocalTime()); to = from.plusMinutes(len) }
            Gap(18)
            FromTo(from, to) { a, b -> from = a; to = b }
            Text(when {
                mins <= 0 -> "From and To are the same"
                odd -> "To is earlier than From, so this would run ${lengthLong(mins)}, into the next day. Change one of them."
                cams.isEmpty() -> "The cameras of ${site?.name ?: "this place"} are not known yet. Open Cameras once while it is linked."
                else -> "${lengthLong(mins)} on ${site?.camName(ch) ?: "Camera $ch"}, ${site?.name ?: ""}" + if (from.toLocalDate() != to.toLocalDate()) ". Ends the next day" else ""
            }, color = if (mins <= 0 || odd || cams.isEmpty()) Amber else InkSoft, fontSize = 13.5.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp))
            SignalButton("Save", Modifier.fillMaxWidth(), enabled = good) { save(); Nav.back() }
            Gap(16)
            if (old == null) GhostButton("Save, then the next time", Modifier.fillMaxWidth(), Icons.Rounded.Add) {
                if (good) { save(); saved++; word = ""; from = to; to = from.plusMinutes(mins) }
            }
            else GhostButton("Delete this time", Modifier.fillMaxWidth(), Icons.Rounded.Delete, color = LiveRed) { Notes.remove(old.id); Nav.back() }
            if (saved > 0) Text(if (saved == 1) "1 time saved to the list" else "$saved times saved to the list", color = Good, fontSize = 13.5.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp))
            Gap(18)
            Field(word, { word = it.take(60) }, "Short note (optional)")
            Gap(30)
        }
    }
}

@Composable
internal fun Label(t: String, top: Int = 18) { Text(t, color = InkSoft, fontSize = 12.5.sp, modifier = Modifier.padding(start = 6.dp, top = top.dp, bottom = 8.dp)) }

private val PLAIN = Regex("(?i)\\s*(ip)?\\s*(camera|cam|channel)\\s*0*\\d+\\s*")

/** The cameras as numbers, four in a row; a name of its own stands under the number. */
@Composable
private fun CamGrid(site: Site?, cams: List<Cam>, ch: Int, onPick: (Int) -> Unit) {
    for (row in cams.chunked(4)) {
        Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (c in row) {
                val name = site?.camName(c.ch).orEmpty()
                if (PLAIN.matches(name) || name.isBlank()) Choice("${c.ch}", c.ch == ch, Modifier.weight(1f)) { onPick(c.ch) }
                else Choice("${c.ch}", c.ch == ch, Modifier.weight(1f), 50.dp, sub = name) { onPick(c.ch) }
            }
            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}
