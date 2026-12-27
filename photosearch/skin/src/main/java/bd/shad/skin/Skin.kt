package bd.shad.skin

import android.app.Activity
import android.content.Context
import android.content.res.AssetManager
import android.graphics.Canvas
import android.graphics.RectF
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.core.view.WindowCompat

/**
 * The look of Gallery for the parts that are made with Compose (Cloud, Text to voice). The app gives it in [ask]; null = the part keeps
 * its own colours. The surfaces are drawn by the app itself, so they are the same in every part.
 */
class Skin(val dark: Boolean, val bg1: Int, val bg2: Int, val solid: Int, text: Int, muted: Int, accent: Int, fill: Int, onFill: Int, track: Int, line: Int,
    c1: Int, c2: Int, c3: Int, c4: Int, good: Int, bad: Int, /** where the font Inter lies; null = the font of the phone */ inter: AssetManager?,
    /** a raised surface: place, corner, height of the shadow, colour (0 = that of the cards) */
    private val up: (Canvas, RectF, Float, Float, Int) -> Unit,
    /** a pressed-in surface */
    private val well: (Canvas, RectF, Float, Float) -> Unit) {
    val text = Color(text); val muted = Color(muted); val accent = Color(accent); val fill = Color(fill); val onFill = Color(onFill); val track = Color(track); val line = Color(line); val card = Color(solid)
    val c1 = Color(c1); val c2 = Color(c2); val c3 = Color(c3); val c4 = Color(c4); val good = Color(good); val bad = Color(bad)
    val font: FontFamily = inter?.let { a -> FontFamily(Font("inter/Regular.ttf", a, FontWeight.Normal), Font("inter/Medium.ttf", a, FontWeight.Medium), Font("inter/SemiBold.ttf", a, FontWeight.SemiBold)) } ?: FontFamily.SansSerif
    fun raise(s: DrawScope, r: Dp, deep: Dp, fill: Color?) = with(s) { drawIntoCanvas { up(it.nativeCanvas, RectF(0f, 0f, size.width, size.height), r.toPx(), deep.toPx(), if (fill == null) 0 else android.graphics.Color.argb((fill.alpha * 255).toInt(), (fill.red * 255).toInt(), (fill.green * 255).toInt(), (fill.blue * 255).toInt())) } }
    fun sink(s: DrawScope, r: Dp, deep: Dp) = with(s) { drawIntoCanvas { well(it.nativeCanvas, RectF(0f, 0f, size.width, size.height), r.toPx(), deep.toPx()) } }
    val back: Brush get() = object : androidx.compose.ui.graphics.ShaderBrush() { override fun createShader(size: androidx.compose.ui.geometry.Size) = android.graphics.LinearGradient(0f, 0f, size.width * 0.3f, size.height, bg1, bg2, android.graphics.Shader.TileMode.CLAMP) }
    companion object {
        var ask: ((Context) -> Skin?)? = null
        /** what the open page wears */
        var now by mutableStateOf<Skin?>(null); private set
        /** to be called where a part begins; it follows the phone when it turns light or dark */
        @Composable fun wear(): Skin? { val c = LocalContext.current; val ui = LocalConfiguration.current.uiMode; val s = remember(ui) { ask?.invoke(c) }; if (now !== s) now = s
            // dark signs of the phone on a light page, whatever the phone itself wears
            if (s != null) SideEffect { val w = (c as? Activity)?.window; if (w != null) WindowCompat.getInsetsController(w, w.decorView).apply { isAppearanceLightStatusBars = !s.dark; isAppearanceLightNavigationBars = !s.dark } }
            return s }
    }
}

fun Modifier.raised(s: Skin, r: Dp, deep: Dp, fill: Color? = null) = drawBehind { s.raise(this, r, deep, fill) }
fun Modifier.sunk(s: Skin, r: Dp, deep: Dp) = drawBehind { s.sink(this, r, deep) }
/** a touch makes it a little smaller, without a grey flash that would show square edges */
fun Modifier.press(on: Boolean = true, act: () -> Unit) = composed { val i = remember { MutableInteractionSource() }; val down by i.collectIsPressedAsState(); scale(if (down) 0.97f else 1f).clickable(i, null, enabled = on, onClick = act) }
