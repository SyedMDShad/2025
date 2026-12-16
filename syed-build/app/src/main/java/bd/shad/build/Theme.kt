package bd.shad.build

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

// SYED Build: hi-vis safety orange on blueprint slate (dark) or concrete grey-white (light), steel blue as the second colour.
val Cone = Color(0xFFFFB27A)
val Safety = Color(0xFFFF6B1A)
val Burnt = Color(0xFFD9480F)
val Steel = Color(0xFF5B7A99)
val SteelLight = Color(0xFFB9CBDD)
val Slate = Color(0xFF0D131A)
val SlateCard = Color(0xFF16202A)
val Concrete = Color(0xFFEEF2F5)
val OnAccent = Color.White
val Good = Color(0xFF1E9E6A)
val Bad = Color(0xFFE5484D)

val AccentBrush = Brush.linearGradient(listOf(Cone, Safety, Burnt))
val AccentBrushH = Brush.horizontalGradient(listOf(Color(0xFFFF8A3D), Safety, Color(0xFFE5560F)))
val SteelBrush = Brush.linearGradient(listOf(SteelLight, Steel, Color(0xFF34495E)))
val HeroBrush = Brush.linearGradient(listOf(Color(0xFF2C3A49), Color(0xFF18212B), Color(0xFF0D131A)))

private val Light = lightColorScheme(
    primary = Color(0xFFD9530F), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE1CC), onPrimaryContainer = Color(0xFF3A1600),
    secondary = Color(0xFF3F5A75), onSecondary = Color.White, secondaryContainer = Color(0xFFDCE6F0),
    onSecondaryContainer = Color(0xFF14212E),
    tertiary = Steel, error = Color(0xFFBA1A1A),
    background = Concrete, onBackground = Color(0xFF131A21),
    surface = Color(0xFFFAFBFC), onSurface = Color(0xFF131A21),
    surfaceVariant = Color(0xFFE2E8EE), onSurfaceVariant = Color(0xFF5A6673),
    outline = Color(0xFFCBD4DD), outlineVariant = Color(0xFFDDE3E9)
)

private val Dark = darkColorScheme(
    primary = Color(0xFFFF8A3D), onPrimary = Color(0xFF2A0F00),
    primaryContainer = Color(0xFF4A2410), onPrimaryContainer = Cone,
    secondary = SteelLight, onSecondary = Color(0xFF12202C), secondaryContainer = Color(0xFF263646),
    onSecondaryContainer = Color(0xFFDCE6F0),
    tertiary = Steel, error = Color(0xFFFFB4AB),
    background = Slate, onBackground = Color(0xFFE9EEF3),
    surface = SlateCard, onSurface = Color(0xFFE9EEF3),
    surfaceVariant = Color(0xFF1E2A36), onSurfaceVariant = Color(0xFF9EADBB),
    outline = Color(0xFF2E3D4C), outlineVariant = Color(0xFF243140)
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
fun BuildTheme(themeMode: Int, content: @Composable () -> Unit) {
    val dark = when (themeMode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    CompositionLocalProvider(LocalDark provides dark) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = Type, content = content)
    }
}
