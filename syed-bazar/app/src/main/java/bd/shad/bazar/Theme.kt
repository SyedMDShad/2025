package bd.shad.bazar

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

/*
 * SYED Bazar's own look, "morning market": warm paper background, deep bottle green for actions,
 * turmeric for highlights, a pastel tile for each food group and big, confident numbers.
 */

@Immutable
data class Palette(
    val bg: Color, val surface: Color, val surface2: Color, val line: Color,
    val ink: Color, val ink2: Color, val ink3: Color,
    val primary: Color, val onPrimary: Color, val primarySoft: Color,
    val accent: Color, val accentSoft: Color, val bad: Color, val badSoft: Color,
    val glass: Color, val dark: Boolean,
)

private val LightPal = Palette(
    bg = Color(0xFFF6F2EA), surface = Color(0xFFFFFFFF), surface2 = Color(0xFFEFE9DE), line = Color(0xFFE5DDCF),
    ink = Color(0xFF17211B), ink2 = Color(0xFF59625B), ink3 = Color(0xFF8B938C),
    primary = Color(0xFF0E5A39), onPrimary = Color(0xFFFFFFFF), primarySoft = Color(0xFFDCEEE2),
    accent = Color(0xFFC77D0C), accentSoft = Color(0xFFFCEACB), bad = Color(0xFFC23F2E), badSoft = Color(0xFFF8E0DA),
    glass = Color(0xF0FFFFFF), dark = false,
)

private val DarkPal = Palette(
    bg = Color(0xFF0E1210), surface = Color(0xFF181E1B), surface2 = Color(0xFF222A26), line = Color(0xFF2E3833),
    ink = Color(0xFFEDF2EE), ink2 = Color(0xFFAAB4AD), ink3 = Color(0xFF7C877F),
    primary = Color(0xFF63D59F), onPrimary = Color(0xFF062318), primarySoft = Color(0xFF173A2A),
    accent = Color(0xFFF3B85C), accentSoft = Color(0xFF3A2B12), bad = Color(0xFFF07B6B), badSoft = Color(0xFF3B1E1A),
    glass = Color(0xEE1C2420), dark = true,
)

val LocalPalette = staticCompositionLocalOf { LightPal }
val P: Palette @Composable @ReadOnlyComposable get() = LocalPalette.current
val cs: ColorScheme @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme

/** Fixed colours that read the same in light and dark (charts and the exported picture). */
object C {
    val Green = Color(0xFF138A57)
    val Turmeric = Color(0xFFE39A22)
    val Chili = Color(0xFFD24A39)
    val Sky = Color(0xFF3C82D6)
    val Plum = Color(0xFF8A5BB8)
    val Rose = Color(0xFFD46A8C)
    val Teal = Color(0xFF1F9A8A)
    val Sand = Color(0xFFB08A55)
    val CHART = listOf(Green, Turmeric, Sky, Chili, Plum, Teal, Rose, Sand)
}

private fun tintIndex(cat: String?): Int = when (cat) {
    "veg", "leafy" -> 0; "fruit", "spice", "health" -> 1; "fish", "baby", "clean" -> 2; "meat", "dal", "snack" -> 3
    "egg", "oil", "ready", "electric" -> 4; "sugar", "personal", "stationery" -> 5; "rice", "drink", "kitchen" -> 6; else -> 7
}
private val TINT_LIGHT = listOf(0xFFE2F1E4, 0xFFFBE3E3, 0xFFE0ECFA, 0xFFFCE7D6, 0xFFFBF0CF, 0xFFECE4F7, 0xFFF2EADB, 0xFFE6EEE4)
private val TINT_DARK = listOf(0xFF1D2D22, 0xFF33201F, 0xFF1C2635, 0xFF35261B, 0xFF332C17, 0xFF2A2235, 0xFF2E2820, 0xFF222B24)

/** Pastel tile colour for a food group (light), or a deep tint of the same hue (dark). */
@Composable
@ReadOnlyComposable
fun catTint(cat: String?): Color = Color(if (P.dark) TINT_DARK[tintIndex(cat)] else TINT_LIGHT[tintIndex(cat)])

