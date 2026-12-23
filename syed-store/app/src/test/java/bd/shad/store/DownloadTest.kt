package bd.shad.store

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.security.MessageDigest

class DownloadTest {
    private val data = ByteArray(500_000) { (it * 31 % 251).toByte() }
    private val sha = MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }
    private lateinit var server: HttpServer
    private lateinit var dir: File
    private lateinit var out: File
    private val ranges = mutableListOf<String?>()
    private var handler: (HttpExchange, Int) -> Unit = { _, _ -> }

    @Before fun up() {
        dir = Files.createTempDirectory("dl").toFile()
        out = File(dir, "a.apk")
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { x ->
            val r = x.requestHeaders.getFirst("Range")
            ranges += r
            try { handler(x, r?.removePrefix("bytes=")?.removeSuffix("-")?.toInt() ?: 0) } catch (e: java.io.IOException) { }
            x.close()
        }
        server.start()
    }

    @After fun down() { server.stop(0); dir.deleteRecursively() }

    private fun get(exact: Boolean = true, hash: String? = sha) = Download.fetch(
        Source("http://127.0.0.1:${server.address.port}/a", data.size.toLong(), exact, hash),
        out, { false }, { true }, { }) { _, _ -> }

    private fun full(x: HttpExchange) {
        x.sendResponseHeaders(200, data.size.toLong()); x.responseBody.write(data)
    }

    private fun rest(x: HttpExchange, from: Int) {
        x.responseHeaders.add("Content-Range", "bytes $from-${data.size - 1}/${data.size}")
        x.sendResponseHeaders(206, (data.size - from).toLong()); x.responseBody.write(data, from, data.size - from)
    }

    @Test fun resumesAfterCut() {
        handler = { x, from ->
            if (from > 0) rest(x, from) else {
                x.sendResponseHeaders(200, data.size.toLong()); x.responseBody.write(data, 0, 200_000); x.responseBody.flush()
            }
        }
        assertArrayEquals(data, get().readBytes())
        assertEquals(2, ranges.size)
        assertNotNull(ranges[1])
        assertFalse(Download.part(out).exists())
    }

    @Test fun rangeNotSatisfiableMeansFinished() {
        Download.part(out).writeBytes(data)
        handler = { x, _ -> x.responseHeaders.add("Content-Range", "bytes */${data.size}"); x.sendResponseHeaders(416, -1) }
        assertArrayEquals(data, get(exact = false).readBytes())
    }

    @Test fun badHashTriesTwiceThenFails() {
        handler = { x, _ -> full(x) }
        try { get(hash = "00"); fail() } catch (e: DownloadError) { assertEquals(Fault.BAD, e.fault) }
        assertEquals(2, ranges.size)
        assertFalse(out.exists() || Download.part(out).exists())
    }

    @Test fun fullAnswerToRangeStartsFromZero() {
        Download.part(out).writeBytes(ByteArray(1000))
        handler = { x, _ -> full(x) }
        assertArrayEquals(data, get().readBytes())
        assertEquals(listOf<String?>("bytes=1000-"), ranges)
    }

    @Test fun missingFileIsGone() {
        handler = { x, _ -> x.sendResponseHeaders(404, -1) }
        try { get(); fail() } catch (e: DownloadError) { assertEquals(Fault.GONE, e.fault) }
    }
}
