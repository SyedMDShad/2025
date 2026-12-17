package bd.shad.browser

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

// SYED Browser has its own identity: "sunset glass". Coral into rose into deep magenta,
// on warm pearl by day and on ink-black by night. No green (Seba), no violet or blue (App Lock), no amber (Sleep).
val Blush = Color(0xFFFF8A6B)   // coral
val Rose = Color(0xFFFF3D7F)
val Berry = Color(0xFFC2187A)   // magenta
val Plum = Color(0xFF6E1450)
val OnAccent = Color.White

val AccentBrush = Brush.linearGradient(listOf(Blush, Rose, Berry))
val SheenBrush = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.06f), Blush.copy(alpha = 0.35f)))
val AccentBrushH = Brush.horizontalGradient(listOf(Blush, Rose, Berry))

private val Light = lightColorScheme(
    primary = Color(0xFFC81E62), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD9E6), onPrimaryContainer = Color(0xFF4A0A24),
    secondary = Color(0xFFA8326A), secondaryContainer = Color(0xFFFFDCEA),
    tertiary = Plum, error = Color(0xFFC8372A),
    background = Color(0xFFFFF7F4), onBackground = Color(0xFF26121C),
    surface = Color(0xFFFFFBFC), onSurface = Color(0xFF2A1220),
    surfaceVariant = Color(0xFFF7E6EE), onSurfaceVariant = Color(0xFF7A5A69),
    outline = Color(0xFFE8CFDB), outlineVariant = Color(0xFFF1DEE7),
    tertiaryContainer = Color(0xFFFFD6E6), onTertiaryContainer = Color(0xFF4A0A24),
    onSecondaryContainer = Color(0xFF3F0A22),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFFF7FA),
    surfaceContainer = Color(0xFFFFF1F6), surfaceContainerHigh = Color(0xFFFFECF3),
    surfaceContainerHighest = Color(0xFFF9E2EC), surfaceTint = Color(0xFFC81E62)
)
private val Dark = darkColorScheme(
    primary = Color(0xFFFF7AA8), onPrimary = Color(0xFF3D0219),
    primaryContainer = Color(0xFF5A1533), onPrimaryContainer = Color(0xFFFFE1EC),
    secondary = Color(0xFFFF9EC2), secondaryContainer = Color(0xFF4D1530),
    tertiary = Color(0xFFE7B6CB), error = Color(0xFFFF8A75),
    background = Color(0xFF0C080D), onBackground = Color(0xFFFBEAF0),
    surface = Color(0xFF17101A), onSurface = Color(0xFFFBEAF0),
    surfaceVariant = Color(0xFF28171F), onSurfaceVariant = Color(0xFFC0A0AF),
    outline = Color(0xFF3F2632), outlineVariant = Color(0xFF331F29),
    tertiaryContainer = Color(0xFF5A1533), onTertiaryContainer = Color(0xFFFFE1EC),
    onSecondaryContainer = Color(0xFFFFE1EC),
    surfaceContainerLowest = Color(0xFF0D060A), surfaceContainerLow = Color(0xFF180E13),
    surfaceContainer = Color(0xFF1F1219), surfaceContainerHigh = Color(0xFF28171F),
    surfaceContainerHighest = Color(0xFF331F29), surfaceTint = Color(0xFFFF7AA8)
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

/** mode: 0 = follow the phone, 1 = light, 2 = dark. */
@Composable
fun appDark(mode: Int): Boolean = when (mode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }

@Composable
fun BrowserTheme(dark: Boolean, content: @Composable () -> Unit) {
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
