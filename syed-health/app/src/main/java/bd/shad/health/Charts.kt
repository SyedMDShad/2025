package bd.shad.health

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.floor

/** One line on a chart. */
class Series(val name: String, val color: Color, val values: List<Pair<Long, Double>>)

/**
 * A simple line chart for BP, sugar or weight readings. [guides] are dashed lines at helpful values
 * (for example 140 and 90 for blood pressure).
 */
@Composable
fun LineChart(series: List<Series>, guides: List<Double> = emptyList(), modifier: Modifier = Modifier, height: androidx.compose.ui.unit.Dp = 180.dp) {
    val all = series.flatMap { it.values }
    if (all.size < 2) {
        Box(modifier.fillMaxWidth().height(80.dp)) {
            SmallNote("Add two or more readings to see a chart.", Modifier.padding(top = 26.dp))
        }
        return
    }
    val t0 = all.minOf { it.first }; val t1 = all.maxOf { it.first }
    val vs = all.map { it.second } + guides
    var lo = vs.min(); var hi = vs.max()
    val pad = maxOf((hi - lo) * 0.12, 1.0); lo = floor(lo - pad); hi = ceil(hi + pad)
    val grid = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    val guideColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.height(height).width(36.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Text(num(hi), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(num(lo), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Canvas(Modifier.weight(1f).height(height)) {
                val w = size.width; val h = size.height
                fun x(t: Long) = if (t1 == t0) w / 2 else ((t - t0).toFloat() / (t1 - t0)) * (w - 12.dp.toPx()) + 6.dp.toPx()
                fun y(v: Double) = (h - ((v - lo) / (hi - lo) * h)).toFloat()
                for (k in 0..3) { val yy = h * k / 3f; drawLine(grid, Offset(0f, yy), Offset(w, yy), 1.dp.toPx()) }
                guides.forEach { g ->
                    drawLine(guideColor, Offset(0f, y(g)), Offset(w, y(g)), 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
                }
                series.forEach { s ->
                    val pts = s.values.sortedBy { it.first }
                    if (pts.isEmpty()) return@forEach
                    val p = Path()
                    pts.forEachIndexed { i, (t, v) -> if (i == 0) p.moveTo(x(t), y(v)) else p.lineTo(x(t), y(v)) }
                    drawPath(p, s.color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                    pts.forEach { (t, v) ->
                        drawCircle(s.color, 4.5.dp.toPx(), Offset(x(t), y(v)))
                        drawCircle(Color.White, 2.dp.toPx(), Offset(x(t), y(v)))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 36.dp, top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(Fmt.shortDay(t0), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(Fmt.shortDay(t1), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (series.size > 1) {
            Row(Modifier.padding(start = 36.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                series.forEach { s ->
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        StatusDot(s.color); Spacer(Modifier.width(6.dp))
                        Text(s.name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
