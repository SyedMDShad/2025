package bd.shad.cam

import java.io.BufferedInputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * A tiny local server so the phone's video player can play a recording that is on the camera phone.
 * The player opens http://127.0.0.1:<port>/clip/NAME and this forwards it over the Wi-Fi with the PIN.
 */
object LocalProxy {
    private var server: ServerSocket? = null
    private val pool = Executors.newCachedThreadPool { r -> Thread(r, "proxy").apply { isDaemon = true } }
    private val cams = ConcurrentHashMap<String, SavedCam>()

    @Synchronized
    fun url(cam: SavedCam, path: String): String {
        cams[cam.id] = cam
        val s = server ?: ServerSocket(0, 16, InetAddress.getByName("127.0.0.1")).also { ss ->
            server = ss
            Thread({ while (true) { val c = runCatching { ss.accept() }.getOrNull() ?: break; pool.execute { serve(c) } } }, "proxy-accept")
                .apply { isDaemon = true; start() }
        }
        return "http://127.0.0.1:${s.localPort}/${cam.id}$path"
    }

    private fun serve(c: Socket) {
        var up: Socket? = null
        try {
            val i = BufferedInputStream(c.getInputStream())
            val first = line(i) ?: return
            val parts = first.split(" ")
            if (parts.size < 3) return
            val headers = ArrayList<String>()
            while (true) { val l = line(i) ?: break; if (l.isEmpty()) break; headers.add(l) }
            val full = parts[1].removePrefix("/")
            val id = full.substringBefore('/')
            val cam = cams[id] ?: return
            val path = "/" + full.substringAfter('/', "")
            val u = Net.connect(cam.host, cam.port)
            up = u
            val uo = u.getOutputStream()
            val sb = StringBuilder("${parts[0]} $path HTTP/1.1\r\nHost: ${cam.host}:${cam.port}\r\nX-Key: ${cam.pin}\r\nConnection: close\r\n")
            headers.filter { h -> val k = h.substringBefore(':').trim().lowercase(); k == "range" || k == "accept" || k == "if-range" }
                .forEach { sb.append(it).append("\r\n") }
            sb.append("\r\n")
            uo.write(sb.toString().toByteArray()); uo.flush()
            val ui = u.getInputStream()
            val co = c.getOutputStream()
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = ui.read(buf)
                if (n <= 0) break
                co.write(buf, 0, n)
            }
            co.flush()
        } catch (_: Throwable) {
        } finally {
            runCatching { up?.close() }
            runCatching { c.close() }
        }
    }

    private fun line(i: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val b = i.read()
            if (b < 0) return if (sb.isEmpty()) null else sb.toString()
            if (b == '\n'.code) return sb.toString().trimEnd('\r')
            sb.append(b.toChar())
            if (sb.length > 8192) return null
        }
    }
}
