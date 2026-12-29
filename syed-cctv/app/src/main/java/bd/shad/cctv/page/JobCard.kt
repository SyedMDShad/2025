package bd.shad.cctv

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val JT = java.time.format.DateTimeFormatter.ofPattern("d MMM, h:mm a", java.util.Locale.US)

private val JE = java.time.format.DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.US)

@Composable
internal fun JobCard(j: Job, ctx: android.content.Context) {
    Glass(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${j.siteName} · ${j.camName}", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text("${JT.format(j.fromT)} to ${JE.format(j.toT)}", color = InkSoft, fontSize = 13.sp)
            }
            when (j.state) {
                "done" -> Chip("Saved", Lime)
                "fail" -> Chip("Failed", LiveRed)
                "run" -> Chip("Downloading", Cyan)
                "convert" -> Chip("Saving", Cyan)
                "pause" -> Chip("Paused", Amber)
                else -> Chip("Waiting", InkDim)
            }
        }
        when (j.state) {
            "run", "wait" -> {
                Gap(10)
                if (j.state == "wait") InfoLine("Waiting for the downloads before it")
                else if (j.info.isNotEmpty()) {
                    if (j.progress > 0f) LinearProgressIndicator(progress = { j.progress.coerceIn(0f, 1f) }, Modifier.fillMaxWidth(), color = Lime)
                    else LinearProgressIndicator(Modifier.fillMaxWidth(), color = Lime)
                    Gap(6)
                    InfoLine(j.info + if (j.bytes > 0) " · " + DownloadService.mb(j.bytes) else "")
                } else {
                    if (j.total > 0) LinearProgressIndicator(progress = { (j.bytes.toFloat() / j.total).coerceIn(0f, 1f) }, Modifier.fillMaxWidth(), color = Lime)
                    else LinearProgressIndicator(Modifier.fillMaxWidth(), color = Lime)
                    Gap(6)
                    InfoLine(DownloadService.mb(j.bytes) + if (j.total > 0) " of " + DownloadService.mb(j.total) else "")
                }
                Gap(10)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton("Pause", Modifier.weight(1f), Icons.Rounded.Pause) { Downloads.pause(j.id) }
                    GhostButton("Cancel", Modifier.weight(1f), Icons.Rounded.Close, color = InkSoft) { Downloads.remove(j.id) }
                }
            }
            "pause" -> {
                Gap(6); InfoLine("Paused. Resume starts this clip again from its beginning.", InkSoft); Gap(10)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton("Resume", Modifier.weight(1f), Icons.Rounded.PlayArrow) { Downloads.resume(j.id, ctx) }
                    GhostButton("Cancel", Modifier.weight(1f), Icons.Rounded.Close, color = InkSoft) { Downloads.remove(j.id) }
                }
            }
            "convert" -> { Gap(10); LinearProgressIndicator(progress = { j.progress.coerceIn(0f, 1f) }, Modifier.fillMaxWidth(), color = Cyan) }
            "done" -> {
                if (j.err.isNotEmpty()) { Gap(6); InfoLine(j.err, Amber) }
                if (j.dest == "drive") {
                    Gap(8)
                    when (j.up) {
                        "done" -> InfoLine("On Google Drive (CCTV folder). Removed from the phone.", Lime)
                        "run" -> { LinearProgressIndicator(progress = { j.upPct.coerceIn(0f, 1f) }, Modifier.fillMaxWidth(), color = Cyan); Gap(4)
                                   InfoLine("Uploading to Drive · ${(j.upPct * 100).toInt()}%") }
                        "fail" -> { InfoLine(j.upErr.ifEmpty { "Upload failed" }, Amber); Gap(6)
                                    GhostButton("Upload again", Modifier.fillMaxWidth(), Icons.Rounded.Refresh) { Downloads.retryUpload(j.id, ctx) } }
                        else -> InfoLine(j.upErr.ifEmpty { if (Drive.connected(ctx)) "Waiting to upload to Drive" else "Connect Google Drive in Settings to upload" }, Amber)
                    }
                }
                if (j.dest == "drive" && j.up == "done") return@Glass
                Gap(10)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (j.dest != "drive") GhostButton("Drive", Modifier.weight(1f), Icons.Rounded.CloudUpload) { Drive.shareToDriveApp(ctx, Uri.parse(j.uri), j.file.endsWith(".mp4")) }
                    GhostButton("Play", Modifier.weight(1f), Icons.Rounded.Movie) {
                        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(j.uri), if (j.file.endsWith(".mp4")) "video/mp4" else "video/*")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }
                    GhostButton("Share", Modifier.weight(1f), Icons.Rounded.Share) {
                        runCatching { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("video/*")
                            .putExtra(Intent.EXTRA_STREAM, Uri.parse(j.uri)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share video")
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }
                }
            }
            "fail" -> {
                Gap(6); InfoLine(j.err, Amber); Gap(10)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton("Try again", Modifier.weight(1f), Icons.Rounded.Refresh) { Downloads.retry(j.id, ctx) }
                    GhostButton("Remove", Modifier.weight(1f), Icons.Rounded.Delete, color = InkSoft) { Downloads.remove(j.id) }
                }
            }
            else -> { Gap(8); GhostButton("Remove", Modifier.fillMaxWidth().height(40.dp), Icons.Rounded.Delete, color = InkSoft) { Downloads.remove(j.id) } }
        }
    }
}
