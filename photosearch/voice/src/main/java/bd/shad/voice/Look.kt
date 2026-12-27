package bd.shad.voice

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bd.shad.skin.Skin
import bd.shad.skin.press
import bd.shad.skin.raised
import bd.shad.skin.sunk
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** SYED Voice look: a studio feel. Cyan and sunflower sound-wave colours on ink navy (dark) or paper white (light). */
data class VoiceColors(
    val dark: Boolean,
    val bg: Color, val bg2: Color,
    val text: Color, val sub: Color, val faint: Color,
    val pane: Color, val edge: Color, val field: Color,
    val cyan: Color, val sun: Color, val onAccent: Color,
    val bad: Color, val good: Color, val track: Color
)

val DarkVoice = VoiceColors(
    dark = true,
    bg = Color(0xFF070B18), bg2 = Color(0xFF101A38),
    text = Color(0xFFEFF3FF), sub = Color(0xFFA9B4D0), faint = Color(0xFF6B7594),
    pane = Color(0x14FFFFFF), edge = Color(0x2EBFD8FF), field = Color(0x1AFFFFFF),
    cyan = Color(0xFF2EE6F0), sun = Color(0xFFFFC93C), onAccent = Color(0xFF06101F),
    bad = Color(0xFFFF7A7A), good = Color(0xFF5BE3A1), track = Color(0x26FFFFFF)
)

val LightVoice = VoiceColors(
    dark = false,
    bg = Color(0xFFF7F9FC), bg2 = Color(0xFFE6EEFA),
    text = Color(0xFF0B1430), sub = Color(0xFF4A5677), faint = Color(0xFF8C96B2),
    pane = Color(0xD9FFFFFF), edge = Color(0x1F1A2C66), field = Color(0x0F0B1430),
    cyan = Color(0xFF0BB4C4), sun = Color(0xFFE8A800), onAccent = Color(0xFFFFFFFF),
    bad = Color(0xFFD63B3B), good = Color(0xFF14A06A), track = Color(0x1A0B1430)
)

val LocalVoice = staticCompositionLocalOf { DarkVoice }
val V: VoiceColors @Composable get() = LocalVoice.current

@Composable
fun VoiceTheme(dark: Boolean, content: @Composable () -> Unit) {
    val s = Skin.wear()   // the look of Gallery, when it gives one
    val c = if (s != null) VoiceColors(s.dark, Color(s.bg1), s.card, s.text, s.muted, s.muted, s.card, s.line, s.track, s.accent, s.c2, s.onFill, s.bad, s.good, s.track) else if (dark) DarkVoice else LightVoice
    val scheme = if (c.dark) darkColorScheme(primary = c.cyan, secondary = c.sun, background = c.bg, surface = c.bg2, onSurface = c.text, onBackground = c.text)
    else lightColorScheme(primary = c.cyan, secondary = c.sun, background = c.bg, surface = c.bg2, onSurface = c.text, onBackground = c.text)
    CompositionLocalProvider(LocalVoice provides c) { MaterialTheme(colorScheme = scheme) { if (s != null) ProvideTextStyle(LocalTextStyle.current.copy(fontFamily = s.font, letterSpacing = 0.sp), content) else content() } }
}

fun accentBrush(c: VoiceColors) = Skin.now?.let { androidx.compose.ui.graphics.SolidColor(it.fill) } ?: Brush.linearGradient(listOf(c.cyan, c.sun))

@Composable
fun Backdrop(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Skin.now?.let { s -> Box(modifier.fillMaxSize().background(s.back), content = content); return }
    val c = V
    Box(modifier.fillMaxSize().background(Brush.verticalGradient(listOf(c.bg2, c.bg, c.bg)))) {
        Canvas(Modifier.fillMaxSize()) {
            val a = if (c.dark) 0.22f else 0.20f
            drawCircle(Brush.radialGradient(listOf(c.cyan.copy(alpha = a), Color.Transparent),
                center = Offset(size.width * 0.05f, size.height * 0.02f), radius = size.width * 0.95f),
                radius = size.width * 0.95f, center = Offset(size.width * 0.05f, size.height * 0.02f))
            drawCircle(Brush.radialGradient(listOf(c.sun.copy(alpha = a * 0.7f), Color.Transparent),
                center = Offset(size.width * 1.0f, size.height * 0.45f), radius = size.width * 0.85f),
                radius = size.width * 0.85f, center = Offset(size.width * 1.0f, size.height * 0.45f))
        }
        content()
    }
}

@Composable
fun Pane(modifier: Modifier = Modifier, pad: Dp = 18.dp, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Skin.now?.let { s -> Column(modifier.fillMaxWidth().raised(s, 24.dp, 5.dp).then(if (onClick != null) Modifier.press(act = onClick) else Modifier).padding(pad), content = content); return }
    val c = V
    val shape = RoundedCornerShape(24.dp)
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
        Text(text, color = V.text, fontSize = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
        if (sub != null) Text(sub, color = V.sub, fontSize = 14.sp)
    }
}

@Composable
fun Label(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.padding(start = 6.dp, top = 16.dp, bottom = 6.dp), color = V.faint,
        fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
}

