package bd.shad.cam

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import bd.shad.look.OnVideo
import bd.shad.look.VideoBars
import java.io.File

/** Plays a clip on this phone, or a clip on a camera phone over the Wi-Fi. */
@Composable
fun PlayerScreen(file: File?, camId: String?, name: String?, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val cam = camId?.let { id -> Data.cams.firstOrNull { it.id == id } }
    var err by remember { mutableStateOf("") }
    val title = file?.name ?: name ?: ""
    val parsed = remember(title) { Clips.parse(File(title)) }
    VideoBars()
    OnVideo { Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(factory = { c ->
            VideoView(c).apply {
                val mc = MediaController(c)
                mc.setAnchorView(this)
                setMediaController(mc)
                setOnErrorListener { _, _, _ -> err = "This clip could not be played."; true }
                setOnPreparedListener { it.start(); mc.show(3000) }
                if (file != null) setVideoPath(file.path)
                else if (cam != null && name != null) setVideoURI(Uri.parse(LocalProxy.url(cam, "/clip/" + Uri.encode(name))))
            }
        }, modifier = Modifier.align(Alignment.Center).fillMaxWidth(), onRelease = { it.stopPlayback() })
        Row(Modifier.align(Alignment.TopStart).fillMaxWidth().statusBarsPadding().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassCircleButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(parsed?.mode?.short ?: "Clip", color = Platinum, style = MaterialTheme.typography.titleMedium)
                if (parsed != null) Text("${Fmt.day(parsed.start)} · ${Fmt.clockSec(parsed.start)}", color = Steel, style = MaterialTheme.typography.bodySmall)
            }
            if (file != null) GlassCircleButton(Icons.Filled.Share, "Share", { shareClip(ctx, file) })
        }
        if (err.isNotEmpty()) Text(err, color = RecRed, modifier = Modifier.align(Alignment.Center))
    } }
}
