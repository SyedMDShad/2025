package bd.shad.cam

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URLEncoder
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Talking to camera phones on the same Wi-Fi. Every connection is opened on the Wi-Fi network itself,
 * so it still works when a VPN (like Surfshark) is on and would otherwise take all traffic.
 */
object Net {
    private const val TAG = "SyedCam"
    lateinit var app: Context

    fun init(ctx: Context) { if (!::app.isInitialized) app = ctx.applicationContext }

    /** The Wi-Fi (or wired) network, even when a VPN is the main network. */
    @Suppress("DEPRECATION")
    fun localNetwork(): Network? {
        val cm = app.getSystemService(ConnectivityManager::class.java) ?: return null
        var best: Network? = null
        for (n in cm.allNetworks) {
            val c = cm.getNetworkCapabilities(n) ?: continue
            if (c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
            if (c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return n
            if (c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) best = n
        }
        return best
    }

    fun vpnOn(): Boolean = runCatching {
        val cm = app.getSystemService(ConnectivityManager::class.java)
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
    }.getOrDefault(false)

    fun onWifi(): Boolean = localNetwork() != null

    /** This phone's own address on the Wi-Fi, like 192.168.0.12. */
    fun myIp(): String? = runCatching {
        val cm = app.getSystemService(ConnectivityManager::class.java)
        val n = localNetwork() ?: return null
        cm.getLinkProperties(n)?.linkAddresses?.map { it.address }?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }?.hostAddress
    }.getOrNull()

    /** Opens a connection to a camera. Tries the Wi-Fi network first, then the normal way. */
    fun connect(host: String, port: Int, timeoutMs: Int = 4000): Socket {
        val addr = InetSocketAddress(host, port)
        val n = localNetwork()
        if (n != null) {
            val s = runCatching { n.socketFactory.createSocket() }.getOrNull()
            if (s != null) {
                try { s.connect(addr, timeoutMs); return s } catch (t: Throwable) { runCatching { s.close() } }
            }
        }
        val s = Socket()
        try { s.connect(addr, timeoutMs) } catch (t: Throwable) { runCatching { s.close() }; throw t }
        return s
    }

    class Resp(val code: Int, val headers: Map<String, String>, val body: InputStream, val sock: Socket) {
        fun bytes(max: Int = 32 shl 20): ByteArray = sock.use {
            val len = headers["content-length"]?.toIntOrNull()
            val bos = ByteArrayOutputStream(len ?: 8192)
            val buf = ByteArray(16 * 1024)
            var left = len ?: Int.MAX_VALUE
            while (left > 0 && bos.size() < max) {
                val n = body.read(buf, 0, minOf(buf.size, left))
                if (n <= 0) break
                bos.write(buf, 0, n); left -= n
            }
            bos.toByteArray()
        }
        fun text() = String(bytes(), Charsets.UTF_8)
        fun json() = JSONObject(text())
        fun close() = runCatching { sock.close() }
    }

    private fun readLine(i: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val b = i.read()
            if (b < 0) return if (sb.isEmpty()) null else sb.toString()
            if (b == '\n'.code) return sb.toString().trimEnd('\r')
            sb.append(b.toChar())
            if (sb.length > 8192) return null
        }
    }

    /** One HTTP request to a camera. The caller reads the body and closes it. */
    fun request(host: String, port: Int, pin: String, method: String, path: String,
                readTimeoutMs: Int = 8000, extraHeaders: String = "", body: ((OutputStream) -> Unit)? = null): Resp {
        val s = connect(host, port)
        s.soTimeout = readTimeoutMs
        s.tcpNoDelay = true
        val out = s.getOutputStream()
        val head = StringBuilder("$method $path HTTP/1.1\r\nHost: $host:$port\r\nX-Key: $pin\r\nConnection: close\r\n")
        head.append(extraHeaders)
        if (body == null && method == "POST") head.append("Content-Length: 0\r\n")
        head.append("\r\n")
        out.write(head.toString().toByteArray()); out.flush()
        body?.invoke(out)
        val i = BufferedInputStream(s.getInputStream(), 32 * 1024)
        val status = readLine(i) ?: run { s.close(); throw java.io.IOException("No answer") }
        val code = status.split(" ").getOrNull(1)?.toIntOrNull() ?: 0
        val h = HashMap<String, String>()
        while (true) {
            val l = readLine(i) ?: break
            if (l.isEmpty()) break
            val k = l.indexOf(':')
            if (k > 0) h[l.substring(0, k).trim().lowercase()] = l.substring(k + 1).trim()
        }
        return Resp(code, h, i, s)
    }

    fun get(c: SavedCam, path: String, timeoutMs: Int = 8000): Resp = request(c.host, c.port, c.pin, "GET", path, timeoutMs)

    fun getJson(c: SavedCam, path: String): JSONObject {
        val r = get(c, path)
        if (r.code == 401) { r.close(); throw PinException() }
        if (r.code != 200) { r.close(); throw java.io.IOException("HTTP ${r.code}") }
        return r.json()
    }

    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    class PinException : java.io.IOException("Wrong PIN")

    /** Asks an address whether a CCTV camera is there. */
    fun hello(host: String, port: Int, timeoutMs: Int = 1500): Found? = runCatching {
        val s = connect(host, port, timeoutMs)
        s.soTimeout = timeoutMs * 2
        s.getOutputStream().write("GET /hello HTTP/1.1\r\nHost: $host\r\nConnection: close\r\n\r\n".toByteArray())
        val i = BufferedInputStream(s.getInputStream())
        val st = readLine(i)
        while (true) { val l = readLine(i) ?: break; if (l.isEmpty()) break }
        val txt = s.use { String(i.readBytes(), Charsets.UTF_8) }
        if (st?.contains(" 200") != true) return null
        val o = JSONObject(txt)
        if (o.optString("app") != "SYED Cam") return null
        Found(o.optString("name"), host, port, o.optString("token"), o.optString("mode"))
    }.getOrNull()

    data class Found(val name: String, val host: String, val port: Int, val token: String, val mode: String)

    /** Looks at every address on this Wi-Fi for cameras. Works even when the phone hides from Wi-Fi discovery. */
    fun scan(port: Int = 8765, onFound: (Found) -> Unit) {
        val ip = myIp() ?: return
        val base = ip.substringBeforeLast('.')
        val pool = Executors.newFixedThreadPool(48)
        for (i in 1..254) {
            val h = "$base.$i"
            if (h == ip) continue
            pool.execute { hello(h, port, 700)?.let(onFound) }
        }
        pool.shutdown()
        pool.awaitTermination(20, TimeUnit.SECONDS)
    }
}
