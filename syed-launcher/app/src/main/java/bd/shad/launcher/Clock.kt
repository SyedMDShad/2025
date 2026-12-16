package bd.shad.launcher

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoField
import java.util.Locale

object Hijri {
    private val months = listOf(
        "Muharram", "Safar", "Rabi al-Awwal", "Rabi al-Thani", "Jumada al-Ula", "Jumada al-Akhirah",
        "Rajab", "Shaban", "Ramadan", "Shawwal", "Dhul Qadah", "Dhul Hijjah"
    )

    /** Hijri date for today; [adjust] days fixes moon-sighting differences (Bangladesh is usually one day behind). */
    fun today(adjust: Int): String = runCatching {
        val h = HijrahDate.from(LocalDate.now().plusDays(adjust.toLong()))
        val d = h.get(ChronoField.DAY_OF_MONTH); val m = h.get(ChronoField.MONTH_OF_YEAR); val y = h.get(ChronoField.YEAR)
        "$d ${months[(m - 1).coerceIn(0, 11)]} $y AH"
    }.getOrDefault("")
}

/** The built-in SYED Clock widget: time, date and Hijri date on titanium glass. */
@Composable
fun ClockFace(modifier: Modifier = Modifier, preview: Boolean = false) {
    val ctx = LocalContext.current
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay((60 - now.second).coerceIn(1, 60) * 1000L)
        }
    }
    val h24 = DateFormat.is24HourFormat(ctx)
    val time = now.format(DateTimeFormatter.ofPattern(if (h24) "HH:mm" else "h:mm", Locale.ENGLISH))
    val ampm = if (h24) "" else now.format(DateTimeFormatter.ofPattern("a", Locale.ENGLISH))
    val date = now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH))
    val hijri = Hijri.today(L.prefs.hijriAdjust)
    val shape = RoundedCornerShape(28.dp)
    val bg = if (preview) Brush.linearGradient(listOf(Color(0xFF5E6772), Color(0xFF23272D)))
    else Brush.linearGradient(listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.12f)))
    BoxWithConstraints(modifier.clip(shape).background(bg).border(1.dp, Glass.homeEdge, shape)) {
        val big = (maxHeight.value * 0.36f).coerceIn(30f, 74f).sp
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.Center) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(time, color = Color.White, style = TextStyle(fontSize = big, fontWeight = FontWeight.Light, letterSpacing = (-1).sp, shadow = LabelStyle.shadow))
                if (ampm.isNotEmpty()) {
                    Spacer(Modifier.width(6.dp))
                    Text(ampm, color = Color.White.copy(alpha = 0.85f), style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium),
                        modifier = Modifier.padding(bottom = 10.dp))
                }
            }
            Text(date, color = Color.White, style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, shadow = LabelStyle.shadow), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (hijri.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(HoloBrush))
                    Spacer(Modifier.width(7.dp))
                    Text(hijri, color = Color.White.copy(alpha = 0.9f), style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, shadow = LabelStyle.shadow), maxLines = 1)
                }
            }
        }
    }
}
