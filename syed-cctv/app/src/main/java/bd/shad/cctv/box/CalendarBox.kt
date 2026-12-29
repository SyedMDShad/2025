package bd.shad.cctv

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bd.shad.look.Tone
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A month calendar for one camera. Days with recordings get a green dot; days without are dimmed. The month is
 * asked fresh from the recorder each time it is shown.
 */
@Composable
fun RecCalendar(site: Site, ch: Int, selected: LocalDate, onPick: (LocalDate) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var month by remember { mutableStateOf(java.time.YearMonth.from(selected)) }
    var days by remember { mutableStateOf<Set<Int>?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(month) {
        days = null; err = null
        val r = withContext(Dispatchers.IO) {
            runCatching {
                val ep = Conn.resolve(ctx, site.serial) ?: throw java.io.IOException("The recorder can't be reached right now")
                Conn.dvr(site, ep).recordDays(ch, month)
            }
        }
        r.onSuccess { days = it }.onFailure { err = it.message ?: "Couldn't read the recordings"; days = emptySet() }
    }
    val today = LocalDate.now()
    AlertDialog(onDismissRequest = onClose, containerColor = NightHi,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundIcon(Icons.Rounded.ChevronLeft, "Previous month", { month = month.minusMonths(1) }, size = 36)
                Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", java.util.Locale.US)), color = Ink, fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                RoundIcon(Icons.Rounded.ChevronRight, "Next month", { if (month.isBefore(java.time.YearMonth.from(today))) month = month.plusMonths(1) }, size = 36)
            }
        },
        text = {
            Column {
                Row {
                    for (w in listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"))
                        Text(w, color = InkDim, fontSize = 11.sp, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
                Gap(6)
                val first = month.atDay(1)
                val lead = first.dayOfWeek.value % 7
                val count = month.lengthOfMonth()
                val cells = ((lead + count + 6) / 7) * 7
                for (row in 0 until cells / 7) {
                    Row {
                        for (col in 0 until 7) {
                            val n = row * 7 + col - lead + 1
                            Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp), contentAlignment = Alignment.Center) {
                                if (n in 1..count) {
                                    val d = month.atDay(n)
                                    val has = days?.contains(n) == true
                                    val sel = d == selected
                                    val future = d.isAfter(today)
                                    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))
                                        .background(if (sel) Tone.fill else if (has) Tone.track else Color.Transparent)
                                        .clickable(enabled = !future) { onPick(d) }, contentAlignment = Alignment.Center) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text("$n", color = when { sel -> Night; future -> InkDim.copy(alpha = 0.4f); has -> Ink; days == null -> InkSoft; else -> InkDim },
                                                fontSize = 14.sp, fontWeight = if (has || sel) FontWeight.SemiBold else FontWeight.Normal)
                                            Box(Modifier.size(5.dp).clip(RoundedCornerShape(3.dp))
                                                .background(if (has) (if (sel) Night else Good) else Color.Transparent))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Gap(8)
                when {
                    days == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(16.dp), color = Lime, strokeWidth = 2.dp); Spacer(Modifier.width(8.dp))
                        Text("Checking which days have recordings…", color = InkSoft, fontSize = 12.sp)
                    }
                    err != null -> InfoLine(err!!, Amber)
                    days!!.isEmpty() -> InfoLine("No recordings on this camera this month.")
                    else -> InfoLine("Green dot: this day has recordings. ${days!!.size} days this month.")
                }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(today) }) { Text("Today", color = Lime) } },
        dismissButton = { TextButton(onClick = onClose) { Text("Close", color = InkSoft) } })
}
