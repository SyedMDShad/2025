package bd.shad.cctv

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bd.shad.look.raised

/** One camera on the page "Cameras": a fresh picture every few seconds. A tap opens it live, a long press names or hides it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CamTile(site: Site, ep: Endpoint, cam: Cam, modifier: Modifier) {
    val snaps = rememberSnaps(site, ep, cam.ch, if (ep.remote) 4000 else 1500)
    var menu by remember { mutableStateOf(false) }
    val ok = snaps.bmp != null
    Box(modifier.aspectRatio(16f / 9f).raised(18.dp, 4.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF1B1F27))
        .combinedClickable(onClick = { Nav.go(Page.Live(site.serial, cam.ch)) }, onLongClick = { menu = true })) {
        SnapView(snaps, Modifier.fillMaxSize())
        if (!ok && snaps.error != null) Column(Modifier.align(Alignment.Center).padding(bottom = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.VideocamOff, null, tint = Color(0xB3FFFFFF), modifier = Modifier.size(22.dp))
            Text(snaps.error ?: "", color = Color(0xB3FFFFFF), fontSize = 11.sp, lineHeight = 13.sp, maxLines = 1)
        }
        else if (!ok) CircularProgressIndicator(Modifier.size(22.dp).align(Alignment.Center), color = Color(0xB3FFFFFF), strokeWidth = 2.dp)
        Box(Modifier.align(Alignment.TopEnd).padding(11.dp).size(8.dp).clip(CircleShape).background(if (ok && snaps.error == null) Color(0xFF5CE696) else Color(0x80FFFFFF)))
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000)))).padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 8.dp)) {
            Text(site.camName(cam.ch), color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    if (menu) CamMenu(site, cam.ch) { menu = false }
}
