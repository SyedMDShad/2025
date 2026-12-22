package bd.shad.cctv

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import org.webrtc.CandidatePairChangeEvent
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.nio.ByteBuffer
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.net.SocketFactory

private const val TAG = "SyedCctv"

/**
 * Mailbox for the short, sealed hello/offer/answer notes between the two phones (ntfy.sh, free, no account).
 * Video never goes through it.
 */
object Mailbox {
    private const val BASE = "https://ntfy.sh/"

    fun post(topic: String, text: String) {
        val c = URL(BASE + topic).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"; c.doOutput = true
            c.connectTimeout = 15000; c.readTimeout = 20000
            c.setRequestProperty("Content-Type", "text/plain")
            c.outputStream.use { it.write(text.toByteArray()) }
            if (c.responseCode !in 200..299) throw IOException("Message server answered ${c.responseCode}")
        } finally { c.disconnect() }
    }

    /**
     * Listens to the mailbox until [stop] is set. Calls [onOpen] once the server is listening, then [onText] for each note.
     * Returns normally when the connection ends; callers loop.
     */
    fun listen(topic: String, sinceSec: Long?, stop: AtomicBoolean, onOpen: () -> Unit, onText: (String) -> Unit) {
        val q = if (sinceSec != null) "?since=$sinceSec" else ""
        val c = URL("$BASE$topic/json$q").openConnection() as HttpURLConnection
        current[topic + stop.hashCode()] = c
        try {
            c.connectTimeout = 15000; c.readTimeout = 100_000
            if (c.responseCode !in 200..299) throw IOException("Message server answered ${c.responseCode}")
            onOpen()
            c.inputStream.bufferedReader().use { r ->
                while (!stop.get()) {
                    val line = r.readLine() ?: break
                    val o = runCatching { JSONObject(line) }.getOrNull() ?: continue
                    if (o.optString("event") != "message") continue
                    val att = o.optJSONObject("attachment")?.optString("url")
                    val text = if (!att.isNullOrEmpty()) runCatching { fetch(att) }.getOrNull() else o.optString("message")
                    if (!text.isNullOrEmpty()) onText(text)
                }
            }
        } finally {
            current.remove(topic + stop.hashCode())
            runCatching { c.disconnect() }
        }
    }

    private val current = ConcurrentHashMap<String, HttpURLConnection>()

    fun cut(topic: String, stop: AtomicBoolean) { current[topic + stop.hashCode()]?.let { runCatching { it.disconnect() } } }

    private fun fetch(url: String): String {
        if (!url.startsWith("https://ntfy.sh/")) return ""
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 20000
        try { return c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
    }
}

/** WebRTC set-up: data channels only (no camera, no microphone). */
object Rtc {
    @Volatile private var f: PeerConnectionFactory? = null

