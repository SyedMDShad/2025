package bd.shad.pdf

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// SYED PDF has its own identity: paper white and ink, lit by a coral-to-scarlet glow.
// No green (SYED Seba), no violet or blue (SYED App Lock), no amber (SYED Sleep).
val Coral = Color(0xFFFF6F61)
val Scarlet = Color(0xFFF2414B)
val Crimson = Color(0xFFC21E4E)
val Blush = Color(0xFFFFE4E1)
val Ink = Color(0xFF1C1418)
val Slate = Color(0xFF5E4E55)

val AccentBrush = Brush.linearGradient(listOf(Coral, Scarlet, Crimson))
val AccentBrushH = Brush.horizontalGradient(listOf(Coral, Scarlet, Crimson))
val OnAccent = Color.White

private val Light = lightColorScheme(
    primary = Color(0xFFD62F45), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDDE0), onPrimaryContainer = Color(0xFF410010),
    secondary = Color(0xFFB4485A), secondaryContainer = Color(0xFFFFD9DE),
    tertiary = Slate, error = Color(0xFFBA1A1A),
    background = Color(0xFFFFF7F6), onBackground = Ink,
    surface = Color(0xFFFFFBFA), onSurface = Ink,
    surfaceVariant = Color(0xFFF7E8E8), onSurfaceVariant = Color(0xFF6E5A60),
    outline = Color(0xFFE8D2D4), outlineVariant = Color(0xFFF2E1E2),
    tertiaryContainer = Color(0xFFF1DEE2), onTertiaryContainer = Ink,
    onSecondaryContainer = Color(0xFF3E0A16),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFFF7F7),
    surfaceContainer = Color(0xFFFFF1F1), surfaceContainerHigh = Color(0xFFFCEBEC),
    surfaceContainerHighest = Color(0xFFF6E3E4), surfaceTint = Color(0xFFD62F45)
)
private val Dark = darkColorScheme(
    primary = Color(0xFFFF8A80), onPrimary = Color(0xFF4A0012),
    primaryContainer = Color(0xFF5C1322), onPrimaryContainer = Blush,
    secondary = Color(0xFFFFB2BC), secondaryContainer = Color(0xFF4A1C25),
    tertiary = Color(0xFFD8C2C8), error = Color(0xFFFFB4AB),
    background = Color(0xFF100B0D), onBackground = Color(0xFFF6E9EB),
    surface = Color(0xFF1A1316), onSurface = Color(0xFFF6E9EB),
    surfaceVariant = Color(0xFF271D21), onSurfaceVariant = Color(0xFFC2AEB4),
    outline = Color(0xFF3E2F35), outlineVariant = Color(0xFF30252A),
    tertiaryContainer = Color(0xFF3A2A30), onTertiaryContainer = Blush,
    onSecondaryContainer = Blush,
    surfaceContainerLowest = Color(0xFF0B0709), surfaceContainerLow = Color(0xFF171013),
    surfaceContainer = Color(0xFF1E1519), surfaceContainerHigh = Color(0xFF271D21),
    surfaceContainerHighest = Color(0xFF30252A), surfaceTint = Color(0xFFFF8A80)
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
fun PdfTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        typography = Type,
        shapes = Shapes(
            small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(18.dp),
            large = RoundedCornerShape(26.dp), extraLarge = RoundedCornerShape(30.dp)
        ),
        content = content
    )
}
