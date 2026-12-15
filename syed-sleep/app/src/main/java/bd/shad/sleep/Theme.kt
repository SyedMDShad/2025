package bd.shad.sleep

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

// SYED Sleep has its own identity: warm moonlight. Honey and apricot glow on dark espresso glass,
// soft sand by day. No green (SYED Seba) and no violet or blue (SYED App Lock).
val Honey = Color(0xFFFFC15E)
val Apricot = Color(0xFFFF9547)
val Ember = Color(0xFFF2694B)
val Cream = Color(0xFFFFF1D6)
val Sand = Color(0xFFE9C9A0)
val Cocoa = Color(0xFF8A5A2B)

val AccentBrush = Brush.linearGradient(listOf(Honey, Apricot, Ember))
val AccentBrushH = Brush.horizontalGradient(listOf(Honey, Apricot, Ember))
val SnoreBrush = Brush.verticalGradient(listOf(Color(0xFFFF8B6B), Ember))

private val Light = lightColorScheme(
    primary = Color(0xFFC9621A), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE3C2), onPrimaryContainer = Color(0xFF4A2206),
    secondary = Color(0xFFD4492D), secondaryContainer = Color(0xFFFFDCD2),
    tertiary = Cocoa, error = Color(0xFFC8372A),
    background = Color(0xFFFFF8EE), onBackground = Color(0xFF2B1A0E),
    surface = Color(0xFFFFFCF7), onSurface = Color(0xFF2B1A0E),
    surfaceVariant = Color(0xFFF6EADB), onSurfaceVariant = Color(0xFF7D6450),
    outline = Color(0xFFE6D3BE), outlineVariant = Color(0xFFF0E2D2),
    tertiaryContainer = Color(0xFFFFD9B8), onTertiaryContainer = Color(0xFF4A2206),
    onSecondaryContainer = Color(0xFF4A1A0C),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFFF8F0),
    surfaceContainer = Color(0xFFFFF3E6), surfaceContainerHigh = Color(0xFFFFF0E0),
    surfaceContainerHighest = Color(0xFFF8E6D2), surfaceTint = Color(0xFFC9621A)
)
private val Dark = darkColorScheme(
    primary = Honey, onPrimary = Color(0xFF3A1F02),
    primaryContainer = Color(0xFF4A2B0C), onPrimaryContainer = Cream,
    secondary = Color(0xFFFF9A7E), secondaryContainer = Color(0xFF4D2016),
    tertiary = Sand, error = Color(0xFFFF8A75),
    background = Color(0xFF0F0B08), onBackground = Color(0xFFFBEBD5),
    surface = Color(0xFF1A140F), onSurface = Color(0xFFFBEBD5),
    surfaceVariant = Color(0xFF261D15), onSurfaceVariant = Color(0xFFBBA58C),
    outline = Color(0xFF3D2F22), outlineVariant = Color(0xFF30251B),
    tertiaryContainer = Color(0xFF5A3410), onTertiaryContainer = Cream,
    onSecondaryContainer = Cream,
    surfaceContainerLowest = Color(0xFF0C0906), surfaceContainerLow = Color(0xFF17110C),
    surfaceContainer = Color(0xFF1E1711), surfaceContainerHigh = Color(0xFF261D15),
    surfaceContainerHighest = Color(0xFF30251B), surfaceTint = Honey
)

private val Type = Typography().let { t ->
    t.copy(
        displayLarge = t.displayLarge.copy(fontWeight = FontWeight.Light, letterSpacing = (-2).sp),
        displayMedium = t.displayMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-1.4).sp),
        displaySmall = t.displaySmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-1).sp),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp),
        headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    )
}

/** True while drawing a screen that is always dark (the sleeping screen). */
val LocalForceDark = staticCompositionLocalOf { false }

@Composable
fun isDark(): Boolean = LocalForceDark.current || isSystemInDarkTheme()

@Composable
fun SleepTheme(forceDark: Boolean = false, content: @Composable () -> Unit) {
    val dark = forceDark || isSystemInDarkTheme()
    CompositionLocalProvider(LocalForceDark provides forceDark) {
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