    fun factory(ctx: Context): PeerConnectionFactory = f ?: synchronized(this) {
        f ?: run {
            PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(ctx.applicationContext)
                .createInitializationOptions())
            PeerConnectionFactory.builder().createPeerConnectionFactory().also { f = it }
        }
    }

    fun config(): PeerConnection.RTCConfiguration {
        val servers = listOf(
            PeerConnection.IceServer.builder(listOf("stun:stun.l.google.com:19302", "stun:stun1.l.google.com:19302")).createIceServer(),
            PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer(),
        )
        return PeerConnection.RTCConfiguration(servers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_ONCE
        }
    }

    /** Observer that only cares about gathering and connection state. */
    open class Obs : PeerConnection.Observer {
        val gathered = CountDownLatch(1)
        val connected = CountDownLatch(1)
        @Volatile var state: PeerConnection.PeerConnectionState = PeerConnection.PeerConnectionState.NEW
        var onState: ((PeerConnection.PeerConnectionState) -> Unit)? = null
        var onChannel: ((DataChannel) -> Unit)? = null
        override fun onSignalingChange(s: PeerConnection.SignalingState?) {}
        override fun onIceConnectionChange(s: PeerConnection.IceConnectionState?) {}
        override fun onConnectionChange(s: PeerConnection.PeerConnectionState?) {
            if (s == null) return
            state = s
            if (s == PeerConnection.PeerConnectionState.CONNECTED) connected.countDown()
            onState?.invoke(s)
        }
        override fun onIceConnectionReceivingChange(b: Boolean) {}
        override fun onIceGatheringChange(s: PeerConnection.IceGatheringState?) {
            if (s == PeerConnection.IceGatheringState.COMPLETE) gathered.countDown()
        }
        override fun onIceCandidate(c: IceCandidate?) {}
        override fun onIceCandidatesRemoved(c: Array<out IceCandidate>?) {}
        override fun onSelectedCandidatePairChanged(e: CandidatePairChangeEvent?) {}
        override fun onAddStream(s: MediaStream?) {}
        override fun onRemoveStream(s: MediaStream?) {}
        override fun onDataChannel(dc: DataChannel?) { if (dc != null) onChannel?.invoke(dc) }
        override fun onRenegotiationNeeded() {}
    }

    private class Sdp(val latch: CountDownLatch) : SdpObserver {
        @Volatile var desc: SessionDescription? = null
        @Volatile var err: String? = null
        override fun onCreateSuccess(d: SessionDescription?) { desc = d; latch.countDown() }
        override fun onSetSuccess() { latch.countDown() }
        override fun onCreateFailure(e: String?) { err = e ?: "failed"; latch.countDown() }
        override fun onSetFailure(e: String?) { err = e ?: "failed"; latch.countDown() }
    }

    private fun await(f: (SdpObserver) -> Unit): SessionDescription? {
        val o = Sdp(CountDownLatch(1))
        f(o)
        if (!o.latch.await(10, TimeUnit.SECONDS)) throw IOException("Link set-up timed out")
        o.err?.let { throw IOException("Link set-up failed: $it") }
        return o.desc
    }

    fun offer(pc: PeerConnection, obs: Obs): String {
        val d = await { pc.createOffer(it, MediaConstraints()) } ?: throw IOException("No offer")
        await { pc.setLocalDescription(it, d) }
        obs.gathered.await(6, TimeUnit.SECONDS)
        return pc.localDescription?.description ?: d.description
    }

    fun answer(pc: PeerConnection, obs: Obs, offer: String): String {
        await { pc.setRemoteDescription(it, SessionDescription(SessionDescription.Type.OFFER, offer)) }
        val d = await { pc.createAnswer(it, MediaConstraints()) } ?: throw IOException("No answer")
        await { pc.setLocalDescription(it, d) }
        obs.gathered.await(6, TimeUnit.SECONDS)
        return pc.localDescription?.description ?: d.description
    }

    fun setAnswer(pc: PeerConnection, sdp: String) {
        await { pc.setRemoteDescription(it, SessionDescription(SessionDescription.Type.ANSWER, sdp)) }
    }
}

/** Joins one TCP connection with one data channel, both ways, with flow control. */
object Pipe {
    private val EOF = ByteArray(0)
    private const val CHUNK = 16 * 1024
    private const val HIGH = 2L shl 20

    /** [connect] opens the socket; on the sharing phone it reaches the recorder, on the viewing phone it is already open. */
    fun join(dc: DataChannel, connect: () -> Socket, onEnd: () -> Unit = {}) {
        val q = LinkedBlockingQueue<ByteArray>()
        val open = CountDownLatch(1)
        val closed = AtomicBoolean(false)
        dc.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(prev: Long) {}
            override fun onStateChange() {
                when (dc.state()) {
                    DataChannel.State.OPEN -> open.countDown()
                    DataChannel.State.CLOSED, DataChannel.State.CLOSING -> { open.countDown(); q.offer(EOF) }
                    else -> {}
                }
            }
            override fun onMessage(b: DataChannel.Buffer) {
                val a = ByteArray(b.data.remaining()); b.data.get(a); q.offer(a)
            }
        })
        if (dc.state() == DataChannel.State.OPEN) open.countDown()
        Thread {
            var sock: Socket? = null
            fun finish() {
                if (closed.compareAndSet(false, true)) {
                    runCatching { sock?.close() }
                    runCatching { dc.close() }
                    q.offer(EOF)
                    onEnd()
                }
            }
            try {
                val s = connect(); sock = s
                s.tcpNoDelay = true
                // channel -> socket
                Thread {
                    try {
                        val out = s.getOutputStream()
                        while (true) {
                            val a = q.take()
                            if (a === EOF) break
                            out.write(a)
                        }
                    } catch (_: Throwable) {
                    } finally { finish() }
                }.apply { isDaemon = true; name = "pipe-w" }.start()
                // socket -> channel
                if (!open.await(20, TimeUnit.SECONDS) || dc.state() != DataChannel.State.OPEN) throw IOException("channel not open")
                val inp = s.getInputStream()
                val buf = ByteArray(CHUNK)
                while (!closed.get()) {
                    val n = inp.read(buf)
                    if (n < 0) break
                    var waited = 0
                    while (dc.bufferedAmount() > HIGH && !closed.get() && dc.state() == DataChannel.State.OPEN) {
                        Thread.sleep(8); waited += 8
                        if (waited > 60_000) throw IOException("stalled")
                    }
                    if (dc.state() != DataChannel.State.OPEN) break
                    if (!dc.send(DataChannel.Buffer(ByteBuffer.wrap(buf.copyOf(n)), true))) break
                }
            } catch (t: Throwable) {
                Log.d(TAG, "pipe ended: ${t.message}")
            } finally {
                // Let the last bytes leave before closing the channel.
                var w = 0
                while (!closed.get() && dc.state() == DataChannel.State.OPEN && dc.bufferedAmount() > 0 && w < 5000) { Thread.sleep(20); w += 20 }
                finish()
            }
        }.apply { isDaemon = true; name = "pipe-r" }.start()
    }
}

