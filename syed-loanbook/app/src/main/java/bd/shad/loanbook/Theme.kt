package bd.shad.loanbook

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

// SYED Loan Book has its own identity: a copper ledger. Polished copper and terracotta on graphite
// glass at night, on pale stone by day. Not used by any other SYED app: no green (Seba), violet or
// blue (App Lock, Sports), amber (Sleep), gold (Gold), rose/wine/coral (Health, Islam, Madrasa, PDF,
// Browser) or cyan/teal (Map, Live).
val CopperLight = Color(0xFFF6C9A8)
val Copper = Color(0xFFD9895E)
val CopperDeep = Color(0xFFB4592F)
val Terracotta = Color(0xFF8E4220)
val Graphite = Color(0xFF101215)
val Slate = Color(0xFF1A1D22)
val Stone = Color(0xFFF5F2EE)
val OnAccent = Color(0xFF2A1206)

/** Money coming back to you (they owe you). */
val InColor = Color(0xFF2F9E86)
/** Money you have to pay back (you owe). */
val OutColor = Color(0xFFD9534F)

val AccentBrush = Brush.linearGradient(listOf(CopperLight, Copper, CopperDeep))
val AccentBrushH = Brush.horizontalGradient(listOf(Color(0xFFF0B48C), Copper, Color(0xFFC0643A)))
val HeroBrush = Brush.linearGradient(listOf(Color(0xFF3A2A22), Color(0xFF1E1B1C), Color(0xFF0E0F12)))

private val Light = lightColorScheme(
    primary = Color(0xFFA9512A), onPrimary = Color.White,
    primaryContainer = Color(0xFFFBE2D2), onPrimaryContainer = Color(0xFF3A1505),
    secondary = Color(0xFF5B6270), onSecondary = Color.White, secondaryContainer = Color(0xFFE4E6EA),
    onSecondaryContainer = Color(0xFF1B1E24),
    tertiary = Terracotta, error = Color(0xFFBA1A1A),
    background = Stone, onBackground = Color(0xFF1E1A17),
    surface = Color(0xFFFFFCFA), onSurface = Color(0xFF1E1A17),
    surfaceVariant = Color(0xFFEDE7E1), onSurfaceVariant = Color(0xFF6A615A),
    outline = Color(0xFFDDD3CB), outlineVariant = Color(0xFFECE4DD)
)

private val Dark = darkColorScheme(
    primary = Color(0xFFF0A97E), onPrimary = Color(0xFF3A1505),
    primaryContainer = Color(0xFF4A2616), onPrimaryContainer = CopperLight,
    secondary = Color(0xFFB4BAC5), onSecondary = Color(0xFF16191E), secondaryContainer = Color(0xFF2A2E35),
    onSecondaryContainer = Color(0xFFE6E8EC),
    tertiary = Copper, error = Color(0xFFFFB4AB),
    background = Graphite, onBackground = Color(0xFFF1ECE7),
    surface = Slate, onSurface = Color(0xFFF1ECE7),
    surfaceVariant = Color(0xFF23262C), onSurfaceVariant = Color(0xFFB0A9A3),
    outline = Color(0xFF383C44), outlineVariant = Color(0xFF2A2D33)
)

val LocalDark = compositionLocalOf { false }

@Composable
fun isDark(): Boolean = LocalDark.current

private val Type = Typography(
    headlineLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.6).sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.4).sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 27.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 23.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 12.5.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.6.sp)
)

/** mode: 0 = follow phone, 1 = light, 2 = dark */
@Composable
fun LoanTheme(mode: Int, content: @Composable () -> Unit) {
    val dark = when (mode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    CompositionLocalProvider(LocalDark provides dark) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = Type, content = content)
    }
}
