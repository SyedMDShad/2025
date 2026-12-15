package bd.shad.sleep

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar
import kotlin.math.max

@Composable
private fun axisColor() = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)

@Composable
fun TinyLabel(text: String, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Center) {
    Text(text, modifier = modifier, textAlign = align, maxLines = 1,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Ring that fills toward the sleep goal. */
@Composable
fun GoalRing(fraction: Float, modifier: Modifier = Modifier, size: Dp = 74.dp, stroke: Dp = 8.dp, content: @Composable () -> Unit = {}) {
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f)
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx()
            val r = Size(this.size.width - s, this.size.height - s)
            drawArc(track, 0f, 360f, false, Offset(s / 2, s / 2), r, style = Stroke(s))
            drawArc(Brush.sweepGradient(listOf(Ember, Honey, Apricot, Ember)), -90f, 360f * fraction.coerceIn(0f, 1f), false,
                Offset(s / 2, s / 2), r, style = Stroke(s, cap = StrokeCap.Round))
        }
        content()
    }
}

/** Snores in each 10 minutes of one night, with the hours under it. */
@Composable
fun NightTimeline(n: Night, modifier: Modifier = Modifier) {
    val end = if (n.end == 0L) System.currentTimeMillis() else n.end
    val slots = max(1, ((end - n.start + BUCKET_MS - 1) / BUCKET_MS).toInt())
    val counts = (0 until slots).map { n.buckets.getOrElse(it) { 0 } }
    val top = max(4, counts.maxOrNull() ?: 0)
    val grid = axisColor()
    val empty = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
    Column(modifier.fillMaxWidth().semantics { contentDescription = "Snoring through the night" }) {
        Canvas(Modifier.fillMaxWidth().height(110.dp)) {
            val w = size.width / slots
            val bw = (w * 0.68f).coerceAtLeast(2f)
            for (k in 0..2) { val y = size.height * k / 2f; drawLine(grid, Offset(0f, y), Offset(size.width, y), 1f) }
            counts.forEachIndexed { i, c ->
                val x = i * w + (w - bw) / 2
                if (c == 0) {
                    drawRoundRect(empty, Offset(x, size.height - 4f), Size(bw, 4f), CornerRadius(2f))
                } else {
                    val h = (size.height * c / top).coerceAtLeast(6f)
                    drawRoundRect(SnoreBrush, Offset(x, size.height - h), Size(bw, h), CornerRadius(bw / 2))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        // Four times spread along the night.
        Row(Modifier.fillMaxWidth()) {
            val marks = 4
            for (k in 0 until marks) {
                val t = n.start + (end - n.start) * k / (marks - 1)
                TinyLabel(Fmt.time(t), Modifier.weight(1f),
                    align = when (k) { 0 -> TextAlign.Start; marks - 1 -> TextAlign.End; else -> TextAlign.Center })
            }
        }
    }
}

/** One value per day (hours slept or snores), newest on the right. */
@Composable
fun DayBars(days: List<Pair<Long, Float>>, goal: Float?, brush: Brush, modifier: Modifier = Modifier, height: Dp = 140.dp,
            labelEvery: Int = 1, valueText: (Float) -> String = { "" }, desc: String = "") {
    val top = max(goal ?: 0f, days.maxOfOrNull { it.second } ?: 0f).coerceAtLeast(1f) * 1.12f
    val grid = axisColor()
    val empty = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
    val goalColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
    Column(modifier.fillMaxWidth().semantics { contentDescription = desc }) {
        if (labelEvery == 1 && days.size <= 7) {
            Row(Modifier.fillMaxWidth()) { days.forEach { TinyLabel(if (it.second > 0) valueText(it.second) else "", Modifier.weight(1f)) } }
            Spacer(Modifier.height(4.dp))
        }
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val n = days.size.coerceAtLeast(1)
            val w = size.width / n
            val bw = (w * if (n > 10) 0.62f else 0.5f).coerceAtMost(34.dp.toPx())
            drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height), 1.5f)
            days.forEachIndexed { i, (_, v) ->
                val x = i * w + (w - bw) / 2
                if (v <= 0f) drawRoundRect(empty, Offset(x, size.height - 5f), Size(bw, 5f), CornerRadius(3f))
                else {
                    val h = size.height * v / top
                    drawRoundRect(brush, Offset(x, size.height - h), Size(bw, h), CornerRadius(minOf(bw / 2, 10.dp.toPx())))
                }
            }
            if (goal != null && goal > 0) {
                val y = size.height - size.height * goal / top
                drawLine(goalColor, Offset(0f, y), Offset(size.width, y), 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)))
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            days.forEachIndexed { i, (d, _) ->
                val show = (days.size - 1 - i) % labelEvery == 0
                TinyLabel(if (!show) "" else if (labelEvery == 1) Fmt.weekday(d) else Fmt.dayNum(d), Modifier.weight(1f))
            }
        }
    }
}

