package bd.shad.cctv

import android.content.Context
import android.util.Log
import org.json.JSONObject
import org.webrtc.DataChannel
import org.webrtc.PeerConnection
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.util.UUID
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
 */
class Tunnel(private val ctx: Context, val link: Link, val serial: String) {
    private val keys = Crypto.Keys(link.code)
    private var pc: PeerConnection? = null
    private var obs = Rtc.Obs()
    private val httpSrv = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val rtspSrv = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val n = AtomicInteger()
    private val dead = AtomicBoolean(false)
    @Volatile var lastUse = System.currentTimeMillis()

    val endpoint: Endpoint get() = Endpoint("127.0.0.1", httpSrv.localPort, rtspSrv.localPort, SocketFactory.getDefault(), true)

    fun alive(): Boolean = !dead.get() && obs.state == PeerConnection.PeerConnectionState.CONNECTED

    /** [say] gets a line for the screen at every step. */
    fun open(say: (String) -> Unit = {}) {
        say("Linking the two phones…")
        direct(30_000)
        serve()
        Log.d(TAG, "link: straight")
    }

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
                throw IOException(when {
                    !Rtc.seenOutside(offer) -> "This phone's network or VPN lets no direct connection out"
                    !Rtc.seenOutside(sdp) -> "The sharing phone's network lets no direct connection out"
                    else -> "The two networks don't let the phones connect directly"
                })
            }
            o.onState = { s -> if (s == PeerConnection.PeerConnectionState.FAILED || s == PeerConnection.PeerConnectionState.CLOSED) close() }
        } catch (t: Throwable) { pc = null; Thread { runCatching { p.close() } }.start(); throw t }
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
                val dc = runCatching { pc!!.createDataChannel("$kind${n.incrementAndGet()}", DataChannel.Init().apply { ordered = true }) }.getOrNull()
                if (dc == null) runCatching { s.close() } else Pipe.join(dc, { s })
            }
        }.apply { isDaemon = true; name = "tunnel-$kind" }.start()
    }

    fun close() {
        if (!dead.compareAndSet(false, true)) return
        runCatching { httpSrv.close() }; runCatching { rtspSrv.close() }
        val p = pc; pc = null
        Thread { runCatching { p?.close() } }.start()
    }
}
