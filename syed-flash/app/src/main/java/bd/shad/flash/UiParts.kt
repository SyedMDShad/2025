package bd.shad.flash

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun Card(p: Pal, title: String? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(p.small.dp)
    Column(
        modifier.fillMaxWidth().clip(shape).background(p.card)
            .then(if (p.border) Modifier.border(1.dp, p.line, shape) else Modifier)
            .padding(18.dp)
    ) {
        if (title != null) {
            Text(title, color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.3.sp)
            Spacer(Modifier.height(10.dp))
        }
        content()
    }
}

@Composable
fun Chip(p: Pal, text: String, on: Boolean, modifier: Modifier = Modifier, side: Int = 6, click: () -> Unit) {
    val bg by animateColorAsState(if (on) p.fill else p.track, label = "chip")
    val fg by animateColorAsState(if (on) p.onFill else p.text, label = "chipText")
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.94f else 1f, spring(dampingRatio = 0.5f, stiffness = 600f), label = "press")
    Box(
        modifier.scale(s).clip(RoundedCornerShape(99.dp)).background(bg)
            .clickable(src, null) { click() }.padding(horizontal = side.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = fg, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false) }
}

@Composable
fun BigButton(p: Pal, text: String, modifier: Modifier = Modifier, primary: Boolean = true, click: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.96f else 1f, spring(dampingRatio = 0.5f, stiffness = 600f), label = "press")
    Box(
        modifier.fillMaxWidth().scale(s).clip(RoundedCornerShape(p.small.dp))
            .background(if (primary) p.fill else p.track).clickable(src, null) { click() }.padding(vertical = 15.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (primary) p.onFill else p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

@Composable
fun FlashSlider(p: Pal, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int, change: (Float) -> Unit) {
    Slider(
        value = value, onValueChange = change, valueRange = range, steps = steps,
        colors = SliderDefaults.colors(
            thumbColor = p.fill, activeTrackColor = p.accent, inactiveTrackColor = p.track,
            activeTickColor = p.onFill.copy(alpha = 0.6f), inactiveTickColor = p.muted.copy(alpha = 0.5f)
        )
    )
}

@Composable
fun SwitchRow(p: Pal, title: String, sub: String, on: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { change(!on) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(sub, color = p.muted, fontSize = 13.sp)
        }
        Spacer(Modifier.width(12.dp))
        Switch(on, change, colors = SwitchDefaults.colors(checkedTrackColor = p.fill, checkedThumbColor = p.onFill, uncheckedTrackColor = p.track, uncheckedThumbColor = p.muted, uncheckedBorderColor = Color.Transparent))
    }
}
