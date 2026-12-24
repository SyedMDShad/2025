package bd.shad.islam

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Islam has its own identity: illuminated manuscript. Deep wine and ruby with champagne gold,
// on parchment by day and on dark plum at night. "Rose" is that look and stays the default;
// Settings offers a few other colour sets and light or dark.

/** One colour set. Rose is the original; the others only swap these colours. */
class Palette(
    val id: String, val name: String,
    val main: Color, val mid: Color, val soft: Color, val deep: Color, val gold: Color, val paper: Color,
    val lightBlobs: List<Color>, val darkBlobs: List<Color>, val darkBg: Color,
    val darkPrimary: Color, val containerL: Color, val onContainer: Color, val containerD: Color,
    val text: Color, val textVar: Color, val surfVar: Color, val outline: Color, val glassTint: Color,
)

val Palettes = listOf(
    Palette("rose", "Rose", Color(0xFF8C1D40), Color(0xFFB8325A), Color(0xFFD95C7A), Color(0xFF4E0F25), Color(0xFFD9B977), Color(0xFFFBF6EE),
        listOf(Color(0xFFF7C9D6), Color(0xFFF3E1B8), Color(0xFFF9DCE3), Color(0xFFEEDDBA)),
        listOf(Color(0xFF7A1736), Color(0xFF5A4318), Color(0xFF4A1030), Color(0xFF6A1A3A)), Color(0xFF130A0F),
        Color(0xFFF08AA6), Color(0xFFFADDE5), Color(0xFF3E0A1C), Color(0xFF5C1630),
        Color(0xFF2A1219), Color(0xFF7A5F66), Color(0xFFF4E9E2), Color(0xFFE6D5CF), Color(0xFFFFE3EA)),
    Palette("emerald", "Emerald", Color(0xFF0F6B4F), Color(0xFF1F8A66), Color(0xFF4DB38C), Color(0xFF083D2E), Color(0xFFD4B26A), Color(0xFFF5F8F2),
        listOf(Color(0xFFBFE6D3), Color(0xFFF1E2B4), Color(0xFFD3EEDF), Color(0xFFE9DDB8)),
        listOf(Color(0xFF0E5A42), Color(0xFF54451A), Color(0xFF0A3D2F), Color(0xFF125E47)), Color(0xFF07110D),
        Color(0xFF7FD8B2), Color(0xFFD3F0E2), Color(0xFF05281D), Color(0xFF0F4A37),
        Color(0xFF13201B), Color(0xFF5A6E66), Color(0xFFE6EFE9), Color(0xFFD3E2D9), Color(0xFFE3FFF2)),
    Palette("ocean", "Ocean", Color(0xFF0E5E7E), Color(0xFF1B7FA3), Color(0xFF4FA9C8), Color(0xFF073247), Color(0xFFD9B977), Color(0xFFF3F7FA),
        listOf(Color(0xFFBFE0EE), Color(0xFFF2E3BC), Color(0xFFD2E9F3), Color(0xFFE6DCC0)),
        listOf(Color(0xFF0D4A63), Color(0xFF4F4320), Color(0xFF0A3347), Color(0xFF10506B)), Color(0xFF07101A),
        Color(0xFF86CFEA), Color(0xFFD2EAF5), Color(0xFF062636), Color(0xFF0E3E55),
        Color(0xFF111C22), Color(0xFF5A6A73), Color(0xFFE5EDF2), Color(0xFFD2DFE6), Color(0xFFE3F6FF)),
    Palette("sand", "Sand", Color(0xFF8A5A1C), Color(0xFFA8732E), Color(0xFFCF9F5C), Color(0xFF4A2F0C), Color(0xFFC9A45C), Color(0xFFFBF6EC),
        listOf(Color(0xFFF3D9AE), Color(0xFFEFE2C2), Color(0xFFF6E3C6), Color(0xFFE6D5B0)),
        listOf(Color(0xFF6A4615), Color(0xFF4A3A16), Color(0xFF3F2A0C), Color(0xFF5C3D14)), Color(0xFF130E07),
        Color(0xFFE8B978), Color(0xFFF6E3C3), Color(0xFF2E1D05), Color(0xFF4F3511),
        Color(0xFF261C10), Color(0xFF75644E), Color(0xFFF1E8DA), Color(0xFFE5D8C5), Color(0xFFFFF1DE)),
    Palette("night", "Indigo", Color(0xFF2F3A8C), Color(0xFF4553B0), Color(0xFF7A86D6), Color(0xFF18204F), Color(0xFFD9B977), Color(0xFFF5F5FB),
        listOf(Color(0xFFCDD2F2), Color(0xFFF1E3BC), Color(0xFFDDE0F6), Color(0xFFE8DDBF)),
        listOf(Color(0xFF2A3478), Color(0xFF4F4320), Color(0xFF1C2358), Color(0xFF303B85)), Color(0xFF0A0B17),
        Color(0xFFA9B3F5), Color(0xFFDDE1FA), Color(0xFF0F1640), Color(0xFF283170),
        Color(0xFF15172A), Color(0xFF5E6278), Color(0xFFE8E9F3), Color(0xFFD7D9EA), Color(0xFFE6E9FF)),
)

