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

// The sports pages use the colours of the app around them (bd/shad/live/Theme.kt).
val Cobalt = bd.shad.live.Turquoise
val Sky = bd.shad.live.Lagoon
val Ice = bd.shad.live.Cyan
val Navy = Color(0xFF070D22)
val DeepBlue = bd.shad.live.Lagoon

/** Live red, used only for the live dot and the live badge. */
val LiveRed = Color(0xFFFF3B5C)
val WinColor = bd.shad.live.Lagoon

val AccentBrush = bd.shad.live.AccentBrush
val AccentBrushH = bd.shad.live.AccentBrushH
val OnAccent = bd.shad.live.InkOnAccent

private val LocalDark = staticCompositionLocalOf { false }

@Composable
fun isDark(): Boolean = LocalDark.current

/** Sports pages wear the look of the whole app (bd.shad.live LiveTheme); only light or dark is passed on here. */
@Composable
fun SportsTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDark provides bd.shad.live.isDark(), content = content)
}
