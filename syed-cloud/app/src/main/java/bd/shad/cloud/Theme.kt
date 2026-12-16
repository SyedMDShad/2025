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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// SYED Cloud's own look, "Nebula": deep night navy with periwinkle and mint light; pale mist when light.
val Night = Color(0xFF0A0F1F)
val NightCard = Color(0xFF131B33)
val Mist = Color(0xFFF2F4FB)
val Periwinkle = Color(0xFF8EA2FF)
val Sky = Color(0xFF5EC8FF)
val Mint = Color(0xFF6EF2C4)
val Teal = Color(0xFF22B8A0)
val Violet = Color(0xFF6C5BFF)
val Danger = Color(0xFFFF6B7D)
val Amber = Color(0xFFFFC266)

val TgBrush = Brush.linearGradient(listOf(Periwinkle, Sky))
val GdBrush = Brush.linearGradient(listOf(Mint, Teal))
val MainBrush = Brush.linearGradient(listOf(Violet, Periwinkle, Mint))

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
    secondary = Mint, onSecondary = Color(0xFF00382F), secondaryContainer = Color(0xFF113C35),
    onSecondaryContainer = Color(0xFFC6FBEA), tertiary = Sky,
    error = Danger, background = Night, onBackground = Color(0xFFE9ECFF),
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
    val dark = when (mode) { 1 -> true; 2 -> false; else -> isSystemInDarkTheme() }
    CompositionLocalProvider(LocalDark provides dark) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = Type, content = content)
    }
}
