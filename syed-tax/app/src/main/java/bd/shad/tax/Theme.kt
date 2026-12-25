package bd.shad.tax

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

// Tax & Money has its own look: fresh lime on graphite (dark) or pale sage paper (light), with a cool slate as the second colour.
val Lime = Color(0xFFD7F56A)
val LimeMid = Color(0xFFB4E330)
val Olive = Color(0xFF7FA815)
val DeepOlive = Color(0xFF3C520A)
val Graphite = Color(0xFF0B0E0A)
val GraphiteCard = Color(0xFF151A12)
val Sage = Color(0xFFF4F7EC)
val Slate = Color(0xFF6C7B8E)
val SlateLight = Color(0xFFDDE4EC)
val OnAccent = Color(0xFF1A2400)
val PayColor = Color(0xFFE0603C)
val RefundColor = Color(0xFF1C9E77)

val AccentBrush = Brush.linearGradient(listOf(Lime, LimeMid, Olive))
val AccentBrushH = Brush.horizontalGradient(listOf(Color(0xFFDDF77D), LimeMid, Color(0xFF93C21E)))
val SlateBrush = Brush.linearGradient(listOf(SlateLight, Color(0xFFA9B6C6), Slate))
val HeroBrush = Brush.linearGradient(listOf(Color(0xFF2E3D10), Color(0xFF172009), Color(0xFF0A0D06)))

private val Light = lightColorScheme(
    primary = Color(0xFF4E6E00), onPrimary = Color.White,
    primaryContainer = Color(0xFFE3F5A8), onPrimaryContainer = Color(0xFF162100),
    secondary = Color(0xFF55657A), onSecondary = Color.White, secondaryContainer = Color(0xFFDDE4EC),
    onSecondaryContainer = Color(0xFF1A2230),
    tertiary = Olive, error = Color(0xFFBA1A1A),
    background = Sage, onBackground = Color(0xFF171C10),
    surface = Color(0xFFFCFDF8), onSurface = Color(0xFF171C10),
    surfaceVariant = Color(0xFFE8EEDB), onSurfaceVariant = Color(0xFF5F6A52),
    outline = Color(0xFFD3DDC0), outlineVariant = Color(0xFFE4EAD6)
)

private val Dark = darkColorScheme(
    primary = Color(0xFFC6EE4E), onPrimary = Color(0xFF1A2400),
    primaryContainer = Color(0xFF2C3B0B), onPrimaryContainer = Lime,
    secondary = Color(0xFFA9B6C6), onSecondary = Color(0xFF141A22), secondaryContainer = Color(0xFF26303C),
    onSecondaryContainer = SlateLight,
    tertiary = LimeMid, error = Color(0xFFFFB4AB),
    background = Graphite, onBackground = Color(0xFFEDF2E2),
    surface = GraphiteCard, onSurface = Color(0xFFEDF2E2),
    surfaceVariant = Color(0xFF1E2519), onSurfaceVariant = Color(0xFFA7B297),
    outline = Color(0xFF34402A), outlineVariant = Color(0xFF262E1F)
)

val LocalDark = compositionLocalOf { false }

@Composable
fun isDark(): Boolean = LocalDark.current

private val Type = Typography(
    displaySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 38.sp, lineHeight = 44.sp, letterSpacing = (-0.8).sp),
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
fun TaxTheme(themeMode: Int, content: @Composable () -> Unit) {
    val dark = when (themeMode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    CompositionLocalProvider(LocalDark provides dark) {
        val scheme = if (dark) Dark else Light
        MaterialTheme(colorScheme = scheme, typography = Type) {
            // Text with no colour of its own follows the theme (otherwise it stays black on the dark background).
            CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides scheme.onBackground, content = content)
        }
        // Status bar icons follow the app's theme, not only the phone's.
        val view = androidx.compose.ui.platform.LocalView.current
        if (!view.isInEditMode) androidx.compose.runtime.SideEffect {
            val w = (view.context as? android.app.Activity)?.window ?: return@SideEffect
            androidx.core.view.WindowCompat.getInsetsController(w, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
}
