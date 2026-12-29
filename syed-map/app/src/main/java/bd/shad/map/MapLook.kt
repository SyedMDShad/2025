package bd.shad.map

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shad.syed.core.Ico
import org.oscim.theme.StreamRenderTheme
import org.oscim.theme.ThemeFile

/** One of the drawn icons (core/Ico.kt). [q]: half its size. */
@Composable
fun Icn(kind: String, col: Color, q: Dp, modifier: Modifier = Modifier, lw: Dp = 1.9.dp, box: Dp = q * 2.4f) = Canvas(modifier.size(box)) {
    drawIntoCanvas { Ico.draw(it.nativeCanvas, kind, size.width / 2, size.height / 2, q.toPx(), col.toArgb(), lw.toPx()) }
}

/** The colours of the map itself: files in assets/theme made by data/make_vtm_theme.py. */
object MapTheme {
    const val STANDARD = 0; const val CLEAR = 1; const val DAY = 2; const val GREY = 3
    val NAMES = listOf("Standard", "Clear", "Day", "Grey")
    /** whether the map itself is dark: Day is always light */
    fun dark(colors: Int, look: Boolean) = look && colors != DAY
    fun file(colors: Int, look: Boolean) = "theme/" + (when (colors) { CLEAR -> "clear-"; GREY -> "grey-"; else -> "" }) + (if (dark(colors, look)) "dark" else "light") + ".xml"

    private val RIVER = Regex("<m e=\"way\" k=\"waterway\" v=\"river\\|canal\" zoom-min=\"11\"><text k=\"name\" size=\"12\" fill=\"(#\\w+)\" stroke=\"(#\\w+)\" stroke-width=\"3\" priority=\"15\"/></m>")
    private val LAKE = Regex("<m e=\"way\" k=\"natural\" v=\"water\" zoom-min=\"13\"><caption k=\"name\" size=\"12\"")
    /** names of rivers: larger, earlier, and before the names of small places */
    fun rivers(xml: String): String = xml.replace(RIVER) { m -> val (f, s) = m.destructured
        "<m e=\"way\" k=\"waterway\" v=\"river\" zoom-min=\"9\" zoom-max=\"11\"><text k=\"name\" size=\"14\" fill=\"$f\" stroke=\"$s\" stroke-width=\"3.5\" priority=\"3\" font-style=\"bold\"/></m>" +
            "<m e=\"way\" k=\"waterway\" v=\"river|canal\" zoom-min=\"12\"><text k=\"name\" size=\"17\" fill=\"$f\" stroke=\"$s\" stroke-width=\"3.5\" priority=\"3\" font-style=\"bold\"/></m>" }
        .replace(LAKE, "<m e=\"way\" k=\"natural\" v=\"water\" zoom-min=\"12\"><caption k=\"name\" size=\"15\"")

    fun make(colors: Int, look: Boolean, rivers: Boolean): ThemeFile {
        val x = MapApp.app.assets.open(file(colors, look)).use { it.readBytes().decodeToString() }
        return StreamRenderTheme("", (if (rivers) rivers(x) else x).byteInputStream())
    }
}

/** A sheet over the bottom of the map, with its title. The tabs are away while it is open. */
@Composable
fun BoxScope.Low(title: String, end: @Composable () -> Unit = {}, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BackHandler { close() }
    val s = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().floating(s, 16.dp).background(C.page).pointerInput(Unit) { detectTapGestures {} }.navigationBarsPadding().imePadding().padding(horizontal = 16.dp)) {
        Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp).size(49.dp, 5.dp).clip(RoundedCornerShape(3.dp)).background(C.line))
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
            end()
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
    }
}

