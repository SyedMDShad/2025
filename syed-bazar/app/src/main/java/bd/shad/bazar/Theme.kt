package bd.shad.bazar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** SYED Bazar's own look: market green with mango-yellow, on warm paper. */
object C {
    val Leaf = Color(0xFF0F8A6C)
    val Deep = Color(0xFF064E3B)
    val Mint = Color(0xFFB8F5C9)
    val Mango = Color(0xFFF5A524)
    val Chili = Color(0xFFE4572E)
    val Sky = Color(0xFF3B82F6)
    val Plum = Color(0xFF8B5CF6)
}

private val Light = lightColorScheme(
    primary = C.Leaf, onPrimary = Color.White, secondary = C.Mango, onSecondary = Color(0xFF2B1A00),
    background = Color(0xFFFBF6EA), onBackground = Color(0xFF1B2A24), surface = Color(0xFFFFFDF8), onSurface = Color(0xFF1B2A24),
    surfaceVariant = Color(0xFFEFE8D6), onSurfaceVariant = Color(0xFF5B6A62), error = C.Chili, outline = Color(0x22064E3B)
)
private val Dark = darkColorScheme(
    primary = Color(0xFF34D3A4), onPrimary = Color(0xFF00281D), secondary = C.Mango, onSecondary = Color(0xFF2B1A00),
    background = Color(0xFF0C1A15), onBackground = Color(0xFFE7F2EC), surface = Color(0xFF13241D), onSurface = Color(0xFFE7F2EC),
    surfaceVariant = Color(0xFF1C3229), onSurfaceVariant = Color(0xFF9DB5AA), error = Color(0xFFFF7A59), outline = Color(0x33B8F5C9)
)

@Composable
fun BazarTheme(content: @Composable () -> Unit) {
    val scheme = if (isSystemInDarkTheme()) Dark else Light
    // Every text without its own colour takes the theme's readable colour (light text on dark, dark on light).
    MaterialTheme(colorScheme = scheme) {
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides scheme.onBackground, content = content)
    }
}

val cs: ColorScheme @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme

@Composable
fun headerBrush(): Brush = if (isSystemInDarkTheme()) Brush.linearGradient(listOf(Color(0xFF0B3B2D), Color(0xFF0C1A15)))
    else Brush.linearGradient(listOf(Color(0xFF13A57F), C.Deep))

/** A soft glass card. */
@Composable
fun Card(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, pad: PaddingValues = PaddingValues(14.dp), content: @Composable ColumnScope.() -> Unit) {
    val dark = isSystemInDarkTheme()
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(if (dark) Color(0xCC16291F) else Color(0xE6FFFFFF))
            .border(1.dp, if (dark) Color(0x2234D3A4) else Color(0x14064E3B), RoundedCornerShape(20.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(pad),
        content = content
    )
}

@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, icon: String? = null) {
    val bg = if (selected) cs.primary else cs.surfaceVariant.copy(alpha = 0.8f)
    val fg = if (selected) cs.onPrimary else cs.onSurface
    Row(
        modifier.clip(RoundedCornerShape(50)).background(bg).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) { Text(icon, fontSize = 15.sp); Spacer(Modifier.width(6.dp)) }
        Text(text, color = fg, fontSize = 14.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
    }
}

@Composable
fun Tag(text: String, color: Color) {
    Text(text, color = color, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(color.copy(alpha = 0.13f)).padding(horizontal = 6.dp, vertical = 2.dp))
}

@Composable
fun IconBubble(icon: String, size: Int = 42, tint: Color = C.Leaf) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(tint.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
        Text(icon, fontSize = (size * 0.48).sp)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, right: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp, start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = cs.onBackground, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        right()
    }
}

@Composable
fun BigButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = cs.primary, enabled: Boolean = true) {
    Box(
        modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(16.dp))
            .background(if (enabled) color else color.copy(alpha = 0.35f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(text, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp) }
}

@Composable
fun SmallButton(text: String, onClick: () -> Unit, color: Color = cs.primary, filled: Boolean = false) {
    Text(text, color = if (filled) Color.White else color, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(if (filled) color else color.copy(alpha = 0.12f))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp))
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier, size: Int = 13) {
    Text(text, color = cs.onSurfaceVariant, fontSize = size.sp, modifier = modifier)
}

@Composable
fun Credit() {
    Column(Modifier.fillMaxWidth().padding(vertical = 22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Muted("Developed by Syed MD Shad", size = 12)
        Muted("Shad.Linux@Gmail.Com", size = 12)
        Muted("+8801756684429", size = 12)
    }
}
