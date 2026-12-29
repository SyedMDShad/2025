package bd.shad.cctv

import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetSocketAddress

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
