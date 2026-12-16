package bd.shad.pods

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Buttons on the status notification and the widget. */
class ActionReceiver : BroadcastReceiver() {
    companion object {
        const val MODE_ANC = "bd.shad.pods.ANC"
        const val MODE_TRANSPARENCY = "bd.shad.pods.TRANSPARENCY"
        const val MODE_ADAPTIVE = "bd.shad.pods.ADAPTIVE"
        const val MODE_OFF = "bd.shad.pods.OFF"
        const val MODE_NEXT = "bd.shad.pods.NEXT_MODE"
    }

    override fun onReceive(c: Context, i: Intent) {
        when (i.action) {
            MODE_ANC -> PodsHub.setMode(c, Aap.MODE_ANC)
            MODE_TRANSPARENCY -> PodsHub.setMode(c, Aap.MODE_TRANSPARENCY)
            MODE_ADAPTIVE -> PodsHub.setMode(c, Aap.MODE_ADAPTIVE)
            MODE_OFF -> PodsHub.setMode(c, Aap.MODE_OFF)
            MODE_NEXT -> PodsHub.setMode(c, PodsHub.nextMode(c))
        }
    }
}

/** Starts SYED Pods after the phone restarts, after an update, and when Bluetooth audio connects. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (!PodsService.running) PodsService.start(c)
        else PodsService.instance?.let { s -> if (i.action == "android.bluetooth.device.action.ACL_CONNECTED") s.retry() }
    }
}
