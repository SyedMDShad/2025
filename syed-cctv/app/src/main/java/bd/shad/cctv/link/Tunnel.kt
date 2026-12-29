package bd.shad.cctv

import android.content.Context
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
        obs.onState = { s ->
            if (s == PeerConnection.PeerConnectionState.FAILED || s == PeerConnection.PeerConnectionState.CLOSED) { close(); LinkKeeper.kick(serial) }
            // A short gap heals by itself; after a few seconds a new link is quicker than waiting.
            if (s == PeerConnection.PeerConnectionState.DISCONNECTED) Thread {
                Thread.sleep(4000)
                if (!dead.get() && obs.state != PeerConnection.PeerConnectionState.CONNECTED) { close(); LinkKeeper.kick(serial) }
            }.apply { isDaemon = true }.start()
        }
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
        Thread { runCatching { p?.close() } }.start()
    }
}
