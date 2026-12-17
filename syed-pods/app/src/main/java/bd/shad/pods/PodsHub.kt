package bd.shad.pods

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject

data class Batt(val level: Int? = null, val charging: Boolean = false) {
    val known get() = level != null
}

enum class Link { NONE, CONNECTING, READY, BLOCKED }

data class DeviceInfo(
    val name: String = "", val modelNumber: String = "", val manufacturer: String = "", val serial: String = "",
    val firmware: String = "", val serialLeft: String = "", val serialRight: String = ""
)

data class PodsState(
    val demo: Boolean = false,
    val bluetoothOn: Boolean = true,
    val deviceName: String = "",
    val deviceAddress: String = "",
    val connected: Boolean = false,          // audio link to the phone
    val link: Link = Link.NONE,
    val linkNote: String = "",
    val model: String = "AirPods Pro 2",
    val left: Batt = Batt(), val right: Batt = Batt(), val case: Batt = Batt(),
    val exact: Boolean = false,              // battery in 1% steps (control channel or decrypted broadcast)
    val leftInEar: Boolean = false, val rightInEar: Boolean = false,
    val inCaseLeft: Boolean = false, val inCaseRight: Boolean = false,
    val lidOpen: Boolean = false,
    val nearbySeen: Long = 0L,               // last time a broadcast from our AirPods was heard
    val rssi: Int = 0,                       // smoothed signal strength of our AirPods' broadcast (dBm)
    val mode: Int = 0,                       // Aap.MODE_*, 0 unknown
    val controls: Map<Int, Int> = emptyMap(),
    val info: DeviceInfo = DeviceInfo(),
    val speaking: Boolean = false,
    val updated: Long = 0L
) {
    val hasData get() = left.known || right.known || case.known
    val nearby get() = System.currentTimeMillis() - nearbySeen < 60_000
    val anyCharging get() = left.charging || right.charging || case.charging
    val full get() = link == Link.READY
    val minBud: Int? get() = listOfNotNull(left.level, right.level).minOrNull()
}

/** One shared state for the service, the screens, the widget and the tile. */
object PodsHub {
    private val _s = MutableStateFlow(PodsState())
    val state: StateFlow<PodsState> = _s

    /** Set by the service while the control channel is open. */
    @Volatile var sender: ((ByteArray) -> Boolean)? = null
    val log = ArrayDeque<String>()

    fun update(f: (PodsState) -> PodsState) = _s.update { f(it).copy(updated = System.currentTimeMillis()) }

    fun note(s: String) {
        synchronized(log) {
            log.addFirst(java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date()) + "  " + s)
            while (log.size > 60) log.removeLast()
        }
    }

    fun send(p: ByteArray): Boolean {
        if (_s.value.demo) return true
        val ok = sender?.invoke(p) ?: false
        note((if (ok) "→ " else "✕ ") + Aap.hex(p).take(60))
        return ok
    }

    /** Changes an AirPods setting. The screen updates at once; the AirPods confirm with their own packet. */
    fun setControl(ctx: Context, id: Int, value: Int) {
        Store(ctx).setControl(id, value)
        update { it.copy(controls = it.controls + (id to value), mode = if (id == Aap.Id.LISTENING) value else it.mode) }
        send(Aap.control(id, value))
    }

    fun setMode(ctx: Context, mode: Int) = setControl(ctx, Aap.Id.LISTENING, mode)

    fun control(ctx: Context, id: Int, d: Int): Int = _s.value.controls[id] ?: Store(ctx).control(id, d)

    /** Next mode in the user's press-and-hold cycle (Off / ANC / Transparency / Adaptive). */
    fun nextMode(ctx: Context): Int {
        val mask = control(ctx, Aap.Id.MODE_CYCLE, Aap.CYCLE_ANC or Aap.CYCLE_TRANSPARENCY or Aap.CYCLE_ADAPTIVE)
        val order = listOf(Aap.MODE_OFF to Aap.CYCLE_OFF, Aap.MODE_ANC to Aap.CYCLE_ANC,
            Aap.MODE_TRANSPARENCY to Aap.CYCLE_TRANSPARENCY, Aap.MODE_ADAPTIVE to Aap.CYCLE_ADAPTIVE)
            .filter { mask and it.second != 0 }.map { it.first }.ifEmpty { listOf(Aap.MODE_ANC, Aap.MODE_TRANSPARENCY) }
        val cur = _s.value.mode
        val i = order.indexOf(cur)
        return order[(i + 1) % order.size]
    }

    fun modeName(m: Int) = when (m) {
        Aap.MODE_OFF -> "Off"; Aap.MODE_ANC -> "Noise Cancellation"; Aap.MODE_TRANSPARENCY -> "Transparency"
        Aap.MODE_ADAPTIVE -> "Adaptive"; else -> "Unknown"
    }

    fun modeShort(m: Int) = when (m) {
        Aap.MODE_OFF -> "Off"; Aap.MODE_ANC -> "ANC"; Aap.MODE_TRANSPARENCY -> "Transparency"; Aap.MODE_ADAPTIVE -> "Adaptive"; else -> "—"
    }

    // ---------- demo ----------
    fun demoState(): PodsState = PodsState(
        demo = true, deviceName = "Saad's AirPods Pro", deviceAddress = "DEMO", connected = true,
        link = Link.READY, linkNote = "Demo mode", model = "AirPods Pro 2 (USB-C)",
        left = Batt(82, false), right = Batt(79, false), case = Batt(64, true), exact = true,
        leftInEar = true, rightInEar = true, lidOpen = false, nearbySeen = System.currentTimeMillis(), rssi = -52,
        mode = Aap.MODE_ADAPTIVE,
        controls = mapOf(Aap.Id.CONVERSATION to 1, Aap.Id.PERSONAL_VOLUME to 1, Aap.Id.ADAPTIVE_LEVEL to 50,
            Aap.Id.TONE_VOLUME to 75, Aap.Id.MODE_CYCLE to 0x0E, Aap.Id.SWIPE to 1, Aap.Id.ONE_BUD_ANC to 1,
            Aap.Id.OPTIMIZED_CHARGE to 1, Aap.Id.SLEEP_DETECT to 1, Aap.Id.ALLOW_OFF to 2),
        info = DeviceInfo("Saad's AirPods Pro", "A3048", "Apple Inc.", "DEMO12345", "7E93", "DEMOL", "DEMOR"),
        updated = System.currentTimeMillis()
    )

    fun setDemo(ctx: Context, on: Boolean) {
        Store(ctx).demo = on
        _s.value = if (on) demoState() else PodsState()
    }

    // ---------- remembering the last reading ----------
    fun saveLast(ctx: Context) {
        val s = _s.value
        if (s.demo || !s.hasData) return
        val o = JSONObject()
        s.left.level?.let { o.put("l", it) }; s.right.level?.let { o.put("r", it) }; s.case.level?.let { o.put("c", it) }
        o.put("t", System.currentTimeMillis()); o.put("m", s.model); o.put("n", s.deviceName)
        Store(ctx).lastBattery = o.toString()
    }

    fun loadLast(ctx: Context): Triple<Map<String, Int>, Long, String>? = runCatching {
        val o = JSONObject(Store(ctx).lastBattery)
        val m = HashMap<String, Int>()
        for (k in listOf("l", "r", "c")) if (o.has(k)) m[k] = o.getInt(k)
        Triple(m, o.getLong("t"), o.optString("m"))
    }.getOrNull()
}