/** A recorder offered by a sharing phone. */
data class SharedDvr(val serial: String, val model: String, val name: String, val user: String, val pass: String)

/**
 * The viewing side: an encrypted link to one recorder through the sharing phone at that place.
 * Local apps (the player and the recorder client) talk to two ports on this phone (127.0.0.1), and each of their
 * connections travels as its own data channel straight to the sharing phone, which passes it to the recorder.
 */
class Tunnel(private val ctx: Context, val link: Link, val serial: String) {
    private val keys = Crypto.Keys(link.code)
    private var pc: PeerConnection? = null
    private val obs = Rtc.Obs()
    private val httpSrv = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val rtspSrv = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val n = AtomicInteger()
    private val dead = AtomicBoolean(false)
    @Volatile var lastUse = System.currentTimeMillis()

    val endpoint: Endpoint get() = Endpoint("127.0.0.1", httpSrv.localPort, rtspSrv.localPort, SocketFactory.getDefault(), true)

    fun alive(): Boolean = !dead.get() && obs.state == PeerConnection.PeerConnectionState.CONNECTED

    fun open(timeoutMs: Long = 30_000) {
        val id = UUID.randomUUID().toString()
        val p = Rtc.factory(ctx).createPeerConnection(Rtc.config(), obs) ?: throw IOException("Can't start the link")
        pc = p
        obs.onState = { s -> if (s == PeerConnection.PeerConnectionState.FAILED || s == PeerConnection.PeerConnectionState.CLOSED) close() }
        p.createDataChannel("ctl", DataChannel.Init().apply { ordered = true })
        val offer = Rtc.offer(p, obs)
        val answer = Signal.request(keys, JSONObject().put("t", "offer").put("id", id).put("serial", serial).put("sdp", offer),
            "answer", id, 25_000)
        if (answer.optString("err").isNotEmpty()) throw IOException(answer.optString("err"))
        Rtc.setAnswer(p, answer.getString("sdp"))
        if (!obs.connected.await(timeoutMs, TimeUnit.MILLISECONDS))
            throw IOException("The two phones couldn't connect directly on these networks")
        accept(httpSrv, 'h'); accept(rtspSrv, 'r')
    }

    private fun accept(srv: ServerSocket, kind: Char) {
        Thread {
            while (!dead.get()) {
                val s = runCatching { srv.accept() }.getOrNull() ?: break
                lastUse = System.currentTimeMillis()
                val p = pc ?: break
                val dc = runCatching { p.createDataChannel("$kind${n.incrementAndGet()}", DataChannel.Init().apply { ordered = true }) }.getOrNull()
                if (dc == null) { runCatching { s.close() }; continue }
                Pipe.join(dc, { s })
            }
        }.apply { isDaemon = true; name = "tunnel-$kind" }.start()
    }

    fun close() {
        if (!dead.compareAndSet(false, true)) return
        runCatching { httpSrv.close() }; runCatching { rtspSrv.close() }
        val p = pc; pc = null
        Thread { runCatching { p?.close() }; runCatching { p?.dispose() } }.start()
    }
}

