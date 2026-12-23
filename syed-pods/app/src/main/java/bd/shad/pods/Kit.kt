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
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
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

/**
 * The house look of SYED Internet & Privacy, three styles with light and dark:
 * Pastel (soft colour blocks, the default), Bento (clean tiles, black buttons) and Dashboard (quiet tiles, big numbers).
 * Colour values come from that app's kit, with its Emerald colour as this app's accent.
 */
object Styles {
    const val PASTEL = 0; const val BENTO = 1; const val DASH = 2
    val NAMES = listOf("Pastel", "Bento", "Dashboard")
    val ABOUT = listOf("Colour blocks", "Clean tiles", "Big numbers")
}

data class PodsColors(
    val dark: Boolean,
    val style: Int,
    val bg: Color, val bg2: Color,
    val text: Color, val sub: Color, val faint: Color,
    val pane: Color, val edge: Color, val edgeW: Dp, val radius: Dp,
    val mint: Color, val jade: Color, val deep: Color,
    val fill: Color, val onFill: Color,
    val warn: Color, val bad: Color,
    val track: Color,
    val blocks: List<Color>, val glow: Boolean
) {
    /** Pastel: the soft block colour of pane number [i]; other styles use the plain card. */
    fun block(i: Int?): Color = if (style == Styles.PASTEL && i != null) blocks[((i % blocks.size) + blocks.size) % blocks.size] else pane
}

private fun mix(top: Color, alpha: Float, under: Color) = Color(
    top.red * alpha + under.red * (1 - alpha), top.green * alpha + under.green * (1 - alpha), top.blue * alpha + under.blue * (1 - alpha), 1f)

fun podsColors(style: Int, dark: Boolean): PodsColors {
    val accD = Color(0xFF4FE0A6); val accL = Color(0xFF047857)
    val warnD = Color(0xFFFBBF24); val warnL = Color(0xFFA15C07); val badD = Color(0xFFFB7A7A); val badL = Color(0xFFC62828)
    return when (style) {
        Styles.BENTO -> if (dark) PodsColors(true, style, mix(accD, 0.05f, Color(0xFF08090B)), mix(accD, 0.08f, Color(0xFF0B0C0F)),
            Color(0xFFF6F6F8), Color(0xFFA9ACB6), Color(0xFF6F727B), mix(accD, 0.06f, Color(0xFF17181C)), Color(0x12FFFFFF), 1.dp, 24.dp,
            accD, Color(0xFF0A7A55), Color(0xFF0A7A55), Color(0xFFF6F6F8), Color(0xFF111215), warnD, badD, Color(0x1FFFFFFF), emptyList(), false)
        else PodsColors(false, style, mix(accL, 0.03f, Color(0xFFF2F2F4)), mix(accL, 0.05f, Color(0xFFEEEEF1)),
            Color(0xFF111214), Color(0xFF5F626B), Color(0xFF8E9199), Color.White, Color(0x0A000000), 1.dp, 24.dp,
            accL, Color(0xFF0A7A55), Color(0xFF0A7A55), Color(0xFF111214), Color.White, warnL, badL, Color(0x14000000), emptyList(), false)
        Styles.DASH -> if (dark) PodsColors(true, style, Color(0xFF04140E), Color(0xFF08241A),
            Color(0xFFECFDF5), Color(0xFF94BFAC), Color(0xFF5F8576), Color(0xFF0D2B20), Color(0xFF1C4A38), 1.dp, 18.dp,
            accD, Color(0xFF0A7A55), Color(0xFF0A7A55), Color(0xFF0A7A55), Color.White, warnD, badD, Color(0xFF1F4A3A), emptyList(), true)
        else PodsColors(false, style, Color(0xFFF2FBF6), Color(0xFFE0F5EA),
            Color(0xFF06281C), Color(0xFF48695B), Color(0xFF7D978C), Color.White, Color(0xFFCBE8DA), 1.dp, 18.dp,
            accL, Color(0xFF0A7A55), Color(0xFF0A7A55), Color(0xFF0A7A55), Color.White, warnL, badL, Color(0x1A06281C), emptyList(), true)
        else -> if (dark) PodsColors(true, Styles.PASTEL, mix(accD, 0.04f, Color(0xFF0F1211)), mix(accD, 0.06f, Color(0xFF111514)),
            Color(0xFFF3F7F4), Color(0xFFBCC7C2), Color(0xFF7F8B86), Color(0xFF1C201F), Color.Transparent, 0.dp, 26.dp,
            accD, Color(0xFF0A7A55), Color(0xFF0A7A55), accD, Color(0xFF101512), warnD, badD, Color(0x26FFFFFF),
            listOf(mix(accD, 0.25f, Color(0xFF1C201F)), Color(0xFF1E3350), Color(0xFF42381C), Color(0xFF342A50), Color(0xFF4A2C22), Color(0xFF1B4039), Color(0xFF482636)), false)
        else PodsColors(false, Styles.PASTEL, mix(accL, 0.04f, Color(0xFFF8F8F5)), mix(accL, 0.06f, Color(0xFFF4F4F0)),
            Color(0xFF13201C), Color(0xFF495652), Color(0xFF7C8884), Color.White, Color.Transparent, 0.dp, 26.dp,
            accL, Color(0xFF0A7A55), Color(0xFF0A7A55), Color(0xFF12241F), Color.White, warnL, badL, Color(0x1A13201C),
            listOf(Color(0xFFCDEFAE), Color(0xFFC6DEFC), Color(0xFFFAE4A0), Color(0xFFDFD4FC), Color(0xFFFFD0B8), Color(0xFFBDEBDE), Color(0xFFFBD1E1)), false)
    }
}

