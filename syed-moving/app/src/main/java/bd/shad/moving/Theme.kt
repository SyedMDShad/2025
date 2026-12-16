package bd.shad.moving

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

// SYED Moving has its own identity: sunshine lemon and ink indigo, like a bright moving van at dusk.
// Lemon-yellow glow on deep indigo-ink glass at night, on soft butter paper by day.
// Not used by any other SYED app: no green (Seba), violet (App Lock), cobalt (Sports), honey/amber
// (Sleep), metallic gold on black (Gold), rose/wine/ruby/coral (Health, Islam, Madrasa, PDF, Browser),
// cyan/teal (Map, Live), copper/terracotta (Loan Book, Kitchen), safety orange (Build), olive (Fatwa),
// lime (Tax) or titanium (Launcher).
val LemonLight = Color(0xFFFFF4A8)
val Lemon = Color(0xFFFFD93D)
val LemonDeep = Color(0xFFE0B400)
val Indigo = Color(0xFF3A3F8C)
val IndigoDeep = Color(0xFF1E2257)
val Ink = Color(0xFF0E1024)
val NightSurface = Color(0xFF171A36)
val Butter = Color(0xFFFBF8EC)
val OnAccent = Color(0xFF2A2200)

/** A finished task or an unpacked box. */
val DoneColor = Color(0xFF2FA37A)
/** Late tasks, delete buttons. */
val DangerColor = Color(0xFFE5484D)
/** Fragile boxes. */
val FragileColor = Color(0xFFFF7A3D)

val AccentBrush = Brush.linearGradient(listOf(LemonLight, Lemon, LemonDeep))
val AccentBrushH = Brush.horizontalGradient(listOf(Color(0xFFFFEC7A), Lemon, Color(0xFFF2C500)))
val HeroBrush = Brush.linearGradient(listOf(Color(0xFF3A3F8C), Color(0xFF23275F), Color(0xFF12142E)))

private val Light = lightColorScheme(
    primary = Indigo, onPrimary = Color.White,
    primaryContainer = Color(0xFFE3E4F7), onPrimaryContainer = IndigoDeep,
    secondary = Color(0xFF8A6D00), onSecondary = Color.White, secondaryContainer = Color(0xFFFFF1B8),
    onSecondaryContainer = Color(0xFF2A2200),
    tertiary = LemonDeep, error = Color(0xFFBA1A1A),
    background = Butter, onBackground = Color(0xFF1A1B2C),
    surface = Color(0xFFFFFEF8), onSurface = Color(0xFF1A1B2C),
    surfaceVariant = Color(0xFFF1EDDC), onSurfaceVariant = Color(0xFF5E5F70),
    outline = Color(0xFFDCD6BF), outlineVariant = Color(0xFFEDE8D4)
)

private val Dark = darkColorScheme(
    primary = Lemon, onPrimary = OnAccent,
    primaryContainer = Color(0xFF3A3410), onPrimaryContainer = LemonLight,
    secondary = Color(0xFFB9BCF0), onSecondary = Color(0xFF15183A), secondaryContainer = Color(0xFF2A2E5E),
    onSecondaryContainer = Color(0xFFE4E5FF),
    tertiary = Lemon, error = Color(0xFFFFB4AB),
    background = Ink, onBackground = Color(0xFFF0F0FA),
    surface = NightSurface, onSurface = Color(0xFFF0F0FA),
    surfaceVariant = Color(0xFF222650), onSurfaceVariant = Color(0xFFADAFCB),
    outline = Color(0xFF363A6A), outlineVariant = Color(0xFF282C55)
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
fun MovingTheme(mode: Int, content: @Composable () -> Unit) {
    val dark = when (mode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    CompositionLocalProvider(LocalDark provides dark) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = Type, content = content)
    }
}
