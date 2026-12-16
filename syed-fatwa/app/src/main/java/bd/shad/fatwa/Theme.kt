package bd.shad.fatwa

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

// SYED Fatwa has its own identity: an olive grove and an old kitab. Olive leaf and khaki parchment by day,
// deep olive-black glass at night, with a warm sand second colour. Not used by any other SYED app:
// no green (Seba), violet/blue (App Lock, Sports), amber (Sleep), gold (Gold), rose/wine/ruby/coral
// (Health, Islam, Madrasa, PDF, Browser), terracotta (Kitchen), copper (Loan Book), cyan (Live, Map), lime (Tax).
val OliveLight = Color(0xFFE3E2A6)
val Olive = Color(0xFF8E9238)
val OliveDeep = Color(0xFF5B5E1F)
val OliveInk = Color(0xFF2E3010)
val Sand = Color(0xFFD8C28E)
val SandDeep = Color(0xFF9C8550)
val Parchment = Color(0xFFF6F4E8)
val NightOlive = Color(0xFF101209)
val NightCard = Color(0xFF1A1C10)
val OnAccent = Color(0xFFFDFCF2)

val AccentBrush = Brush.linearGradient(listOf(Color(0xFFA9AD4A), Olive, OliveDeep))
val AccentBrushH = Brush.horizontalGradient(listOf(Color(0xFF9EA243), Olive, Color(0xFF6A6D25)))
val SandBrush = Brush.linearGradient(listOf(Color(0xFFEFE2BD), Sand, SandDeep))
val HeroBrush = Brush.linearGradient(listOf(Color(0xFF4C5019), Color(0xFF2C2E0F), Color(0xFF151608)))

private val Light = lightColorScheme(
    primary = Color(0xFF5F6322), onPrimary = Color.White,
    primaryContainer = Color(0xFFE8E8B4), onPrimaryContainer = Color(0xFF1E2000),
    secondary = Color(0xFF7D6A3A), onSecondary = Color.White, secondaryContainer = Color(0xFFF1E5C4),
    onSecondaryContainer = Color(0xFF2A2005),
    tertiary = SandDeep, error = Color(0xFFB3261E),
    background = Parchment, onBackground = Color(0xFF1D1E12),
    surface = Color(0xFFFCFBF3), onSurface = Color(0xFF1D1E12),
    surfaceVariant = Color(0xFFEBE9D6), onSurfaceVariant = Color(0xFF5F604B),
    outline = Color(0xFFD9D7BE), outlineVariant = Color(0xFFE7E5D0)
)

private val Dark = darkColorScheme(
    primary = Color(0xFFC9CD72), onPrimary = Color(0xFF2B2D00),
    primaryContainer = Color(0xFF3B3E12), onPrimaryContainer = OliveLight,
    secondary = Sand, onSecondary = Color(0xFF2B2108), secondaryContainer = Color(0xFF3A3220),
    onSecondaryContainer = Color(0xFFF2E6C6),
    tertiary = Color(0xFFE0CB92), error = Color(0xFFFFB4AB),
    background = NightOlive, onBackground = Color(0xFFEEEEDD),
    surface = NightCard, onSurface = Color(0xFFEEEEDD),
    surfaceVariant = Color(0xFF26281A), onSurfaceVariant = Color(0xFFB8B99D),
    outline = Color(0xFF3B3D2A), outlineVariant = Color(0xFF2C2E1E)
)

val LocalDark = compositionLocalOf { false }

@Composable
fun isDark(): Boolean = LocalDark.current

private val Type = Typography(
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.4).sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 24.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 12.5.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.6.sp)
)

/** themeMode: 0 = follow phone, 1 = light, 2 = dark */
@Composable
fun FatwaTheme(themeMode: Int, content: @Composable () -> Unit) {
    val dark = when (themeMode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    CompositionLocalProvider(LocalDark provides dark) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = Type, content = content)
    }
}
