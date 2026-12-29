package bd.shad.cctv

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Gets the way to a recorder for a page, waiting if needed. */
@Composable
fun rememberEndpoint(serial: String): Pair<Endpoint?, Boolean> {
    val ctx = LocalContext.current
    var ep by remember { mutableStateOf(Nav.reach[serial]?.ep) }
    var busy by remember { mutableStateOf(ep == null) }
    LaunchedEffect(serial) {
        if (ep == null) {
            busy = true
            ep = withContext(Dispatchers.IO) { runCatching { Conn.resolve(ctx, serial) }.getOrNull() }
            busy = false
            Nav.reach[serial] = Reach(ep, false)
        }
    }
    return ep to busy
}

@Composable
fun KeepScreenOn() {
    val v = LocalView.current
    DisposableEffect(Unit) { v.keepScreenOn = true; onDispose { v.keepScreenOn = false } }
}

@Composable
fun LiveScreen(serial: String, ch: Int) {
    val site = Store.site(serial) ?: run { Nav.back(); return }
    KeepScreenOn()
    val (ep, busy) = rememberEndpoint(serial)
    var hd by remember { mutableStateOf(false) }
    val url = ep?.let { Conn.liveUrl(site, it, ch, hd) }
    val p = rememberRtsp(url, ep)
    val land = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        VideoView(p, Modifier.fillMaxSize(), zoom = true)
        // If the video stream fails, keep showing fresh pictures so the camera is still visible.
        if (ep != null && p?.error != null) SnapView(rememberSnaps(site, ep, ch, if (ep.remote) 2000 else 800, 1600), Modifier.fillMaxSize(), crop = false)
        when {
            busy -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Lime)
            ep == null -> Text("Can't reach ${site.name} right now", color = Color(0xD9FFFFFF), modifier = Modifier.align(Alignment.Center))
            p?.error != null -> Column(Modifier.align(Alignment.BottomCenter).padding(bottom = if (land) 16.dp else 150.dp).padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Video: ${p.error}. Showing pictures instead.", color = Color(0xD9FFFFFF), fontSize = 13.sp,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0x99000000)).padding(horizontal = 10.dp, vertical = 6.dp))
                Gap(8)
                GhostButton("Try video again", icon = Icons.Rounded.Refresh) { p.retry() }
            }
            p?.playing != true -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Lime)
        }
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", { Nav.back() })
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(site.camName(ch), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(site.name + if (ep?.remote == true) " · remote" else "", color = Color(0xD9FFFFFF), fontSize = 12.sp, maxLines = 1)
            }
            Row(Modifier.clip(RoundedCornerShape(50)).background(Color(0x66000000)).padding(3.dp)) {
                for ((label, v) in listOf("SD" to false, "HD" to true)) {
                    Box(Modifier.clip(RoundedCornerShape(50)).background(if (hd == v) Lime else Color.Transparent)
                        .clickable { hd = v }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Text(label, color = if (hd == v) Night else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        if (!land) {
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(16.dp)) {
                InfoLine("Pinch to zoom, double-tap to reset.", Color(0x99FFFFFF))
                Gap(10)
                SignalButton("Playback and download", Modifier.fillMaxWidth(), icon = Icons.Rounded.History) { Nav.go(Page.Playback(serial, ch)) }
            }
        }
    }
}
