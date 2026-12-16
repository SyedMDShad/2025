package bd.shad.floorplan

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

// SYED Floor Plan: blueprint blue. Deep ink navy (dark) or drafting paper (light), azure and sky cyan as the accent,
// warm amber only for the electrical layer.
val Sky = Color(0xFF8FDBFF)
val Azure = Color(0xFF2F7BFF)
val Indigo = Color(0xFF2338C9)
val Ink = Color(0xFF061230)
val InkCard = Color(0xFF0C1D3F)
val Paper = Color(0xFFEEF4FC)
val Amber = Color(0xFFFFB020)
val AmberDeep = Color(0xFFE08A00)
val OnAccent = Color.White
val Good = Color(0xFF1FA67A)
val Bad = Color(0xFFE5484D)

val AccentBrush = Brush.linearGradient(listOf(Sky, Azure, Indigo))
val AccentBrushH = Brush.horizontalGradient(listOf(Color(0xFF4AA3FF), Azure, Color(0xFF2A4FE0)))
val SteelBrush = Brush.linearGradient(listOf(Color(0xFFB8D4F2), Color(0xFF5C84B8), Color(0xFF2C4B7A)))
val AmberBrush = Brush.linearGradient(listOf(Color(0xFFFFD27A), Amber, AmberDeep))

private val Light = lightColorScheme(
    primary = Color(0xFF1F63E6), onPrimary = Color.White,
    primaryContainer = Color(0xFFD7E5FF), onPrimaryContainer = Color(0xFF001A4A),
    secondary = Color(0xFF3B5B8C), onSecondary = Color.White, secondaryContainer = Color(0xFFDCE7F6),
    onSecondaryContainer = Color(0xFF0E1F3A),
    tertiary = AmberDeep, error = Color(0xFFBA1A1A),
    background = Paper, onBackground = Color(0xFF0D1A33),
    surface = Color(0xFFF8FBFF), onSurface = Color(0xFF0D1A33),
    surfaceVariant = Color(0xFFE0E9F5), onSurfaceVariant = Color(0xFF55657E),
    outline = Color(0xFFC6D3E5), outlineVariant = Color(0xFFDAE3EF)
)

private val Dark = darkColorScheme(
    primary = Color(0xFF6FB0FF), onPrimary = Color(0xFF001A4A),
    primaryContainer = Color(0xFF13306A), onPrimaryContainer = Sky,
    secondary = Color(0xFFB8D4F2), onSecondary = Color(0xFF0E1F3A), secondaryContainer = Color(0xFF1A2E55),
    onSecondaryContainer = Color(0xFFDCE7F6),
    tertiary = Amber, error = Color(0xFFFFB4AB),
    background = Ink, onBackground = Color(0xFFE6EEFB),
    surface = InkCard, onSurface = Color(0xFFE6EEFB),
    surfaceVariant = Color(0xFF15284D), onSurfaceVariant = Color(0xFF98AACA),
    outline = Color(0xFF243A66), outlineVariant = Color(0xFF1B2F57)
)

val LocalDark = compositionLocalOf { false }

@Composable
fun isDark(): Boolean = LocalDark.current

private val Type = Typography(
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.4).sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 27.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 23.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 12.5.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.6.sp)
)

/** themeMode: 0 = follow phone, 1 = light, 2 = dark */
@Composable
fun PlanTheme(themeMode: Int, content: @Composable () -> Unit) {
    val dark = when (themeMode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    CompositionLocalProvider(LocalDark provides dark) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = Type, content = content)
    }
}
