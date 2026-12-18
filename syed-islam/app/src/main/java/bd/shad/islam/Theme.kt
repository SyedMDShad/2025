package bd.shad.islam

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// SYED Islam has its own identity: illuminated manuscript. Deep wine and ruby with champagne gold,
// on parchment by day and on dark plum at night. No green (Seba), violet or blue (App Lock), or amber (Sleep).
val Wine = Color(0xFF8C1D40)
val Ruby = Color(0xFFB8325A)
val Rosewood = Color(0xFFD95C7A)
val Plum = Color(0xFF4E0F25)
val Champagne = Color(0xFFD9B977)
val Parchment = Color(0xFFFBF6EE)

val AccentBrush = Brush.linearGradient(listOf(Rosewood, Ruby, Wine))
val AccentBrushH = Brush.horizontalGradient(listOf(Ruby, Wine, Plum))
val GoldBrush = Brush.linearGradient(listOf(Color(0xFFF1DDA8), Champagne, Color(0xFFB8955A)))

private val Light = lightColorScheme(
    primary = Wine, onPrimary = Color.White,
    primaryContainer = Color(0xFFFADDE5), onPrimaryContainer = Color(0xFF3E0A1C),
    secondary = Color(0xFF9A7434), onSecondary = Color.White, secondaryContainer = Color(0xFFF5E8CC),
    onSecondaryContainer = Color(0xFF3A2A0C),
    tertiary = Ruby, error = Color(0xFFC0392B),
    background = Parchment, onBackground = Color(0xFF2A1219),
    surface = Color(0xFFFFFCF8), onSurface = Color(0xFF2A1219),
    surfaceVariant = Color(0xFFF4E9E2), onSurfaceVariant = Color(0xFF7A5F66),
    outline = Color(0xFFE6D5CF), outlineVariant = Color(0xFFF0E3DD),
    tertiaryContainer = Color(0xFFF8D9E1), onTertiaryContainer = Color(0xFF3E0A1C),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFFF9F5),
    surfaceContainer = Color(0xFFFFF4EF), surfaceContainerHigh = Color(0xFFFCEFE9),
    surfaceContainerHighest = Color(0xFFF6E6DF), surfaceTint = Wine
)
private val Dark = darkColorScheme(
    primary = Color(0xFFF08AA6), onPrimary = Color(0xFF3E0A1C),
    primaryContainer = Color(0xFF5C1630), onPrimaryContainer = Color(0xFFFFD9E2),
    secondary = Champagne, onSecondary = Color(0xFF2E2206), secondaryContainer = Color(0xFF3F3216),
    onSecondaryContainer = Color(0xFFF5E8CC),
    tertiary = Color(0xFFFFB3C6), error = Color(0xFFFF8A80),
    background = Color(0xFF130A0F), onBackground = Color(0xFFF7E8EC),
    surface = Color(0xFF1C1016), onSurface = Color(0xFFF7E8EC),
    surfaceVariant = Color(0xFF2A1820), onSurfaceVariant = Color(0xFFC3A6AE),
    outline = Color(0xFF45293A), outlineVariant = Color(0xFF34202A),
    tertiaryContainer = Color(0xFF5C1630), onTertiaryContainer = Color(0xFFFFD9E2),
    surfaceContainerLowest = Color(0xFF0E070B), surfaceContainerLow = Color(0xFF180D13),
    surfaceContainer = Color(0xFF20121A), surfaceContainerHigh = Color(0xFF2A1820),
    surfaceContainerHighest = Color(0xFF34202A), surfaceTint = Color(0xFFF08AA6)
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

@Composable
fun isDark(): Boolean = isSystemInDarkTheme()

@Composable
fun IslamTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        typography = Type,
        shapes = Shapes(
            small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(18.dp),
            large = RoundedCornerShape(26.dp), extraLarge = RoundedCornerShape(30.dp)
        ),
    ) {
        // Every text that does not set its own colour follows the theme, so nothing is dark on dark at night.
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground, content = content)
    }
}
