package bd.shad.cam

import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * The small web server on the camera phone. Viewer phones on the same Wi-Fi connect to it.
 * Everything except /hello needs the camera's PIN (?k=PIN or the X-Key header).
 */
class CamServer(private val svc: CamService) {
    private var sock: ServerSocket? = null
    @Volatile private var on = false
    private val pool = Executors.newCachedThreadPool { r -> Thread(r, "web").apply { isDaemon = true } }
    private val watchers = AtomicInteger(0)
    private val badTries = ConcurrentHashMap<String, Pair<Int, Long>>()
    private val open = ConcurrentHashMap.newKeySet<Socket>()

    /** Starts listening. Returns the port, or -1 if no port could be opened. */
    fun start(port: Int): Int {
        for (p in listOf(port, port + 1, port + 2, port + 3, 0)) {
            val s = runCatching { ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(p), 32) } }.getOrNull() ?: continue
            sock = s; on = true
            Thread({ loop(s) }, "web-accept").apply { isDaemon = true; start() }
            Log.i(CamService.TAG, "server on port ${s.localPort}")
            return s.localPort
        }
        return -1
    }

    fun stop() {
        on = false
        runCatching { sock?.close() }
        open.forEach { runCatching { it.close() } }
        pool.shutdownNow()
        FrameHub.clients = 0
    }

    private fun loop(s: ServerSocket) {
        while (on) {
            val c = runCatching { s.accept() }.getOrNull() ?: if (on) continue else break
            open.add(c)
            runCatching { pool.execute { try { handle(c) } catch (_: Throwable) {} finally { open.remove(c); runCatching { c.close() } } } }
                .onFailure { open.remove(c); runCatching { c.close() } }
        }
    }

    private class Req(val method: String, val path: String, val query: Map<String, String>, val headers: Map<String, String>, val body: InputStream)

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

    private fun parse(i: InputStream): Req? {
        val first = readLine(i) ?: return null
        val parts = first.split(" ")
        if (parts.size < 2) return null
        val headers = HashMap<String, String>()
        while (true) {
            val l = readLine(i) ?: break
            if (l.isEmpty()) break
            val k = l.indexOf(':')
            if (k > 0) headers[l.substring(0, k).trim().lowercase()] = l.substring(k + 1).trim()
            if (headers.size > 60) return null
        }
        val raw = parts[1]
        val q = HashMap<String, String>()
        val qi = raw.indexOf('?')
        val path = if (qi >= 0) raw.substring(0, qi) else raw
        if (qi >= 0) raw.substring(qi + 1).split('&').forEach {
            val e = it.indexOf('=')
            if (e > 0) q[dec(it.substring(0, e))] = dec(it.substring(e + 1)) else if (it.isNotEmpty()) q[dec(it)] = ""
        }
        return Req(parts[0].uppercase(), dec(path), q, headers, i)
    }

    private fun dec(s: String) = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)

    private fun handle(c: Socket) {
        c.soTimeout = 20_000
        c.tcpNoDelay = true
        val input = BufferedInputStream(c.getInputStream(), 16 * 1024)
        val out = c.getOutputStream()
        val r = parse(input) ?: return
        val ip = c.inetAddress?.hostAddress ?: "?"
        if (r.method == "OPTIONS") { send(out, 204, "text/plain", ByteArray(0)); return }
        if (r.path == "/hello") { json(out, hello()); return }
        if (!authOk(r, ip)) {
            Thread.sleep(700)
            send(out, 401, "application/json", """{"error":"pin"}""".toByteArray())
            return
        }
        badTries.remove(ip)
        val p = r.path
        when {
            p == "/" || p == "/index.html" -> send(out, 200, "text/html; charset=utf-8", page(r.query["k"] ?: "").toByteArray())
            p == "/status" -> json(out, status())
            p == "/video" -> video(c, out, r.query["fps"]?.toIntOrNull() ?: 15)
            p == "/snap.jpg" -> {
                val j = svc.snapshot()
                if (j == null) send(out, 503, "text/plain", "No picture yet".toByteArray()) else send(out, 200, "image/jpeg", j)
            }
            p == "/audio.wav" -> audio(c, out)
            p == "/talk" && r.method == "POST" -> talk(r, out)
            p == "/cmd" -> json(out, cmd(r.query))
            p == "/clips" -> json(out, clips())
            p.startsWith("/clip/") -> clip(r, out, p.removePrefix("/clip/"))
            p.startsWith("/thumb/") -> {
                val f = Clips.find(svc, p.removePrefix("/thumb/"))
                val tf = f?.let { Clips.thumbFile(svc, it) }
                if (tf == null) send(out, 404, "text/plain", ByteArray(0)) else send(out, 200, "image/jpeg", tf.readBytes())
            }
            p == "/events" -> events(c, out)
            p == "/events/list" -> {
                val since = r.query["since"]?.toLongOrNull() ?: 0L
                val a = JSONArray()
                Data.events.filter { it.time > since }.take(200).forEach { a.put(it.json()) }
                json(out, a)
            }
            p.startsWith("/event/") -> {
                val name = p.removePrefix("/event/")
                val f = File(Data.eventsDir, name)
                if (!name.matches(Regex("^ev_\\d+\\.jpg$")) || !f.exists()) send(out, 404, "text/plain", ByteArray(0))
                else send(out, 200, "image/jpeg", f.readBytes())
            }
            else -> send(out, 404, "text/plain", "Not found".toByteArray())
        }
    }

    private fun authOk(r: Req, ip: String): Boolean {
        val now = System.currentTimeMillis()
        val (n, since) = badTries[ip] ?: (0 to now)
        if (n >= 8 && now - since < 60_000) return false
        val key = r.query["k"] ?: r.headers["x-key"] ?: ""
        if (key == Prefs.pin) return true
        badTries[ip] = (if (now - since > 60_000) 1 else n + 1) to (if (now - since > 60_000) now else since)
        return false
    }

    private fun hello() = JSONObject()
        .put("app", "SYED Cam").put("name", Prefs.camName).put("token", Prefs.token)
        .put("mode", svc.mode.key).put("v", 1)

    fun status(): JSONObject {
        val ev = Live.lastEvent.value
        return JSONObject()
            .put("name", Prefs.camName).put("token", Prefs.token)
            .put("mode", svc.mode.key).put("running", Live.running.value)
            .put("recording", Live.recording.value).put("recSince", Live.recSince.value)
            .put("manual", svc.manual?.let { if (it) "on" else "off" } ?: "auto")
            .put("night", Live.night.value).put("nightMode", Live.nightOverride.value?.let { if (it) "on" else "off" } ?: "auto")
            .put("torch", Live.torch.value).put("hasTorch", svc.hasTorch())
            .put("motion", Live.motion.value.toDouble()).put("sound", Live.sound.value.toDouble())
            .put("battery", Live.battery.value).put("charging", Live.charging.value)
            .put("speed", Live.speedKmh.value.toDouble()).put("viewers", Live.viewers.value)
            .put("front", Prefs.front).put("mic", !Live.noMic.value).put("micRate", svc.audio?.rate ?: 0)
            .put("talking", Live.talking.value).put("error", Live.error.value)
            .put("lastEvent", ev?.json() ?: JSONObject.NULL)
            .put("time", System.currentTimeMillis())
    }

    private fun cmd(q: Map<String, String>): JSONObject {
        val ok = when (q["do"]) {
            "rec_on" -> { svc.setManual(true); true }
            "rec_off" -> { svc.setManual(false); true }
            "rec_auto" -> { svc.manual = null; true }
            "torch_on" -> { svc.setTorch(true); true }
            "torch_off" -> { svc.setTorch(false); true }
            "switch" -> { svc.switchCamera(); true }
            "night_on" -> { Live.nightOverride.value = true; true }
            "night_off" -> { Live.nightOverride.value = false; true }
            "night_auto" -> { Live.nightOverride.value = null; true }
            "lock" -> svc.lockClip()
            "lockclip", "unlockclip" -> {
                val f = Clips.find(svc, q["name"] ?: "")
                val c = f?.let { Clips.parse(it) }
                if (c != null) { Clips.setLocked(svc, c, q["do"] == "lockclip"); true } else false
            }
            "delete" -> {
                val f = Clips.find(svc, q["name"] ?: "")
                val c = f?.let { Clips.parse(it) }
                if (c != null && c.name !in Clips.active) { Clips.delete(svc, c); true } else false
            }
            else -> false
        }
        return status().put("ok", ok)
    }

    private fun clips(): JSONArray {
        val a = JSONArray()
        Clips.list(svc).take(500).forEach { c ->
            a.put(JSONObject().put("name", c.name).put("mode", c.mode.key).put("start", c.start)
                .put("locked", c.locked).put("size", c.size).put("dur", Clips.durationMs(c.file)))
        }
        return a
    }

    // ---------- Streams ----------

    private fun viewerJoin() { Live.viewers.value = watchers.incrementAndGet(); svc.updateNote() }
    private fun viewerLeave() { Live.viewers.value = watchers.decrementAndGet().coerceAtLeast(0); svc.updateNote() }

    private fun video(c: Socket, out: OutputStream, fps: Int) {
        val gap = 1000L / fps.coerceIn(1, 30)
        c.soTimeout = 0
        c.sendBufferSize = 256 * 1024
        val b = "syedcamframe"
        out.write(("HTTP/1.1 200 OK\r\nContent-Type: multipart/x-mixed-replace; boundary=$b\r\n" +
            "Cache-Control: no-store\r\nConnection: close\r\nAccess-Control-Allow-Origin: *\r\n\r\n").toByteArray())
        out.flush()
        FrameHub.clients++
        viewerJoin()
        try {
            var seq = 0L
            var lastSent = 0L
            while (on && Live.running.value) {
                val got = FrameHub.next(seq, 3000)
                if (got == null) continue
                seq = got.first
                val now = System.currentTimeMillis()
                if (now - lastSent < gap) { Thread.sleep(gap - (now - lastSent)) }
                lastSent = System.currentTimeMillis()
                val j = got.second
                out.write("--$b\r\nContent-Type: image/jpeg\r\nContent-Length: ${j.size}\r\n\r\n".toByteArray())
                out.write(j)
                out.write("\r\n".toByteArray())
                out.flush()
            }
        } finally {
            FrameHub.clients = (FrameHub.clients - 1).coerceAtLeast(0)
            viewerLeave()
        }
    }

    private fun audio(c: Socket, out: OutputStream) {
        val a = svc.audio
        if (a == null) { send(out, 503, "text/plain", "No microphone".toByteArray()); return }
        c.soTimeout = 0
        val rate = a.rate
        val q = LinkedBlockingQueue<ByteArray>(100)
        val l: (ShortArray, Int, Long) -> Unit = { s, n, _ ->
            val bb = ByteArray(n * 2)
            for (i in 0 until n) { bb[i * 2] = (s[i].toInt() and 0xff).toByte(); bb[i * 2 + 1] = (s[i].toInt() shr 8).toByte() }
            if (!q.offer(bb)) { q.poll(); q.offer(bb) }
        }
        out.write(("HTTP/1.1 200 OK\r\nContent-Type: audio/wav\r\nCache-Control: no-store\r\nConnection: close\r\n" +
            "X-Rate: $rate\r\nAccess-Control-Allow-Origin: *\r\n\r\n").toByteArray())
        out.write(wavHeader(rate))
        out.flush()
        a.listeners.add(l)
        viewerJoin()
        try {
            while (on && Live.running.value) {
                val bb = q.poll(2, TimeUnit.SECONDS) ?: continue
                // While the viewer talks, send silence so the viewer does not hear its own voice back.
                if (Live.talking.value) bb.fill(0)
                out.write(bb)
                if (q.isEmpty()) out.flush()
            }
        } finally {
            a.listeners.remove(l)
            viewerLeave()
        }
    }

    private fun wavHeader(rate: Int): ByteArray {
        val h = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray()); h.putInt(Int.MAX_VALUE); h.put("WAVE".toByteArray())
        h.put("fmt ".toByteArray()); h.putInt(16); h.putShort(1); h.putShort(1); h.putInt(rate); h.putInt(rate * 2)
        h.putShort(2); h.putShort(16)
        h.put("data".toByteArray()); h.putInt(Int.MAX_VALUE - 36)
        return h.array()
    }

    @Volatile private var talkBusy = false

    private fun talk(r: Req, out: OutputStream) {
        val rate = (r.query["rate"]?.toIntOrNull() ?: 16000).coerceIn(8000, 48000)
        synchronized(this) {
            if (talkBusy) { send(out, 409, "application/json", """{"error":"busy"}""".toByteArray()); return }
            talkBusy = true
        }
        Live.talking.value = true
        try {
            val len = r.headers["content-length"]?.toLongOrNull()
            val body: InputStream = when {
                r.headers["transfer-encoding"]?.contains("chunked", true) == true -> ChunkedIn(r.body)
                len != null -> Limited(r.body, len)
                else -> r.body
            }
            TalkPlayer(rate).play(body)
            send(out, 200, "application/json", """{"ok":true}""".toByteArray())
        } catch (t: Throwable) {
            Log.w(CamService.TAG, "talk failed", t)
        } finally {
            Live.talking.value = false
            talkBusy = false
        }
    }

    private fun events(c: Socket, out: OutputStream) {
        c.soTimeout = 0
        val q = LinkedBlockingQueue<CamEvent>(50)
        val l: (CamEvent) -> Unit = { q.offer(it) }
        out.write("HTTP/1.1 200 OK\r\nContent-Type: application/x-ndjson\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n".toByteArray())
        out.flush()
        EventHub.listeners.add(l)
        try {
            out.write((JSONObject().put("hello", true).put("mode", svc.mode.key).toString() + "\n").toByteArray()); out.flush()
            while (on && Live.running.value) {
                val e = q.poll(15, TimeUnit.SECONDS)
                val line = e?.json()?.put("event", true)?.toString() ?: JSONObject().put("ping", System.currentTimeMillis()).toString()
                out.write((line + "\n").toByteArray())
                out.flush()
            }
        } finally {
            EventHub.listeners.remove(l)
        }
    }

    private fun clip(r: Req, out: OutputStream, name: String) {
        val f = Clips.find(svc, name)
        if (f == null || name in Clips.active) { send(out, 404, "text/plain", ByteArray(0)); return }
        val total = f.length()
        var start = 0L; var end = total - 1
        val range = r.headers["range"]
        val partial = range != null && range.startsWith("bytes=")
        if (partial) {
            val spec = range!!.removePrefix("bytes=").substringBefore(',')
            val a = spec.substringBefore('-').trim(); val b = spec.substringAfter('-').trim()
            if (a.isEmpty()) { start = (total - (b.toLongOrNull() ?: 0)).coerceAtLeast(0) }
            else { start = a.toLongOrNull() ?: 0; if (b.isNotEmpty()) end = (b.toLongOrNull() ?: end).coerceAtMost(total - 1) }
            if (start >= total) {
                out.write("HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */$total\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                out.flush(); return
            }
        }
        val len = end - start + 1
        val head = StringBuilder()
        head.append(if (partial) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n")
        head.append("Content-Type: video/mp4\r\nAccept-Ranges: bytes\r\nContent-Length: $len\r\nConnection: close\r\n")
        if (partial) head.append("Content-Range: bytes $start-$end/$total\r\n")
        if (r.query["dl"] != null) head.append("Content-Disposition: attachment; filename=\"$name\"\r\n")
        head.append("\r\n")
        out.write(head.toString().toByteArray())
        if (r.method == "HEAD") { out.flush(); return }
        RandomAccessFile(f, "r").use { raf ->
            raf.seek(start)
            val buf = ByteArray(64 * 1024)
            var left = len
            while (left > 0) {
                val n = raf.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                if (n <= 0) break
                out.write(buf, 0, n); left -= n
            }
        }
        out.flush()
    }

    // ---------- Helpers ----------

    private fun json(out: OutputStream, o: Any) = send(out, 200, "application/json; charset=utf-8", o.toString().toByteArray())

    private fun send(out: OutputStream, code: Int, type: String, body: ByteArray) {
        val msg = when (code) { 200 -> "OK"; 204 -> "No Content"; 401 -> "Unauthorized"; 404 -> "Not Found"; 409 -> "Conflict"; 503 -> "Service Unavailable"; else -> "Error" }
        out.write(("HTTP/1.1 $code $msg\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\nCache-Control: no-store\r\n" +
            "Access-Control-Allow-Origin: *\r\nAccess-Control-Allow-Headers: X-Key, Content-Type\r\nConnection: close\r\n\r\n").toByteArray())
        out.write(body)
        out.flush()
    }

    private class Limited(private val i: InputStream, private var left: Long) : InputStream() {
        override fun read(): Int { if (left <= 0) return -1; val b = i.read(); if (b >= 0) left--; return b }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (left <= 0) return -1
            val n = i.read(b, off, minOf(len.toLong(), left).toInt())
            if (n > 0) left -= n
            return n
        }
    }

    private class ChunkedIn(private val i: InputStream) : InputStream() {
        private var left = 0L
        private var done = false
        private fun next(): Boolean {
            if (done) return false
            if (left > 0) return true
            var line = readLn() ?: run { done = true; return false }
            if (line.isEmpty()) line = readLn() ?: run { done = true; return false }
            left = line.substringBefore(';').trim().toLongOrNull(16) ?: 0
            if (left == 0L) { done = true; return false }
            return true
        }
        private fun readLn(): String? {
            val sb = StringBuilder()
            while (true) {
                val b = i.read()
                if (b < 0) return null
                if (b == '\n'.code) return sb.toString().trim()
                sb.append(b.toChar())
                if (sb.length > 100) return null
            }
        }
        override fun read(): Int {
            if (!next()) return -1
            val b = i.read(); if (b >= 0) left--; return b
        }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (!next()) return -1
            val n = i.read(b, off, minOf(len.toLong(), left).toInt())
            if (n > 0) left -= n
            return n
        }
    }

    /** A simple page for opening the camera in any web browser on the same Wi-Fi. */
    private fun page(k: String): String {
        val key = k.filter { it.isLetterOrDigit() }
        return """<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>SYED Cam · ${esc(Prefs.camName)}</title><style>
body{margin:0;background:#0a0c0f;color:#f4f6f9;font-family:-apple-system,system-ui,sans-serif;text-align:center}
img{width:100%;max-width:1100px;border-radius:14px;margin-top:10px;background:#14171c}
.b{display:inline-block;margin:10px 6px;padding:10px 18px;border-radius:22px;background:#3a424d;color:#f4f6f9;text-decoration:none}
h1{font-size:18px;font-weight:600;margin:16px 0 0}p{color:#7d8794;font-size:13px}
</style></head><body><h1>SYED Cam · ${esc(Prefs.camName)}</h1>
<img src="/video?k=$key" alt="Live video">
<div><a class="b" href="/audio.wav?k=$key">Listen</a><a class="b" href="/snap.jpg?k=$key">Photo</a></div>
<p>For alerts, talk and recordings, open the SYED Cam app on your phone.</p></body></html>"""
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}
