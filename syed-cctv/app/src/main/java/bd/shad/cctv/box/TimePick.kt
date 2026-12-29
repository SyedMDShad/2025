package bd.shad.cctv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import bd.shad.look.Clock
import bd.shad.look.Wheel
import java.time.LocalTime

/** A time by turning wheels: hour and minute, and AM or PM on the 12-hour clock. [which]: a new number shows another time at once. */
@Composable
fun TimeWheels(t: LocalTime, which: Int = 0, onChange: (LocalTime) -> Unit) {
    val h24 = Clock.h24
    key(which, h24) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (h24) Wheel(24, t.hour, { "%02d".format(it) }, "Hour", Modifier.weight(1f)) { onChange(t.withHour(it)) }
            else Wheel(12, t.hour % 12, { if (it == 0) "12" else "$it" }, "Hour", Modifier.weight(1f)) { onChange(t.withHour(it + if (t.hour >= 12) 12 else 0)) }
            Wheel(60, t.minute, { "%02d".format(it) }, "Minute", Modifier.weight(1f)) { onChange(t.withMinute(it)) }
            if (!h24) Wheel(2, t.hour / 12, { if (it == 0) "AM" else "PM" }, "Half of the day", Modifier.weight(1f), loop = false) { onChange(t.withHour(t.hour % 12 + it * 12)) }
        }
    }
}
