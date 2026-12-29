package bd.shad.cctv

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import bd.shad.look.Segments

/** Only for the phone that stays at the recorder: keep running, and how often to wake up. */
@Composable
internal fun BackgroundCard() {
    val ctx = LocalContext.current
    var flow by remember { mutableStateOf(false) }
    var wake by remember { mutableIntStateOf(Store.wakeMinutes()) }
    if (flow) KeepAliveFlow(all = true) { flow = false }
    Glass(Modifier.fillMaxWidth()) {
        SwitchRow("Run 24 hours", if (Store.keepAlive.value) "On. Comes back if it is swiped away or the phone restarts" else "Only for the phone that stays at the recorder", Store.keepAlive.value) { v ->
            Store.setKeepAlive(v)
            if (v) { flow = true; if (Store.shareOn.value) ShareService.start(ctx) }
        }
        if (Store.keepAlive.value) {
            Gap(16)
            InfoLine("Wake up and check the recorder every")
            Gap(8)
            val steps = listOf(15, 60, 180)
            Segments(listOf("15 min", "1 hour", "3 hours"), steps.indexOf(wake), Modifier.fillMaxWidth()) { wake = steps[it]; Store.setWakeMinutes(wake); ShareWatch.schedule(ctx) }
            if (!Store.shareOn.value) { Gap(12); InfoLine("Sharing is off on this phone. On the phone at the recorder, also turn on Share this place.", Amber) }
            Gap(14)
            GhostButton("Check permissions again", Modifier.fillMaxWidth(), Icons.Rounded.Refresh) { flow = true }
        }
    }
}
