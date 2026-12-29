package bd.shad.cctv

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import org.webrtc.PeerConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * The sharing side, run by [ShareService] on a phone kept on a recorder's Wi-Fi. It answers only notes sealed
 * with this phone's code, and only passes traffic to the Hikvision recorders on this Wi-Fi (web and video ports).
 */
class Relay(private val ctx: Context, code: String) {
    private val AWAY = "That recorder isn't on the sharing phone's Wi-Fi right now."
    private val keys = Crypto.Keys(code)
    private val stop = AtomicBoolean(false)
    private class Peer(private val pc: PeerConnection, val obs: Rtc.Obs) { fun close() { runCatching { pc.close() } } }
    private val peers = ConcurrentHashMap<String, Peer>()
    private val seen = ConcurrentHashMap<String, Long>()
    @Volatile var dvrs: List<Target> = emptyList(); private set
    @Volatile private var lastScan = 0L
    val active = AtomicInteger()
    var onChange: () -> Unit = {}
    /** What stops this phone from hearing the other one right now, empty when all is well. */
    @Volatile var trouble = ""; private set
    private fun trouble(s: String) { if (s != trouble) { trouble = s; onChange() } }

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
        Thread { while (!stop.get()) { runCatching { refresh() }; sleepQuiet(180_000) } }.apply { isDaemon = true }.start()
        var since = System.currentTimeMillis() / 1000
        var bad = 0
        while (!stop.get()) {
            val t0 = System.currentTimeMillis()
            try {
                Mailbox.listen(keys.topic, since, stop, { bad = 0; trouble("") }) { text -> handle(text) }
                if (System.currentTimeMillis() - t0 < 5000) sleepQuiet(4000)
            } catch (t: Throwable) {
                Log.d(TAG, "mailbox: ${t.message}")
                bad++
                if (!stop.get() && (bad > 1 || t is MailRefused)) trouble(if (t is MailRefused) t.message!! else "No internet on this phone right now.")
                // Asking a service that refuses every few seconds would keep it refusing.
                sleepQuiet(if (t is MailRefused) minOf(15_000L shl minOf(bad - 1, 3), 120_000L) else if (bad > 8) 15_000 else 4000)
            }
            since = System.currentTimeMillis() / 1000 - 30
        }
    }

    private fun sleepQuiet(ms: Long) { val end = System.currentTimeMillis() + ms; while (!stop.get() && System.currentTimeMillis() < end) Thread.sleep(500) }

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
                                .put("user", s?.user ?: "").put("pass", s?.pass ?: "").put("cams", JSONArray().apply { s?.cams?.forEach { put(it.json()) } }))
                        }
                        // Recorders this phone knows but doesn't see right now (another place): named, without their login.
                        for (s in Store.sites.toList()) if (fixed == null && dvrs.none { it.serial == s.serial })
                            put(JSONObject().put("serial", s.serial).put("model", s.model).put("name", s.name).put("away", true))
                    }))
                    "offer" -> offer(id, o.optString("serial"), o.optString("sdp"))
                    "mid" -> middle(id, o.optString("serial"), o.optString("me"))
                }
            }.onFailure { Log.d(TAG, "handle: ${it.message}") }
        }.start()
    }

    private fun reply(o: JSONObject) {
        try { Mailbox.post(keys.topic, Crypto.seal(keys, o.put("from", "r"))); trouble("") }
        catch (t: MailRefused) { trouble(t.message!!); throw t }
    }

    private fun target(serial: String): Target? = dvrs.firstOrNull { it.serial == serial } ?: run { runCatching { refresh() }; dvrs.firstOrNull { it.serial == serial } }

    private fun reach(t: Target, port: Int): Socket = Net.wifiFactory().createSocket().also { it.connect(InetSocketAddress(t.ip, port), 6000) }

    private val guests = AtomicInteger()
    /** The straight way did not come about, so the other phone asks to meet over the free server ([Middle]). */
    private fun middle(id: String, serial: String, who: String) {
        val r = JSONObject().put("t", "midok").put("id", id)
        if (!Store.linkAuto.value) { reply(r.put("no", "only phone to phone is allowed (Settings, Connection)")); return }
        if (target(serial) == null) { reply(r.put("err", AWAY)); return }
        val a = try { Middle.address(ctx) } catch (e: NoMiddle) { reply(r.put("no", e.message)); return }
        Middle.expect(who, { s, kind ->
            val t = dvrs.firstOrNull { it.serial == s }
            if (stop.get() || t == null || kind !in "hr") null
            else reach(t, if (kind == 'h') t.http else t.rtsp)
        }, { active.addAndGet(it); onChange() }) { guests.addAndGet(it); onChange() }
        reply(r.put("key", a.id).put("relay", a.relay).put("at", JSONArray(a.direct.take(12))))
    }

    private fun offer(id: String, serial: String, sdp: String) {
        val t = target(serial)
        if (t == null) { reply(JSONObject().put("t", "answer").put("id", id).put("err", AWAY)); return }
        val target = t
        val obs = Rtc.Obs()
        val pc = Rtc.factory(ctx).createPeerConnection(Rtc.config(), obs) ?: return
        peers[id] = Peer(pc, obs)
        obs.onChannel = { dc ->
            val label = dc.label()
            val port = when (label.firstOrNull()) { 'h' -> target.http; 'r' -> target.rtsp; else -> -1 }
            if (port > 0) {
                active.incrementAndGet(); onChange()
                Pipe.join(dc, { reach(target, port) }) { active.decrementAndGet(); onChange() }
            }
        }
        obs.onState = { s ->
            if (s == PeerConnection.PeerConnectionState.FAILED || s == PeerConnection.PeerConnectionState.CLOSED ||
                s == PeerConnection.PeerConnectionState.DISCONNECTED) {
                Thread {
                    if (s == PeerConnection.PeerConnectionState.DISCONNECTED) Thread.sleep(20_000)
                    if (obs.state != PeerConnection.PeerConnectionState.CONNECTED) peers.remove(id)?.close()
                    onChange()
                }.start()
            } else onChange()
        }
        val ans = Rtc.answer(pc, obs, sdp)
        reply(JSONObject().put("t", "answer").put("id", id).put("sdp", ans).put("mid", if (Store.linkAuto.value) 1 else 0))
        Thread {
            obs.connected.await(40, TimeUnit.SECONDS)
            if (obs.state != PeerConnection.PeerConnectionState.CONNECTED) peers.remove(id)?.close()
        }.start()
    }

    /** Phones whose link is really up. */
    fun viewers(): Int = peers.values.count { it.obs.state == PeerConnection.PeerConnectionState.CONNECTED } + guests.get()

    fun stop() {
        stop.set(true); Mailbox.cut(keys.topic, stop); Middle.dismiss()
        for (k in peers.keys.toList()) peers.remove(k)?.close()
    }
}
