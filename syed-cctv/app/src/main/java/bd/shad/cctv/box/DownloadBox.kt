package bd.shad.cctv

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadDialog(site: Site, ch: Int, day0: LocalDate, at: LocalDateTime, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var day by remember { mutableStateOf(day0) }
    val base = if (at.toLocalDate() == day) at.toLocalTime() else LocalTime.of(12, 0)
    var fromT by remember { mutableStateOf(LocalTime.of(base.hour, (base.minute / 5) * 5)) }
    var toT by remember { mutableStateOf(fromT.plusMinutes(30)) }
    val from = day.atTime(fromT)
    var to = day.atTime(toT)
    if (!to.isAfter(from)) to = to.plusDays(1)
    val mins = java.time.Duration.between(from, to).toMinutes()
    var est by remember { mutableStateOf("Working out the size…") }
    LaunchedEffect(from, to) {
        est = "Working out the size…"
        delay(900)
        val b = withContext(Dispatchers.IO) { estLock.withLock { runCatching { Downloads.estimate(ctx, site, ch, from, to) }.getOrNull() } }
        est = if (b == null) "Size not known yet" else if (b < 1024) "No recording in this time" else "About ${DownloadService.mb(b)}"
    }
    var folder by remember { mutableStateOf(Downloads.folderName(ctx)) }
    var dest by remember { mutableStateOf(Drive.defaultDest(ctx)) }
    val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()) { u ->
        if (u != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(u, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            Downloads.folder = u.toString(); folder = Downloads.folderName(ctx)
        }
    }
    AlertDialog(onDismissRequest = onClose, containerColor = NightHi,
        title = { Text("Download a clip", color = Ink) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(site.camName(ch), color = InkSoft, fontSize = 13.sp)
                Gap(8)
                DateRow(site, ch, day) { day = it }
                Gap(14)
                FromTo(from, to) { a, b -> day = a.toLocalDate(); fromT = a.toLocalTime(); toT = b.toLocalTime() }
                Gap(12)
                val n = if (mins <= 180) 1L else (mins + 59) / 60
                if (overDay(from, to)) InfoLine("To is earlier than From, so this would run ${lengthLong(mins)}, into the next day. Change one of them.", Amber)
                else InfoLine("${HM.format(from)} to ${HM.format(to)} (${if (mins >= 60) "${mins / 60} h " else ""}${mins % 60} min). " +
                    (if (n == 1L) "Saved as one MP4, same quality as the recorder." else "Longer than 3 hours, so it is saved as $n one-hour MP4 files, same quality as the recorder."))
                Gap(6)
                Text(est, color = Lime, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Gap(12)
                DestRow(dest) { dest = it; Drive.setDefaultDest(ctx, it) }
                Gap(12)
                Text(if (dest == "drive") "Kept on the phone until uploaded, in" else "Folder", color = InkSoft, fontSize = 13.sp)
                Text(folder, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Gap(6)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton("Choose folder", Modifier.weight(1f)) { runCatching { pick.launch(null) } }
                    if (Downloads.folder.isNotEmpty()) GhostButton("Use Download", Modifier.weight(1f)) { Downloads.folder = ""; folder = Downloads.folderName(ctx) }
                }
                Gap(12)
            }
        },
        confirmButton = { TextButton(enabled = mins in 1..(24 * 60) && !overDay(from, to), onClick = {
            Downloads.add(ctx, site, ch, from, to, if (mins <= 180) 180 else 60, dest); onClose(); Nav.go(Page.Downloads)
        }) { Text("Download", color = Lime) } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel", color = InkSoft) } })
}

private val estLock = kotlinx.coroutines.sync.Mutex()
