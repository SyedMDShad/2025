package bd.shad.cctv

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bd.shad.look.Tone
import bd.shad.look.raised
import bd.shad.look.tap
import java.time.LocalDate
import java.time.LocalDateTime

/** The two times of a clip with the wheels for the one that is lit. A new From takes the To along, so the length stays. */
@Composable
fun FromTo(from: LocalDateTime, to: LocalDateTime, onChange: (LocalDateTime, LocalDateTime) -> Unit) {
    var step by remember { mutableIntStateOf(0) }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for ((i, l) in listOf("From", "To").withIndex()) {
            val on = step == i
            BoxWithConstraints(Modifier.weight(1f)) { val tight = maxWidth / LocalDensity.current.fontScale < 150.dp; Row(Modifier.fillMaxWidth().height(56.dp).raised(20.dp, 3.5.dp, if (on) Tone.fill else Color.Unspecified).clip(RoundedCornerShape(20.dp)).clickable { step = i }
                .padding(horizontal = if (tight) 12.dp else 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(l, color = if (on) Night else InkSoft, fontSize = if (tight) 12.sp else 13.sp, maxLines = 1, modifier = Modifier.weight(1f))
                Text(HM.format(if (i == 0) from else to), color = if (on) Night else Ink, fontSize = if (tight) 15.sp else 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            } }
        }
    }
    Gap(18)
    val t = (if (step == 0) from else to).toLocalTime()
    TimeWheels(t, step) { n ->
        if (step == 0) { val a = from.toLocalDate().atTime(n); onChange(a, a.plusMinutes(minutes(from, to))) }
        else { var b = from.toLocalDate().atTime(n); if (b.isBefore(from)) b = b.plusDays(1); onChange(from, b) }
    }
}

/** The day, with an arrow to the day before and after. A tap on it opens the calendar that shows the days with recordings. */
@Composable
fun DateRow(site: Site?, ch: Int, day: LocalDate, onPick: (LocalDate) -> Unit) {
    var cal by remember { mutableStateOf(false) }
    val today = LocalDate.now()
    Row(Modifier.fillMaxWidth().height(50.dp).raised(25.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(52.dp, 50.dp).tap { onPick(day.minusDays(1)) }, contentAlignment = Alignment.Center) { Icon(Icons.Rounded.ChevronLeft, "Day before", tint = Ink) }
        Row(Modifier.weight(1f).fillMaxHeight().tap { cal = true }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.CalendarMonth, null, tint = Lime, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(9.dp))
            Text(DAY.format(day), color = Ink, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        Box(Modifier.size(52.dp, 50.dp).tap { if (day.isBefore(today)) onPick(day.plusDays(1)) }, contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.ChevronRight, "Day after", tint = if (day.isBefore(today)) Ink else Tone.stroke)
        }
    }
    if (cal && site != null) RecCalendar(site, ch, day, { cal = false; onPick(it) }) { cal = false }
}
