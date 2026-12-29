package bd.shad.cctv

import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Random
import java.util.concurrent.atomic.AtomicInteger

/**
 * Stands in for a Hikvision recorder in the tests: it always sends whole files by HTTP, plays recorded time by RTSP
 * no faster than [pace] times real time, and refuses more than [most] videos at once.
 */
class FakeRecorder(val start: LocalDateTime, seconds: Int, val pace: Double, val most: Int, val clips: Boolean = false, val httpBps: Double = 0.0,
                   /** the stream carries the sound too, not only the file */ val voice: Boolean = true) {
    /** 5 pictures a second, a full one every 2 seconds. */
    val frames: List<Frame> = Random(7).let { r ->
        List(seconds * 5) { i ->
            val key = i % 10 == 0
            val body = ByteArray(if (key) 900 else 200).also { b -> r.nextBytes(b); for (k in b.indices) if (b[k] in 0..3) b[k] = 9; b[0] = if (key) 0x65 else 0x41 }
            Frame(i * 18_000L, (if (key) listOf(byteArrayOf(0x67, 0x42, 0x11, 0x22), byteArrayOf(0x68, 0x33, 0x44)) else emptyList()) + body)
        }
    }
    /** G.711 mu-law, 40 ms a piece; every byte tells its own place, so a lost, doubled or moved piece shows. */
    val sounds: List<Sound> = List(seconds * 25) { i -> Sound(i * 3600L, SoundKind.PCMU, ByteArray(320) { k -> tone(i * 320L + k) }) }
    val end: LocalDateTime = start.plusSeconds(seconds.toLong())
    val file: ByteArray by lazy { ps(frames) }
    private fun ps(l: List<Frame>) = ByteArrayOutputStream().also { o -> val w = PsWriter(o, false); var k = sounds.indexOfFirst { it.ts >= l.first().ts }
        for (f in l) { w.au(f.nals, f.ts + 5_000_000); while (k in sounds.indices && sounds[k].ts < f.ts + 18_000) { w.sound(sounds[k], sounds[k].ts + 5_000_000); k++ } }; w.flush() }.toByteArray()

    val http = ServerSocket(0); val rtsp = ServerSocket(0)
    val now = AtomicInteger(); val peak = AtomicInteger(); val refused = AtomicInteger(); val wholeReads = AtomicInteger()
    private val socks = java.util.Collections.synchronizedSet(HashSet<Socket>())
    @Volatile var away = false
    val ep: Endpoint? get() = if (away) null else Endpoint("127.0.0.1", http.localPort, rtsp.localPort, javax.net.SocketFactory.getDefault(), false)
    val seg get() = Seg(start, end, "rtsp://1.2.3.4/Streaming/tracks/101/?starttime=${C.format(start)}Z&endtime=${C.format(end)}Z&name=x&size=${file.size}")

    init { serve(http, ::web); serve(rtsp, ::video) }
    private fun serve(s: ServerSocket, f: (Socket) -> Unit) = Thread { while (true) { val k = runCatching { s.accept() }.getOrNull() ?: break; if (away) { k.close(); continue }
        socks += k; Thread { runCatching { k.use(f) }; socks -= k }.start() } }.apply { isDaemon = true }.start()

    /** The connection goes away for [ms]. */
    fun drop(ms: Long) { away = true; synchronized(socks) { socks.toList() }.forEach { runCatching { it.close() } }; Thread.sleep(ms); away = false }
    fun close() { http.close(); rtsp.close() }

    private fun time(q: String, k: String) = LocalDateTime.parse(Regex("$k=(\\d{8}T\\d{6})").find(q)!!.groupValues[1], C)
    private fun at(t: LocalDateTime) = java.time.Duration.between(start, t).seconds

    private fun web(s: Socket) {
        val i = s.getInputStream(); val h = head(i); val len = Regex("Content-Length: (\\d+)").find(h)?.groupValues?.get(1)?.toInt() ?: 0
        val q = String(ByteArray(len).also { b -> var o = 0; while (o < len) o += i.read(b, o, len - o) })
        val out = s.getOutputStream()
        if ("/ContentMgmt/download" !in h) { out.write("HTTP/1.1 404 No\r\nContent-Length: 0\r\n\r\n".toByteArray()); return }
        val d = if (clips) { val a = at(time(q, "starttime")); val b = at(time(q, "endtime")); ps(frames.filter { it.ts / 90000 in (a / 2 * 2)..b }) } else { wholeReads.incrementAndGet(); file }
        out.write("HTTP/1.1 200 OK\r\nContent-Type: video/mpeg\r\nContent-Length: ${d.size}\r\n\r\n".toByteArray())
        val t0 = System.nanoTime(); var o = 0
        while (o < d.size) { val n = minOf(32 * 1024, d.size - o); out.write(d, o, n); o += n
            if (httpBps > 0) { val due = o / httpBps * 1000; val el = (System.nanoTime() - t0) / 1e6; if (due > el) Thread.sleep((due - el).toLong()) } }
        out.flush()
    }

    private fun head(i: java.io.InputStream): String { val sb = StringBuilder(); while (!sb.endsWith("\r\n\r\n")) { val b = i.read(); if (b < 0) break; sb.append(b.toChar()) }; return sb.toString() }

    private fun video(s: Socket) {
        val i = s.getInputStream(); val o = s.getOutputStream(); var url = ""; var mine = false
        fun ok(h: String, extra: String = "", body: String = "") = o.write("RTSP/1.0 200 OK\r\nCSeq: ${Regex("CSeq: (\\d+)").find(h)!!.groupValues[1]}\r\n$extra${if (body.isEmpty()) "" else "Content-Length: ${body.length}\r\n"}\r\n$body".toByteArray())
        try {
            while (true) {
                val h = head(i); if (h.isEmpty()) return
                when (h.substringBefore(' ')) {
                    "DESCRIBE" -> { url = h.split(' ')[1]
                        if ("onvif-replay" in h) o.write("RTSP/1.0 551 Option not supported\r\nCSeq: 1\r\n\r\n".toByteArray())
                        else ok(h, "Content-Type: application/sdp\r\n", "v=0\r\nm=video 0 RTP/AVP 96\r\na=rtpmap:96 H264/90000\r\na=control:trackID=1\r\n" + if (voice) "m=audio 0 RTP/AVP 0\r\na=control:trackID=2\r\n" else "") }
                    "SETUP" -> if (mine) ok(h, "Session: 5\r\n") else { val n = now.incrementAndGet(); mine = true
                        if (n > most) { refused.incrementAndGet(); o.write("RTSP/1.0 453 Not Enough Bandwidth\r\nCSeq: 1\r\n\r\n".toByteArray()); return }
                        peak.updateAndGet { maxOf(it, n) }; ok(h, "Session: 5\r\n") }
                    "PLAY" -> { ok(h); play(o, at(time(url, "starttime")), at(time(url, "endtime"))); return }
                    else -> return
                }
            }
        } finally { if (mine) now.decrementAndGet() }
    }

    /** Starts at the full picture before the asked time, like the real ones may do. */
    private fun play(o: OutputStream, a: Long, b: Long) {
        val l = frames.filter { it.ts / 90000 >= a / 2 * 2 && it.ts / 90000 < b }; val t0 = System.nanoTime(); var seq = 0; val base = l.firstOrNull()?.ts ?: return
        for (f in l) {
            for ((k, n) in f.nals.withIndex()) { val m = if (k == f.nals.lastIndex) 0x80 else 0; val ts = f.ts + 777
                val p = byteArrayOf(0x80.toByte(), (96 or m).toByte(), (seq ushr 8).toByte(), seq.toByte(), (ts ushr 24).toByte(), (ts ushr 16).toByte(), (ts ushr 8).toByte(), ts.toByte(), 0, 0, 0, 1) + n
                seq = (seq + 1) and 0xFFFF; o.write(byteArrayOf('$'.code.toByte(), 0, (p.size ushr 8).toByte(), p.size.toByte()) + p) }
            if (voice) for (x in sounds.subList((f.ts / 3600).toInt(), minOf(sounds.size, (f.ts / 3600).toInt() + 5))) { val ts = (x.ts * 8 / 90 + 4242).toInt()
                val p = byteArrayOf(0x80.toByte(), 0x80.toByte(), 0, 0, (ts ushr 24).toByte(), (ts ushr 16).toByte(), (ts ushr 8).toByte(), ts.toByte(), 0, 0, 0, 2) + x.data
                o.write(byteArrayOf('$'.code.toByte(), 2, (p.size ushr 8).toByte(), p.size.toByte()) + p) }
            val due = (f.ts - base) / 90.0 / pace; val el = (System.nanoTime() - t0) / 1e6; if (due > el) Thread.sleep((due - el).toLong())
        }
        o.flush(); Thread.sleep(200)
    }
    companion object {
        fun tone(i: Long): Byte = ((i * 31 + i / 320 * 7) and 0x7F).toByte()
        val C: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss") }
}
