package bd.shad.look

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/** All colours of one look. The numbers are the same as in the owner's other apps. */
class Palette(val dark: Boolean, val glass: Boolean, val neon: Boolean,
    val bg: Int, val card1: Int, val card2: Int, val track: Int, val stroke: Int, val text: Int, val muted: Int,
    /** accent for text and icons, and for filled buttons */ val accent: Int, val fill: Int,
    val blue: Int, val green: Int, val gold: Int, val hot: Int, val ok: Int, val edge: Int = 0)

/**
 * The look of the whole app: Soft, Soft glass or Neon, each light, dark or like the phone. Soft Light is the start.
 * Everything that draws reads [now], so a new choice shows at once.
 */
object Style {
    val STYLES = listOf("Soft", "Soft glass", "Neon")
    val MODES = listOf("Light", "Dark", "Phone")
    var style by mutableIntStateOf(0); private set
    var mode by mutableIntStateOf(0); private set
    /** The phone itself is in dark mode. */
    var night by mutableStateOf(false)

    val dark: Boolean get() = when (mode) { 0 -> false; 1 -> true; else -> night }
    val now: Palette get() = ALL[style * 2 + if (dark) 1 else 0]

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("look", Context.MODE_PRIVATE)

    fun load(ctx: Context) {
        night(ctx)
        val p = prefs(ctx)
        style = p.getInt("style", 0).coerceIn(0, 2); mode = p.getInt("mode", 0).coerceIn(0, 2)
    }
    fun night(ctx: Context) {
        night = ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES
    }
    fun set(ctx: Context, s: Int, m: Int) { style = s; mode = m; prefs(ctx).edit().putInt("style", s).putInt("mode", m).apply() }

    private fun c(v: Long) = v.toInt()
    private fun soft(dark: Boolean, glass: Boolean) =
        if (!dark) Palette(false, glass, false, c(0xFFE0E4ED), c(0xFFEFF2F7), c(0xFFE4E8F0), c(0xFFDDE2EC), c(0x1F4A5878), c(0xFF24272F), c(0xFF5F6779), c(0xFFC04410), c(0xFFFF6A2B),
            c(0xFF2F62C4), c(0xFF1E7D6B), c(0xFF8A5A00), c(0xFFC83222), c(0xFF1B7A45))
        else Palette(true, glass, false, c(0xFF21242B), c(0xFF2D313A), c(0xFF24272F), c(0xFF1B1E24), c(0x1AFFFFFF), c(0xFFECEFF5), c(0xFF9BA3B4), c(0xFFFF8A58), c(0xFFFF7033),
            c(0xFF8FB4FF), c(0xFF7FD8C0), c(0xFFFFC266), c(0xFFFF7868), c(0xFF5CD69A))
    private fun neon(dark: Boolean) =
        if (!dark) Palette(false, false, true, c(0xFFF3F6FF), c(0xFFFFFFFF), c(0xFFFAFBFF), c(0xFFDEE4F6), c(0x3300A8C4), c(0xFF141030), c(0xFF545A7E), c(0xFF00748C), c(0xFFC026D3),
            c(0xFF00748C), c(0xFF0A7A4E), c(0xFF925E00), c(0xFFC81E50), c(0xFF0A7A4E), c(0xFF00A8C4))
        else Palette(true, false, true, c(0xFF080518), c(0xFF110D2A), c(0xFF0D0A20), c(0xFF1E193A), c(0x3322D3EE), c(0xFFF2FBFF), c(0xFFA7B3D6), c(0xFF22E6F5), c(0xFFD946EF),
            c(0xFF22E6F5), c(0xFF5CFF9D), c(0xFFFFE45C), c(0xFFFF7A9C), c(0xFF5CFF9D), c(0xFF22D3EE))
    val ALL = listOf(soft(false, false), soft(true, false), soft(false, true), soft(true, true), neon(false), neon(true))
}

/** The colours of the look in use, for text and icons. */
object Tone {
    val bg get() = Color(Style.now.bg)
    val card get() = Color(Style.now.card1)
    val track get() = Color(Style.now.track)
    val stroke get() = Color(Style.now.stroke)
    val ink get() = Color(Style.now.text)
    val muted get() = Color(Style.now.muted)
    val accent get() = Color(Style.now.accent)
    val fill get() = Color(Style.now.fill)
    val onFill get() = Color.White
    val blue get() = Color(Style.now.blue)
    val green get() = Color(Style.now.green)
    val gold get() = Color(Style.now.gold)
    val hot get() = Color(Style.now.hot)
    val ok get() = Color(Style.now.ok)
    /** a paler accent, for what is only half there */
    val half get() = androidx.compose.ui.graphics.lerp(track, fill, if (Style.now.dark) 0.55f else 0.6f)
}
