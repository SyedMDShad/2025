package bd.shad.cctv

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Phone or Google Drive, picked before a download starts. */
@Composable
fun DestPick(dest: String, onPick: (String) -> Unit) {
    val ctx = LocalContext.current
    Text("Where should it go?", color = InkSoft, fontSize = 13.sp)
    Gap(6)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((l, v) in listOf("Phone" to "phone", "Google Drive" to "drive")) {
            Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (dest == v) Lime else GlassFill2)
                .clickable { onPick(v) }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                Text(l, color = if (dest == v) Night else Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
        }
    }
    if (dest == "drive") {
        Gap(6)
        InfoLine(if (Drive.connected(ctx)) "Downloads to the phone in 30-minute pieces, uploads each by itself, then removes it from the phone." +
            (if (Drive.wifiOnly(ctx)) " Uploads only on Wi-Fi." else "")
            else "Google Drive isn't connected yet (Settings). Until then the clip stays on the phone and waits.", if (Drive.connected(ctx)) InkSoft else Amber)
    }
}
