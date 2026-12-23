package bd.shad.flash

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/** Colours taken from the Internet & Privacy styles: Pastel, Bento (Chalk) and Dashboard, each in light and dark. */
data class Pal(
    val bg: Color, val card: Color, val line: Color, val text: Color, val muted: Color,
    val accent: Color, val fill: Color, val onFill: Color, val track: Color, val warm: Color,
    val corner: Int, val small: Int, val border: Boolean, val dark: Boolean,
)

object Look {
    const val PASTEL = 0; const val BENTO = 1; const val DASH = 2
    const val LIGHT = 0; const val DARK = 1; const val PHONE = 2
    val styles = listOf("Pastel", "Bento", "Dashboard")
    val modes = listOf("Light", "Dark", "Phone")

    var style by mutableIntStateOf(PASTEL)
    var mode by mutableIntStateOf(LIGHT)

    fun load() { style = Torch.prefs.getInt("look_style", PASTEL); mode = Torch.prefs.getInt("look_mode", LIGHT) }
    fun set(s: Int = style, m: Int = mode) { style = s; mode = m; Torch.prefs.edit().putInt("look_style", s).putInt("look_mode", m).apply() }

    private fun c(v: Long) = Color(v)

    fun pal(ctx: Context, mode: Int = this.mode): Pal {
        val dark = when (mode) { LIGHT -> false; DARK -> true; else -> (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES }
        return when (style) {
            BENTO -> if (dark) Pal(c(0xFF0C0C0D), c(0xFF1A1A1C), c(0xFF2C2C30), c(0xFFF7F7F8), c(0xFFA6A6AD), c(0xFF4ADE80), c(0xFFF7F7F8), c(0xFF111113), c(0xFF2C2C30), c(0xFFFFC24D), 26, 22, false, true)
                else Pal(c(0xFFF1F1F3), c(0xFFFFFFFF), c(0xFFE9E9EC), c(0xFF111113), c(0xFF66666E), c(0xFF16A34A), c(0xFF111113), c(0xFFFFFFFF), c(0xFFE9E9EC), c(0xFFB87503), 26, 22, true, false)
            DASH -> if (dark) Pal(c(0xFF101318), c(0xFF1D2024), c(0xFF3A3F47), c(0xFFE3E2E9), c(0xFFC0C4CE), c(0xFFA8C8FF), c(0xFFA8C8FF), c(0xFF08305F), c(0xFF3A3F47), c(0xFFFFB454), 20, 14, false, true)
                else Pal(c(0xFFF9F9FF), c(0xFFECEDF6), c(0xFFD3D7E1), c(0xFF191C20), c(0xFF44474E), c(0xFF345E94), c(0xFF345E94), c(0xFFFFFFFF), c(0xFFD3D7E1), c(0xFFB45309), 20, 14, false, false)
            else -> if (dark) Pal(c(0xFF101711), c(0xFF1C261D), c(0xFF2F3B30), c(0xFFF6F7F2), c(0xFFA9B8A6), c(0xFFA6E37F), c(0xFFC9EFA4), c(0xFF14241B), c(0xFF2F3B30), c(0xFFFFAC8A), 30, 24, false, true)
                else Pal(c(0xFFFBF7EE), c(0xFFFFFFFF), c(0xFFEBE6D8), c(0xFF14241B), c(0xFF5A6A5F), c(0xFF1F6B3A), c(0xFF1C3A28), c(0xFFFFFFFF), c(0xFFEBE6D8), c(0xFFC2491D), 30, 24, false, false)
        }
    }
}
