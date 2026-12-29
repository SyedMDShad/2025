package bd.shad.look

import android.os.Build
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class TabItem(val name: String, val icon: ImageVector, val count: Int = 0)

/** Room to leave under a page that has the tab bar over it. */
val TabSpace = 104.dp

/** Keeps a picture of the page, so the glass bar can show it blurred. */
class Backdrop(val layer: GraphicsLayer) { internal var tick by mutableIntStateOf(0) }

@Composable fun rememberBackdrop(): Backdrop { val l = rememberGraphicsLayer(); return remember(l) { Backdrop(l) } }
fun glassHere() = Style.now.glass && Build.VERSION.SDK_INT >= 31

/** Goes on the page behind the bar. It has a layer of its own, so drawing the bar never draws the page again. */
fun Modifier.behindGlass(b: Backdrop): Modifier = if (!glassHere()) this else graphicsLayer().drawWithContent {
    b.layer.record { this@drawWithContent.drawContent() }
    drawLayer(b.layer)
    b.tick++
}

/** The floating bar at the bottom. */
@Composable
fun TabBar(items: List<TabItem>, sel: Int, back: Backdrop, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    val glass = glassHere(); val neon = Style.now.neon
    val base = modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 10.dp).fillMaxWidth().height(62.dp)
    BoxWithConstraints(if (glass) base.graphicsLayer().frost(back) else base.raised(31.dp, 5.dp)) {
        if (!glass && !neon) Box(Modifier.fillMaxSize().padding(3.5.dp).well(27.5.dp, 3.2.dp))
        val u = (maxWidth - 10.dp) / items.size
        val x by animateDpAsState(6.dp + u * sel, spring(0.8f, 420f), label = "tab")
        val pill = Modifier.offset(x = x, y = 6.dp).width(u - 2.dp).height(50.dp)
        if (glass) Box(pill.drawBehind { drawRoundRect(Color.White.copy(alpha = if (Style.now.dark) 0.16f else 0.6f), cornerRadius = CornerRadius(25.dp.toPx())) })
        else Box(pill.raised(25.dp, 2.5.dp, if (neon) Tone.fill else Color.Unspecified))
        Row(Modifier.fillMaxSize().padding(horizontal = 5.dp)) {
            items.forEachIndexed { i, t ->
                val on = i == sel; val c = if (on) (if (neon) Color.White else Tone.accent) else if (glass) Tone.ink.copy(alpha = 0.8f) else Tone.muted
                Column(Modifier.weight(1f).fillMaxHeight().tap(Role.Tab) { onPick(i) }.semantics { contentDescription = t.name },
                    Arrangement.Center, Alignment.CenterHorizontally) {
                    Box {
                        Icon(t.icon, null, tint = c, modifier = Modifier.size(22.dp))
                        if (t.count > 0) Box(Modifier.align(Alignment.TopEnd).offset(x = 12.dp, y = (-4).dp).size(16.dp).drawBehind { drawCircle(if (neon && on) Color(0x55000000) else Tone.fill) }, contentAlignment = Alignment.Center) {
                            Text(if (t.count > 9) "9+" else "${t.count}", color = Color.White, fontSize = 9.sp, lineHeight = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    val k = LocalDensity.current.fontScale.let { if (it > 1.1f) 1.1f / it else 1f } // the bar does not grow with very big letters
                    Text(t.name, color = c, fontSize = 11.5.sp * k, lineHeight = 15.sp * k, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}

/** Glass that shows the page behind it, blurred, with a bright rim. */
@Composable
private fun Modifier.frost(back: Backdrop): Modifier {
    val blur = rememberGraphicsLayer()
    var at by remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { at = it.positionInRoot() }.drawBehind {
        back.tick // the page behind was drawn again
        val dark = Style.now.dark; val r = CornerRadius(size.height / 2)
        for (k in 5 downTo 1) drawRoundRect(Color(if (dark) 0xFF000000 else 0xFF465473).copy(alpha = if (dark) 0.07f else 0.035f), Offset(-k * 1.6.dp.toPx(), 3.dp.toPx()),
            Size(size.width + k * 3.2.dp.toPx(), size.height + k * 1.4.dp.toPx()), CornerRadius(size.height / 2 + k * 1.6.dp.toPx()))
        val shape = Path().apply { addRoundRect(RoundRect(size.toRect(), r)) }
        blur.renderEffect = BlurEffect(9.dp.toPx(), 9.dp.toPx(), TileMode.Clamp)
        blur.record(size = IntSize(size.width.toInt(), size.height.toInt())) { drawRect(Tone.bg); translate(-at.x, -at.y) { drawLayer(back.layer) } }
        clipPath(shape) {
            drawLayer(blur)
            drawRect(if (dark) Color(0xB8222630) else Color(0xC7FFFFFF)) // enough to read the names over a bright or a dark picture
            drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) 0.10f else 0.35f), Color.Transparent), endY = size.height * 0.55f))
        }
        val w = 1.dp.toPx()
        drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) 0.45f else 0.95f), Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = if (dark) 0.3f else 0.7f))),
            Offset(w / 2, w / 2), Size(size.width - w, size.height - w), r, style = Stroke(w))
    }
}