val LocalPods = staticCompositionLocalOf { podsColors(Styles.PASTEL, false) }
val P: PodsColors @Composable get() = LocalPods.current

@Composable
fun PodsTheme(dark: Boolean, style: Int = Styles.PASTEL, content: @Composable () -> Unit) {
    val c = podsColors(style, dark)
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
        if (c.glow) Canvas(Modifier.fillMaxSize()) {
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

/**
 * A card. In Pastel, [block] gives it one of the soft colour blocks. Like SYED Internet & Privacy, a card
 * rises and fades in once when it first appears, and a tappable card sinks a little while pressed.
 */
@Composable
fun Pane(modifier: Modifier = Modifier, pad: Dp = 18.dp, block: Int? = null, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val c = P
    val shape = RoundedCornerShape(c.radius)
    val shown = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(420, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val sc by animateFloatAsState(if (pressed) 0.975f else 1f, tween(140), label = "press")
    Column(
        modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = shown.value; translationY = (1f - shown.value) * 28f; scaleX = sc; scaleY = sc }
            .clip(shape)
            .background(c.block(block))
            .then(if (c.edgeW > 0.dp) Modifier.border(c.edgeW, c.edge, shape) else Modifier)
            .then(if (onClick != null) Modifier.clickable(interactionSource = press, indication = androidx.compose.material3.ripple(), onClick = onClick) else Modifier)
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
    val bg by animateColorAsState(if (on) (if (c.style == Styles.BENTO) c.fill else c.jade) else c.track, tween(180), label = "bg")
    Box(
        Modifier.size(50.dp, 30.dp).clip(CircleShape).background(bg)
            .clickable(enabled = enabled, role = Role.Switch) { onChange(!on) }
            .padding(3.dp)
    ) {
        Box(Modifier.offset(x = x).size(24.dp).clip(CircleShape).background(if (!enabled) Color(0xFFCCCCCC) else if (on && c.style == Styles.BENTO) c.onFill else Color.White))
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
            .background(if (enabled) c.fill else c.track)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (enabled) c.onFill else c.faint, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1) }
}

@Composable
fun QuietButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val c = P
    Box(
        modifier.height(46.dp).clip(RoundedCornerShape(23.dp)).background(if (c.style == Styles.BENTO) c.track else c.mint.copy(alpha = 0.13f))
            .border(1.dp, if (c.style == Styles.BENTO) Color.Transparent else c.mint.copy(alpha = 0.25f), RoundedCornerShape(23.dp))
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (!enabled) c.faint else if (c.style == Styles.BENTO) c.text else c.mint, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1) }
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
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(if (c.dark) c.bg2 else Color.White).padding(20.dp)) {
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
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(if (c.dark) c.bg2 else Color.White).padding(22.dp)) {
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