/** The layers button: colours of the map, river names, bridges, pins. */
@Composable
fun BoxScope.LookPanel() = Low("Map look", { Box(Modifier.size(38.dp).glassy().raised(19.dp, 3.dp, C.fillMain).tap("Done") { Ui.sheet = "" }, contentAlignment = Alignment.Center) { Icn("check", C.onMain, 7.dp, lw = 2.3.dp) } }, { Ui.sheet = "" }) {
    val dark = LocalSoft.current.dark
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        MapTheme.NAMES.forEachIndexed { i, n ->
            val on = Store.mapColors == i
            Column(Modifier.weight(1f).semantics(true) { contentDescription = n + if (on) ", chosen" else "" }.tap { Store.chooseColors(i) }, horizontalAlignment = Alignment.CenterHorizontally) {
                val (a, b, c) = sample(i, dark)
                Canvas(Modifier.fillMaxWidth().height(76.dp).let { if (on) it.border(2.dp, C.main, RoundedCornerShape(20.dp)) else it }.padding(3.dp).clip(RoundedCornerShape(17.dp))) {
                    drawRect(a); val u = size.width / 86; fun p(x: Int, y: Int) = Offset(x * u, y.dp.toPx())
                    for ((s, t) in listOf(p(8, 56) to p(30, 44), p(30, 44) to p(55, 51), p(55, 51) to p(78, 37))) drawLine(b, s, t, 11.dp.toPx(), StrokeCap.Round)
                    for ((s, t) in listOf(p(8, 12) to p(36, 26), p(36, 26) to p(80, 14), p(36, 26) to p(46, 64))) drawLine(c, s, t, 3.4.dp.toPx(), StrokeCap.Round)
                }
                Text(n, Modifier.padding(top = 9.dp), fontSize = tight(13), fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, color = if (on) C.text else C.dim, maxLines = 1)
            }
        }
    }
    Card {
        Switch("wave", C.blue, "River names", "Bigger, on every river", Store.rivers) { Store.chooseRivers(it) }
        Thin()
        Switch("bridge", C.gold, "Bridges and ferries", "Touch one for its length and toll", Store.bridges) { Store.chooseBridges(it); Ui.marks() }
        Thin()
        val n = Store.saved.size
        Switch("spot", C.main, "My pins", if (n == 0) "None yet. Touch a place and save it" else "$n on the map", Store.showSaved) { Store.chooseShowSaved(it); Ui.marks() }
    }
}

private fun sample(i: Int, dark: Boolean) = when (i) {
    MapTheme.CLEAR -> if (dark) Triple(Color(0xFF080A0E), Color(0xFF0C406E), Color(0xFFFFAA3C)) else Triple(Color(0xFFFFFFFF), Color(0xFF7CC4F5), Color(0xFFE8650A))
    MapTheme.DAY -> Triple(Color(0xFFF7F5F0), Color(0xFFB4DCEB), Color(0xFFF6BC74))
    MapTheme.GREY -> if (dark) Triple(Color(0xFF1E2024), Color(0xFF30343C), Color(0xFF787C84)) else Triple(Color(0xFFF1F2F4), Color(0xFFCDD2DA), Color(0xFF9A9FA8))
    else -> if (dark) Triple(Color(0xFF12181B), Color(0xFF0B2B3B), Color(0xFF87602F)) else Triple(Color(0xFFF7F5F0), Color(0xFFB4DCEB), Color(0xFFF6BC74))
}

@Composable fun Thin(start: Dp = 36.dp) = Box(Modifier.padding(start = start, top = 6.dp, bottom = 6.dp).fillMaxWidth().height(1.dp).background(C.line.copy(alpha = 0.7f)))

@Composable
private fun Switch(icon: String, col: Color, title: String, below: String, on: Boolean, change: (Boolean) -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    Icn(icon, col, 10.dp, lw = 2.dp); Spacer(Modifier.width(12.dp)); SwitchLine(title, below, on, change)
}

/** two to four choices in one groove */
@Composable
fun Segments(names: List<String>, at: Int, modifier: Modifier = Modifier, pick: (Int) -> Unit) = Row(modifier.fillMaxWidth().height(44.dp).hollow(22.dp).padding(4.dp)) {
    names.forEachIndexed { i, n -> Box(Modifier.weight(1f).fillMaxHeight().let { if (i == at) it.raised(18.dp, 2.5.dp, if (LocalSoft.current.neon) C.fillMain else null) else it.clip(RoundedCornerShape(18.dp)) }.tap { pick(i) }, contentAlignment = Alignment.Center) {
        Text(n, fontSize = tight(14), fontWeight = FontWeight.SemiBold, color = if (i == at) (if (LocalSoft.current.neon) C.onMain else C.text) else C.dim, maxLines = 1) } }
}

/** small words in the middle under everything */
@Composable fun Foot(text: String, modifier: Modifier = Modifier) = Text(text, modifier.fillMaxWidth().padding(horizontal = 10.dp), fontSize = 12.sp, lineHeight = 17.sp, color = C.dim, textAlign = TextAlign.Center)
