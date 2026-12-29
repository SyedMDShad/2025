package bd.shad.cctv

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bd.shad.look.Line

/** The version on this phone, the new one when there is one, and updating by itself. */
@Composable
internal fun UpdateCard(update: UpdateState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val nr = update.newRelease
    Glass(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.SystemUpdate, null, tint = Lime, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Version ${BuildConfig.VERSION_NAME}", color = Ink, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
                if (nr != null) Text("A new version is ready", color = Good, fontSize = 12.5.sp)
            }
            if (update.progress < 0f) SignalButton(if (nr != null) "Update now" else "Check now", Modifier.height(42.dp), busy = update.busy) {
                if (nr != null) update.install(ctx, scope) else update.check(scope, true)
            }
        }
        if (update.progress >= 0f) { Gap(14); Line(update.progress) }
        if (nr != null) { Gap(10); InfoLine("Your recorders, times, passwords and settings stay.") }
        if (update.msg.isNotEmpty()) { Gap(10); InfoLine(update.msg) }
        Gap(18)
        SwitchRow("Update by itself", "After you leave the app", Store.autoUpdate.value) { v ->
            Store.setAutoUpdate(v); Updater.schedule(ctx)
            if (v && !Updater.canInstall(ctx)) Updater.askInstallPermission(ctx)
        }
    }
}
