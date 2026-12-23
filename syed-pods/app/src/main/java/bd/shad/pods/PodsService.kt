package bd.shad.pods

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.Service
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.ParcelUuid
import android.os.PowerManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.util.UUID

/** Runs in the background: watches the AirPods, keeps the control channel, alerts, popup and button actions. */
class PodsService : Service() {
    companion object {
        /** Set by the app's screen while it is on top, so the scan can be quick only then. */
        @Volatile var uiVisible = false
        @Volatile var running = false
        @Volatile var instance: PodsService? = null

        fun start(ctx: Context) {
            if (!canRun(ctx)) return
            runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, PodsService::class.java)) }
        }

        fun canRun(ctx: Context) = Build.VERSION.SDK_INT < 31 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

        fun isAirPods(d: BluetoothDevice): Boolean = try {
            @SuppressLint("MissingPermission")
            val uuids: Array<ParcelUuid>? = d.uuids
            val byUuid = uuids?.any { it.uuid == UUID.fromString(Aap.SERVICE_UUID) } == true
            @SuppressLint("MissingPermission") val name = d.name.orEmpty()
            byUuid || name.contains("AirPods", true) || name.contains("Beats", true)
        } catch (_: Throwable) { false }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var store: Store
    private var adapter: BluetoothAdapter? = null
    private var ble: BleWatch? = null
    private var link: AapLink? = null
    private var device: BluetoothDevice? = null
    private var retryJob: Job? = null
    private var failures = 0
    private var lastLid = false
    private var lastPopup = 0L
    private var pausedByUs = false
    private var lastInEar = -1
    private val alerted = HashMap<String, Int>()   // what level we last warned about
    private var a2dp: BluetoothA2dp? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        instance = this
        store = Store(this)
        Notifier.channels(this)
        val n = Notifier.status(this, PodsHub.state.value)
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(Notifier.ID_STATUS, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            else startForeground(Notifier.ID_STATUS, n)
        } catch (t: Throwable) {
            PodsHub.note("Could not start in background: ${t.javaClass.simpleName}")
            stopSelf(); return
        }
        adapter = getSystemService(BluetoothManager::class.java)?.adapter
        if (store.demo) PodsHub.setDemo(this, true)
        else PodsHub.restoreLast(this)
        registerReceivers()
        startScan()
        findConnected()
        scope.launch { watchdog() }
        scope.launch {
            PodsHub.state.map { Triple(Notifier.summary(it), it.mode to it.full, it.connected to it.nearby) }
                .distinctUntilChanged().collectLatest {
                    delay(300)
                    val s = PodsHub.state.value
                    runCatching { getSystemService(NotificationManager::class.java).notify(Notifier.ID_STATUS, Notifier.status(this@PodsService, s)) }
                    PodsWidget.refresh(this@PodsService)
                    History.add(this@PodsService, s)
                    PodsHub.saveLast(this@PodsService)
                    checkAlerts(s)
                }
        }
    }

    private var lastSpotSave = 0L
    private var lidOpenedAt = 0L
    private var lastRestart = 0L

    /** The app's screen came to the front or went away. */
    fun onUiVisible(v: Boolean) { uiVisible = v; startScan() }

    /** Every 20 seconds: make sure the scan is running and the connection state is right, and note where the AirPods are. */
    private suspend fun watchdog() {
        while (true) {
            delay(20_000)
            if (store.demo) continue
            val a = adapter ?: continue
            if (!a.isEnabled) continue
            val s = PodsHub.state.value
            // Phones sometimes stop a long scan quietly; restart it if nothing came for two minutes.
            if (System.currentTimeMillis() - s.nearbySeen > 120_000 && System.currentTimeMillis() - lastRestart > 300_000) {
                lastRestart = System.currentTimeMillis(); ble?.stop(); startScan()
            } else if (uiVisible || lidOpenedAt > 0) startScan()   // mode may need to change (lid popup window over)
            checkLinkState()
            // Nothing new may arrive (case closed): touch the state so the notification and widget show the reading's time.
            PodsHub.update { it }
            if ((s.connected || s.nearby) && System.currentTimeMillis() - lastSpotSave > 180_000) {
                lastSpotSave = System.currentTimeMillis()
                Locator.capture(this, if (s.connected) "connected" else "nearby")
            }
        }
    }

    /** Asks Android directly which of our AirPods are connected, in case a connect or disconnect event was missed. */
    @SuppressLint("MissingPermission")
    private fun checkLinkState() {
        val a = adapter ?: return
        if (Build.VERSION.SDK_INT >= 28) runCatching { org.lsposed.hiddenapibypass.HiddenApiBypass.addHiddenApiExemptions("Landroid/bluetooth/BluetoothDevice;") }
        val bonded = runCatching { a.bondedDevices.filter { isMine(it) } }.getOrDefault(emptyList())
        val on = bonded.firstOrNull { d -> runCatching { d.javaClass.getMethod("isConnected").invoke(d) as Boolean }.getOrDefault(false) }
        val cur = device
        if (on != null && cur == null) { PodsHub.note("Found the AirPods connected"); onConnected(on) }
        else if (on == null && cur != null && bonded.isNotEmpty()) {
            val still = runCatching { cur.javaClass.getMethod("isConnected").invoke(cur) as Boolean }.getOrNull()
            if (still == false) onDisconnected()
        } else if (on == null) findConnected()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!store.demo) findConnected()
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        instance = null
        runCatching { unregisterReceiver(receiver) }
        ble?.stop()
        link?.close(); link = null
        PodsHub.sender = null
        a2dp?.let { p -> runCatching { adapter?.closeProfileProxy(BluetoothProfile.A2DP, p) } }
        scope.cancel()
        super.onDestroy()
    }

    // ---------- Bluetooth events ----------
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                BluetoothDevice.ACTION_ACL_CONNECTED -> deviceOf(i)?.let { if (isMine(it)) scope.launch { delay(1500); onConnected(it) } }
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> deviceOf(i)?.let { if (it.address == device?.address) onDisconnected() }
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val on = i.getIntExtra(BluetoothAdapter.EXTRA_STATE, 0) == BluetoothAdapter.STATE_ON
                    PodsHub.update { it.copy(bluetoothOn = on) }
                    if (on) { startScan(); findConnected() } else { ble?.stop(); onDisconnected() }
                }
                Intent.ACTION_SCREEN_ON -> startScan()
                Intent.ACTION_SCREEN_OFF -> startScan()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun deviceOf(i: Intent): BluetoothDevice? =
        if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        else i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)

    private fun registerReceivers() {
        val f = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        ContextCompat.registerReceiver(this, receiver, f, ContextCompat.RECEIVER_EXPORTED)
    }

    private fun isMine(d: BluetoothDevice): Boolean {
        val chosen = store.deviceAddress
        return if (chosen.isNotBlank()) d.address == chosen else isAirPods(d)
    }

    private fun hasScan() = ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED

    private fun startScan() {
        if (store.demo) return
        val a = adapter ?: return
        if (!a.isEnabled || !hasScan()) return
        if (ble == null) ble = BleWatch(a, store) { ad, mine -> scope.launch { onAd(ad, mine) } }
        // Fastest scan only while someone looks at the app or the case was just opened; otherwise a gentle scan saves battery.
        val screenOn = getSystemService(PowerManager::class.java)?.isInteractive ?: true
        val quick = uiVisible || ble?.finding == true || System.currentTimeMillis() - lidOpenedAt < 60_000
        ble?.start(when {
            !screenOn -> android.bluetooth.le.ScanSettings.SCAN_MODE_LOW_POWER
            quick -> android.bluetooth.le.ScanSettings.SCAN_MODE_LOW_LATENCY
            else -> android.bluetooth.le.ScanSettings.SCAN_MODE_BALANCED
        })
    }

    @SuppressLint("MissingPermission")
    private fun findConnected() {
        if (store.demo) return
        val a = adapter ?: return
        if (!a.isEnabled) { PodsHub.update { it.copy(bluetoothOn = false) }; return }
        PodsHub.update { it.copy(bluetoothOn = true) }
        if (link?.ready == true) return
        val listener = object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                a2dp = proxy as? BluetoothA2dp
                val d = runCatching { proxy.connectedDevices }.getOrDefault(emptyList()).firstOrNull { isMine(it) }
                if (d != null) scope.launch { onConnected(d) }
            }
            override fun onServiceDisconnected(profile: Int) { a2dp = null }
        }
        if (a2dp != null) {
            val d = runCatching { a2dp!!.connectedDevices }.getOrDefault(emptyList()).firstOrNull { isMine(it) }
            if (d != null) scope.launch { onConnected(d) }
        } else runCatching { a.getProfileProxy(this, listener, BluetoothProfile.A2DP) }
        // Also try the headset profile, in case only calls are connected.
        runCatching {
            a.getProfileProxy(this, object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                    val d = runCatching { proxy.connectedDevices }.getOrDefault(emptyList()).firstOrNull { isMine(it) }
                    if (d != null) scope.launch { onConnected(d) }
                    runCatching { a.closeProfileProxy(BluetoothProfile.HEADSET, proxy) }
                }
                override fun onServiceDisconnected(profile: Int) {}
            }, BluetoothProfile.HEADSET)
        }
    }

    @SuppressLint("MissingPermission")
    private fun onConnected(d: BluetoothDevice) {
        if (store.demo) return
        if (device?.address == d.address && (link != null)) return
        device = d
        val name = runCatching { d.name }.getOrNull().orEmpty()
        PodsHub.update { it.copy(connected = true, deviceName = name, deviceAddress = d.address) }
        PodsHub.note("Connected to $name")
        lastSpotSave = System.currentTimeMillis(); Locator.capture(this, "connected")
        openLink()
    }

    private fun onDisconnected() {
        if (device != null) { lastSpotSave = System.currentTimeMillis(); Locator.capture(this, "disconnected") }
        retryJob?.cancel()
        link?.close(); link = null
        PodsHub.sender = null
        device = null
        Media.unduck(this)
        PodsHub.update { it.copy(connected = false, link = Link.NONE, linkNote = "", leftInEar = false, rightInEar = false, speaking = false) }
        PodsHub.note("Disconnected")
    }

    private fun openLink() {
        val a = adapter ?: return
        val d = device ?: return
        link?.close()
        val l = AapLink(a, d, scope, onPacket = { p -> scope.launch { onPacket(p) } }, onState = { st, note ->
            scope.launch {
                PodsHub.note("Control channel: $note")
                when (st) {
                    AapLink.State.CONNECTING -> PodsHub.update { it.copy(link = Link.CONNECTING, linkNote = note) }
                    AapLink.State.READY -> { failures = 0; PodsHub.update { it.copy(link = Link.READY, linkNote = note) } }
                    AapLink.State.FAILED -> {
                        failures++
                        PodsHub.sender = null
                        PodsHub.update { it.copy(link = Link.BLOCKED, linkNote = note) }
                        if (failures < 3 && device != null) { retryJob?.cancel(); retryJob = scope.launch { delay(4000L * failures); openLink() } }
                    }
                    AapLink.State.CLOSED -> {
                        PodsHub.sender = null
                        PodsHub.update { it.copy(link = Link.NONE, linkNote = note) }
                        if (device != null) { retryJob?.cancel(); retryJob = scope.launch { delay(3000); if (device != null) openLink() } }
                    }
                }
            }
        })
        link = l
        PodsHub.sender = { p -> l.send(p) }
        l.start()
    }

    /** Public call from the screens: try the control channel again. */
    fun retry() { failures = 0; if (device != null) openLink() else findConnected() }

    fun refind() { device = null; link?.close(); link = null; PodsHub.sender = null; findConnected() }

    /** The Find screen asks for the fastest scan and to follow a weak signal. */
    fun setFinding(on: Boolean) { ble?.finding = on; startScan() }

    fun leaveDemo() { PodsHub.update { PodsState() }; startScan(); findConnected() }

    // ---------- packets from the AirPods ----------
    private fun onPacket(p: ByteArray) {
        val m = Aap.parse(p) ?: return
        when (m) {
            is Aap.Msg.Battery -> PodsHub.update { s ->
                val now = System.currentTimeMillis()
                s.copy(
                    left = m.left?.takeIf { it.connected && it.level != null }?.let { Batt(it.level, it.charging, now) } ?: s.left,
                    right = m.right?.takeIf { it.connected && it.level != null }?.let { Batt(it.level, it.charging, now) } ?: s.right,
                    case = m.case?.takeIf { it.connected && it.level != null }?.let { Batt(it.level, it.charging, now) } ?: s.case,
                    exact = true
                )
            }
            is Aap.Msg.Ear -> {
                // Which physical side is "primary" is not in this packet; keep the count and the case state.
                val bleFresh = System.currentTimeMillis() - PodsHub.state.value.nearbySeen < 15_000
                if (!bleFresh) PodsHub.update { it.copy(leftInEar = m.primary == 0, rightInEar = m.secondary == 0,
                    inCaseLeft = m.primary == 2, inCaseRight = m.secondary == 2) }
                onEar(m.inEarCount)
            }
            is Aap.Msg.Control -> {
                store.setControl(m.id, m.first)
                PodsHub.update { it.copy(controls = it.controls + (m.id to m.first), mode = if (m.id == Aap.Id.LISTENING) m.first else it.mode) }
            }
            is Aap.Msg.Conversation -> onSpeaking(m.level)
            is Aap.Msg.Info -> {
                val info = DeviceInfo(m.name, m.modelNumber, m.manufacturer, m.serial, m.firmware, m.serialLeft, m.serialRight)
                PodsHub.update { it.copy(info = info, model = Proximity.MODEL_NUMBERS[m.modelNumber] ?: it.model) }
                store.lastInfo = listOf(m.name, m.modelNumber, m.manufacturer, m.serial, m.firmware, m.serialLeft, m.serialRight).joinToString("\u0001")
            }
            is Aap.Msg.Keys -> {
                m.irk?.takeIf { it.size == 16 }?.let { store.irk = it }
                m.enc?.takeIf { it.size == 16 }?.let { store.encKey = it }
                PodsHub.note("Got the AirPods' keys: exact battery and own-AirPods check on")
            }
            is Aap.Msg.Stem -> onStem(m.type, m.bud)
            is Aap.Msg.Other -> {}
        }
    }

    // ---------- broadcasts ----------
    private fun onAd(ad: ProxAd, mine: Boolean) {
        val s = PodsHub.state.value
        if (s.demo) return
        // The control channel is better while it is open, but only for parts it has read recently:
        // with the case closed it stops sending the case, while the broadcast may still carry it.
        val chan = s.full && s.exact
        fun pick(old: Batt, lv: Int?, ch: Boolean): Batt =
            if (lv == null) old else if (chan && old.fresh(ad.time)) old else Batt(lv, ch, ad.time)
        val fresh = ad.time - s.nearbySeen < 8_000 && s.rssi != 0
        val rs = if (fresh) (s.rssi * 0.6 + ad.rssi * 0.4).toInt() else ad.rssi
        val lIn = ad.leftCharging || (ad.bothInCase && !ad.leftInEar)
        val rIn = ad.rightCharging || (ad.bothInCase && !ad.rightInEar)
        PodsHub.update {
            it.copy(
                model = if (it.info.modelNumber.isBlank()) Proximity.modelName(ad.modelId) else it.model,
                left = pick(it.left, ad.left, ad.leftCharging),
                right = pick(it.right, ad.right, ad.rightCharging),
                case = pick(it.case, ad.case, ad.caseCharging),
                exact = if (chan) it.exact else ad.exact,
                leftInEar = ad.leftInEar,
                rightInEar = ad.rightInEar,
                lidOpen = ad.lidOpen,
                inCaseLeft = lIn, inCaseRight = rIn,
                nearbySeen = ad.time,
                rssi = rs
            )
        }
        if (!s.full) onEar((if (ad.leftInEar) 1 else 0) + (if (ad.rightInEar) 1 else 0))
        if (ad.lidOpen && !lastLid) { lidOpenedAt = System.currentTimeMillis(); onLidOpened(); startScan() }
        lastLid = ad.lidOpen
    }

    private fun onLidOpened() {
        if (!store.popup) return
        val now = System.currentTimeMillis()
        if (now - lastPopup < 20_000) return
        lastPopup = now
        val screenOn = getSystemService(PowerManager::class.java)?.isInteractive ?: true
        if (!screenOn) return
        if (!Popup.show(this)) Notifier.popupNote(this, PodsHub.state.value)
    }

    // ---------- ear detection: pause and resume ----------
    private fun onEar(inEar: Int) {
        if (lastInEar == -1) { lastInEar = inEar; return }
        if (inEar == lastInEar) return
        val before = lastInEar
        lastInEar = inEar
        if (!store.autoPause) return
        val out = if (store.pauseOnOne) inEar < before && before == 2 else inEar == 0 && before > 0
        if (out && Media.playing(this)) { Media.pause(this); pausedByUs = true; PodsHub.note("Paused: AirPod taken out") }
        val back = if (store.pauseOnOne) inEar == 2 else inEar > 0
        if (back && pausedByUs) {
            pausedByUs = false
            if (store.autoResume) { Media.play(this); PodsHub.note("Resumed: AirPod back in") }
        }
    }

    // ---------- conversation awareness ----------
    private fun onSpeaking(level: Int) {
        if (!store.duckOnSpeak) return
        val talking = level == 1 || level == 2
        val done = level == 3 || level >= 6
        if (talking) { PodsHub.update { it.copy(speaking = true) }; Media.duck(this, store.duckPercent) }
        else if (done) { PodsHub.update { it.copy(speaking = false) }; Media.unduck(this) }
    }

    // ---------- stem presses ----------
    private fun onStem(type: Int, bud: Int) {
        val a = store.stem(type, bud).let { if (it == Actions.DEFAULT) Actions.builtIn(type) else it }
        PodsHub.note("${Actions.pressNames[type] ?: "Press"} on ${if (bud == 1) "left" else "right"}: ${Actions.names[a]}")
        if (a != Actions.NOTHING) Media.run(this, a)
    }

    // ---------- battery warnings ----------
    private fun checkAlerts(s: PodsState) {
        if (s.demo || !s.hasData) return
        fun check(key: String, name: String, b: Batt, on: Boolean, levels: List<Int>) {
            val lv = b.level ?: return
            if (!b.fresh()) return      // never warn from an old reading kept on screen
            if (b.charging) {
                if (lv >= 100 && store.fullAlert && alerted[key] != 100) { alerted[key] = 100; Notifier.alert(this, key.hashCode() and 0xFF, "$name fully charged", "$name is at 100%.") }
                if (lv > (levels.maxOrNull() ?: 0) + 5) alerted.remove(key)
                return
            }
            if (alerted[key] == 100 && lv < 100) alerted.remove(key)
            if (!on) return
            val hit = levels.filter { lv <= it }.minOrNull() ?: run { if (lv > (levels.maxOrNull() ?: 0) + 5) alerted.remove(key); return }
            val prev = alerted[key]
            if (prev == null || hit < prev) {
                alerted[key] = hit
                Notifier.alert(this, key.hashCode() and 0xFF, "$name battery low", "$name is at $lv%. Your warning level is $hit%.")
            }
        }
        val budLevels = listOf(store.budLevel, store.budLevel2).filter { it > 0 }.distinct()
        if (s.connected || s.leftInEar || s.rightInEar) {
            check("left", "Left AirPod", s.left, store.budAlert, budLevels)
            check("right", "Right AirPod", s.right, store.budAlert, budLevels)
        }
        check("case", "AirPods case", s.case, store.caseAlert, listOf(store.caseLevel))
    }
}
