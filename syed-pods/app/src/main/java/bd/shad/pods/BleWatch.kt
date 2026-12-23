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
    private var scanMode = -99
    private val seen = HashMap<String, ProxAd>()
    /** The broadcast address we last took as ours. AirPods keep one address for about 15 minutes. */
    private var locked: String? = null
    private var lockedAt = 0L
    /** Set while the Find screen is open: also follow a weak signal so you can walk towards it. */
    @Volatile var finding = false
    var lastModel = 0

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
        val now = System.currentTimeMillis()
        if (mine) { take(ad, true); return }
        if (irk != null) return
        // Without the key we cannot prove whose AirPods these are. Keep following the address we already took,
        // otherwise take the closest AirPods (strong signal).
        if (ad.address == locked && now - lockedAt < 120_000) { take(ad, false); return }
        val fresh = seen.values.filter { now - it.time < 10_000 }
        val best = fresh.maxByOrNull { it.rssi } ?: return
        if (best.address != ad.address) return
        val alone = fresh.size == 1 && (lastModel == 0 || ad.modelId == lastModel)
        if (ad.rssi >= -80 || (finding && alone)) take(ad, false)
        if (seen.size > 40) seen.entries.removeAll { System.currentTimeMillis() - it.value.time > 30_000 }
    }

    private fun take(ad: ProxAd, mine: Boolean) {
        locked = ad.address; lockedAt = ad.time; lastModel = ad.modelId
        onAd(ad, mine)
    }

    private val starts = ArrayDeque<Long>()

    /** [mode] is one of ScanSettings.SCAN_MODE_*. */
    @SuppressLint("MissingPermission")
    fun start(mode: Int, force: Boolean = false) {
        if (running && mode == scanMode && !force) return
        // Android blocks an app that starts scanning more than 5 times in 30 seconds; stay well under that.
        val now = System.currentTimeMillis()
        while (starts.isNotEmpty() && now - starts.first() > 30_000) starts.removeFirst()
        if (starts.size >= 3 && running) return
        if (running) stop()
        scanMode = mode
        val scanner = adapter.bluetoothLeScanner ?: return
        // Match on the first two bytes only (type 0x07, length 0x19); a longer filter drops shorter broadcasts.
        val filter = ScanFilter.Builder().setManufacturerData(76, byteArrayOf(7, 25), byteArrayOf(-1, -1)).build()
        val settings = ScanSettings.Builder()
            .setScanMode(mode)
            .setReportDelay(0)
            .build()
        try { scanner.startScan(listOf(filter), settings, cb); running = true; starts.addLast(now) } catch (t: Throwable) {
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
