package bd.shad.cctv

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.InputStream
import java.net.Socket
import javax.net.SocketFactory

/** Where a recorder can be reached right now: on the Wi-Fi itself, or through the encrypted link. */
data class Endpoint(val host: String, val http: Int, val rtsp: Int, val factory: SocketFactory, val remote: Boolean)

class HttpResp(val code: Int, val headers: Map<String, List<String>>, val body: InputStream, private val sock: Socket) : Closeable {
    fun header(n: String): String? = headers[n.lowercase()]?.firstOrNull()
    val length: Long get() = header("content-length")?.toLongOrNull() ?: -1L

    fun bytes(max: Int = 8 shl 20): ByteArray = use {
        val bos = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        while (bos.size() < max) {
            val n = body.read(buf); if (n < 0) break
            bos.write(buf, 0, n)
        }
        bos.toByteArray()
    }

    fun text(): String = String(bytes(), Charsets.UTF_8)
    override fun close() { runCatching { sock.close() } }
}
