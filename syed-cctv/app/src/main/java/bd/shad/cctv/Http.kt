package bd.shad.cctv

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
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

/** Login details for one recorder, with the Digest challenge kept so later requests need one trip. */
class Auth(val user: String, val pass: String) {
    private var ch: Map<String, String>? = null
    private var basic = false
    private var nc = 0
    @Volatile var learnedAt = 0L
    private val rnd = SecureRandom()

    @Synchronized fun hasChallenge() = ch != null || basic

    @Synchronized fun learn(headers: List<String>?): Boolean {
        if (headers.isNullOrEmpty()) return false
        val d = headers.firstOrNull { it.trim().startsWith("Digest", true) }
        if (d != null) { ch = parse(d.trim().substring(6)); basic = false; nc = 0; learnedAt = System.currentTimeMillis(); return true }
        if (headers.any { it.trim().startsWith("Basic", true) }) { basic = true; ch = null; return true }
        return false
    }

    @Synchronized fun header(method: String, uri: String): String? {
        if (basic) return "Basic " + android.util.Base64.encodeToString("$user:$pass".toByteArray(), android.util.Base64.NO_WRAP)
        val c = ch ?: return null
        val realm = c["realm"] ?: ""
        val nonce = c["nonce"] ?: ""
        val qop = c["qop"]?.split(',')?.map { it.trim() }?.firstOrNull { it == "auth" }
        val ha1 = md5("$user:$realm:$pass")
        val ha2 = md5("$method:$uri")
        nc++
        val ncs = "%08x".format(nc)
        val cnonce = ByteArray(8).also { rnd.nextBytes(it) }.joinToString("") { "%02x".format(it) }
        val resp = if (qop != null) md5("$ha1:$nonce:$ncs:$cnonce:$qop:$ha2") else md5("$ha1:$nonce:$ha2")
        val sb = StringBuilder("Digest username=\"$user\", realm=\"$realm\", nonce=\"$nonce\", uri=\"$uri\", algorithm=MD5, response=\"$resp\"")
        c["opaque"]?.let { sb.append(", opaque=\"$it\"") }
        if (qop != null) sb.append(", qop=$qop, nc=$ncs, cnonce=\"$cnonce\"")
        return sb.toString()
    }

    private fun parse(s: String): Map<String, String> {
        val m = HashMap<String, String>()
        Regex("""(\w+)\s*=\s*(?:"([^"]*)"|([^,\s]+))""").findAll(s).forEach {
            m[it.groupValues[1].lowercase()] = it.groupValues[2].ifEmpty { it.groupValues[3] }
        }
        return m
    }

    companion object {
        fun md5(s: String): String = MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}

/** A small HTTP/1.1 client that can speak to Hikvision recorders (Digest login, chunked answers, GET with a body). */
object Http {
    private fun readLine(i: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val b = i.read()
            if (b < 0) return if (sb.isEmpty()) null else sb.toString()
            if (b == '\n'.code) return sb.toString().trimEnd('\r')
            sb.append(b.toChar())
            if (sb.length > 16384) throw IOException("Header too long")
        }
    }

