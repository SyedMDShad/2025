package bd.shad.madrasa

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// SYED Madrasa has its own identity: ruby and deep wine glass on a soft pearl-pink day look,
// dark mulberry at night. No green (SYED Seba), no violet or blue (SYED App Lock), no amber (SYED Sleep).
val Ruby = Color(0xFFE8456F)
val Crimson = Color(0xFFC81E52)
val Wine = Color(0xFF8E1238)
val Blush = Color(0xFFFFB3C6)
val Pearl = Color(0xFFFFF5F7)
val Rosewood = Color(0xFF5A1026)
val OnAccent = Color.White

val Good = Color(0xFF1E9E6A)
val Warn = Color(0xFFD9822B)
val Bad = Color(0xFFD7263D)

val AccentBrush = Brush.linearGradient(listOf(Color(0xFFFF6A8E), Ruby, Crimson))
val AccentBrushH = Brush.horizontalGradient(listOf(Color(0xFFFF6A8E), Ruby, Crimson))

/** Tile colours for the tools, all from the ruby family so the app reads as one. */
val ToolTints = listOf(
    Color(0xFFE8456F), Color(0xFFC81E52), Color(0xFFFF7A9A), Color(0xFFB0285C),
    Color(0xFFD94A7A), Color(0xFF9E1F45), Color(0xFFF0607F), Color(0xFFBF3A62)
)

private val Light = lightColorScheme(
    primary = Crimson, onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD9E2), onPrimaryContainer = Color(0xFF3F0019),
    secondary = Wine, secondaryContainer = Color(0xFFFFE3EA), onSecondaryContainer = Color(0xFF3F0019),
    tertiary = Color(0xFF7D4A57), tertiaryContainer = Color(0xFFFFD9E0), onTertiaryContainer = Color(0xFF3F0019),
    error = Bad,
    background = Pearl, onBackground = Color(0xFF2A1218),
    surface = Color(0xFFFFFBFC), onSurface = Color(0xFF2A1218),
    surfaceVariant = Color(0xFFF6E6EA), onSurfaceVariant = Color(0xFF7A5A63),
    outline = Color(0xFFE8CFD6), outlineVariant = Color(0xFFF2E0E5),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFFF7F9),
    surfaceContainer = Color(0xFFFFF0F3), surfaceContainerHigh = Color(0xFFFCE9EE),
    surfaceContainerHighest = Color(0xFFF6E1E7), surfaceTint = Crimson
)
private val Dark = darkColorScheme(
    primary = Color(0xFFFF8BA7), onPrimary = Color(0xFF4A0420),
    primaryContainer = Color(0xFF5C1029), onPrimaryContainer = Color(0xFFFFD9E2),
    secondary = Blush, secondaryContainer = Color(0xFF4D1426), onSecondaryContainer = Color(0xFFFFD9E2),
    tertiary = Color(0xFFE7BAC6), tertiaryContainer = Color(0xFF5A2A38), onTertiaryContainer = Color(0xFFFFD9E2),
    error = Color(0xFFFF8A8A),
    background = Color(0xFF120A0D), onBackground = Color(0xFFF9E6EB),
    surface = Color(0xFF1B1014), onSurface = Color(0xFFF9E6EB),
    surfaceVariant = Color(0xFF2A1A20), onSurfaceVariant = Color(0xFFC9A9B3),
    outline = Color(0xFF45303A), outlineVariant = Color(0xFF35242B),
    surfaceContainerLowest = Color(0xFF0D0709), surfaceContainerLow = Color(0xFF180E12),
    surfaceContainer = Color(0xFF201419), surfaceContainerHigh = Color(0xFF2A1A20),
    surfaceContainerHighest = Color(0xFF35242B), surfaceTint = Color(0xFFFF8BA7)
)

private val Type = Typography().let { t ->
    t.copy(
        displaySmall = t.displaySmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-1).sp),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp),
        headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    )
}

@Composable
fun isDark(): Boolean = isSystemInDarkTheme()

@Composable
fun MadrasaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isDark()) Dark else Light,
        typography = Type,
        shapes = Shapes(
            small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(18.dp),
            large = RoundedCornerShape(26.dp), extraLarge = RoundedCornerShape(30.dp)
        ),
        content = content
    )
}
