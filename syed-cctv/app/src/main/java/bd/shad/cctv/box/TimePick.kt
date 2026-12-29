package bd.shad.cctv

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalTime

/** A simple 12-hour time picker made of taps (no keyboard): hour, minutes, AM or PM. */
@Composable
fun TimePick(t: LocalTime, onChange: (LocalTime) -> Unit) {
    val pm = t.hour >= 12
    val h12 = if (t.hour % 12 == 0) 12 else t.hour % 12
    fun set(h: Int = h12, m: Int = t.minute, p: Boolean = pm) {
        val h24 = (h % 12) + if (p) 12 else 0
        onChange(LocalTime.of(h24, m.coerceIn(0, 59)))
    }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(HM.format(t), color = Lime, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            for ((l, v) in listOf("AM" to false, "PM" to true)) {
                Box(Modifier.padding(start = 6.dp).clip(RoundedCornerShape(10.dp)).background(if (pm == v) Lime else GlassFill2)
                    .clickable { set(p = v) }.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(l, color = if (pm == v) Night else Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }
        }
        Gap(8)
        Text("Hour", color = InkSoft, fontSize = 12.sp)
        Gap(4)
        for (rowH in listOf(listOf(12, 1, 2, 3, 4, 5), listOf(6, 7, 8, 9, 10, 11))) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (h in rowH) Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (h == h12) Lime else GlassFill2)
                    .clickable { set(h = h) }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Text("$h", color = if (h == h12) Night else Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }
            Gap(6)
        }
        Text("Minute", color = InkSoft, fontSize = 12.sp)
        Gap(4)
        for (rowM in listOf(listOf(0, 5, 10, 15, 20, 25), listOf(30, 35, 40, 45, 50, 55))) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (m in rowM) {
                    val on = t.minute == m
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (on) Lime else GlassFill2)
                        .clickable { set(m = m) }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                        Text("%02d".format(m), color = if (on) Night else Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                }
            }
            Gap(6)
        }
        var typed by remember { mutableStateOf("") }
        Field(typed, { v ->
            val d = v.filter { it.isDigit() }.take(2)
            typed = d
            d.toIntOrNull()?.let { n ->
                if (n in 0..59) set(m = n) else if (n == 60) onChange(t.withMinute(0).plusHours(1))
            }
        }, "Or type the minute (0 to 59)", number = true)
        Gap(6)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((l, d) in listOf("−1 min" to -1L, "+1 min" to 1L)) {
                Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(GlassFill2)
                    .clickable { onChange(t.plusMinutes(d)) }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Text(l, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }
        }
    }
}
