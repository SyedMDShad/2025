package bd.shad.cctv

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import bd.shad.look.Tone
import bd.shad.look.well
import java.time.LocalDate
import java.time.LocalDateTime

@Composable
internal fun Timeline(day: LocalDate, segs: List<Seg>, at: LocalDateTime, onDrag: (LocalDateTime) -> Unit, onPick: (LocalDateTime) -> Unit) {
    val start = day.atStartOfDay()
    fun frac(t: LocalDateTime) = (java.time.Duration.between(start, t).seconds / 86400f).coerceIn(0f, 1f)
    fun timeAt(x: Float, w: Int) = start.plusSeconds(((x / w).coerceIn(0f, 1f) * 86399).toLong()).withSecond(0)
    var last by remember { mutableStateOf<LocalDateTime?>(null) }
    Canvas(Modifier.fillMaxWidth().height(56.dp).well(16.dp).clip(RoundedCornerShape(16.dp))
        .pointerInput(day) { detectTapGestures { o -> onPick(timeAt(o.x, size.width)) } }
        .pointerInput(day) {
            detectHorizontalDragGestures(
                onDragStart = { o -> timeAt(o.x, size.width).also { last = it; onDrag(it) } },
                onHorizontalDrag = { ch, _ -> timeAt(ch.position.x, size.width).also { last = it; onDrag(it) } },
                onDragEnd = { last?.let(onPick); last = null },
                onDragCancel = { last?.let(onPick); last = null },
            )
        }) {
        for (h in 1 until 24) {
            val x = size.width * h / 24f
            drawLine(Tone.stroke, Offset(x, if (h % 6 == 0) 0f else size.height * 0.6f), Offset(x, size.height), 1f)
        }
        for (s in segs) {
            val a = frac(s.start) * size.width; val b = frac(s.end) * size.width
            drawRoundRect(Tone.fill.copy(alpha = 0.85f), Offset(a, size.height * 0.28f), Size((b - a).coerceAtLeast(2f), size.height * 0.44f), CornerRadius(4f, 4f))
        }
        if (at.toLocalDate() == day) {
            val x = frac(at) * size.width
            drawRect(Cyan, Offset(x - 2f, 0f), Size(4f, size.height))
            drawCircle(Cyan, 9f, Offset(x, size.height / 2f))
        }
    }
}
