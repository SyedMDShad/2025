package bd.shad.look

import android.graphics.RectF
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** True over a video: buttons there are plain dark glass, because soft shadows need the app's own background. */
val LocalOnVideo = compositionLocalOf { false }

/** Something that can be pressed, or a card. [fill]: a filled button. */
fun Modifier.raised(r: Dp = 24.dp, deep: Dp = 5.dp, fill: Color = Color.Unspecified): Modifier = composed {
    val flat = LocalOnVideo.current
    drawBehind {
        if (flat) { drawRoundRect(if (fill == Color.Unspecified) Color(0x8014161B) else fill, cornerRadius = CornerRadius(r.toPx())); return@drawBehind }
        val l = Style.now
        drawIntoCanvas { Soft.up(it.nativeCanvas, RectF(0f, 0f, size.width, size.height), r.toPx(), deep.toPx(), l, if (fill == Color.Unspecified) 0 else fill.toArgb()) }
    }
}

/** Something that holds other things: a row of choices, a line of progress, a small place for an icon. */
fun Modifier.well(r: Dp = 20.dp, deep: Dp = 3.dp): Modifier = composed {
    val flat = LocalOnVideo.current
    drawBehind {
        if (flat) { drawRoundRect(Color(0x6614161B), cornerRadius = CornerRadius(r.toPx())); return@drawBehind }
        val l = Style.now
        drawIntoCanvas { Soft.well(it.nativeCanvas, RectF(0f, 0f, size.width, size.height), r.toPx(), deep.toPx(), l) }
    }
}

/** Text on a surface: white over a video, else the ink of the look. */
@Composable fun inkHere() = if (LocalOnVideo.current) Color.White else Tone.ink

/** Everything inside lies over a video. */
@Composable fun OnVideo(content: @Composable () -> Unit) = androidx.compose.runtime.CompositionLocalProvider(LocalOnVideo provides true, content = content)
