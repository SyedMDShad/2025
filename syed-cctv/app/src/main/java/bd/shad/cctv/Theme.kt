package bd.shad.cctv

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// SYED CCTV look: night-watch dark glass with a lime-to-cyan signal accent.
val Night = Color(0xFF070A12)
val NightHi = Color(0xFF101629)
val NightTop = Color(0xFF16203D)
val Ink = Color(0xFFF2F5FA)
val InkSoft = Color(0xFFA4ADC2)
val InkDim = Color(0xFF6C7590)
val Lime = Color(0xFFC6F432)
val Cyan = Color(0xFF22D3EE)
val LiveRed = Color(0xFFFF3B5C)
val Amber = Color(0xFFFFB020)
val GlassFill = Color(0x14FFFFFF)
val GlassFill2 = Color(0x22FFFFFF)
val GlassLine = Color(0x26FFFFFF)

val SignalBrush = Brush.linearGradient(listOf(Lime, Cyan))
val BackdropBrush = Brush.verticalGradient(listOf(NightTop, Night, Night))

@Composable
fun CctvTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Lime, onPrimary = Night,
            secondary = Cyan, onSecondary = Night,
            background = Night, onBackground = Ink,
            surface = NightHi, onSurface = Ink,
            surfaceVariant = Color(0xFF1A2138), onSurfaceVariant = InkSoft,
            surfaceContainerHigh = Color(0xFF161D31), surfaceContainer = Color(0xFF131A2C),
            surfaceContainerHighest = Color(0xFF1C2440),
            outline = GlassLine, error = LiveRed,
        ),
        content = content,
    )
}
