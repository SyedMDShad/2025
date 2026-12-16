package bd.shad.health

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// SYED Health has its own identity: rose and raspberry, the colour of a healthy heart, on blush glass
// by day and deep wine glass at night. No green (SYED Seba), no violet or blue (SYED App Lock),
// no amber (SYED Sleep).
val Blush = Color(0xFFFF8FB1)
val Rose = Color(0xFFFF5C8D)
val Raspberry = Color(0xFFE8336D)
val Wine = Color(0xFFB0144F)
val Petal = Color(0xFFFFE3EC)

// Status colours (used only for small dots and badges).
val OkColor = Color(0xFF1FA67A)
val WarnColor = Color(0xFFE58A00)
val MissColor = Color(0xFFD7263D)

val AccentBrush = Brush.linearGradient(listOf(Blush, Rose, Raspberry))
val AccentBrushH = Brush.horizontalGradient(listOf(Blush, Rose, Raspberry))
val OnAccent = Color.White

private val Light = lightColorScheme(
    primary = Color(0xFFC81E5B), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD9E4), onPrimaryContainer = Color(0xFF4A0620),
    secondary = Color(0xFF9C2A55), secondaryContainer = Color(0xFFFFE1EA),
    tertiary = Color(0xFF7D4A5C), error = Color(0xFFC62828),
    background = Color(0xFFFFF6F8), onBackground = Color(0xFF2A1219),
    surface = Color(0xFFFFFBFC), onSurface = Color(0xFF2A1219),
    surfaceVariant = Color(0xFFF7E6EB), onSurfaceVariant = Color(0xFF7A5862),
    outline = Color(0xFFE8CCD5), outlineVariant = Color(0xFFF2DFE5),
    tertiaryContainer = Color(0xFFFFD6E2), onTertiaryContainer = Color(0xFF4A0620),
    onSecondaryContainer = Color(0xFF4A0620),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFFF7F9),
    surfaceContainer = Color(0xFFFFF1F5), surfaceContainerHigh = Color(0xFFFFEDF2),
    surfaceContainerHighest = Color(0xFFF9E2EA), surfaceTint = Color(0xFFC81E5B)
)
private val Dark = darkColorScheme(
    primary = Color(0xFFFF8FB1), onPrimary = Color(0xFF4A0620),
    primaryContainer = Color(0xFF5C1230), onPrimaryContainer = Petal,
    secondary = Color(0xFFFFB1C8), secondaryContainer = Color(0xFF4A1426),
    tertiary = Color(0xFFE0B8C5), error = Color(0xFFFF8A80),
    background = Color(0xFF12090D), onBackground = Color(0xFFFBE7EE),
    surface = Color(0xFF1C1015), onSurface = Color(0xFFFBE7EE),
    surfaceVariant = Color(0xFF2A1820), onSurfaceVariant = Color(0xFFC9A6B2),
    outline = Color(0xFF45293A), outlineVariant = Color(0xFF35202B),
    tertiaryContainer = Color(0xFF5C1230), onTertiaryContainer = Petal,
    onSecondaryContainer = Petal,
    surfaceContainerLowest = Color(0xFF0D0609), surfaceContainerLow = Color(0xFF180D12),
    surfaceContainer = Color(0xFF201218), surfaceContainerHigh = Color(0xFF2A1820),
    surfaceContainerHighest = Color(0xFF35202B), surfaceTint = Color(0xFFFF8FB1)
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

/** textScale makes every word bigger (Settings > Text size), for easy reading. */
@Composable
fun HealthTheme(textScale: Float = 1f, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale * textScale)) {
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
