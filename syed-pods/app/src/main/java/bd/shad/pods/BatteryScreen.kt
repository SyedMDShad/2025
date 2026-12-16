package bd.shad.pods

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BatteryScreen() {
    val ctx = LocalContext.current
    val s by PodsHub.state.collectAsState()
    val st = remember { Store(ctx) }
    Page {
        BigTitle("Battery", if (s.hasData) "Left ${Notifier.pct(s.left)} · Right ${Notifier.pct(s.right)} · Case ${Notifier.pct(s.case)}" else "No reading yet")

        Label("History")
        var range by remember { mutableIntStateOf(0) }
        val since = if (range == 0) 24L * 3600_000 else 7L * 24 * 3600_000
        val pts = remember(range, s.updated / 60_000, s.demo) { if (s.demo) History.demo() else History.read(ctx, since) }
        Pane {
            Pills(listOf("24 hours", "7 days"), range) { range = it }
            Spacer(Modifier.height(14.dp))
            if (pts.size < 2) {
                Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                    Small("The chart fills in as you use your AirPods.", center = true)
                }
            } else Chart(pts)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Dot(P.mint); Small("  Left    ", color = P.sub)
                Dot(Color(0xFF7FB8FF)); Small("  Right    ", color = P.sub)
                Dot(Color(0xFFC9D4D0)); Small("  Case", color = P.sub)
            }
        }

        Label("Warnings")
        Pane(pad = 16.dp) {
            var bud by remember { mutableStateOf(st.budAlert) }
            var lv by remember { mutableFloatStateOf(st.budLevel.toFloat()) }
            var lv2 by remember { mutableFloatStateOf(st.budLevel2.toFloat()) }
            ToggleRow("AirPods low battery", "Warn me when either AirPod drops to these levels", on = bud) { bud = it; st.budAlert = it }
            if (bud) {
                Small("First warning at ${lv.toInt()}%")
                MintSlider(lv, 5f..60f, steps = 10, onChange = { lv = it }, onDone = { st.budLevel = lv.toInt() })
                Small(if (lv2.toInt() == 0) "Second warning: off" else "Second warning at ${lv2.toInt()}%")
                MintSlider(lv2, 0f..30f, steps = 5, onChange = { lv2 = it }, onDone = { st.budLevel2 = lv2.toInt() })
            }
            Hairline()
            var cs by remember { mutableStateOf(st.caseAlert) }
            var clv by remember { mutableFloatStateOf(st.caseLevel.toFloat()) }
            ToggleRow("Case low battery", on = cs) { cs = it; st.caseAlert = it }
            if (cs) {
                Small("Warn at ${clv.toInt()}%")
                MintSlider(clv, 5f..60f, steps = 10, onChange = { clv = it }, onDone = { st.caseLevel = clv.toInt() })
            }
            Hairline()
            var full by remember { mutableStateOf(st.fullAlert) }
            ToggleRow("Tell me when fully charged", on = full) { full = it; st.fullAlert = it }
            Hairline()
            var snd by remember { mutableStateOf(st.alertSound) }
            ToggleRow("Warning sound", on = snd) { snd = it; st.alertSound = it }
            Spacer(Modifier.height(8.dp))
            QuietButton("Send a test warning", Modifier.fillMaxWidth()) {
                Notifier.channels(ctx)
                Notifier.alert(ctx, 99, "Left AirPod battery low", "This is a test. Left AirPod is at ${st.budLevel}%.")
            }
        }

        Label("Saved history")
        Pane(pad = 16.dp) {
            var keep by remember { mutableStateOf(st.history) }
            ToggleRow("Keep battery history", on = keep) { keep = it; st.history = it }
            Hairline()
            var confirm by remember { mutableStateOf(false) }
            NavRow("Clear history") { confirm = true }
            if (confirm) InfoDialog("Clear battery history?", "This removes the saved chart. Your settings stay.", "Clear",
                onDismiss = { confirm = false }, onConfirm = { History.clear(ctx); confirm = false })
        }
    }
}

@Composable
private fun Chart(pts: List<History.Point>) {
    val c = P
    val t0 = pts.first().t; val t1 = pts.last().t.coerceAtLeast(t0 + 1)
    val fmt = remember(t1 - t0) { SimpleDateFormat(if (t1 - t0 > 36 * 3600_000L) "EEE" else "HH:mm", Locale.US) }
    Column {
        Canvas(Modifier.fillMaxWidth().height(170.dp)) {
            val w = size.width; val h = size.height
            listOf(0f, 0.5f, 1f).forEach { f ->
                drawLine(c.track, Offset(0f, h * f), Offset(w, h * f), strokeWidth = 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 10f)))
            }
            fun line(pick: (History.Point) -> Int, col: Color, width: Float) {
                val path = Path(); var started = false
                pts.forEach { p ->
                    val v = pick(p)
                    if (v < 0) { started = false; return@forEach }
                    val x = (p.t - t0).toFloat() / (t1 - t0) * w
                    val y = h - v / 100f * h
                    if (!started) { path.moveTo(x, y); started = true } else path.lineTo(x, y)
                }
                drawPath(path, col, style = Stroke(width, cap = StrokeCap.Round))
            }
            line({ it.c }, Color(0xFFC9D4D0), 4f)
            line({ it.r }, Color(0xFF7FB8FF), 5f)
            line({ it.l }, c.mint, 6f)
        }
        Row(Modifier.fillMaxWidth()) {
            Text(fmt.format(Date(t0)), color = c.faint, fontSize = 11.sp, modifier = Modifier.weight(1f))
            Text("100%  ·  50%  ·  0%", color = c.faint, fontSize = 11.sp, fontWeight = FontWeight.Normal)
            Text(fmt.format(Date(t1)), color = c.faint, fontSize = 11.sp, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
    }
}
