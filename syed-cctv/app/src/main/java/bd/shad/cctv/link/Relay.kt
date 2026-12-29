package bd.shad.cctv

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import org.webrtc.PeerConnection
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * The sharing side, run by [ShareService] on a phone kept on a recorder's Wi-Fi. It answers only notes sealed
 * with this phone's code, and only passes traffic to the Hikvision recorders on this Wi-Fi (web and video ports).
 */
class Relay(private val ctx: Context, code: String) {
    private val keys = Crypto.Keys(code)
    private val stop = AtomicBoolean(false)
    private val peers = ConcurrentHashMap<String, PeerConnection>()
    private val seen = ConcurrentHashMap<String, Long>()
    @Volatile var dvrs: List<Target> = emptyList(); private set
    @Volatile private var lastScan = 0L
    val active = AtomicInteger()
    var onChange: () -> Unit = {}

    data class Target(val serial: String, val model: String, val name: String, val ip: String, val http: Int, val rtsp: Int)

    /** Set only by the built-in self test. */
    @Volatile var fixed: List<Target>? = null

    fun refresh() {
        fixed?.let { dvrs = it; lastScan = System.currentTimeMillis(); onChange(); return }
        val found = Sadp.probe(ctx, 2500)
        val m = LinkedHashMap<String, Target>()
        for (f in found) {
            if (f.serial.isEmpty()) continue
            val s = Store.site(f.serial)
            m[f.serial] = Target(f.serial, f.model, s?.name ?: f.model, f.ip, f.http, s?.rtsp ?: 554)
            if (s != null && s.ip != f.ip) Store.updateSite(s.serial) { it.copy(ip = f.ip) }
        }
        // Recorders saved on this phone that answer on the Wi-Fi, even when SADP is blocked.
        for (s in Store.sites.toList()) {
            if (m.containsKey(s.serial)) continue
            val ok = runCatching { Net.wifiFactory().createSocket().use { it.connect(InetSocketAddress(s.ip, s.http), 1200) }; true }.getOrDefault(false)
            if (ok) m[s.serial] = Target(s.serial, s.model, s.name, s.ip, s.http, s.rtsp)
        }
        dvrs = m.values.toList()
        lastScan = System.currentTimeMillis()
        onChange()
    }

    fun run() {
        // One look at the start; after that only when a phone asks, on another Wi-Fi, or when ShareWatch wakes it.
        Thread { runCatching { refresh() } }.apply { isDaemon = true }.start()
        var bad = 0
        var since = System.currentTimeMillis() / 1000
        while (!stop.get()) {
            try {
                Mailbox.listen(keys.topic, since, stop, { bad = 0 }) { text -> onNote(); handle(text) }
            } catch (t: Throwable) {
                Log.d(TAG, "mailbox: ${t.message}")
                // Without internet it asks less and less often; a new network wakes it at once (again).
                bad++
                again.poll(minOf(3000L * bad, 60_000L), TimeUnit.MILLISECONDS)
            }
            since = System.currentTimeMillis() / 1000 - 30
        }
    }

    private val again = java.util.concurrent.LinkedBlockingQueue<Unit>(1)

    /** Called for every note, so the phone can stay awake while it answers. */
    var onNote: () -> Unit = {}

    /** The phone is on another network: listen there at once, and look for the recorders again. */
    fun rejoin() { Mailbox.cut(keys.topic, stop); again.offer(Unit); Thread { runCatching { refresh() } }.start() }

    private fun handle(text: String) {
        val o = Crypto.open(keys, text, 90_000) ?: return
        if (o.optString("from") != "v") return
        val id = o.optString("id"); if (id.isEmpty() || seen.putIfAbsent(id, System.currentTimeMillis()) != null) return
        seen.entries.removeAll { System.currentTimeMillis() - it.value > 600_000 }
        Thread {
            runCatching {
                when (o.optString("t")) {
                    "hello" -> reply(JSONObject().put("t", "here").put("id", id).put("dvrs", JSONArray().apply {
                        if (System.currentTimeMillis() - lastScan > 30_000) runCatching { refresh() }
                        for (d in dvrs) {
                            val s = Store.site(d.serial)
                            put(JSONObject().put("serial", d.serial).put("model", d.model).put("name", d.name)
                                .put("user", s?.user ?: "").put("pass", s?.pass ?: ""))
                        }
                    }))
                    "offer" -> offer(id, o.optString("serial"), o.optString("sdp"))
                }
            }.onFailure { Log.d(TAG, "handle: ${it.message}") }
        }.start()
    }

    private fun reply(o: JSONObject) = Mailbox.post(keys.topic, Crypto.seal(keys, o.put("from", "r")))

    private fun offer(id: String, serial: String, sdp: String) {
        var t = dvrs.firstOrNull { it.serial == serial }
        // Gone from its last address (a restarted router gives new ones)? Then look again before answering.
        if (t != null && fixed == null && !answers(t)) t = null
        if (t == null) { runCatching { refresh() }; t = dvrs.firstOrNull { it.serial == serial } }
        if (t == null) { reply(JSONObject().put("t", "answer").put("id", id).put("err", "That recorder isn't on the sharing phone's Wi-Fi right now.")); return }
        val target = t
        val obs = Rtc.Obs()
        val pc = Rtc.factory(ctx).createPeerConnection(Rtc.config(), obs) ?: return
        peers[id] = pc
        obs.onChannel = { dc ->
            val label = dc.label()
            val port = when (label.firstOrNull()) { 'h' -> target.http; 'r' -> target.rtsp; else -> -1 }
            if (port > 0) {
                active.incrementAndGet(); onChange()
                Pipe.join(dc, {
                    val s = Net.wifiFactory().createSocket()
                    s.connect(InetSocketAddress(target.ip, port), 6000); s
                }) { active.decrementAndGet(); onChange() }
            }
        }
        obs.onState = { s ->
            if (s == PeerConnection.PeerConnectionState.FAILED || s == PeerConnection.PeerConnectionState.CLOSED ||
                s == PeerConnection.PeerConnectionState.DISCONNECTED) {
                Thread {
                    if (s == PeerConnection.PeerConnectionState.DISCONNECTED) Thread.sleep(20_000)
                    if (obs.state != PeerConnection.PeerConnectionState.CONNECTED) peers.remove(id)?.let { runCatching { it.close() } }
                    onChange()
                }.start()
            } else onChange()
        }
        val ans = Rtc.answer(pc, obs, sdp)
        reply(JSONObject().put("t", "answer").put("id", id).put("sdp", ans))
        Thread {
            if (!obs.connected.await(40, TimeUnit.SECONDS)) peers.remove(id)?.let { runCatching { it.close() } }
        }.start()
    }

    private fun answers(t: Target) = runCatching { Net.wifiFactory().createSocket().use { it.connect(InetSocketAddress(t.ip, t.http), 1500) }; true }.getOrDefault(false)

    fun viewers(): Int = peers.size

    fun stop() {
        stop.set(true); Mailbox.cut(keys.topic, stop); again.offer(Unit)
        for (k in peers.keys.toList()) peers.remove(k)?.let { runCatching { it.close() } }
    }
}
