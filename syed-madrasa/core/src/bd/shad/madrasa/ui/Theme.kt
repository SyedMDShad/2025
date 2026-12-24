package bd.shad.madrasa.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Lapis and brass on warm paper: the colours of an old Quran binding. The pointed arch of a mihrab is the one
 * shape that belongs to this app; it holds every person and every tool.
 */
@Immutable
class Pal(val dark: Boolean, val bg: Color, val card: Color, val sunk: Color, val line: Color, val ink: Color, val soft: Color,
          val lapis: Color, val lapisText: Color, val hero: Color, val onHero: Color, val brass: Color, val brassText: Color, val brassSoft: Color, val lapisSoft: Color,
          val good: Color, val bad: Color, val warn: Color)

val Day = Pal(false, bg = Color(0xFFF7F2E8), card = Color(0xFFFFFDF8), sunk = Color(0xFFEFE8D9), line = Color(0xFFE5DCCA), ink = Color(0xFF1A2138), soft = Color(0xFF5E6478),
    lapis = Color(0xFF22407F), lapisText = Color(0xFF22407F), hero = Color(0xFF1B3266), onHero = Color(0xFFFBF5E6), brass = Color(0xFFC39238), brassText = Color(0xFF80590F), brassSoft = Color(0xFFF4E6C8), lapisSoft = Color(0xFFE3E8F3),
    good = Color(0xFF256B4B), bad = Color(0xFFA83A28), warn = Color(0xFF8A5A0B))
val Night = Pal(true, bg = Color(0xFF0D1322), card = Color(0xFF172037), sunk = Color(0xFF222D49), line = Color(0xFF2B3757), ink = Color(0xFFF2ECDD), soft = Color(0xFFA9B1C7),
    lapis = Color(0xFF3F64B5), lapisText = Color(0xFFA9C0F5), hero = Color(0xFF182B58), onHero = Color(0xFFFBF5E6), brass = Color(0xFFD9A94C), brassText = Color(0xFFE6BF72), brassSoft = Color(0xFF3A3220), lapisSoft = Color(0xFF223258),
    good = Color(0xFF79C9A1), bad = Color(0xFFF0927F), warn = Color(0xFFE6BF72))

val LocalPal = staticCompositionLocalOf { Day }
val C: Pal @Composable get() = LocalPal.current

object T {
    private const val NUM = "tnum"
    val display get() = TextStyle(fontFamily = P.serif, fontWeight = FontWeight.SemiBold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.4).sp)
    val title get() = TextStyle(fontFamily = P.serif, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp)
    val figure get() = TextStyle(fontFamily = P.serif, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 30.sp)
    val head get() = TextStyle(fontFamily = P.sans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp)
    val body get() = TextStyle(fontFamily = P.sans, fontSize = 16.sp, lineHeight = 23.sp)
    val small get() = TextStyle(fontFamily = P.sans, fontSize = 14.sp, lineHeight = 20.sp, fontFeatureSettings = NUM)
    val label get() = TextStyle(fontFamily = P.sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 19.sp)
    val tiny get() = TextStyle(fontFamily = P.sans, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp)
    val money get() = TextStyle(fontFamily = P.sans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp, fontFeatureSettings = NUM)
}

@Composable
fun MadrasaTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val c = if (dark) Night else Day
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(primary = c.lapisText, onPrimary = if (dark) c.bg else Color.White, background = c.bg, surface = c.card, onSurface = c.ink, onBackground = c.ink,
        onSurfaceVariant = c.soft, outline = c.line, surfaceVariant = c.sunk, error = c.bad)
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalPal provides c, LocalContentColor provides c.ink, LocalTextStyle provides T.body, content = content)
    }
}

/** A pointed arch on a straight base. */
val Arch = GenericShape { s, _ ->
    val w = s.width; val h = s.height; val r = w * 0.16f; val spring = h * 0.46f
    moveTo(0f, spring)
    cubicTo(0f, h * 0.20f, w * 0.26f, h * 0.10f, w * 0.5f, 0f)
    cubicTo(w * 0.74f, h * 0.10f, w, h * 0.20f, w, spring)
    lineTo(w, h - r); quadraticBezierTo(w, h, w - r, h)
    lineTo(r, h); quadraticBezierTo(0f, h, 0f, h - r); close()
}

/** Eight-pointed stars and the crosses between them, as on old tiles; drawn faintly behind the top of the home page. */
fun DrawScope.tiles(color: Color, cell: Float) {
    val st = Stroke(width = 1.dp.toPx()); val k = cell * 0.5f
    var y = -cell * 0.25f; var row = 0
    while (y < size.height + cell) {
        var x = -cell * 0.1f
        while (x < size.width + cell) {
            val p = Path()
            for (i in 0 until 16) {
                val a = Math.PI / 8 * i - Math.PI / 2; val r = if (i % 2 == 0) k else k * 0.765f
                val o = Offset(x + (Math.cos(a) * r).toFloat(), y + (Math.sin(a) * r).toFloat()); if (i == 0) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y)
            }
            p.close(); drawPath(p, color, style = st)
            val q = k * 0.32f; val d = Path().apply { moveTo(x, y - q); lineTo(x + q, y); lineTo(x, y + q); lineTo(x - q, y); close() }
            drawPath(d, color, style = st)
            x += cell
        }
        y += cell; row++
    }
}
val Size.short get() = minOf(width, height)