@Composable
fun Small(text: String, modifier: Modifier = Modifier, color: Color = V.sub, center: Boolean = false) {
    Text(text, modifier, color = color, fontSize = 13.sp, lineHeight = 18.sp, textAlign = if (center) TextAlign.Center else TextAlign.Start)
}

/** Main action button: cyan to sunflower gradient. */
@Composable
fun BigButton(text: String, icon: ImageVector? = null, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = V
    val s = Skin.now
    Row(
        if (s != null) modifier.fillMaxWidth().height(56.dp).then(if (enabled) Modifier.raised(s, 28.dp, 4.dp, s.fill) else Modifier.sunk(s, 28.dp, 3.dp)).press(enabled, onClick)
        else modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(18.dp))
            .background(if (enabled) accentBrush(c) else Brush.linearGradient(listOf(c.track, c.track)))
            .clickable(enabled = enabled, onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) { Icon(icon, null, tint = if (enabled) c.onAccent else c.faint, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, color = if (enabled) c.onAccent else c.faint, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}

/** Quiet button with an outline. */
@Composable
fun SoftButton(text: String, icon: ImageVector? = null, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val c = V
    val s = Skin.now
    Row(
        (if (s != null) modifier.height(44.dp).raised(s, 22.dp, 3.dp).press(enabled, onClick)
        else modifier.height(44.dp).clip(RoundedCornerShape(14.dp)).background(c.field)
            .border(1.dp, c.edge, RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)).padding(horizontal = 14.dp).alpha(if (enabled) 1f else 0.45f),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) { Icon(icon, null, tint = c.cyan, modifier = Modifier.size(19.dp)); Spacer(Modifier.width(6.dp)) }
        Text(text, color = c.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Two or three choices side by side, one picked. */
@Composable
fun Segments(options: List<String>, picked: Int, onPick: (Int) -> Unit) {
    val c = V
    val s = Skin.now
    Row((if (s != null) Modifier.fillMaxWidth().sunk(s, 24.dp, 3.dp) else Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.field).border(1.dp, c.edge, RoundedCornerShape(16.dp))).padding(4.dp)) {
        options.forEachIndexed { i, o ->
            val on = i == picked
            Box(
                if (s != null) Modifier.weight(1f).height(40.dp).then(if (on) Modifier.raised(s, 20.dp, 2.5.dp) else Modifier).press { onPick(i) } else
                Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (on) accentBrush(c) else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)))
                    .clickable { onPick(i) },
                contentAlignment = Alignment.Center
            ) { Text(o, color = if (on && s != null) c.cyan else if (on) c.onAccent else c.sub, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1) }
        }
    }
}

@Composable
fun RoundIcon(icon: ImageVector, desc: String, size: Dp = 44.dp, filled: Boolean = false, onClick: () -> Unit) {
    val c = V
    val s = Skin.now
    Box(
        if (s != null) Modifier.size(size).raised(s, size / 2, 2.5.dp, if (filled) s.fill else null).press(act = onClick) else
        Modifier.size(size).clip(CircleShape)
            .background(if (filled) accentBrush(c) else Brush.linearGradient(listOf(c.field, c.field)))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, desc, tint = if (filled) c.onAccent else c.text, modifier = Modifier.size(size * 0.5f)) }
}

/** Sound-wave bars. Moves while [live] is true. */
@Composable
fun Wave(live: Boolean, modifier: Modifier = Modifier, bars: Int = 28) {
    val c = V
    val t = rememberInfiniteTransition(label = "wave")
    val phase by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart), label = "p")
    Canvas(modifier.fillMaxWidth().height(48.dp)) {
        val gap = size.width / bars
        val w = gap * 0.55f
        for (i in 0 until bars) {
            val base = 0.25f + 0.75f * abs(sin(i * 0.55f))
            val move = if (live) 0.35f + 0.65f * abs(sin((i * 0.42f + phase * 2f * PI.toFloat()))) else 0.35f
            val h = size.height * base * move
            val x = i * gap + (gap - w) / 2
            val f = i.toFloat() / (bars - 1)
            val col = Color(
                red = c.cyan.red + (c.sun.red - c.cyan.red) * f,
                green = c.cyan.green + (c.sun.green - c.cyan.green) * f,
                blue = c.cyan.blue + (c.sun.blue - c.cyan.blue) * f,
                alpha = if (live) 1f else 0.55f
            )
            drawRoundRect(col, Offset(x, (size.height - h) / 2), Size(w, h), CornerRadius(w / 2, w / 2))
        }
    }
}

@Composable
fun Credit() {
    Column(Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Small("Developed by Syed MD Shad", color = V.faint, center = true)
        Small("Shad.Linux@Gmail.Com", color = V.faint, center = true)
        Small("+8801756684429", color = V.faint, center = true)
    }
}

@Composable
fun voiceFieldColors(): TextFieldColors {
    val c = V
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = c.text, unfocusedTextColor = c.text,
        focusedBorderColor = c.cyan, unfocusedBorderColor = c.edge,
        focusedContainerColor = c.field, unfocusedContainerColor = c.field,
        cursorColor = c.cyan, focusedLabelColor = c.cyan, unfocusedLabelColor = c.sub,
        focusedPlaceholderColor = c.faint, unfocusedPlaceholderColor = c.faint
    )
}
