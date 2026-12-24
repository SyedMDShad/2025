package bd.shad.gold

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp

private data class Pt(val t: Long, val v: Double, val day: String)

private val RANGES = listOf("1M" to (30 to 1), "3M" to (90 to 3), "6M" to (182 to 7), "1Y" to (365 to 14))

@Composable
fun ChartScreen() {
    var metalIdx by remember { mutableIntStateOf(0) }
    var grade by remember { mutableStateOf(Grade.K22) }
    var rangeIdx by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    val metal = if (metalIdx == 0) Metal.GOLD else Metal.SILVER
    val (daysBack, step) = RANGES[rangeIdx].second
    val days = remember(rangeIdx) { (daysBack downTo 1 step step).map { Day.minus(it) } }

    // Gold comes from one small list of past BAJUS rates. Only the silver estimate needs a read per day.
    LaunchedEffect(Unit) { Repo.loadDays() }
    LaunchedEffect(rangeIdx, metal) { if (metal == Metal.SILVER) { loading = true; try { Repo.loadSilverDays(days) } finally { loading = false } } }

    val v = Repo.intlVersion
    val world = remember(v, metal, grade, rangeIdx, Repo.spot, Repo.days) {
        if (metal == Metal.GOLD && Repo.days.isNotEmpty()) return@remember emptyList<Pt>()
        val list = days.mapNotNull { d -> Repo.intlDays[d]?.let { s -> Day.parse(d)?.let { Pt(it, s.localVori(metal, grade), d) } } }.toMutableList()
        Repo.spot?.let { s -> list.add(Pt(System.currentTimeMillis(), s.localVori(metal, grade), s.day)) }
        list.filter { it.v > 0 }
    }
    val start = Day.parse(Day.minus(daysBack)) ?: 0L
    val local = remember(Repo.history.size, metal, grade, rangeIdx, Repo.days, Repo.bajus) {
        val past = if (metal == Metal.GOLD) Repo.days.mapNotNull { d -> Day.parse(d.day)?.let { Pt(it, d.gold.getValue(grade), d.day) } } else emptyList()
        val all = if (past.isNotEmpty()) past + listOfNotNull(Repo.bajus?.let { b -> b.gold[grade]?.let { Pt(b.fetchedAt, it, Day.of(b.fetchedAt)) } }?.takeIf { it.t > past.last().t })
        else Repo.history.mapNotNull { h -> (if (metal == Metal.GOLD) h.gold else h.silver)[grade]?.let { Pt(h.at, it, h.day) } }.sortedBy { it.t }
        val before = all.lastOrNull { it.t < start }
        (listOfNotNull(before?.copy(t = start)) + all.filter { it.t >= start })
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        LargeTitle("Price Chart", "History")
        Segmented(listOf("Gold", "Silver"), metalIdx, { metalIdx = it })
        Spacer(Modifier.height(12.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Grade.entries.forEach { g -> GlassChip(g.label, g == grade, { grade = g }) }
        }
        Spacer(Modifier.height(12.dp))
        Segmented(RANGES.map { it.first }, rangeIdx, { rangeIdx = it })
        Spacer(Modifier.height(14.dp))

        GlassCard(padding = 16.dp) {
            Text("${grade.label} ${if (metal == Metal.GOLD) "gold" else "silver"}, per vori", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Legend(MaterialTheme.colorScheme.primary, "BAJUS"); Spacer(Modifier.width(14.dp)); if (world.isNotEmpty()) Legend(SilverMid, "Estimate from world price")
                Spacer(Modifier.weight(1f))
                if (loading) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = GoldMid)
            }
            Spacer(Modifier.height(10.dp))
            LineChart(world, local, start, Modifier.fillMaxWidth().height(230.dp))
            if (world.isEmpty() && local.isEmpty() && !loading) SmallNote("No past prices yet. Connect to the internet and open this tab again.")
            if (local.size < 2 && (metal == Metal.SILVER || Repo.days.isEmpty())) SmallNote("BAJUS prices are saved each time the app checks, so this line grows from the day you installed the app.", Modifier.padding(top = 8.dp))
        }

        val line = if (metal == Metal.GOLD && Repo.days.isNotEmpty()) local else world
        if (line.size >= 2) {
            SectionLabel(if (line === local) "BAJUS rate in this period" else "Estimate from world price in this period")
            GlassCard {
                val hi = line.maxBy { it.v }; val lo = line.minBy { it.v }
                val ch = line.last().v - line.first().v
                InfoLine(if (line === local) "Last rate (${Day.short(line.last().day)})" else "Now", Fmt.tk(line.last().v))
                InfoLine("Highest (${Day.short(hi.day)})", Fmt.tk(hi.v))
                InfoLine("Lowest (${Day.short(lo.day)})", Fmt.tk(lo.v))
                InfoLine("Change", Fmt.signedTk(ch) + "  (" + Fmt.pct(ch / line.first().v * 100) + ")")
            }
        }

        // Every change of the rate, newest first: from the list of past days, or for silver from what this app has read.
        val changes = remember(Repo.history.size, Repo.days, metal, grade) {
            val seen = if (metal == Metal.GOLD && Repo.days.isNotEmpty()) Repo.days.takeLast(400).map { it.day to it.gold.getValue(grade) }
            else Repo.history.mapNotNull { h -> (if (metal == Metal.GOLD) h.gold else h.silver)[grade]?.let { h.day to it } }
            val out = ArrayList<Triple<String, Double, Double?>>()
            seen.forEach { (d, v) -> if (out.isEmpty() || kotlin.math.abs(out.last().second - v) > 0.5) out += Triple(d, v, out.lastOrNull()?.let { v - it.second }) }
            out.reversed().take(30)
        }
        if (changes.isNotEmpty()) {
            SectionLabel("BAJUS rate changes")
            GlassCard(padding = 6.dp) {
                changes.forEachIndexed { i, (day, v, d) ->
                    if (i > 0) SoftDivider(Modifier.padding(horizontal = 12.dp))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(Day.pretty(day), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                            if (d != null) ChangeTag(d, Modifier.padding(top = 3.dp)) else SmallNote("First rate saved")
                        }
                        Text(Fmt.tk(v), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
        TabBarSpace()
    }
}

@Composable
private fun Legend(c: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(c)); Spacer(Modifier.width(6.dp))
        SmallNote(text)
    }
}

@Composable
private fun LineChart(world: List<Pt>, local: List<Pt>, start: Long, modifier: Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    val textColor = MaterialTheme.colorScheme.onSurfaceVariant
    var touchX by remember { mutableStateOf<Float?>(null) }
    var widthPx by remember { mutableIntStateOf(1) }
    val all = world + local
    if (all.isEmpty()) { Box(modifier); return }
    val end = maxOf(System.currentTimeMillis(), all.maxOf { it.t })
    val minV = all.minOf { it.v }; val maxV = all.maxOf { it.v }
    val pad = ((maxV - minV) * 0.12).coerceAtLeast(maxV * 0.01)
    val lo = minV - pad; val hi = maxV + pad

    Column {
        Canvas(modifier.onSizeChanged { widthPx = it.width }.pointerInput(Unit) {
            detectTapGestures { touchX = it.x }
        }.pointerInput(Unit) {
            detectHorizontalDragGestures(onDragEnd = { }, onHorizontalDrag = { ch, _ -> touchX = ch.position.x })
        }) {
            val w = size.width; val h = size.height
            fun x(t: Long) = ((t - start).toFloat() / (end - start).coerceAtLeast(1)).coerceIn(0f, 1f) * w
            fun y(v: Double) = (h - ((v - lo) / (hi - lo)).toFloat() * h)
            for (i in 0..3) { val yy = h * i / 3f; drawLine(grid, Offset(0f, yy), Offset(w, yy), 1.5f) }
            if (world.size >= 2) {
                val path = Path(); world.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(p.t), y(p.v)) else path.lineTo(x(p.t), y(p.v)) }
                drawPath(path, SilverMid, style = Stroke(4f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))))
            }
            if (local.isNotEmpty()) {
                val path = Path()
                local.forEachIndexed { i, p ->
                    if (i == 0) path.moveTo(x(p.t), y(p.v)) else { path.lineTo(x(p.t), y(local[i - 1].v)); path.lineTo(x(p.t), y(p.v)) }
                }
                path.lineTo(w, y(local.last().v))
                val fill = Path().apply { addPath(path); lineTo(w, h); lineTo(x(local.first().t), h); close() }
                drawPath(fill, Brush.verticalGradient(listOf(primary.copy(alpha = 0.28f), primary.copy(alpha = 0f))))
                drawPath(path, primary, style = Stroke(6f, cap = StrokeCap.Round))
                if (local.size <= 12) local.forEach { drawCircle(primary, 7f, Offset(x(it.t), y(it.v))) }
            }
            touchX?.let { tx -> drawLine(textColor.copy(alpha = 0.5f), Offset(tx, 0f), Offset(tx, h), 2f) }
        }
        val tx = touchX
        if (tx != null) {
            val t = start + ((tx / widthPx.coerceAtLeast(1)) * (end - start)).toLong()
            val wp = world.minByOrNull { kotlin.math.abs(it.t - t) }
            val lp = local.lastOrNull { it.t <= t } ?: local.firstOrNull()
            Spacer(Modifier.height(8.dp))
            Text(Day.pretty(Day.of(t)), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
            if (lp != null) InfoLine("BAJUS", Fmt.tk(lp.v))
            if (wp != null) InfoLine("Estimate", Fmt.tk(wp.v))
        } else {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                SmallNote(Day.short(Day.of(start)), Modifier.weight(1f)); SmallNote("Today")
            }
            SmallNote("Touch the chart to see the price on a day.")
        }
    }
}

