package bd.shad.cctv

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import bd.shad.look.Line

/** A saved clip: play, share, put on Drive. */
@Composable
internal fun DoneRow(j: Job) {
    val ctx = LocalContext.current
    val drive = j.dest == "drive"; val gone = drive && j.up == "done"
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        if (gone) IconSpot(Icons.Rounded.CloudDone, Good)
        else RoundIcon(Icons.Rounded.PlayArrow, "Play", { play(ctx, j) }, tint = Lime, size = 40)
        Spacer(Modifier.width(13.dp))
        JobName(j, Modifier.weight(1f), when {
            gone -> "On Google Drive, off the phone"
            drive && j.up == "run" -> "Going to Drive, ${(j.upPct * 100).toInt()}%"
            else -> DownloadService.mb(j.bytes)
        })
        if (!gone) {
            Spacer(Modifier.width(8.dp))
            if (drive && j.up == "fail") RoundIcon(Icons.Rounded.Refresh, "Upload again", { Downloads.retryUpload(j.id, ctx) }, tint = Amber, size = 36)
            else if (!drive) RoundIcon(Icons.Outlined.CloudUpload, "Put on Google Drive", { Drive.shareToDriveApp(ctx, Uri.parse(j.uri), j.file.endsWith(".mp4")) }, size = 36)
            Spacer(Modifier.width(10.dp))
            RoundIcon(Icons.Outlined.Share, "Share", { share(ctx, j) }, size = 36)
        }
    }
    val note = when {
        j.err.isNotEmpty() -> j.err
        !drive || gone || j.up == "run" -> ""
        j.up == "fail" -> j.upErr.ifEmpty { "The upload failed" }
        else -> j.upErr.ifEmpty { if (Drive.connected(ctx)) "Waiting to go to Drive" else "Connect Google Drive in Settings to upload" }
    }
    if (drive && j.up == "run") { Gap(8); Line(j.upPct) }
    if (note.isNotEmpty()) { Gap(6); InfoLine(note, Amber) }
}

private fun play(ctx: Context, j: Job) = runCatching {
    ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(j.uri), if (j.file.endsWith(".mp4")) "video/mp4" else "video/*")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
}.let { }

private fun share(ctx: Context, j: Job) = runCatching {
    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("video/*")
        .putExtra(Intent.EXTRA_STREAM, Uri.parse(j.uri)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share video").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}.let { }
