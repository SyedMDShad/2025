package bd.shad.launcher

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

// SYED Launcher has its own identity: titanium and holographic pearl. Brushed titanium and graphite glass,
// lit by a soft iridescent shimmer (peach, lilac and aqua, like the inside of a pearl).
// Not green (Seba), violet (App Lock), amber (Sleep), rose/wine/coral (Health, Islam, Madrasa, PDF, Browser),
// gold (Gold), copper (Loan Book), lime (Tax), cyan (Live, Map) or cobalt (Sports).
val Titanium = Color(0xFFE6E8EC)
val TitaniumMid = Color(0xFFA9B0B9)
val Steel = Color(0xFF5E6772)
val Graphite = Color(0xFF23272D)
val Carbon = Color(0xFF0E1013)
val Pearl = Color(0xFFF7F5FA)
val HoloPeach = Color(0xFFFFCDB6)
val HoloLilac = Color(0xFFD9CCFF)
val HoloAqua = Color(0xFFBDF2EA)
val HoloInk = Color(0xFF1B1E24)
val DangerRed = Color(0xFFFF453A)

val HoloBrush = Brush.linearGradient(listOf(HoloPeach, HoloLilac, HoloAqua))
val HoloBrushH = Brush.horizontalGradient(listOf(Color(0xFFFFD3C0), Color(0xFFDCD0FF), Color(0xFFC3F3EC)))
val TitaniumBrush = Brush.linearGradient(listOf(Color(0xFFF4F5F7), TitaniumMid, Steel))

private val Light = lightColorScheme(
    primary = Color(0xFF3D4651), onPrimary = Color.White,
    primaryContainer = Color(0xFFE4E1F0), onPrimaryContainer = Color(0xFF1C1F26),
    secondary = Steel, onSecondary = Color.White, secondaryContainer = Color(0xFFE3E6EA),
    onSecondaryContainer = Color(0xFF1B1E23),
    tertiary = Color(0xFF7E6FB0), error = Color(0xFFD70015),
    background = Pearl, onBackground = Color(0xFF15171B),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF15171B),
    surfaceVariant = Color(0xFFEDEDF2), onSurfaceVariant = Color(0xFF666C76),
    outline = Color(0xFFD8DAE0), outlineVariant = Color(0xFFE8E9EE)
)

private val Dark = darkColorScheme(
    primary = Color(0xFFE9E4F7), onPrimary = HoloInk,
    primaryContainer = Color(0xFF2E3038), onPrimaryContainer = Color(0xFFEDEAF6),
    secondary = TitaniumMid, onSecondary = Color(0xFF14161A), secondaryContainer = Color(0xFF2A2D33),
    onSecondaryContainer = Titanium,
    tertiary = Color(0xFFC9BCF2), error = Color(0xFFFF6961),
    background = Carbon, onBackground = Color(0xFFF1F2F5),
    surface = Color(0xFF16181C), onSurface = Color(0xFFF1F2F5),
    surfaceVariant = Color(0xFF22252B), onSurfaceVariant = Color(0xFFA4AAB4),
    outline = Color(0xFF353942), outlineVariant = Color(0xFF292C33)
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
fun LauncherTheme(themeMode: Int, content: @Composable () -> Unit) {
    val dark = when (themeMode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    CompositionLocalProvider(LocalDark provides dark) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = Type, content = content)
    }
}
