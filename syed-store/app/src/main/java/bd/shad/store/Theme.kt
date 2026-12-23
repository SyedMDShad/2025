package bd.shad.store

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

// SYED Store: orchid purple glass on deep aubergine (dark) or soft lilac mist (light), with mint for "ready" and updates.
val Orchid = Color(0xFFC084FC)
val OrchidMid = Color(0xFFA855F7)
val Grape = Color(0xFF7E22CE)
val Aubergine = Color(0xFF3B0764)
val Night = Color(0xFF0E0815)
val NightCard = Color(0xFF1A1124)
val Mist = Color(0xFFF7F3FC)
val Mint = Color(0xFF2DD4A3)
val MintDeep = Color(0xFF0E9F76)
val Coral = Color(0xFFFF6B6B)
val Amber = Color(0xFFF5A524)
val OnAccent = Color.White

val AccentBrush = Brush.linearGradient(listOf(Color(0xFFD8B4FE), OrchidMid, Grape))
val AccentBrushH = Brush.horizontalGradient(listOf(Color(0xFFB66BFA), OrchidMid, Color(0xFF8B3BE8)))
val MintBrush = Brush.horizontalGradient(listOf(Color(0xFF4BE3B6), Mint, MintDeep))
val HeroBrush = Brush.linearGradient(listOf(Color(0xFF6D28D9), Color(0xFF4C1D95), Color(0xFF2A0E4A)))

private val Light = lightColorScheme(
    primary = Color(0xFF8B2FE0), onPrimary = Color.White,
    primaryContainer = Color(0xFFF1E4FF), onPrimaryContainer = Color(0xFF2E0B52),
    secondary = MintDeep, onSecondary = Color.White, secondaryContainer = Color(0xFFD5F7EC),
    onSecondaryContainer = Color(0xFF06392A),
    tertiary = Grape, error = Color(0xFFC62828),
    background = Mist, onBackground = Color(0xFF1C1424),
    surface = Color(0xFFFFFCFF), onSurface = Color(0xFF1C1424),
    surfaceVariant = Color(0xFFEFE7F7), onSurfaceVariant = Color(0xFF675A75),
    outline = Color(0xFFDCCFEA), outlineVariant = Color(0xFFEAE0F4)
)

private val Dark = darkColorScheme(
    primary = Color(0xFFD3A6FF), onPrimary = Color(0xFF2E0B52),
    primaryContainer = Color(0xFF3E1A66), onPrimaryContainer = Color(0xFFF1E4FF),
    secondary = Mint, onSecondary = Color(0xFF00281C), secondaryContainer = Color(0xFF0D3B2E),
    onSecondaryContainer = Color(0xFFBDF5E3),
    tertiary = Orchid, error = Color(0xFFFFB4AB),
    background = Night, onBackground = Color(0xFFF2EAFA),
    surface = NightCard, onSurface = Color(0xFFF2EAFA),
    surfaceVariant = Color(0xFF241832), onSurfaceVariant = Color(0xFFB7A8C8),
    outline = Color(0xFF3A2B4B), outlineVariant = Color(0xFF2C2039)
)

val LocalDark = compositionLocalOf { false }

@Composable
fun isDark(): Boolean = LocalDark.current

private val Type = Typography(
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 31.sp, lineHeight = 37.sp, letterSpacing = (-0.5).sp),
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
fun StoreTheme(themeMode: Int, content: @Composable () -> Unit) {
    val dark = when (themeMode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    CompositionLocalProvider(LocalDark provides dark) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = Type, content = content)
    }
}
