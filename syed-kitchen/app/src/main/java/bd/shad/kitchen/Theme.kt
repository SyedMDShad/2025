package bd.shad.kitchen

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

// SYED Kitchen: warm terracotta and saffron on cream (light) or espresso brown (dark). Basil green for halal.
val Saffron = Color(0xFFF2A93B)
val Terracotta = Color(0xFFC65D3B)
val Paprika = Color(0xFF8F2F1E)
val Cream = Color(0xFFFFF6EC)
val Espresso = Color(0xFF140D0A)
val Clay = Color(0xFF21160F)
val Basil = Color(0xFF3E8E5E)
val OnAccent = Color.White

val HalalColor = Color(0xFF2E9E62)
val DoubtColor = Color(0xFFE08A12)
val HaramColor = Color(0xFFD93A33)
val UnknownColor = Color(0xFF8A8F98)

val AccentBrush = Brush.linearGradient(listOf(Saffron, Terracotta, Paprika))
val AccentBrushH = Brush.horizontalGradient(listOf(Color(0xFFEE9F3A), Terracotta, Color(0xFFAF4429)))
val HerbBrush = Brush.linearGradient(listOf(Color(0xFF8CC48A), Basil, Color(0xFF24603E)))
val HeroBrush = Brush.linearGradient(listOf(Color(0xFFF4B04C), Color(0xFFD0643C), Color(0xFF7E2A1B)))

private val Light = lightColorScheme(
    primary = Color(0xFFB24A2B), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDCCB), onPrimaryContainer = Color(0xFF3A0E02),
    secondary = Color(0xFF8A5A00), onSecondary = Color.White, secondaryContainer = Color(0xFFFFE2B2),
    onSecondaryContainer = Color(0xFF2B1A00),
    tertiary = Basil, error = Color(0xFFBA1A1A),
    background = Cream, onBackground = Color(0xFF2A1A12),
    surface = Color(0xFFFFFBF6), onSurface = Color(0xFF2A1A12),
    surfaceVariant = Color(0xFFF6E6D8), onSurfaceVariant = Color(0xFF75594A),
    outline = Color(0xFFE8D2C0), outlineVariant = Color(0xFFF1E1D3)
)

private val Dark = darkColorScheme(
    primary = Color(0xFFFF9F74), onPrimary = Color(0xFF4A1503),
    primaryContainer = Color(0xFF5A2616), onPrimaryContainer = Color(0xFFFFDCCB),
    secondary = Color(0xFFF6C064), onSecondary = Color(0xFF3A2600), secondaryContainer = Color(0xFF4A3410),
    onSecondaryContainer = Color(0xFFFFE2B2),
    tertiary = Color(0xFF7CC795), error = Color(0xFFFFB4AB),
    background = Espresso, onBackground = Color(0xFFF7E9DF),
    surface = Clay, onSurface = Color(0xFFF7E9DF),
    surfaceVariant = Color(0xFF2E2018), onSurfaceVariant = Color(0xFFC9AE9E),
    outline = Color(0xFF4A3529), outlineVariant = Color(0xFF34251C)
)

val LocalDark = compositionLocalOf { false }

@Composable
fun isDark(): Boolean = LocalDark.current

private val Type = Typography(
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 31.sp, lineHeight = 37.sp, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 25.sp, lineHeight = 31.sp, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 27.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 23.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 12.5.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.6.sp)
)

/** themeMode: 0 = follow phone, 1 = light, 2 = dark */
@Composable
fun KitchenTheme(themeMode: Int, content: @Composable () -> Unit) {
    val dark = when (themeMode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    CompositionLocalProvider(LocalDark provides dark) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = Type, content = content)
    }
}
