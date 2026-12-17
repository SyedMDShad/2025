package bd.shad.pods

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

/** SYED Pods look: mint and jade on pine black (dark) or pearl (light), frosted panes with a silver edge. */
data class PodsColors(
    val dark: Boolean,
    val bg: Color, val bg2: Color,
    val text: Color, val sub: Color, val faint: Color,
    val pane: Color, val edge: Color,
    val mint: Color, val jade: Color, val deep: Color,
    val warn: Color, val bad: Color,
    val track: Color
)

val DarkPods = PodsColors(
    dark = true,
    bg = Color(0xFF05110E), bg2 = Color(0xFF0B1E19),
    text = Color(0xFFEAF6F1), sub = Color(0xFFA7BDB5), faint = Color(0xFF6E857D),
    pane = Color(0x14FFFFFF), edge = Color(0x26DDF5EC),
    mint = Color(0xFF3FE0B0), jade = Color(0xFF12B886), deep = Color(0xFF0A7F63),
    warn = Color(0xFFF2C14E), bad = Color(0xFFFF6B6B),
    track = Color(0x22FFFFFF)
)

val LightPods = PodsColors(
    dark = false,
    bg = Color(0xFFF6FAF8), bg2 = Color(0xFFE6F1EC),
    text = Color(0xFF0D211B), sub = Color(0xFF4D6660), faint = Color(0xFF8AA19A),
    pane = Color(0xC7FFFFFF), edge = Color(0x1A0D3A2E),
    mint = Color(0xFF12B886), jade = Color(0xFF0E9F74), deep = Color(0xFF0A7F63),
    warn = Color(0xFFC98A00), bad = Color(0xFFD63B3B),
    track = Color(0x140D3A2E)
)

val LocalPods = staticCompositionLocalOf { DarkPods }
val P: PodsColors @Composable get() = LocalPods.current

@Composable
fun PodsTheme(dark: Boolean, content: @Composable () -> Unit) {
    val c = if (dark) DarkPods else LightPods
    val scheme = if (dark) darkColorScheme(primary = c.mint, background = c.bg, surface = c.bg2, onSurface = c.text, onBackground = c.text)
    else lightColorScheme(primary = c.mint, background = c.bg, surface = c.bg2, onSurface = c.text, onBackground = c.text)
    CompositionLocalProvider(LocalPods provides c) { MaterialTheme(colorScheme = scheme, content = content) }
}

fun levelColor(c: PodsColors, level: Int?, charging: Boolean = false): Color = when {
    level == null -> c.faint
    charging -> c.mint
    level <= 10 -> c.bad
    level <= 20 -> c.warn
    else -> c.mint
}

@Composable
fun Backdrop(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val c = P
    Box(modifier.fillMaxSize().background(Brush.verticalGradient(listOf(c.bg2, c.bg, c.bg)))) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Brush.radialGradient(listOf(c.mint.copy(alpha = if (c.dark) 0.20f else 0.18f), Color.Transparent),
                center = Offset(size.width * 0.15f, size.height * 0.05f), radius = size.width * 0.9f),
                radius = size.width * 0.9f, center = Offset(size.width * 0.15f, size.height * 0.05f))
            drawCircle(Brush.radialGradient(listOf(Color(0xFFBFD6CF).copy(alpha = if (c.dark) 0.10f else 0.35f), Color.Transparent),
                center = Offset(size.width * 0.95f, size.height * 0.6f), radius = size.width * 0.8f),
                radius = size.width * 0.8f, center = Offset(size.width * 0.95f, size.height * 0.6f))
        }
        content()
    }
}

@Composable
fun Pane(modifier: Modifier = Modifier, pad: Dp = 18.dp, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val c = P
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.pane)
            .border(BorderStroke(1.dp, Brush.linearGradient(listOf(c.edge, c.edge.copy(alpha = c.edge.alpha * 0.3f)))), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(pad),
        content = content
    )
}