    fun raw(ep: Endpoint, method: String, path: String, auth: String?, body: ByteArray?, ctype: String, timeoutMs: Int, extra: String? = null): HttpResp {
        val s = ep.factory.createSocket()
        try {
            s.connect(InetSocketAddress(ep.host, ep.http), if (ep.remote) 15000 else 5000)
            s.soTimeout = timeoutMs
            s.tcpNoDelay = true
            val head = StringBuilder("$method $path HTTP/1.1\r\nHost: ${ep.host}:${ep.http}\r\nConnection: close\r\nUser-Agent: SYED-CCTV\r\nAccept: */*\r\n")
            if (auth != null) head.append("Authorization: $auth\r\n")
            if (extra != null) head.append(extra)
            if (body != null) head.append("Content-Type: $ctype\r\nContent-Length: ${body.size}\r\n")
            else if (method == "POST" || method == "PUT") head.append("Content-Length: 0\r\n")
            head.append("\r\n")
            val out = s.getOutputStream()
            out.write(head.toString().toByteArray())
            if (body != null) out.write(body)
            out.flush()
            val i = BufferedInputStream(s.getInputStream(), 64 * 1024)
            val status = readLine(i) ?: throw IOException("No answer")
            val code = status.split(" ").getOrNull(1)?.toIntOrNull() ?: throw IOException("Bad answer")
            val h = HashMap<String, MutableList<String>>()
            while (true) {
                val l = readLine(i) ?: break
                if (l.isEmpty()) break
                val k = l.indexOf(':')
                if (k > 0) h.getOrPut(l.substring(0, k).trim().lowercase()) { mutableListOf() } += l.substring(k + 1).trim()
            }
            val te = h["transfer-encoding"]?.firstOrNull()?.lowercase()
            val len = h["content-length"]?.firstOrNull()?.toLongOrNull()
            val stream: InputStream = when {
                method == "HEAD" || code == 204 || code == 304 -> LimitedIn(i, 0)
                te != null && te.contains("chunked") -> ChunkedIn(i)
                len != null -> LimitedIn(i, len)
                else -> i
            }
            return HttpResp(code, h, stream, s)
        } catch (t: Throwable) {
            runCatching { s.close() }; throw t
        }
    }

    /**
     * One request with the recorder's login. Answers the Digest challenge by itself. A wrong password costs at most
     * one try on the recorder, so its lock-out counter is never used up by this app.
     */
    fun call(ep: Endpoint, auth: Auth, method: String, path: String, body: ByteArray? = null,
             ctype: String = "application/xml; charset=UTF-8", timeoutMs: Int = 20000, extra: String? = null): HttpResp {
        val hadChallenge = auth.hasChallenge()
        val before = auth.learnedAt
        val r = raw(ep, method, path, auth.header(method, path), body, ctype, timeoutMs, extra)
        if (r.code != 401) return r
        val wa = r.headers["www-authenticate"]
        val stale = wa?.any { it.contains("stale=\"true\"", true) || it.contains("stale=true", true) } == true
        // Another request learned a newer challenge meanwhile (the login helper is shared): just ask again with it.
        if (hadChallenge && auth.learnedAt != before) { r.close(); return raw(ep, method, path, auth.header(method, path), body, ctype, timeoutMs, extra) }
        // A fresh challenge that is refused means the password itself is wrong. An old one may just have expired.
        if (hadChallenge && !stale && System.currentTimeMillis() - auth.learnedAt < 20_000) return r
        r.close()
        if (!auth.learn(wa)) return raw(ep, method, path, null, body, ctype, timeoutMs, extra)
        return raw(ep, method, path, auth.header(method, path), body, ctype, timeoutMs, extra)
    }
}

class LimitedIn(private val i: InputStream, private var left: Long) : InputStream() {
    override fun read(): Int { if (left <= 0) return -1; val b = i.read(); if (b >= 0) left--; return b }
    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (left <= 0) return -1
        val n = i.read(b, off, minOf(len.toLong(), left).toInt())
        if (n > 0) left -= n
        return n
    }
}

class ChunkedIn(private val i: InputStream) : InputStream() {
    private var left = 0L
    private var done = false

    private fun line(): String {
        val sb = StringBuilder()
        while (true) {
            val b = i.read()
            if (b < 0) { done = true; return sb.toString() }
            if (b == '\n'.code) return sb.toString().trim()
            sb.append(b.toChar())
        }
    }

    private fun next(): Boolean {
        if (done) return false
        if (left > 0) return true
        var l = line()
        if (l.isEmpty() && !done) l = line()
        val n = l.substringBefore(';').trim().toLongOrNull(16) ?: run { done = true; return false }
        if (n == 0L) { done = true; return false }
        left = n
        return true
    }

    override fun read(): Int { if (!next()) return -1; val b = i.read(); if (b < 0) { done = true; return -1 }; left--; return b }
    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (!next()) return -1
        val n = i.read(b, off, minOf(len.toLong(), left).toInt())
        if (n < 0) { done = true; return -1 }
        left -= n
        return n
    }
}
