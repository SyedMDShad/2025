package bd.shad.cctv

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import org.webrtc.DataChannel
import org.webrtc.PeerConnection
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.net.SocketFactory

/** The sharing phone answered, but this recorder is not on its Wi-Fi. */
class NotThere(msg: String) : IOException(msg)

/**
 * The viewing side: an encrypted link to one recorder through the sharing phone at that place.
 * Local apps (the player and the recorder client) talk to two ports on this phone (127.0.0.1), and each of their
 * connections travels on its own to the sharing phone, which passes it to the recorder.
 *
 * Two ways lead there. First the straight one between the two phones (WebRTC). When the networks don't let that through, and the choice
 * in Settings allows it, the one over a free server in the middle ([Middle]).
 */
class Tunnel(private val ctx: Context, val link: Link, val serial: String) {
    private val keys = Crypto.Keys(link.code)
    private var pc: PeerConnection? = null
    private var obs = Rtc.Obs()
    @Volatile private var mid: Middle.Way? = null
    private val httpSrv = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val rtspSrv = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val n = AtomicInteger()
    private val dead = AtomicBoolean(false)
    @Volatile var lastUse = System.currentTimeMillis()

    val endpoint: Endpoint get() = Endpoint("127.0.0.1", httpSrv.localPort, rtspSrv.localPort, SocketFactory.getDefault(), true)

    fun alive(): Boolean = !dead.get() && (mid?.alive ?: (obs.state == PeerConnection.PeerConnectionState.CONNECTED))

    /** True while the video goes over the server in the middle. */
    fun overServer(): Boolean = mid?.let { !it.direct() } ?: false

    /** [say] gets a line for the screen at every step. */
    fun open(say: (String) -> Unit = {}) {
        val auto = Store.linkAuto.value
        val at = Net.name() + "|" + link.id
        // The straight way failed here a moment ago and the server worked: no waiting for the same failure again.
        val skip = auto && (blocked[at] ?: 0) > System.currentTimeMillis() - 30 * 60_000L
        var why = ""
        if (!skip) {
            say("Linking the two phones…")
            try { direct(if (auto) 12_000 else 30_000); blocked.remove(at); serve(); Log.d(TAG, "link: straight"); return }
            catch (e: NotThrough) { why = e.message!!; Log.d(TAG, "link: $why"); if (!auto || !e.server) throw e }
        }
        val rest = restUntil - System.currentTimeMillis()
        if (rest > 0) throw IOException(why.ifEmpty { "The two phones couldn't connect directly" } + ". " + restWhy)
        say("The direct way is blocked, going over the free server…")
        try { middle(); misses = 0; blocked[at] = System.currentTimeMillis(); serve() }
        catch (e: NoMiddle) {
            blocked.remove(at)
            // A server that refuses is left alone for a while. The straight way goes on being tried.
            restUntil = System.currentTimeMillis() + 60_000L * intArrayOf(5, 10, 30)[minOf(misses++, 2)]
            restWhy = "Also, " + e.message + "."
            throw IOException(why.ifEmpty { "The two phones couldn't connect directly" } + ". " + restWhy)
        }
    }

    /** The straight way did not come about. [server]: the sharing phone can use the free server. */
    private class NotThrough(msg: String, val server: Boolean) : IOException(msg)

    private fun direct(timeoutMs: Long) {
        val id = UUID.randomUUID().toString()
        val o = Rtc.Obs(); obs = o
        val p = Rtc.factory(ctx).createPeerConnection(Rtc.config(), o) ?: throw IOException("Can't start the link")
        pc = p
        try {
            p.createDataChannel("ctl", DataChannel.Init().apply { ordered = true })
            val offer = Rtc.offer(p, o)
            val answer = Signal.request(keys, JSONObject().put("t", "offer").put("id", id).put("serial", serial).put("sdp", offer),
                "answer", id, 25_000)
            if (answer.optString("err").isNotEmpty()) throw NotThere(answer.optString("err"))
            val sdp = answer.getString("sdp")
            Rtc.setAnswer(p, sdp)
            if (!o.connected.await(timeoutMs, TimeUnit.MILLISECONDS) || o.state != PeerConnection.PeerConnectionState.CONNECTED) {
                val m = answer.optInt("mid", -1)
                throw NotThrough(when {
                    !Rtc.seenOutside(offer) -> "This phone's network or VPN lets no direct connection out"
                    !Rtc.seenOutside(sdp) -> "The sharing phone's network lets no direct connection out"
                    else -> "The two networks don't let the phones connect directly"
                } + when { !Store.linkAuto.value -> ". Settings, Connection, Automatic can go over the free server"
                    m < 0 -> ". Update CCTV on the sharing phone too, then it can go over the free server"
                    m == 0 -> ". The sharing phone is set to phone to phone only"
                    else -> "" }, m == 1)
            }
            o.onState = { s -> if (s == PeerConnection.PeerConnectionState.FAILED || s == PeerConnection.PeerConnectionState.CLOSED) close() }
        } catch (t: Throwable) { pc = null; Thread { runCatching { p.close() } }.start(); throw t }
    }

    private fun middle() {
        val me = Middle.address(ctx)
        val id = UUID.randomUUID().toString()
        val a = Signal.request(keys, JSONObject().put("t", "mid").put("id", id).put("serial", serial).put("me", me.id), "midok", id, 35_000)
        if (a.optString("err").isNotEmpty()) throw NotThere(a.optString("err"))
        if (a.optString("no").isNotEmpty()) throw NoMiddle("on the sharing phone " + a.optString("no"))
        val l = a.optJSONArray("at") ?: JSONArray()
        mid = Middle.join(ctx, Middle.Address(a.getString("key"), a.optString("relay"), (0 until l.length()).map { l.getString(it) }), serial) { close() }
        Log.d(TAG, "link: over the server")
    }

    private fun serve() {
        if (dead.get()) throw IOException("The link ended at once")
        accept(httpSrv, 'h'); accept(rtspSrv, 'r')
    }

    private fun accept(srv: ServerSocket, kind: Char) {
        Thread {
            while (!dead.get()) {
                val s = runCatching { srv.accept() }.getOrNull() ?: break
                lastUse = System.currentTimeMillis()
                mid?.let { it.carry(kind, s); return@let true } ?: run {
                    val dc = runCatching { pc!!.createDataChannel("$kind${n.incrementAndGet()}", DataChannel.Init().apply { ordered = true }) }.getOrNull()
                    if (dc == null) runCatching { s.close() } else Pipe.join(dc, { s })
                }
            }
        }.apply { isDaemon = true; name = "tunnel-$kind" }.start()
    }

    fun close() {
        if (!dead.compareAndSet(false, true)) return
        runCatching { httpSrv.close() }; runCatching { rtspSrv.close() }
        mid?.close()
        val p = pc; pc = null
        Thread { runCatching { p?.close() } }.start()
    }

    companion object {
        /** Network and sharing phone where only the server worked, and when. */
        private val blocked = ConcurrentHashMap<String, Long>()
        @Volatile private var restUntil = 0L
        @Volatile private var restWhy = ""
        @Volatile private var misses = 0
        /** Another network, or he asked himself. */
        fun fresh() { restUntil = 0; misses = 0; blocked.clear() }
    }
}
