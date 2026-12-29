package bd.shad.cam

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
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

// CCTV has its own identity: titanium. Brushed platinum and steel glass on carbon black at night,
// cool platinum by day, like a pro camera body. The only strong colour is the red record light.
// Not green (Seba), violet/blue (App Lock), amber (Sleep), rose/wine (Health, Islam, Madrasa, Browser),
// terracotta (Kitchen), copper (Loan Book), gold (Gold), cyan/teal (Live, Map), cobalt (Sports),
// coral (PDF) or lime (Tax).
val Platinum = Color(0xFFF4F6F9)

val Steel = Color(0xFFC3CAD4)

val SteelDeep = Color(0xFF7D8794)

val Graphite = Color(0xFF3A424D)

val Carbon = Color(0xFF0A0C0F)

val CarbonSoft = Color(0xFF14171C)

val Mist = Color(0xFFEDEFF3)

val OnAccent = Color(0xFF101318)

val RecRed = Color(0xFFFF3B30)

val RecRedDeep = Color(0xFFD70015)

val SignalAmber = Color(0xFFFF9F0A)

val LiveMint = Color(0xFF30D7A0)

val AccentBrush = Brush.linearGradient(listOf(Platinum, Steel, SteelDeep))

val AccentBrushH = Brush.horizontalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFD5DBE3), Color(0xFFA9B2BE)))

val DarkAccentBrushH = Brush.horizontalGradient(listOf(Color(0xFF4A5461), Color(0xFF2E353F), Color(0xFF1E232A)))

val RecBrush = Brush.linearGradient(listOf(Color(0xFFFF6B5E), RecRed, RecRedDeep))

val HeroBrush = Brush.linearGradient(listOf(Color(0xFF2A3038), Color(0xFF15181D), Color(0xFF07080A)))

private val Light = lightColorScheme(
    primary = Color(0xFF2E3640), onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE2E9), onPrimaryContainer = Color(0xFF12161B),
    secondary = Color(0xFF5E6874), onSecondary = Color.White, secondaryContainer = Color(0xFFE3E7ED),
    onSecondaryContainer = Color(0xFF1C2027),
    tertiary = RecRedDeep, error = Color(0xFFBA1A1A),
    background = Mist, onBackground = Color(0xFF12151A),
    surface = Color(0xFFFAFBFC), onSurface = Color(0xFF12151A),
    surfaceVariant = Color(0xFFE4E8EE), onSurfaceVariant = Color(0xFF5B6470),
    outline = Color(0xFFD2D8E0), outlineVariant = Color(0xFFE3E7EC)
)

private val Dark = darkColorScheme(
    primary = Color(0xFFE6EAF0), onPrimary = Color(0xFF12151A),
    primaryContainer = Color(0xFF2A3038), onPrimaryContainer = Platinum,
    secondary = Steel, onSecondary = Color(0xFF15181C), secondaryContainer = Color(0xFF262B33),
    onSecondaryContainer = Platinum,
    tertiary = RecRed, error = Color(0xFFFFB4AB),
    background = Carbon, onBackground = Color(0xFFEEF1F5),
    surface = CarbonSoft, onSurface = Color(0xFFEEF1F5),
    surfaceVariant = Color(0xFF1E232A), onSurfaceVariant = Color(0xFF9AA3AF),
    outline = Color(0xFF323A44), outlineVariant = Color(0xFF262C34)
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
fun CamTheme(themeMode: Int, content: @Composable () -> Unit) {
    val dark = when (themeMode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    CompositionLocalProvider(LocalDark provides dark) {
        val scheme = if (dark) Dark else Light
        MaterialTheme(colorScheme = scheme, typography = Type) {
            // Text with no colour of its own follows the theme (light on dark, dark on light).
            CompositionLocalProvider(LocalContentColor provides scheme.onBackground, content = content)
        }
    }
}
