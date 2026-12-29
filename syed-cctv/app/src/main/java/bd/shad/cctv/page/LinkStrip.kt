package bd.shad.cctv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bd.shad.look.Tone

/** The way from this phone over the sharing phone to the recorder, as a small picture: green = joined, gold = joining. */
@Composable
internal fun LinkStrip(site: Site, r: Reach?) {
    val c = when { r?.ep != null -> Tone.ok; r == null || r.busy -> Tone.gold; else -> Tone.track }
    val phone = Store.links.firstOrNull { site.serial in it.serials }?.name ?: "Sharing phone"
    Glass(Modifier.fillMaxWidth(), radius = 22, pad = 12) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Stop(Icons.Outlined.PhoneAndroid, "This phone"); Bar(c)
            Stop(Icons.Outlined.PhoneAndroid, phone); Bar(c)
            Stop(Icons.Outlined.Dns, "Recorder")
        }
        if (r?.ep != null) Text(if (r.server) "Linked over the free server, sealed" else "Linked phone to phone", color = InkSoft, fontSize = 12.sp, lineHeight = 16.sp,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
    }
}

@Composable
private fun RowScope.Bar(c: Color) { Box(Modifier.weight(0.5f).padding(top = 17.dp).height(4.dp).clip(CircleShape).background(c)) }

@Composable
private fun RowScope.Stop(icon: ImageVector, name: String) {
    Column(Modifier.weight(1.15f), horizontalAlignment = Alignment.CenterHorizontally) {
        IconSpot(icon)
        Gap(6)
        Text(name, color = Ink, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}