object Type {
    val display = TextStyle(fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp)
    val h1 = TextStyle(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp)
    val h2 = TextStyle(fontSize = 19.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
    val title = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
    val body = TextStyle(fontSize = 15.sp, lineHeight = 22.sp)
    val small = TextStyle(fontSize = 13.sp, lineHeight = 18.sp)
    val tiny = TextStyle(fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold)
    val price = TextStyle(fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.ExtraBold)
    val bigPrice = TextStyle(fontSize = 34.sp, lineHeight = 42.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp)
}

@Composable
fun BazarTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val p = if (dark) DarkPal else LightPal
    val scheme = if (dark) darkColorScheme(
        primary = p.primary, onPrimary = p.onPrimary, primaryContainer = p.primarySoft, onPrimaryContainer = p.ink,
        secondary = p.accent, background = p.bg, onBackground = p.ink, surface = p.surface, onSurface = p.ink,
        surfaceVariant = p.surface2, onSurfaceVariant = p.ink2, outline = p.line, error = p.bad,
        surfaceContainerLowest = p.surface, surfaceContainerLow = p.surface, surfaceContainer = p.surface,
        surfaceContainerHigh = p.surface, surfaceContainerHighest = p.surface2,
    ) else lightColorScheme(
        primary = p.primary, onPrimary = p.onPrimary, primaryContainer = p.primarySoft, onPrimaryContainer = p.ink,
        secondary = p.accent, background = p.bg, onBackground = p.ink, surface = p.surface, onSurface = p.ink,
        surfaceVariant = p.surface2, onSurfaceVariant = p.ink2, outline = p.line, error = p.bad,
        surfaceContainerLowest = p.surface, surfaceContainerLow = p.surface, surfaceContainer = p.surface,
        surfaceContainerHigh = p.surface, surfaceContainerHighest = p.surface2,
    )
    MaterialTheme(colorScheme = scheme) {
        // Text that sets no colour of its own follows the page, so nothing goes dark-on-dark.
        CompositionLocalProvider(LocalPalette provides p, LocalContentColor provides p.ink, content = content)
    }
}

/** Shrinks a little while pressed, so taps feel physical. */
@Composable
fun Modifier.press(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.965f else 1f, spring(dampingRatio = 0.6f, stiffness = 600f), label = "press")
    return this.scale(s).clickable(interactionSource = src, indication = null, enabled = enabled, onClick = onClick)
}

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    pad: PaddingValues = PaddingValues(16.dp),
    color: Color = P.surface,
    radius: Dp = 22.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    Column(
        modifier
            .then(if (onClick != null) Modifier.press(onClick = onClick) else Modifier)
            .clip(shape)
            .background(color)
            .border(1.dp, P.line.copy(alpha = 0.6f), shape)
            .padding(pad),
        content = content
    )
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, lead: String? = null) {
    val bg by animateColorAsState(if (selected) P.ink else P.surface, tween(180), label = "chip")
    val fg by animateColorAsState(if (selected) P.bg else P.ink, tween(180), label = "chipfg")
    Row(
        modifier.press(onClick = onClick).clip(CircleShape).background(bg)
            .border(1.dp, if (selected) Color.Transparent else P.line, CircleShape)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (lead != null) { Text(lead, fontSize = 15.sp); Spacer(Modifier.width(6.dp)) }
        Text(text, style = Type.small.copy(fontWeight = FontWeight.SemiBold), color = fg, maxLines = 1)
    }
}

