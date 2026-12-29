package bd.shad.cctv

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CamTile(site: Site, ep: Endpoint, cam: Cam, modifier: Modifier) {
    val snaps = rememberSnaps(site, ep, cam.ch, if (ep.remote) 4000 else 1500)
    var menu by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(18.dp)
    val ok = snaps.bmp != null
    Column(modifier) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(shape).background(Color(0xFF0B0F1A))
            .combinedClickable(onClick = { Nav.go(Page.Live(site.serial, cam.ch)) }, onLongClick = { menu = true })) {
            SnapView(snaps, Modifier.fillMaxSize())
            if (!ok && snaps.error != null) {
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.VideocamOff, null, tint = InkSoft, modifier = Modifier.size(22.dp))
                    Text(snaps.error ?: "", color = InkSoft, fontSize = 11.sp)
                }
            } else if (!ok) {
                CircularProgressIndicator(Modifier.size(22.dp).align(Alignment.Center), color = Lime, strokeWidth = 2.dp)
            }
            Row(Modifier.align(Alignment.TopStart).padding(8.dp).clip(RoundedCornerShape(50))
                .background(Color(0x99000000)).padding(horizontal = 7.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(if (ok && snaps.error == null) LiveRed else InkDim))
                Spacer(Modifier.width(4.dp))
                Text("LIVE", color = Ink, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB0000000)))).padding(horizontal = 9.dp, vertical = 6.dp)) {
                Text(site.camName(cam.ch), color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    if (menu) CamMenu(site, cam.ch) { menu = false }
}

private fun Modifier.matchParentSizeFix(): Modifier = this.fillMaxSize()
