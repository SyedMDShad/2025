package bd.shad.live

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// SYED Live has its own identity: a lagoon at night. Cyan and turquoise light on deep ocean-ink glass,
// icy aqua by day. No green (SYED Seba), no violet or blue (SYED App Lock), no amber (SYED Sleep),
// and none of the rose, ruby and coral used by SYED Browser, Health, Islam, Madrasa and PDF.
val Cyan = Color(0xFF5CE6F2)
val Turquoise = Color(0xFF16C3D3)
val Lagoon = Color(0xFF0B97A8)
val DeepTeal = Color(0xFF06606C)
val Ice = Color(0xFFE2F9FB)
val LiveRed = Color(0xFFFF4D5E) // only for the small LIVE dot
val InkOnAccent = Color(0xFF032429)

val AccentBrush = Brush.linearGradient(listOf(Cyan, Turquoise, Lagoon))
val AccentBrushH = Brush.horizontalGradient(listOf(Cyan, Turquoise, Lagoon))

private val Light = lightColorScheme(
    primary = Color(0xFF00808F), onPrimary = Color.White,
    primaryContainer = Color(0xFFC9F3F7), onPrimaryContainer = Color(0xFF022E34),
    secondary = Color(0xFF2B7A85), secondaryContainer = Color(0xFFD6EEF1),
    tertiary = DeepTeal, error = Color(0xFFD03A48),
    background = Color(0xFFEFFAFB), onBackground = Color(0xFF0A2226),
    surface = Color(0xFFF8FEFF), onSurface = Color(0xFF0A2226),
    surfaceVariant = Color(0xFFDDF0F2), onSurfaceVariant = Color(0xFF4C6A6F),
    outline = Color(0xFFBFDDE1), outlineVariant = Color(0xFFD5EAED),
    tertiaryContainer = Color(0xFFC4ECF0), onTertiaryContainer = Color(0xFF022E34),
    onSecondaryContainer = Color(0xFF062B30),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF3FCFD),
    surfaceContainer = Color(0xFFEAF7F9), surfaceContainerHigh = Color(0xFFE4F4F6),
    surfaceContainerHighest = Color(0xFFDDF0F2), surfaceTint = Color(0xFF00808F)
)
private val Dark = darkColorScheme(
    primary = Cyan, onPrimary = InkOnAccent,
    primaryContainer = Color(0xFF0A4048), onPrimaryContainer = Ice,
    secondary = Color(0xFF8FD8E0), secondaryContainer = Color(0xFF123A40),
    tertiary = Color(0xFF9AE7EF), error = Color(0xFFFF8A94),
    background = Color(0xFF051216), onBackground = Color(0xFFE3F6F8),
    surface = Color(0xFF0B1C21), onSurface = Color(0xFFE3F6F8),
    surfaceVariant = Color(0xFF13292E), onSurfaceVariant = Color(0xFF93B4B9),
    outline = Color(0xFF224147), outlineVariant = Color(0xFF1A3237),
    tertiaryContainer = Color(0xFF0C434B), onTertiaryContainer = Ice,
    onSecondaryContainer = Ice,
    surfaceContainerLowest = Color(0xFF030C0F), surfaceContainerLow = Color(0xFF09181C),
    surfaceContainer = Color(0xFF0E2025), surfaceContainerHigh = Color(0xFF13292E),
    surfaceContainerHighest = Color(0xFF1A3237), surfaceTint = Cyan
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
fun isDark(): Boolean = when (Store.settings.theme) {
    1 -> false
    2 -> true
    else -> isSystemInDarkTheme()
}

@Composable
fun LiveTheme(content: @Composable () -> Unit) {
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
