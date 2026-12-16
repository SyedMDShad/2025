package bd.shad.map

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// SYED Map has its own identity: lagoon water. Cyan and deep teal glass over navy at night,
// pale sea-glass by day. Not green (Seba), violet (App Lock), amber (Sleep) or wine-rose (the others).
val Lagoon = Color(0xFF18C8DB)
val LagoonLight = Color(0xFF5BE6F2)
val DeepTeal = Color(0xFF0E8FB8)
val Abyss = Color(0xFF06232B)
val Ice = Color(0xFFCFF7FB)
val PinRed = Color(0xFFFF5A4E)
val Sun = Color(0xFFFFC94A)

val AccentBrush = Brush.linearGradient(listOf(LagoonLight, Lagoon, DeepTeal))
val AccentBrushH = Brush.horizontalGradient(listOf(LagoonLight, Lagoon, DeepTeal))

private val Light = lightColorScheme(
    primary = Color(0xFF0A8CA3), onPrimary = Color.White,
    primaryContainer = Color(0xFFCDF3F8), onPrimaryContainer = Color(0xFF04323C),
    secondary = Color(0xFF0E6F8F), secondaryContainer = Color(0xFFD5ECF5), onSecondaryContainer = Color(0xFF062B38),
    tertiary = Color(0xFFE0533F), tertiaryContainer = Color(0xFFFFDDD6), onTertiaryContainer = Color(0xFF3F0B04),
    error = Color(0xFFD03A2C),
    background = Color(0xFFF1F8F9), onBackground = Color(0xFF0C2329),
    surface = Color(0xFFFAFDFD), onSurface = Color(0xFF0C2329),
    surfaceVariant = Color(0xFFE1EFF1), onSurfaceVariant = Color(0xFF557078),
    outline = Color(0xFFCFE2E6), outlineVariant = Color(0xFFE0EDEF),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF6FBFC),
    surfaceContainer = Color(0xFFEFF7F8), surfaceContainerHigh = Color(0xFFE8F3F5),
    surfaceContainerHighest = Color(0xFFE0EEF0), surfaceTint = Color(0xFF0A8CA3)
)
private val Dark = darkColorScheme(
    primary = Color(0xFF3FD8EA), onPrimary = Color(0xFF032A32),
    primaryContainer = Color(0xFF0B3D48), onPrimaryContainer = Ice,
    secondary = Color(0xFF7FC9E3), secondaryContainer = Color(0xFF0F3343), onSecondaryContainer = Ice,
    tertiary = Color(0xFFFF8A7A), tertiaryContainer = Color(0xFF4A1610), onTertiaryContainer = Color(0xFFFFDDD6),
    error = Color(0xFFFF8A7A),
    background = Color(0xFF061316), onBackground = Color(0xFFE3F6F8),
    surface = Color(0xFF0C1C21), onSurface = Color(0xFFE3F6F8),
    surfaceVariant = Color(0xFF132A30), onSurfaceVariant = Color(0xFF8FB0B7),
    outline = Color(0xFF1E3940), outlineVariant = Color(0xFF173036),
    surfaceContainerLowest = Color(0xFF040D10), surfaceContainerLow = Color(0xFF0A181C),
    surfaceContainer = Color(0xFF0E1F24), surfaceContainerHigh = Color(0xFF13282E),
    surfaceContainerHighest = Color(0xFF193238), surfaceTint = Color(0xFF3FD8EA)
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

val LocalDark = staticCompositionLocalOf { false }

@Composable
fun isDark(): Boolean = LocalDark.current

/** Resolves the Appearance setting (0 system, 1 light, 2 dark). */
@Composable
fun resolveDark(mode: Int): Boolean = when (mode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }

@Composable
fun MapTheme(dark: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDark provides dark) {
        MaterialTheme(
            colorScheme = if (dark) Dark else Light,
            typography = Type,
            shapes = Shapes(
                small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(18.dp),
                large = RoundedCornerShape(26.dp), extraLarge = RoundedCornerShape(30.dp)
            ),
            content = content
        )
    }
}
