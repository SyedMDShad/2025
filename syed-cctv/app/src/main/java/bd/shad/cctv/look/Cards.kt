package bd.shad.cctv

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bd.shad.look.inkHere
import bd.shad.look.raised
import bd.shad.look.well

/** A card. */
@Composable
fun Glass(modifier: Modifier = Modifier, radius: Int = 24, pad: Int = 18, onClick: (() -> Unit)? = null,
          content: @Composable ColumnScope.() -> Unit) {
    var m = modifier.raised(radius.dp, 5.dp)
    if (onClick != null) m = m.clip(RoundedCornerShape(radius.dp)).clickable(onClick = onClick)
    Column(m.padding(pad.dp), content = content)
}

@Composable
fun TopBar(title: String, sub: String? = null, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f).heightIn(min = 42.dp), verticalArrangement = Arrangement.Center) {
            Text(title, color = Ink, fontSize = 23.sp, lineHeight = 28.sp, letterSpacing = (-0.3).sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, color = InkSoft, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

/** A small sign with a coloured dot. */
@Composable
fun Chip(text: String, color: Color, modifier: Modifier = Modifier, dot: Boolean = true) {
    Row(modifier.raised(15.dp, 2.4.dp).padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        if (dot) { Box(Modifier.size(8.dp).clip(CircleShape).background(color)); Spacer(Modifier.width(7.dp)) }
        Text(text, color = if (dot) inkHere() else color, fontSize = 12.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, color = InkSoft, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = modifier.padding(start = 6.dp, top = 22.dp, bottom = 10.dp))
}

@Composable
fun InfoLine(text: String, color: Color = InkSoft) {
    Text(text, color = color, fontSize = 13.5.sp, lineHeight = 19.sp)
}

/** An icon in its small round place. */
@Composable
fun IconSpot(icon: ImageVector, tint: Color = Lime, size: Int = 38) {
    Box(Modifier.size(size.dp).well((size / 2).dp, 2.6.dp), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size((size * 0.52f).dp))
    }
}

/** One line of a card: icon, name, a few words, and what stands at its end (an arrow when it opens something). */
@Composable
fun RowItem(icon: ImageVector, title: String, sub: String? = null, tint: Color = Lime, onClick: (() -> Unit)? = null,
            trailing: @Composable (() -> Unit)? = null) {
    var m = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
    if (onClick != null) m = m.clickable(onClick = onClick)
    Row(m.padding(vertical = 10.dp, horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconSpot(icon, tint)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Ink, fontSize = 14.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, color = InkSoft, fontSize = 12.5.sp, lineHeight = 17.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
        }
        if (trailing != null) { Spacer(Modifier.width(10.dp)); trailing() }
        else if (onClick != null) Icon(Icons.Rounded.ChevronRight, null, tint = InkSoft, modifier = Modifier.size(22.dp))
    }
}

/** A name, a few words, and a switch. */
@Composable
fun SwitchRow(title: String, sub: String? = null, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Ink, fontSize = 14.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold)
            if (sub != null) Text(sub, color = InkSoft, fontSize = 12.5.sp, lineHeight = 17.sp)
        }
        Spacer(Modifier.width(12.dp))
        bd.shad.look.SoftSwitch(on, onChange = onChange)
    }
}

@Composable
fun Gap(h: Int = 12) = Spacer(Modifier.height(h.dp))
