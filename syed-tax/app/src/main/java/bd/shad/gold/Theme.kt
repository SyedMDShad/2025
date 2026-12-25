package bd.shad.gold

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Gold Update: metallic gold on obsidian black (dark) or warm ivory (light). Silver as the second metal.
val Gilt = Color(0xFFF7E7A1)
val GoldMid = Color(0xFFD4AF37)
val Bronze = Color(0xFFA67C1F)
val DeepGold = Color(0xFF7A5A0C)
val Obsidian = Color(0xFF0B0A08)
val Onyx = Color(0xFF17140F)
val Ivory = Color(0xFFFBF8F1)
val SilverLight = Color(0xFFEDEFF3)
val SilverMid = Color(0xFFB9C0CA)
val SilverDeep = Color(0xFF6E7784)
val OnAccent = Color(0xFF1E1606)
val UpColor = Color(0xFF22A06B)
val DownColor = Color(0xFFE0533D)

val AccentBrush = Brush.linearGradient(listOf(Gilt, GoldMid, Bronze))
val AccentBrushH = Brush.horizontalGradient(listOf(Color(0xFFF3DC86), GoldMid, Color(0xFFB8892A)))
val SilverBrush = Brush.linearGradient(listOf(SilverLight, SilverMid, SilverDeep))
val HeroBrush = Brush.linearGradient(listOf(Color(0xFF2B2416), Color(0xFF15120C), Color(0xFF070605)))

private val Light = lightColorScheme(
    primary = Color(0xFF8C6A0F), onPrimary = Color.White,
    primaryContainer = Color(0xFFF7E9B8), onPrimaryContainer = Color(0xFF2A1E00),
    secondary = Color(0xFF5F6671), onSecondary = Color.White, secondaryContainer = Color(0xFFE3E7ED),
    onSecondaryContainer = Color(0xFF1C2027),
    tertiary = Bronze, error = Color(0xFFBA1A1A),
    background = Ivory, onBackground = Color(0xFF1F1A10),
    surface = Color(0xFFFFFDF8), onSurface = Color(0xFF1F1A10),
    surfaceVariant = Color(0xFFF2ECDD), onSurfaceVariant = Color(0xFF6E6553),
    outline = Color(0xFFE2D8BF), outlineVariant = Color(0xFFEEE6D2)
)

private val Dark = darkColorScheme(
    primary = Color(0xFFE8C463), onPrimary = Color(0xFF241A00),
    primaryContainer = Color(0xFF3A2E10), onPrimaryContainer = Color(0xFFF7E7A1),
    secondary = SilverMid, onSecondary = Color(0xFF15181C), secondaryContainer = Color(0xFF2A2E34),
    onSecondaryContainer = SilverLight,
    tertiary = Color(0xFFD9A84A), error = Color(0xFFFFB4AB),
    background = Obsidian, onBackground = Color(0xFFF3EDE0),
    surface = Onyx, onSurface = Color(0xFFF3EDE0),
    surfaceVariant = Color(0xFF221E16), onSurfaceVariant = Color(0xFFB5AC98),
    outline = Color(0xFF3B3427), outlineVariant = Color(0xFF2B261C)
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
fun GoldTheme(themeMode: Int, content: @Composable () -> Unit) {
    val dark = when (themeMode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    androidx.compose.runtime.CompositionLocalProvider(LocalDark provides dark) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = Type, content = content)
    }
}
