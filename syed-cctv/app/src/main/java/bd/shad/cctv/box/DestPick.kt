package bd.shad.cctv

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bd.shad.look.Segments

/** Phone or Google Drive, picked before a download starts. */
@Composable
fun DestRow(dest: String, onPick: (String) -> Unit) {
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Save to", color = InkSoft, fontSize = 13.5.sp, modifier = Modifier.weight(1f).padding(start = 4.dp))
        Segments(listOf("Phone", "Drive"), if (dest == "drive") 1 else 0, Modifier.width(200.dp), 38.dp, 13.sp) { onPick(if (it == 1) "drive" else "phone") }
    }
    if (dest == "drive") {
        Gap(8)
        InfoLine(if (Drive.connected(ctx)) "Comes to the phone in 30-minute pieces, goes up by itself, then leaves the phone." + (if (Drive.wifiOnly(ctx)) " Goes up only on Wi-Fi." else "")
            else "Google Drive isn't connected yet (Settings). Until then the clip waits on the phone.", if (Drive.connected(ctx)) InkSoft else Amber)
    }
}