@Composable
fun BigTitle(text: String, sub: String? = null) {
    Column(Modifier.padding(start = 4.dp, top = 8.dp, bottom = 6.dp)) {
        Text(text, color = P.text, fontSize = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
        if (sub != null) Text(sub, color = P.sub, fontSize = 14.sp)
    }
}

@Composable
fun Label(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), modifier.padding(start = 6.dp, top = 14.dp, bottom = 6.dp), color = P.faint,
        fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp)
}

@Composable
fun Small(text: String, modifier: Modifier = Modifier, color: Color = P.sub, center: Boolean = false) {
    Text(text, modifier, color = color, fontSize = 13.sp, lineHeight = 18.sp, textAlign = if (center) TextAlign.Center else TextAlign.Start)
}

@Composable
fun MintSwitch(on: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    val c = P
    val x by animateDpAsState(if (on) 20.dp else 0.dp, tween(180), label = "x")
    val bg by animateColorAsState(if (on) c.jade else c.track, tween(180), label = "bg")
    Box(
        Modifier.size(50.dp, 30.dp).clip(CircleShape).background(bg)
            .clickable(enabled = enabled, role = Role.Switch) { onChange(!on) }
            .padding(3.dp)
    ) {
        Box(Modifier.offset(x = x).size(24.dp).clip(CircleShape).background(if (enabled) Color.White else Color(0xFFCCCCCC)))
    }
}

@Composable
fun ToggleRow(title: String, sub: String? = null, on: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!on) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = if (enabled) P.text else P.faint, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            if (sub != null) Small(sub)
        }
        MintSwitch(on, onChange, enabled)
    }
}

@Composable
fun NavRow(title: String, value: String? = null, sub: String? = null, icon: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(P.mint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = P.mint, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = if (enabled) P.text else P.faint, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            if (sub != null) Small(sub)
        }
        if (value != null) Text(value, color = P.sub, fontSize = 15.sp, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 8.dp).widthIn(max = 170.dp))
        Text("  ›", color = P.faint, fontSize = 20.sp)
    }
}

@Composable
fun Hairline() { Box(Modifier.fillMaxWidth().height(1.dp).background(P.edge)) }

@Composable
fun MintButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val c = P
    Box(
        modifier.height(50.dp).clip(RoundedCornerShape(25.dp))
            .background(if (enabled) Brush.horizontalGradient(listOf(c.mint, c.jade)) else Brush.horizontalGradient(listOf(c.track, c.track)))
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (enabled) Color(0xFF032119) else c.faint, fontWeight = FontWeight.SemiBold, fontSize = 16.sp) }
}

@Composable
fun QuietButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val c = P
    Box(
        modifier.height(46.dp).clip(RoundedCornerShape(23.dp)).background(c.mint.copy(alpha = 0.13f))
            .border(1.dp, c.mint.copy(alpha = 0.25f), RoundedCornerShape(23.dp))
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (enabled) c.mint else c.faint, fontWeight = FontWeight.SemiBold, fontSize = 15.sp) }
}

/** Pill selector. */
@Composable
fun Pills(options: List<String>, selected: Int, enabled: Boolean = true, onSelect: (Int) -> Unit) {
    val c = P
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.track).padding(4.dp)) {
        options.forEachIndexed { i, o ->
            val on = i == selected
            Box(
                Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(16.dp))
                    .background(if (on) (if (c.dark) Color(0x33FFFFFF) else Color.White) else Color.Transparent)
                    .clickable(enabled = enabled) { onSelect(i) },
                contentAlignment = Alignment.Center
            ) { Text(o, color = if (on) c.text else c.sub, fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1) }
        }
    }
}

@Composable
fun MintSlider(value: Float, range: ClosedFloatingPointRange<Float>, steps: Int = 0, enabled: Boolean = true, onChange: (Float) -> Unit, onDone: () -> Unit = {}) {
    val c = P
    Slider(value = value, onValueChange = onChange, valueRange = range, steps = steps, enabled = enabled, onValueChangeFinished = onDone,
        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = c.jade, inactiveTrackColor = c.track,
            activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent))
}