/** The chosen colour set and light or dark ("system", "light", "dark"). Set from Settings at start and when changed. */
object ThemeState {
    var id by mutableStateOf("rose")
    var mode by mutableStateOf("system")
    val pal: Palette get() = Palettes.firstOrNull { it.id == id } ?: Palettes[0]
}

val Wine: Color get() = ThemeState.pal.main
val Ruby: Color get() = ThemeState.pal.mid
val Rosewood: Color get() = ThemeState.pal.soft
val Plum: Color get() = ThemeState.pal.deep
val Champagne: Color get() = ThemeState.pal.gold
val Parchment: Color get() = ThemeState.pal.paper

val AccentBrush: Brush get() = Brush.linearGradient(listOf(Rosewood, Ruby, Wine))
val AccentBrushH: Brush get() = Brush.horizontalGradient(listOf(Ruby, Wine, Plum))
val GoldBrush = Brush.linearGradient(listOf(Color(0xFFF1DDA8), Color(0xFFD9B977), Color(0xFFB8955A)))

private val RoseLight = lightColorScheme(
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
private val RoseDark = darkColorScheme(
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

private fun lightOf(p: Palette): ColorScheme = if (p.id == "rose") RoseLight else RoseLight.copy(
    primary = p.main, primaryContainer = p.containerL, onPrimaryContainer = p.onContainer,
    tertiary = p.mid, tertiaryContainer = p.containerL, onTertiaryContainer = p.onContainer,
    background = p.paper, onBackground = p.text, onSurface = p.text,
    surfaceVariant = p.surfVar, onSurfaceVariant = p.textVar, outline = p.outline, outlineVariant = p.surfVar,
    surfaceTint = p.main
)

private fun darkOf(p: Palette): ColorScheme = if (p.id == "rose") RoseDark else RoseDark.copy(
    primary = p.darkPrimary, onPrimary = p.onContainer, primaryContainer = p.containerD, onPrimaryContainer = p.containerL,
    tertiary = p.darkPrimary, tertiaryContainer = p.containerD, onTertiaryContainer = p.containerL,
    background = p.darkBg, surface = p.darkBg.copy(red = (p.darkBg.red + 0.035f).coerceAtMost(1f), green = (p.darkBg.green + 0.025f).coerceAtMost(1f), blue = (p.darkBg.blue + 0.03f).coerceAtMost(1f)),
    surfaceTint = p.darkPrimary
)

@Composable
fun isDark(): Boolean = when (ThemeState.mode) { "light" -> false; "dark" -> true; else -> isSystemInDarkTheme() }

@Composable
fun IslamTheme(content: @Composable () -> Unit) {
    val dark = isDark()
    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) androidx.compose.runtime.SideEffect {
        (view.context as? android.app.Activity)?.window?.let { w ->
            androidx.core.view.WindowCompat.getInsetsController(w, view).apply {
                isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark
            }
        }
    }
    MaterialTheme(
        colorScheme = if (dark) darkOf(ThemeState.pal) else lightOf(ThemeState.pal),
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
