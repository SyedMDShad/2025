package bd.shad.madrasa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import bd.shad.madrasa.data.Fmt
import java.time.LocalDate
import java.time.YearMonth

/** A calendar that starts on Saturday. Tap the month to jump to another year at once (birthdays). */
fun pickDate(now: String, onPick: (String) -> Unit) = Over.dialog { close ->
    val sel = Fmt.parse(now)
    var ym by remember { mutableStateOf(YearMonth.from(sel ?: Fmt.now())) }
    var mode by remember { mutableStateOf("day") }
    Column(Modifier.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clip(R14).clickable { mode = if (mode == "day") "year" else "day" }.padding(8.dp)) { Text(Fmt.month(ym.toString()), style = T.title); Text(if (mode == "day") "Tap to change the year" else if (mode == "year") "Pick the year" else "Pick the month", style = T.tiny, color = C.soft) }
            if (mode == "day") { IconBtn(Icons.Rounded.ChevronLeft, "Month before") { ym = ym.minusMonths(1) }; IconBtn(Icons.Rounded.ChevronRight, "Next month") { ym = ym.plusMonths(1) } }
        }
        Gap(8)
        when (mode) {
            "year" -> { val years = (Fmt.year() - 100..Fmt.year() + 10).toList().reversed(); val st = rememberLazyGridState(maxOf(0, years.indexOf(ym.year) - 8))
                LazyVerticalGrid(GridCells.Fixed(4), Modifier.height(280.dp), st) { items(years.size) { i -> Pick(years[i].toString(), years[i] == ym.year) { ym = ym.withYear(years[i]); mode = "month" } } } }
            "month" -> Column(Modifier.height(280.dp), verticalArrangement = Arrangement.SpaceEvenly) { (0..11).chunked(3).forEach { r -> Row { r.forEach { m -> Pick(Fmt.monthsEn[m].take(3), m + 1 == ym.monthValue, Modifier.weight(1f)) { ym = ym.withMonth(m + 1); mode = "day" } } } } }
            else -> {
                Row { Fmt.daysEn.forEach { Text(it.take(2), style = T.tiny, color = C.soft, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) } }
                val lead = (ym.atDay(1).dayOfWeek.value + 1) % 7
                Column(Modifier.heightIn(min = 264.dp)) { (0 until (lead + ym.lengthOfMonth() + 6) / 7).forEach { w -> Row { (0..6).forEach { d -> val n = w * 7 + d - lead + 1
                    if (n in 1..ym.lengthOfMonth()) { val x: LocalDate = ym.atDay(n); Pick(n.toString(), x == sel, Modifier.weight(1f), ring = x == Fmt.now()) { close(); onPick(x.toString()) } } else Spacer(Modifier.weight(1f)) } } } }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { TextBtn("Cancel", C.soft, onClick = close); TextBtn("Today") { close(); onPick(Fmt.today()) } }
    }
}
@Composable
private fun Pick(t: String, on: Boolean, modifier: Modifier = Modifier, ring: Boolean = false, f: () -> Unit) = Box(modifier.height(44.dp).padding(2.dp).clip(R14).background(if (on) C.lapis else Color.Transparent).then(if (ring && !on) Modifier.border(1.dp, C.brass, R14) else Modifier).clickable(onClick = f), contentAlignment = Alignment.Center) { Text(t, style = T.body, color = if (on) Color(0xFFFFFDF6) else C.ink) }

fun pickTime(now: String, onPick: (String) -> Unit) = Over.sheet { close ->
    val p = now.split(":"); var h by remember { mutableStateOf(p.getOrNull(0)?.toIntOrNull() ?: 16) }; var m by remember { mutableStateOf(p.getOrNull(1)?.toIntOrNull() ?: 0) }
    SheetBody("Time", Fmt.time("%02d:%02d".format(java.util.Locale.US, h, m)) + "  ·  " + Fmt.timeBn("%02d:%02d".format(java.util.Locale.US, h, m)), foot = { Btn("Set time", modifier = Modifier.fillMaxWidth()) { close(); onPick("%02d:%02d".format(java.util.Locale.US, h, m)) } }) {
        Wrap(listOf("am" to "AM", "pm" to "PM"), if (h < 12) "am" else "pm") { h = h % 12 + if (it == "pm") 12 else 0 }; Gap(14)
        Text("Hour", style = T.label, color = C.soft); Gap(4)
        (listOf(12) + (1..11)).chunked(6).forEach { r -> Row { r.forEach { x -> Pick(x.toString(), h % 12 == x % 12, Modifier.weight(1f)) { h = x % 12 + if (h >= 12) 12 else 0 } } } }; Gap(12)
        Text("Minute", style = T.label, color = C.soft); Gap(4)
        (0..55 step 5).chunked(6).forEach { r -> Row { r.forEach { x -> Pick(x.toString().padStart(2, '0'), m == x, Modifier.weight(1f)) { m = x } } } }
    }
}
