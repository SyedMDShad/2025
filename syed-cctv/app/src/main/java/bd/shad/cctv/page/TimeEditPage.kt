package bd.shad.cctv

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

/** Add or change a saved time. Everything is picked by tapping; the short word is the only typing, and it is optional. */
@Composable
fun NoteEditor(old: TimeNote?, start: TimeNote? = null, onClose: () -> Unit) {
    val seed = old ?: start
    val sites = Store.sites.toList()
    var serial by remember { mutableStateOf(seed?.serial ?: sites.firstOrNull()?.serial ?: "") }
    val site = Store.site(serial)
    val cams = site?.shownCams() ?: emptyList()
    var ch by remember { mutableStateOf(seed?.ch ?: cams.firstOrNull()?.ch ?: 1) }
    var day by remember { mutableStateOf(seed?.fromT?.toLocalDate() ?: LocalDate.now()) }
    var fromT by remember { mutableStateOf(seed?.fromT?.toLocalTime() ?: LocalTime.now().withSecond(0).withNano(0).minusMinutes(10)) }
    var toT by remember { mutableStateOf(seed?.toT?.toLocalTime() ?: fromT.plusMinutes(10)) }
    var word by remember { mutableStateOf(seed?.word ?: "") }
    var step by remember { mutableStateOf(0) }
    var cal by remember { mutableStateOf(false) }
    val from = day.atTime(fromT)
    var to = day.atTime(toT)
    if (!to.isAfter(from)) to = to.plusDays(1)
    val mins = java.time.Duration.between(from, to).toMinutes()
    if (cal && site != null) { RecCalendar(site, ch, day, { day = it; cal = false }) { cal = false }; return }
    AlertDialog(onDismissRequest = onClose, containerColor = NightHi,
        title = { Text(if (old == null) "Save a time" else "Change saved time", color = Ink) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Recorder", color = InkSoft, fontSize = 12.sp); Gap(4)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(sites, key = { it.serial }) { s ->
                        Pick(s.name, s.serial == serial) { serial = s.serial; ch = s.shownCams().firstOrNull()?.ch ?: 1 }
                    }
                }
                Gap(10)
                Text("Camera", color = InkSoft, fontSize = 12.sp); Gap(4)
                for (row in cams.chunked(3)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (c in row) Box(Modifier.weight(1f)) { Pick(site?.camName(c.ch) ?: "Camera ${c.ch}", c.ch == ch, Modifier.fillMaxWidth()) { ch = c.ch } }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                    Gap(6)
                }
                Gap(4)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(GlassFill).clickable { cal = true }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CalendarMonth, null, tint = Lime, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(DAY.format(day), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text("Change", color = Lime, fontSize = 13.sp)
                }
                Gap(6)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.weight(1f)) { Pick("Today", day == LocalDate.now(), Modifier.fillMaxWidth()) { day = LocalDate.now() } }
                    Box(Modifier.weight(1f)) { Pick("Yesterday", day == LocalDate.now().minusDays(1), Modifier.fillMaxWidth()) { day = LocalDate.now().minusDays(1) } }
                }
                Gap(10)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((i, l) in listOf("From", "To").withIndex()) {
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (step == i) Lime.copy(alpha = 0.18f) else GlassFill)
                            .clickable { step = i }.padding(10.dp), contentAlignment = Alignment.Center) {
                            Text("$l  ${HM.format(if (i == 0) from else to)}", color = if (step == i) Lime else Ink, fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
                Gap(10)
                if (step == 0) TimePick(fromT) { fromT = it } else TimePick(toT) { toT = it }
                Gap(8)
                InfoLine("${HM.format(from)} to ${HM.format(to)} (${if (mins >= 60) "${mins / 60} h " else ""}${mins % 60} min)")
                Gap(8)
                Field(word, { word = it.take(60) }, "Short note (optional)")
            }
        },
        confirmButton = {
            TextButton(enabled = site != null && mins in 1..(24 * 60), onClick = {
                val n = TimeNote(old?.id ?: UUID.randomUUID().toString(), serial, ch, from.toString(), to.toString(), word.trim(),
                    if (old != null && old.from == from.toString() && old.to == to.toString() && old.ch == ch && old.serial == serial) old.jobs else emptyList(),
                    old?.done == true && old.from == from.toString() && old.to == to.toString())
                Notes.put(n); onClose()
            }) { Text("Save", color = Lime) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel", color = InkSoft) } })
}

@Composable
private fun Pick(text: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(if (on) Lime else GlassFill2).clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 9.dp), contentAlignment = Alignment.Center) {
        Text(text, color = if (on) Night else Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
