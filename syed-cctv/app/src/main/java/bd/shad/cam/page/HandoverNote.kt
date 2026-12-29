package bd.shad.cam

import android.app.Activity
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun HandoverNote() {
    if (Handover.text.isEmpty()) return
    val ctx = androidx.compose.ui.platform.LocalContext.current
    GlassCard(Modifier.padding(bottom = 12.dp)) {
        SmallNote(if (Handover.old) OldApp.state.ifEmpty { Handover.text } else Handover.text)
        if (Handover.old) { Spacer(Modifier.height(10.dp)); GhostButton("Update SYED Cam", { OldApp.get(ctx, "bd.shad.cam", "cam-build-") { Handover.start(it) } }) }
        if (Handover.done) { Spacer(Modifier.height(10.dp)); GhostButton("Uninstall SYED Cam", { (ctx as? Activity)?.let { Handover.uninstall(it) } }) }
    }
}
