package bd.shad.cloud

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import bd.shad.skin.Skin

// Gallery hands its own look over (Skin). Without it: Cloud's own look, "Nebula": deep night navy with periwinkle and mint light; pale mist when light.
val Night = Color(0xFF0A0F1F)
val NightCard = Color(0xFF131B33)
val Mist = Color(0xFFF2F4FB)
val Periwinkle = Color(0xFF8EA2FF)
val Sky = Color(0xFF5EC8FF)
val Mint get() = Skin.now?.c3 ?: Color(0xFF6EF2C4)
val Teal get() = Skin.now?.c3 ?: Color(0xFF22B8A0)
val Violet = Color(0xFF6C5BFF)
val Danger get() = Skin.now?.bad ?: Color(0xFFFF6B7D)
val Amber get() = Skin.now?.c4 ?: Color(0xFFFFC266)
/** a sign on a filled button */
val OnBrush get() = Skin.now?.onFill ?: Color(0xFF0B1030)

private fun fill(): Brush? = Skin.now?.let { SolidColor(it.fill) }
val TgBrush get() = fill() ?: Brush.linearGradient(listOf(Periwinkle, Sky))
val GdBrush get() = fill() ?: Brush.linearGradient(listOf(Mint, Teal))
val MainBrush get() = fill() ?: Brush.linearGradient(listOf(Violet, Periwinkle, Mint))

private val Light = lightColorScheme(
    primary = Color(0xFF4F5FD6), onPrimary = Color.White,
    primaryContainer = Color(0xFFE1E6FF), onPrimaryContainer = Color(0xFF111A5C),
    secondary = Color(0xFF138A78), onSecondary = Color.White, secondaryContainer = Color(0xFFCFF7EC),
    onSecondaryContainer = Color(0xFF00382F), tertiary = Color(0xFF2A8FD6),
    error = Color(0xFFC62940), background = Mist, onBackground = Color(0xFF111528),
    surface = Color.White, onSurface = Color(0xFF111528),
    surfaceVariant = Color(0xFFE6E9F5), onSurfaceVariant = Color(0xFF5B6280),
    outline = Color(0xFFD3D8EA), outlineVariant = Color(0xFFE3E6F2)
)

private val Dark = darkColorScheme(
    primary = Periwinkle, onPrimary = Color(0xFF0D1440),
    primaryContainer = Color(0xFF242E63), onPrimaryContainer = Color(0xFFDDE3FF),
    secondary = Color(0xFF6EF2C4), onSecondary = Color(0xFF00382F), secondaryContainer = Color(0xFF113C35),
    onSecondaryContainer = Color(0xFFC6FBEA), tertiary = Sky,
    error = Color(0xFFFF6B7D), background = Night, onBackground = Color(0xFFE9ECFF),
    surface = NightCard, onSurface = Color(0xFFE9ECFF),
    surfaceVariant = Color(0xFF1B2442), onSurfaceVariant = Color(0xFFA2AACB),
    outline = Color(0xFF2A3458), outlineVariant = Color(0xFF1F2847)
)

val LocalDark = compositionLocalOf { true }

private val Type = Typography(
    displaySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 42.sp, letterSpacing = (-0.8).sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.5).sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 12.5.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.5.sp)
)

/** mode: 0 = follow phone, 1 = dark, 2 = light */
@Composable
fun CloudTheme(mode: Int, content: @Composable () -> Unit) {
    val s = Skin.wear()
    if (s != null) {
        val c = (if (s.dark) Dark else Light).copy(primary = s.accent, onPrimary = s.onFill, primaryContainer = s.track, onPrimaryContainer = s.text, secondary = s.c3, onSecondary = s.onFill,
            secondaryContainer = s.track, onSecondaryContainer = s.text, tertiary = s.c2, error = s.bad, background = Color(s.bg1), onBackground = s.text, surface = s.card, onSurface = s.text,
            surfaceVariant = s.track, onSurfaceVariant = s.muted, outline = s.muted.copy(alpha = 0.5f), outlineVariant = s.line, surfaceTint = s.card,
            surfaceContainer = s.card, surfaceContainerLow = s.card, surfaceContainerLowest = s.card, surfaceContainerHigh = s.card, surfaceContainerHighest = s.track, inverseSurface = s.text, inverseOnSurface = s.card)
        fun TextStyle.own(strong: Boolean = false) = copy(fontFamily = if (strong) s.strong else s.font, fontWeight = if (strong) FontWeight.SemiBold else FontWeight.Normal)
        val t = Typography(displaySmall = Type.displaySmall.own(true), headlineMedium = Type.headlineMedium.own(true).copy(fontSize = 26.sp, letterSpacing = (-0.3).sp), titleLarge = Type.titleLarge.own(true), titleMedium = Type.titleMedium.own(true),
            bodyLarge = Type.bodyLarge.own().copy(fontSize = 15.sp), bodyMedium = Type.bodyMedium.own(), bodySmall = Type.bodySmall.own(), labelLarge = Type.labelLarge.own(true).copy(fontSize = 14.sp), labelMedium = Type.labelMedium.own().copy(letterSpacing = 0.sp))
        CompositionLocalProvider(LocalDark provides s.dark) { MaterialTheme(colorScheme = c, typography = t, content = content) }
        return
    }
    val dark = when (mode) { 1 -> true; 2 -> false; else -> isSystemInDarkTheme() }
    CompositionLocalProvider(LocalDark provides dark) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = Type, content = content)
    }
}