/** When you went to bed and woke up each night, as a bar from bedtime to wake time (8 PM to noon). */
@Composable
fun WindowChart(nights: List<Pair<Long, Night?>>, modifier: Modifier = Modifier) {
    val grid = axisColor()
    val startHour = 20 // 8 PM
    val spanMin = 16 * 60f // to 12 PM
    fun minuteOf(ms: Long, dayStart: Long): Float = ((ms - dayStart) / 60_000f)
    Row(modifier.fillMaxWidth().semantics { contentDescription = "Bedtime and wake time" }) {
        Column(Modifier.height(170.dp).width(54.dp), verticalArrangement = Arrangement.SpaceBetween) {
            listOf(20, 0, 4, 8, 12).forEach { h -> TinyLabel(Fmt.minutesOfDay(h * 60).replace(":00", ""), align = TextAlign.Start) }
        }
        Column(Modifier.weight(1f)) {
            Canvas(Modifier.fillMaxWidth().height(170.dp)) {
                for (k in 0..4) { val y = size.height * k / 4f; drawLine(grid, Offset(0f, y), Offset(size.width, y), 1f) }
                val n = nights.size.coerceAtLeast(1)
                val w = size.width / n
                val bw = (w * 0.5f).coerceAtMost(16.dp.toPx())
                nights.forEachIndexed { i, (day, night) ->
                    night ?: return@forEachIndexed
                    val base = Calendar.getInstance().apply {
                        timeInMillis = day; set(Calendar.HOUR_OF_DAY, startHour); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                    }.timeInMillis
                    val a = (minuteOf(night.start, base) / spanMin).coerceIn(0f, 1f)
                    val b = (minuteOf(if (night.end == 0L) System.currentTimeMillis() else night.end, base) / spanMin).coerceIn(0f, 1f)
                    if (b <= a) return@forEachIndexed
                    val x = i * w + (w - bw) / 2
                    drawRoundRect(Brush.verticalGradient(listOf(Ember, Apricot, Honey)), Offset(x, size.height * a),
                        Size(bw, (size.height * (b - a)).coerceAtLeast(6f)), CornerRadius(bw / 2))
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth()) {
                nights.forEachIndexed { i, (d, _) ->
                    val every = if (nights.size > 10) 5 else 1
                    TinyLabel(if ((nights.size - 1 - i) % every != 0) "" else if (every == 1) Fmt.weekday(d) else Fmt.dayNum(d), Modifier.weight(1f))
                }
            }
        }
    }
}

/** Live sound level: a soft glowing ring that breathes, brighter when the room is louder. */
@Composable
fun LevelGlow(level: Float, phase: Float, modifier: Modifier = Modifier) {
    val loud = ((level + 70f) / 50f).coerceIn(0f, 1f)
    Canvas(modifier) {
        val c = center
        val r = size.minDimension / 2
        val breathe = 0.92f + 0.08f * phase
        drawCircle(Brush.radialGradient(listOf(Apricot.copy(alpha = 0.22f + 0.25f * loud), Color.Transparent), c, r), r, c)
        drawCircle(Brush.radialGradient(listOf(Honey.copy(alpha = 0.16f), Color.Transparent), c, r * 0.75f * breathe), r * 0.75f * breathe, c)
        drawCircle(Color(0xFFFFE9CC).copy(alpha = 0.10f), r * 0.62f, c, style = Stroke(1.5f))
        drawArc(Brush.sweepGradient(listOf(Honey, Apricot, Ember, Honey)), -90f, 360f * (0.04f + 0.96f * loud), false,
            Offset(c.x - r * 0.62f, c.y - r * 0.62f), Size(r * 1.24f, r * 1.24f), style = Stroke(5f, cap = StrokeCap.Round))
    }
}