/** Sends a sealed note and waits for the matching reply in the same mailbox. */
object Signal {
    fun request(keys: Crypto.Keys, msg: JSONObject, want: String, id: String, timeoutMs: Long): JSONObject {
        val stop = AtomicBoolean(false)
        val ready = CountDownLatch(1)
        val got = LinkedBlockingQueue<JSONObject>()
        val t = Thread {
            while (!stop.get()) {
                runCatching {
                    Mailbox.listen(keys.topic, System.currentTimeMillis() / 1000 - 5, stop, { ready.countDown() }) { text ->
                        val o = Crypto.open(keys, text) ?: return@listen
                        if (o.optString("from") == "r" && o.optString("t") == want && o.optString("id") == id) got.offer(o)
                    }
                }.onFailure { ready.countDown(); try { Thread.sleep(1500) } catch (_: InterruptedException) { return@Thread } }
            }
        }.apply { isDaemon = true; start() }
        try {
            ready.await(15, TimeUnit.SECONDS)
            Mailbox.post(keys.topic, Crypto.seal(keys, msg.put("from", "v")))
            return got.poll(timeoutMs, TimeUnit.MILLISECONDS)
                ?: throw IOException("The sharing phone didn't answer. Is it on, with SYED CCTV sharing turned on?")
        } finally {
            stop.set(true); Mailbox.cut(keys.topic, stop); t.interrupt()
        }
    }

    /** Asks a sharing phone which recorders it can reach. */
    fun hello(link: Link): List<SharedDvr> {
        val keys = Crypto.Keys(link.code)
        val id = UUID.randomUUID().toString()
        val o = request(keys, JSONObject().put("t", "hello").put("id", id), "here", id, 20_000)
        val a = o.optJSONArray("dvrs") ?: JSONArray()
        return (0 until a.length()).map { a.getJSONObject(it) }.map {
            SharedDvr(it.optString("serial"), it.optString("model"), it.optString("name"), it.optString("user"), it.optString("pass"))
        }
    }
}

/** Keeps open links per recorder and finds a way to reach a recorder from far away. */
object Remote {
    private val tunnels = ConcurrentHashMap<String, Tunnel>()
    private val locks = ConcurrentHashMap<String, Any>()

    fun endpoint(ctx: Context, serial: String): Endpoint? {
        tunnels[serial]?.let { if (it.alive()) { it.lastUse = System.currentTimeMillis(); return it.endpoint } else { it.close(); tunnels.remove(serial) } }
        if (!Net.online()) return null
        val lock = locks.getOrPut(serial) { Any() }
        synchronized(lock) {
            tunnels[serial]?.let { if (it.alive()) return it.endpoint }
            val links = Store.links.toList().sortedByDescending { serial in it.serials }
            var last: Throwable? = null
            for (l in links) {
                val t = Tunnel(ctx, l, serial)
                try {
                    t.open()
                    tunnels[serial] = t
                    lastError.remove(serial)
                    return t.endpoint
                } catch (e: Throwable) {
                    last = e; t.close()
                }
            }
            last?.let { lastError[serial] = it.message ?: "Couldn't connect" }
            return null
        }
    }

    val lastError = ConcurrentHashMap<String, String>()

    fun drop(serial: String) { tunnels.remove(serial)?.close() }
    fun adopt(t: Tunnel) { tunnels.put(t.serial, t)?.let { if (it !== t) it.close() } }
    fun dropAll() { tunnels.values.forEach { it.close() }; tunnels.clear() }
}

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
        Thread { while (!stop.get()) { runCatching { refresh() }; sleepQuiet(180_000) } }.apply { isDaemon = true }.start()
        var since = System.currentTimeMillis() / 1000
        while (!stop.get()) {
            try {
                Mailbox.listen(keys.topic, since, stop, {}) { text -> handle(text) }
            } catch (t: Throwable) {
                Log.d(TAG, "mailbox: ${t.message}")
                sleepQuiet(4000)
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
                    if (obs.state != PeerConnection.PeerConnectionState.CONNECTED) peers.remove(id)?.let { runCatching { it.close(); it.dispose() } }
                    onChange()
                }.start()
            } else onChange()
        }
        val ans = Rtc.answer(pc, obs, sdp)
        reply(JSONObject().put("t", "answer").put("id", id).put("sdp", ans))
        Thread {
            if (!obs.connected.await(40, TimeUnit.SECONDS)) peers.remove(id)?.let { runCatching { it.close(); it.dispose() } }
        }.start()
    }

    fun viewers(): Int = peers.size

    fun stop() {
        stop.set(true); Mailbox.cut(keys.topic, stop)
        peers.values.forEach { runCatching { it.close(); it.dispose() } }
        peers.clear()
    }
}
