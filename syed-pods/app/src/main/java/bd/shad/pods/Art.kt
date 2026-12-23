package bd.shad.pods

import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val shell = Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFE4EAE8)))

/** One AirPod Pro, drawn. Mirrored for the right side. */
@Composable
fun BudArt(modifier: Modifier, right: Boolean, dim: Boolean = false) {
    Canvas(modifier) {
        val flip = if (right) -1f else 1f
        scale(flip, 1f) { drawBud(dim) }
    }
}

private fun DrawScope.drawBud(dim: Boolean) {
    val w = size.width; val h = size.height
    val a = if (dim) 0.35f else 1f
    // stem
    val stemW = w * 0.24f
    val stemLeft = w * 0.56f
    drawRoundRect(shell, Offset(stemLeft, h * 0.36f), Size(stemW, h * 0.62f), CornerRadius(stemW / 2), alpha = a)
    drawRoundRect(Color(0xFF9AA6A2), Offset(stemLeft + stemW * 0.2f, h * 0.90f), Size(stemW * 0.6f, h * 0.05f), CornerRadius(stemW), alpha = a)
    // head
    drawOval(shell, Offset(w * 0.12f, h * 0.04f), Size(w * 0.74f, h * 0.44f), alpha = a)
    drawOval(Color(0x22000000), Offset(w * 0.12f, h * 0.04f), Size(w * 0.74f, h * 0.44f), style = Stroke(w * 0.012f), alpha = a)
    // ear tip
    drawOval(Color(0xFFDCE3E0), Offset(w * 0.02f, h * 0.14f), Size(w * 0.34f, h * 0.24f), alpha = a)
    drawOval(Color(0xFF5E6A66), Offset(w * 0.07f, h * 0.20f), Size(w * 0.16f, h * 0.12f), alpha = a)
    // sensor
    drawOval(Color(0xFF2B3431), Offset(w * 0.58f, h * 0.12f), Size(w * 0.14f, h * 0.06f), alpha = a)
}

@Composable
fun CaseArt(modifier: Modifier, open: Boolean = false, light: Color = Color(0xFF3FE0B0)) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val top = if (open) h * 0.18f else h * 0.08f
        drawRoundRect(shell, Offset(0f, top), Size(w, h - top), CornerRadius(w * 0.22f))
        drawRoundRect(Color(0x22000000), Offset(0f, top), Size(w, h - top), CornerRadius(w * 0.22f), style = Stroke(w * 0.01f))
        // lid seam
        drawLine(Color(0x33000000), Offset(w * 0.04f, top + (h - top) * 0.36f), Offset(w * 0.96f, top + (h - top) * 0.36f), strokeWidth = w * 0.012f)
        if (open) drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFF7F9F8), Color(0xFFD9E1DE))), Offset(w * 0.02f, 0f), Size(w * 0.96f, h * 0.2f), CornerRadius(w * 0.2f))
        // status light
        drawCircle(light, radius = w * 0.03f, center = Offset(w / 2, top + (h - top) * 0.55f))
        // lanyard loop
        drawRoundRect(Color(0xFFB9C3BF), Offset(w * 0.93f, top + (h - top) * 0.70f), Size(w * 0.06f, h * 0.10f), CornerRadius(w * 0.03f))
    }
}

/** Picture of a bud or the case with its percentage under it. */
@Composable
fun BattTile(label: String, b: Batt, artSize: Dp, art: @Composable (Modifier) -> Unit) {
    val c = P
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val now = System.currentTimeMillis()
        Ring(b.level, b.chargingNow(now), artSize + 26.dp, 4.dp) { art(Modifier.size(artSize)) }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (b.chargingNow(now)) {
                val inf = androidx.compose.animation.core.rememberInfiniteTransition(label = "bolt")
                val a by inf.animateFloat(0.35f, 1f, androidx.compose.animation.core.infiniteRepeatable(
                    androidx.compose.animation.core.tween(700), androidx.compose.animation.core.RepeatMode.Reverse), label = "bolt")
                Icon(Icons.Filled.Bolt, null, tint = c.mint.copy(alpha = a), modifier = Modifier.size(16.dp))
            }
            Text(b.level?.let { "$it%" } ?: "–", color = c.text, fontSize = if (c.style == Styles.DASH) 26.sp else 20.sp, fontWeight = if (c.style == Styles.DASH) FontWeight.Bold else FontWeight.SemiBold)
        }
        Text(label, color = c.sub, fontSize = 13.sp)
        // An old reading stays visible, with the time the AirPods last sent it.
        if (b.known && !b.fresh(now) && b.at > 0) Text(PodsHub.ago(b.at, now), color = c.faint, fontSize = 11.sp)
    }
}

@Composable
fun BatteryTrio(s: PodsState, art: Dp = 46.dp) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
        BattTile("Left", s.left, art) { BudArt(it, right = false, dim = !s.left.known) }
        BattTile("Right", s.right, art) { BudArt(it, right = true, dim = !s.right.known) }
        BattTile("Case", s.case, art) { CaseArt(it.padding(horizontal = 2.dp), open = s.lidOpen) }
    }
}
