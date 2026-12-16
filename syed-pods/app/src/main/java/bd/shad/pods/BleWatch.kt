package bd.shad.pods

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings

/**
 * Listens to the AirPods' own broadcasts. This needs no pairing tricks and no root:
 * it gives battery (10% steps, or 1% with the AirPods' key), charging, in-ear and case lid.
 */
class BleWatch(private val adapter: BluetoothAdapter, private val store: Store, private val onAd: (ProxAd, Boolean) -> Unit) {
    private var running = false
    private var fastMode = false
    private val seen = HashMap<String, ProxAd>()

    private val cb = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) = handle(result)
        override fun onBatchScanResults(results: MutableList<ScanResult>) { results.forEach { handle(it) } }
        override fun onScanFailed(errorCode: Int) { PodsHub.note("Bluetooth scan failed ($errorCode)") }
    }

    private fun handle(r: ScanResult) {
        val data = r.scanRecord?.getManufacturerSpecificData(76) ?: return
        val ad = Proximity.parse(r.device.address, r.rssi, data, store.encKey) ?: return
        val irk = store.irk
        val mine = if (irk != null) Proximity.addressMatches(r.device.address, irk) else false
        seen[ad.address] = ad
        // Without the key we cannot prove whose AirPods these are: take the closest one (strong signal).
        if (mine) onAd(ad, true)
        else if (irk == null) {
            val now = System.currentTimeMillis()
            val best = seen.values.filter { now - it.time < 10_000 }.maxByOrNull { it.rssi }
            if (best != null && best.address == ad.address && ad.rssi >= -72) onAd(ad, false)
        }
        if (seen.size > 40) seen.entries.removeAll { System.currentTimeMillis() - it.value.time > 30_000 }
    }

    @SuppressLint("MissingPermission")
    fun start(fast: Boolean) {
        if (running && fast == fastMode) return
        if (running) stop()
        fastMode = fast
        val scanner = adapter.bluetoothLeScanner ?: return
        val mask = ByteArray(27); mask[0] = -1; mask[1] = -1
        val want = ByteArray(27); want[0] = 7; want[1] = 25
        val filter = ScanFilter.Builder().setManufacturerData(76, want, mask).build()
        val settings = ScanSettings.Builder()
            .setScanMode(if (fast) ScanSettings.SCAN_MODE_LOW_LATENCY else ScanSettings.SCAN_MODE_LOW_POWER)
            .setReportDelay(0)
            .build()
        try { scanner.startScan(listOf(filter), settings, cb); running = true } catch (t: Throwable) {
            PodsHub.note("Could not start Bluetooth scan: ${t.javaClass.simpleName}")
        }
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        if (!running) return
        running = false
        runCatching { adapter.bluetoothLeScanner?.stopScan(cb) }
    }
}
