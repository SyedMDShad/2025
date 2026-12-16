package bd.shad.pods

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Quick Settings tile: tap to switch noise control. */
class NoiseTile : TileService() {
    override fun onStartListening() { paint() }

    override fun onClick() {
        val s = PodsHub.state.value
        if (s.full) PodsHub.setMode(this, PodsHub.nextMode(this))
        paint()
    }

    private fun paint() {
        val t = qsTile ?: return
        val s = PodsHub.state.value
        t.label = "AirPods"
        if (s.full) {
            t.state = if (s.mode == Aap.MODE_OFF) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
            t.subtitle = PodsHub.modeShort(s.mode)
        } else {
            t.state = Tile.STATE_UNAVAILABLE
            t.subtitle = if (s.connected) "Controls blocked" else "Not connected"
        }
        t.updateTile()
    }
}