/** Equal choices in one track with one selected, like দিন / সপ্তাহ / মাস. */
@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(P.surface2).padding(4.dp)) {
        options.forEachIndexed { i, o ->
            val sel = i == selected
            val bg by animateColorAsState(if (sel) P.surface else Color.Transparent, tween(200), label = "seg")
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(bg).clickable { onSelect(i) }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(o, style = Type.small.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium),
                    color = if (sel) P.ink else P.ink2, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null, color: Color = P.primary, onColor: Color = P.onPrimary) {
    Row(
        modifier.height(56.dp).press(enabled, onClick).clip(RoundedCornerShape(18.dp))
            .background(if (enabled) color else P.surface2).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) { Icon(icon, null, tint = if (enabled) onColor else P.ink3, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = Type.title.copy(fontWeight = FontWeight.Bold), color = if (enabled) onColor else P.ink3, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun SoftButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, color: Color = P.primary, bg: Color = P.primarySoft) {
    Row(
        modifier.height(48.dp).press(onClick = onClick).clip(RoundedCornerShape(15.dp)).background(bg).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) { Icon(icon, null, tint = color, modifier = Modifier.size(19.dp)); Spacer(Modifier.width(7.dp)) }
        Text(text, style = Type.small.copy(fontWeight = FontWeight.Bold, fontSize = 14.sp), color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun RoundIcon(icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 44.dp, bg: Color = P.surface, tint: Color = P.ink, desc: String? = null) {
    val bordered = bg == P.surface
    Box(
        modifier.size(size).press(onClick = onClick).clip(CircleShape).background(bg)
            .border(1.dp, if (bordered) P.line else Color.Transparent, CircleShape),
        contentAlignment = Alignment.Center
    ) { Icon(icon, desc, tint = tint, modifier = Modifier.size(size * 0.48f)) }
}

@Composable
fun Tag(text: String, color: Color = P.primary, bg: Color = color.copy(alpha = 0.13f)) {
    Text(text, style = Type.tiny, color = color, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(bg).padding(horizontal = 7.dp, vertical = 3.dp))
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, sub: String? = null, action: String? = null, onAction: () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.h2)
            if (sub != null) Text(sub, style = Type.small, color = P.ink2)
        }
        if (action != null) Text(action, style = Type.small.copy(fontWeight = FontWeight.Bold), color = P.primary,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onAction).padding(horizontal = 8.dp, vertical = 4.dp))
    }
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier, size: Int = 13) {
    Text(text, color = P.ink2, fontSize = size.sp, lineHeight = (size * 1.45).sp, modifier = modifier)
}

@Composable
fun EmptyState(emoji: String, title: String, body: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    Column(modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(96.dp).clip(CircleShape).background(P.surface2), contentAlignment = Alignment.Center) { Text(emoji, fontSize = 44.sp) }
        Spacer(Modifier.height(16.dp))
        Text(title, style = Type.h2, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(body, style = Type.body, color = P.ink2, textAlign = TextAlign.Center)
        if (action != null) { Spacer(Modifier.height(18.dp)); SoftButton(action, onAction) }
    }
}

/**
 * Numbers that roll digit by digit when they change, like a counter.
 * Only digits move; words stay whole, because Bangla letters and their vowel signs must be drawn together.
 */
@Composable
fun RollingText(text: String, style: TextStyle, color: Color = P.ink, modifier: Modifier = Modifier) {
    val parts = remember(text) {
        val out = ArrayList<String>()
        val sb = StringBuilder()
        text.forEach { ch ->
            if (ch.isDigit()) { if (sb.isNotEmpty()) { out.add(sb.toString()); sb.clear() }; out.add(ch.toString()) } else sb.append(ch)
        }
        if (sb.isNotEmpty()) out.add(sb.toString())
        out
    }
    Row(modifier) {
        parts.forEachIndexed { i, part ->
            if (part.length == 1 && part[0].isDigit()) {
                AnimatedContent(
                    targetState = part[0],
                    transitionSpec = {
                        val up = targetState > initialState
                        (slideInVertically(tween(260)) { if (up) it else -it } + fadeIn(tween(200))) togetherWith
                            (slideOutVertically(tween(260)) { if (up) -it else it } + fadeOut(tween(160)))
                    },
                    label = "roll$i"
                ) { c -> Text(c.toString(), style = style, color = color, maxLines = 1, softWrap = false) }
            } else Text(part, style = style, color = color, maxLines = 1, softWrap = false)
        }
    }
}

/**
 * An item's picture: the shop's product photo on white when there is one,
 * otherwise the item's own emoji on its food-group colour.
 */
@Composable
fun Thumb(item: Item?, modifier: Modifier = Modifier, size: Dp? = 56.dp, radius: Dp = 16.dp, emojiSize: Int? = null) {
    val url = item?.let { Prices.picture(it.id) }
    var loaded by remember(url) { mutableStateOf(false) }
    val m = if (size != null) modifier.size(size) else modifier
    Box(m.clip(RoundedCornerShape(radius)).background(if (loaded) Color.White else catTint(item?.cat)), contentAlignment = Alignment.Center) {
        if (!loaded) Text(itemEmoji(item), fontSize = (emojiSize ?: ((size?.value ?: 120f) * 0.5f).toInt()).sp)
        if (url != null) AsyncImage(
            model = url, contentDescription = item?.name, contentScale = ContentScale.Fit,
            onSuccess = { loaded = true }, onError = { loaded = false },
            modifier = Modifier.fillMaxSize().padding(if (loaded) 6.dp else 0.dp)
        )
    }
}

@Composable
fun Dot(color: Color, size: Dp = 8.dp) = Box(Modifier.size(size).clip(CircleShape).background(color))

@Composable
fun Hairline(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(P.line.copy(alpha = 0.7f)))

@Composable
fun Credit() {
    Column(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Developed by Syed MD Shad", style = Type.small.copy(fontWeight = FontWeight.SemiBold), color = P.ink2)
        Text("Shad.Linux@Gmail.Com", style = Type.small, color = P.ink3)
        Text("+8801756684429", style = Type.small, color = P.ink3)
    }
}

@Composable
fun KeyValue(k: String, v: String, strong: Boolean = false, color: Color? = null) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(k, color = P.ink2, style = Type.small, modifier = Modifier.weight(1f))
        Text(v, style = if (strong) Type.title.copy(fontWeight = FontWeight.Bold) else Type.small.copy(fontWeight = FontWeight.SemiBold), color = color ?: P.ink)
    }
}
