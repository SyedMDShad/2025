package bd.shad.cam

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.InputStream
import java.net.Socket

/** Reads the live picture stream from a camera. Reconnects by itself. */
class MjpegReader(private val cam: () -> SavedCam, private val onFrame: (Bitmap) -> Unit, private val onState: (String) -> Unit) {
    @Volatile private var on = false
    private var thread: Thread? = null
    @Volatile private var sock: java.net.Socket? = null
    @Volatile var fps = 15

    fun start() {
        if (on) return
        on = true
        thread = Thread({ run() }, "mjpeg").apply { start() }
    }

    fun stop() { on = false; runCatching { sock?.close() }; thread?.interrupt() }

    private fun run() {
        var fails = 0
        while (on) {
            try {
                onState(if (fails == 0) "connecting" else "reconnecting")
                val c = cam()
                val r = Net.request(c.host, c.port, c.pin, "GET", "/video?fps=$fps", 10_000)
                sock = r.sock
                if (r.code == 401) { r.close(); onState("pin"); return }
                if (r.code != 200) { r.close(); throw java.io.IOException("HTTP ${r.code}") }
                val i = r.body
                var first = true
                val opts = BitmapFactory.Options().apply { inMutable = true }
                while (on) {
                    var len = -1
                    while (true) {
                        val l = readLine(i) ?: throw java.io.EOFException()
                        if (l.isEmpty() && len >= 0) break
                        if (l.startsWith("Content-Length", true)) len = l.substringAfter(':').trim().toIntOrNull() ?: -1
                    }
                    val buf = ByteArray(len)
                    var got = 0
                    while (got < len) { val n = i.read(buf, got, len - got); if (n <= 0) throw java.io.EOFException(); got += n }
                    val bmp = BitmapFactory.decodeByteArray(buf, 0, len, opts)
                    if (bmp != null) {
                        if (first) { onState("live"); first = false; fails = 0 }
                        onFrame(bmp)
                    }
                }
                r.close()
            } catch (t: Throwable) {
                if (!on) break
                fails++
                onState(if (fails >= 3) "offline" else "reconnecting")
                runCatching { Thread.sleep(if (fails < 3) 800L else 3000L) }
            }
        }
    }

    private fun readLine(i: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val b = i.read()
            if (b < 0) return null
            if (b == '\n'.code) return sb.toString().trimEnd('\r')
            sb.append(b.toChar())
            if (sb.length > 1024) return null
        }
    }
}
