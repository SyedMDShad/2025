package bd.shad.cctv

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * The Pastel look shared with Internet & Privacy (app 31): warm cream and deep green in light, soft green on near-black
 * in dark. Light is the default. Every colour below follows the chosen mode.
 */
object Look {
    var dark by mutableStateOf(false)
    fun init(ctx: Context) { dark = ctx.getSharedPreferences("cctv", Context.MODE_PRIVATE).getBoolean("look_dark", false) }
    fun set(ctx: Context, d: Boolean) { dark = d; ctx.getSharedPreferences("cctv", Context.MODE_PRIVATE).edit().putBoolean("look_dark", d).apply() }
}

private fun pick(light: Long, dark: Long) = Color(if (Look.dark) dark else light)

/** Text and icons on the accent colour. */
val Night: Color get() = pick(0xFFFFFFFF, 0xFF14241B)

/** Dialogs and raised surfaces. */
val NightHi: Color get() = pick(0xFFFFFFFF, 0xFF1C261D)

val NightTop: Color get() = pick(0xFFFBF7EE, 0xFF101711)

val Ink: Color get() = pick(0xFF14241B, 0xFFF6F7F2)

val InkSoft: Color get() = pick(0xFF5A6A5F, 0xFFA9B8A6)

val InkDim: Color get() = pick(0xFF8A968D, 0xFF6F7D6E)

/** Main accent (was lime): deep green in light, pastel green in dark. */
val Lime: Color get() = pick(0xFF1F6B3A, 0xFFA6E37F)

val Cyan: Color get() = pick(0xFF1D5FC4, 0xFF8EC2FF)

val LiveRed: Color get() = pick(0xFFC62828, 0xFFFB7A7A)

val Amber: Color get() = pick(0xFFA15C07, 0xFFFBBF24)

val GlassFill: Color get() = pick(0xFFFFFFFF, 0xFF1C261D)

val GlassFill2: Color get() = pick(0xFFF1ECDF, 0xFF26322A)

val GlassLine: Color get() = pick(0xFFEBE6D8, 0xFF2F3B30)

val SignalBrush: Brush get() = if (Look.dark) Brush.linearGradient(listOf(Color(0xFFA6E37F), Color(0xFFC9EFA4)))
    else Brush.linearGradient(listOf(Color(0xFF1F6B3A), Color(0xFF2F7D46)))

val BackdropBrush: Brush get() = if (Look.dark) Brush.verticalGradient(listOf(Color(0xFF142017), Color(0xFF101711)))
    else Brush.verticalGradient(listOf(Color(0xFFFDFBF5), Color(0xFFFBF7EE)))

@Composable
fun CctvTheme(content: @Composable () -> Unit) {
    val scheme = if (Look.dark) darkColorScheme(
        primary = Lime, onPrimary = Night, secondary = Cyan, onSecondary = Night,
        background = NightTop, onBackground = Ink, surface = NightHi, onSurface = Ink,
        surfaceVariant = GlassFill2, onSurfaceVariant = InkSoft,
        surfaceContainerHigh = NightHi, surfaceContainer = NightHi, surfaceContainerHighest = GlassFill2,
        outline = GlassLine, error = LiveRed,
    ) else lightColorScheme(
        primary = Lime, onPrimary = Night, secondary = Cyan, onSecondary = Night,
        background = NightTop, onBackground = Ink, surface = NightHi, onSurface = Ink,
        surfaceVariant = GlassFill2, onSurfaceVariant = InkSoft,
        surfaceContainerHigh = NightHi, surfaceContainer = NightHi, surfaceContainerHighest = GlassFill2,
        outline = GlassLine, error = LiveRed,
    )
    MaterialTheme(colorScheme = scheme, content = content)
}
