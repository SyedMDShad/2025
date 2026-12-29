package bd.shad.look

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A press without the grey flash of the phone. */
@Composable
fun Modifier.tap(role: Role? = null, onClick: () -> Unit): Modifier =
    clickable(remember { MutableInteractionSource() }, null, role = role, onClick = onClick)

/** A few choices side by side; the chosen one is a raised pill that slides over. */
@Composable
fun Segments(items: List<String>, sel: Int, modifier: Modifier = Modifier, height: Dp = 42.dp, size: TextUnit = 13.5.sp, onPick: (Int) -> Unit) {
    BoxWithConstraints(modifier.height(height).well(height / 2, 3.dp)) {
        val u = (maxWidth - 8.dp) / items.size
        val x by animateDpAsState(4.dp + u * sel.coerceAtLeast(0), spring(0.8f, 500f), label = "seg")
        val video = LocalOnVideo.current
        val lit = Style.now.neon || video
        if (sel >= 0) Box(Modifier.offset(x = x, y = 4.dp).width(u).height(height - 8.dp).raised(height / 2, 2.5.dp, if (lit) Tone.fill else androidx.compose.ui.graphics.Color.Unspecified))
        Row(Modifier.fillMaxSize().padding(horizontal = 4.dp)) {
            items.forEachIndexed { i, t ->
                val on = i == sel
                Box(Modifier.weight(1f).fillMaxHeight().tap(Role.RadioButton) { onPick(i) }, contentAlignment = Alignment.Center) {
                    Text(t, color = if (on) (if (lit) Tone.onFill else Tone.ink) else if (video) androidx.compose.ui.graphics.Color(0xD9FFFFFF) else Tone.muted,
                        fontSize = size, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** On and off. */
@Composable
fun SoftSwitch(on: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    val x by animateDpAsState(if (on) 26.dp else 4.dp, spring(0.75f, 600f), label = "switch")
    Box(modifier.width(52.dp).height(30.dp).well(15.dp, 3.dp).tap(Role.Switch) { onChange(!on) }.semantics { contentDescription = if (on) "On" else "Off" }) {
        Box(Modifier.offset(x = x, y = 4.dp).size(22.dp).raised(11.dp, 2.dp, if (on) Tone.fill else androidx.compose.ui.graphics.Color.Unspecified))
    }
}

/** A round tick box. */
@Composable
fun Tick(on: Boolean, modifier: Modifier = Modifier) {
    if (on) Box(modifier.size(22.dp).raised(11.dp, 1.6.dp, Tone.fill), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Check, "Chosen", tint = Tone.onFill, modifier = Modifier.size(15.dp)) }
    else Box(modifier.size(22.dp).well(11.dp, 2.dp).semantics { contentDescription = "Not chosen" })
}

/** A choice that stands alone, such as one camera out of many. */
@Composable
fun Choice(text: String, on: Boolean, modifier: Modifier = Modifier, height: Dp = 42.dp, sub: String = "", dim: Boolean = false, onClick: () -> Unit) {
    Box(modifier.height(height).raised(15.dp, 3.dp, if (on) Tone.fill else androidx.compose.ui.graphics.Color.Unspecified).clip(RoundedCornerShape(15.dp)).clickable(onClick = onClick)
        .padding(horizontal = 7.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text, color = if (on) Tone.onFill else if (dim) Tone.muted else Tone.ink, fontSize = 14.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub.isNotEmpty()) Text(sub, color = if (on) Tone.onFill else Tone.muted, fontSize = 10.5.sp, lineHeight = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** How far something is, 0 to 1. */
@Composable
fun Line(v: Float, modifier: Modifier = Modifier, color: androidx.compose.ui.graphics.Color = Tone.fill) {
    val a by animateFloatAsState(v.coerceIn(0f, 1f), label = "line")
    Box(modifier.fillMaxWidth().height(14.dp).well(7.dp, 2.5.dp).padding(3.dp)) {
        Box(Modifier.fillMaxWidth(a).fillMaxHeight().clip(CircleShape).background(color))
    }
}
