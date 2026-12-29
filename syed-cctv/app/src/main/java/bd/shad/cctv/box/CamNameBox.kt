package bd.shad.cctv

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

@Composable
fun CamMenu(site: Site, ch: Int, onClose: () -> Unit) {
    var name by remember { mutableStateOf(site.camName(ch)) }
    AlertDialog(onDismissRequest = onClose, containerColor = NightHi,
        title = { Text("Camera ${ch}", color = Ink) },
        text = { Column { Field(name, { name = it }, "Name") } },
        confirmButton = { TextButton(onClick = {
            Store.updateSite(site.serial) { it.copy(names = it.names + (ch to name.trim().ifEmpty { "Camera $ch" })) }; onClose()
        }) { Text("Save", color = Lime) } },
        dismissButton = { TextButton(onClick = {
            Store.updateSite(site.serial) { it.copy(hidden = it.hidden + ch) }; onClose()
        }) { Text("Hide camera", color = InkSoft) } })
}
