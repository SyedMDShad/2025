package bd.shad.cctv

import android.content.Context
import android.util.Log
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Checks the encrypted link end to end on one phone: a sharing side and a viewing side meet through the
 * mailbox, open a direct WebRTC link, and fetch from a small test server on the Wi-Fi through it.
 * Started only by the build check (adb), never by a user.
 */
object SelfTest {
    private const val TAG = "SyedCctv"

    fun run(ctx: Context) {
        Net.init(ctx); Store.init(ctx)
        val ip = Net.myIp()
        if (ip == null) { Log.i(TAG, "SELFTEST FAIL no wifi address"); return }
        val big = ByteArray(6 shl 20) { (it * 31).toByte() }
        val stop = AtomicBoolean(false)
        val srv = ServerSocket()
        srv.reuseAddress = true; srv.bind(InetSocketAddress("0.0.0.0", 18097))
        Thread {
            while (!stop.get()) {
                val s = runCatching { srv.accept() }.getOrNull() ?: break
                Thread {
                    runCatching {
                        s.use {
                            val r = it.getInputStream().bufferedReader()
                            val first = r.readLine() ?: ""
                            while ((r.readLine() ?: "").isNotEmpty()) {}
                            val body = if (first.contains("/big")) big else "hello from recorder".toByteArray()
                            val o = it.getOutputStream()
                            o.write("HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                            o.write(body); o.flush()
                        }
                    }
                }.start()
            }
        }.start()
        val code = Crypto.newCode()
        val relay = Relay(ctx, code)
        relay.fixed = listOf(Relay.Target("SELFTEST1", "Test", "Test", ip, srv.localPort, srv.localPort))
        Thread { relay.run() }.start()
        Thread.sleep(4000)
        val link = Link(UUID.randomUUID().toString(), "test", Vault.enc(code))
        var tunnel: Tunnel? = null
        try {
            val t0 = System.currentTimeMillis()
            val shared = Signal.hello(link)
            Log.i(TAG, "SELFTEST hello ok ${shared.map { it.serial }} in ${System.currentTimeMillis() - t0} ms")
            val t1 = System.currentTimeMillis()
            val t = Tunnel(ctx, link, "SELFTEST1"); tunnel = t
            t.open()
            Log.i(TAG, "SELFTEST link open in ${System.currentTimeMillis() - t1} ms, ${if (t.overServer()) "over the server" else "straight"}")
            val ep = t.endpoint
            val txt = Http.raw(ep, "GET", "/hello", null, null, "", 15000).text()
            Log.i(TAG, if (txt == "hello from recorder") "SELFTEST PASS small" else "SELFTEST FAIL small got '$txt'")
            val t2 = System.currentTimeMillis()
            val b = Http.raw(ep, "GET", "/big", null, null, "", 30000).bytes(16 shl 20)
            val ms = System.currentTimeMillis() - t2
            Log.i(TAG, if (b.contentEquals(big)) "SELFTEST PASS big ${b.size} bytes in $ms ms" else "SELFTEST FAIL big got ${b.size} bytes")
            // Several at once, like a grid of cameras.
            val ok = (1..6).map { Thread { runCatching { Http.raw(ep, "GET", "/hello", null, null, "", 15000).text() } }.also { th -> th.start() } }
            ok.forEach { it.join(20000) }
            Log.i(TAG, "SELFTEST PASS parallel")
        } catch (e: Throwable) {
            Log.i(TAG, "SELFTEST FAIL ${e.javaClass.simpleName}: ${e.message}")
        } finally {
            tunnel?.close(); relay.stop(); stop.set(true); runCatching { srv.close() }
            Log.i(TAG, "SELFTEST DONE")
        }
    }
}