/** A simple list to pick one option from. */
@Composable
fun ChoiceDialog(title: String, options: List<String>, selected: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val c = P
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(if (c.dark) Color(0xFF10231E) else Color.White).padding(20.dp)) {
            Text(title, color = c.text, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 10.dp))
            options.forEachIndexed { i, o ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onPick(i); onDismiss() }.padding(vertical = 12.dp, horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(20.dp).clip(CircleShape).border(2.dp, if (i == selected) c.mint else c.faint, CircleShape), contentAlignment = Alignment.Center) {
                        if (i == selected) Box(Modifier.size(10.dp).clip(CircleShape).background(c.mint))
                    }
                    Spacer(Modifier.width(14.dp))
                    Text(o, color = c.text, fontSize = 16.sp)
                }
            }
        }
    }
}

@Composable
fun InfoDialog(title: String, text: String, button: String = "OK", onDismiss: () -> Unit, onConfirm: (() -> Unit)? = null, content: (@Composable ColumnScope.() -> Unit)? = null) {
    val c = P
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(if (c.dark) Color(0xFF10231E) else Color.White).padding(22.dp)) {
            Text(title, color = c.text, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            if (text.isNotBlank()) Small(text)
            if (content != null) { Spacer(Modifier.height(12.dp)); content() }
            Spacer(Modifier.height(16.dp))
            MintButton(button, Modifier.fillMaxWidth(), onClick = onConfirm ?: onDismiss)
        }
    }
}

/** A thin ring showing a battery level. */
@Composable
fun Ring(level: Int?, charging: Boolean, size: Dp, stroke: Dp = 5.dp, content: @Composable BoxScope.() -> Unit = {}) {
    val c = P
    val frac by animateFloatAsState(((level ?: 0) / 100f), tween(600), label = "ring")
    val col = levelColor(c, level, charging)
    // While charging: a soft glow breathes and a bright spark runs round the filled part of the ring.
    val inf = androidx.compose.animation.core.rememberInfiniteTransition(label = "charge")
    val glow by inf.animateFloat(0.15f, 0.55f, androidx.compose.animation.core.infiniteRepeatable(tween(1100), androidx.compose.animation.core.RepeatMode.Reverse), label = "glow")
    val spark by inf.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(1800, easing = androidx.compose.animation.core.LinearEasing)), label = "run")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx()
            val tl = Offset(s / 2, s / 2)
            val sz = androidx.compose.ui.geometry.Size(this.size.width - s, this.size.height - s)
            drawArc(c.track, -90f, 360f, false, style = androidx.compose.ui.graphics.drawscope.Stroke(s), topLeft = tl, size = sz)
            if (charging && level != null) drawArc(col.copy(alpha = glow), -90f, 360f, false,
                style = androidx.compose.ui.graphics.drawscope.Stroke(s * 2.6f), topLeft = tl, size = sz)
            if (level != null) drawArc(col, -90f, 360f * frac, false,
                style = androidx.compose.ui.graphics.drawscope.Stroke(s, cap = androidx.compose.ui.graphics.StrokeCap.Round), topLeft = tl, size = sz)
            if (charging && level != null) {
                val sweep = (360f * frac).coerceAtLeast(30f)
                drawArc(Color.White.copy(alpha = 0.85f), -90f + sweep * spark - 8f, 16f, false,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(s, cap = androidx.compose.ui.graphics.StrokeCap.Round), topLeft = tl, size = sz)
            }
        }
        content()
    }
}

@Composable
fun Dot(color: Color, size: Dp = 8.dp) { Box(Modifier.size(size).clip(CircleShape).background(color)) }

@Suppress("unused")
private val noRipple = MutableInteractionSource()
