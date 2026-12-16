package bd.shad.sports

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

// SYED Sports has its own identity: floodlit stadium blue. Electric cobalt and sky blue on ice glass
// by day, and on deep navy "night match" glass in the dark. No green (Seba), violet (App Lock),
// amber (Sleep) or rose/wine/coral (Health, Madrasa, PDF, Islam, Browser).
val Cobalt = Color(0xFF2F6BFF)
val Sky = Color(0xFF49B8FF)
val Ice = Color(0xFFA9DCFF)
val Navy = Color(0xFF070D22)
val DeepBlue = Color(0xFF1B2E8F)

/** Live red, used only for the live dot and the live badge. */
val LiveRed = Color(0xFFFF3B5C)
val WinColor = Color(0xFF2F6BFF)

val AccentBrush = Brush.linearGradient(listOf(Sky, Cobalt, DeepBlue))
val AccentBrushH = Brush.horizontalGradient(listOf(Sky, Cobalt))
val OnAccent = Color.White

private val Light = lightColorScheme(
    primary = Color(0xFF2257E0), onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE6FF), onPrimaryContainer = Color(0xFF00184F),
    secondary = Color(0xFF1C7FC7), secondaryContainer = Color(0xFFD9EEFF),
    tertiary = Color(0xFF4B5C8A), error = Color(0xFFC62828),
    background = Color(0xFFF3F7FF), onBackground = Color(0xFF0D1530),
    surface = Color(0xFFFBFCFF), onSurface = Color(0xFF0D1530),
    surfaceVariant = Color(0xFFE3EAF8), onSurfaceVariant = Color(0xFF55627F),
    outline = Color(0xFFC6D2EA), outlineVariant = Color(0xFFDDE5F4),
    tertiaryContainer = Color(0xFFDCE6FF), onTertiaryContainer = Color(0xFF00184F),
    onSecondaryContainer = Color(0xFF00243F),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF6F9FF),
    surfaceContainer = Color(0xFFEFF4FF), surfaceContainerHigh = Color(0xFFE9EFFC),
    surfaceContainerHighest = Color(0xFFE2E9F8), surfaceTint = Color(0xFF2257E0)
)
private val Dark = darkColorScheme(
    primary = Color(0xFF7FB2FF), onPrimary = Color(0xFF00205F),
    primaryContainer = Color(0xFF14307A), onPrimaryContainer = Color(0xFFDCE6FF),
    secondary = Color(0xFF8ED3FF), secondaryContainer = Color(0xFF0F3A5E),
    tertiary = Color(0xFFB4C3E8), error = Color(0xFFFF8A80),
    background = Navy, onBackground = Color(0xFFE6ECFF),
    surface = Color(0xFF0D1533), onSurface = Color(0xFFE6ECFF),
    surfaceVariant = Color(0xFF17213F), onSurfaceVariant = Color(0xFF9DAACB),
    outline = Color(0xFF2A3760), outlineVariant = Color(0xFF1E2A4D),
    tertiaryContainer = Color(0xFF14307A), onTertiaryContainer = Color(0xFFDCE6FF),
    onSecondaryContainer = Color(0xFFD9EEFF),
    surfaceContainerLowest = Color(0xFF050A1A), surfaceContainerLow = Color(0xFF0B1330),
    surfaceContainer = Color(0xFF101A3A), surfaceContainerHigh = Color(0xFF162146),
    surfaceContainerHighest = Color(0xFF1D2952), surfaceTint = Color(0xFF7FB2FF)
)

private val Type = Typography().let { t ->
    t.copy(
        displaySmall = t.displaySmall.copy(fontWeight = FontWeight.Black, letterSpacing = (-1).sp),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp),
        headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    )
}

private val LocalDark = staticCompositionLocalOf { false }

@Composable
fun isDark(): Boolean = LocalDark.current

@Composable
fun SportsTheme(content: @Composable () -> Unit) {
    val dark = when (Store.theme.value) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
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
