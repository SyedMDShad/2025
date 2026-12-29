package bd.shad.cctv

import android.net.Uri
import android.util.Base64
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.SocketFactory

/** The recorder said no to a video request, often because it is already sending as many videos as it can. */
class RtspRefused(val code: Int, msg: String) : IOException(msg)

/** One picture's worth of video data: NAL units without start codes, and its running time (90 kHz, it never jumps back when the clock starts anew). */
class AccessUnit(val nals: List<ByteArray>, val ts: Long)

/**
 * A small RTSP client made for Hikvision recorders: Digest login, video over the same TCP connection,
 * H.264 and H.265 (with or without parameter sets in the SDP). Fewer surprises than a general player.
 */
class RtspSession(private val url: String, private val factory: SocketFactory, private val remote: Boolean) {
    companion object { private val authCache = java.util.concurrent.ConcurrentHashMap<String, Auth>() }
    private val uri = Uri.parse(url)
    private val user = uri.userInfo?.substringBefore(':') ?: ""
    private val pass = uri.userInfo?.substringAfter(':', "") ?: ""
    private val host = uri.host ?: ""
    private val port = if (uri.port > 0) uri.port else 554
    private val reqUrl = "rtsp://$host:$port${uri.encodedPath ?: "/"}" + (uri.encodedQuery?.let { "?$it" } ?: "")
    // Shared per recorder, so the login challenge is learned once and each new video stream starts one trip sooner.
    private val auth = authCache.getOrPut("$host:$port|$user|${pass.hashCode()}") { Auth(user, pass) }
    private var sock: Socket? = null
    private lateinit var inp: DataInputStream
    private lateinit var out: OutputStream
    private var cseq = 0
    private var session: String? = null
    private var baseUrl = reqUrl
    private var lastKeep = 0L
    @Volatile private var closed = false

    var hevc = false; private set
    var videoPt = -1; private set
    val sdpParams = ArrayList<ByteArray>()
    /** Called with every piece of sound, on the same clock as the pictures. */
    @Volatile var onSound: ((Sound) -> Unit)? = null
    /** The kind of sound this stream has (see [SoundKind]), -1 when it has none. */
    val soundKind: Int get() = voice?.kind ?: -1
    val soundRate: Int get() = voice?.rate ?: 0
    private var voice: Voice? = null

    class Resp(val code: Int, val headers: Map<String, String>, val body: String)

    private fun readLine(): String {
        val sb = StringBuilder()
        while (true) {
            val b = inp.read()
            if (b < 0) throw IOException("Video connection closed")
            if (b == '\n'.code) return sb.toString().trimEnd('\r')
            sb.append(b.toChar())
            if (sb.length > 8192) throw IOException("Bad answer")
        }
    }

    /** Reads an RTSP answer whose first byte ('R') was already read. */
    private fun readResponse(firstByte: Int): Resp {
        val status = (if (firstByte >= 0) firstByte.toChar().toString() else "") + readLine()
        val code = status.split(" ").getOrNull(1)?.toIntOrNull() ?: throw IOException("Bad answer: $status")
        val h = HashMap<String, String>()
        val wa = ArrayList<String>()
        while (true) {
            val l = readLine()
            if (l.isEmpty()) break
            val k = l.indexOf(':')
            if (k > 0) {
                val key = l.substring(0, k).trim().lowercase(); val v = l.substring(k + 1).trim()
                if (key == "www-authenticate") wa += v else h[key] = v
            }
        }
        if (wa.isNotEmpty()) h["www-authenticate"] = wa.joinToString("\n")
        val len = h["content-length"]?.toIntOrNull() ?: 0
        val body = if (len > 0) { val b = ByteArray(len); inp.readFully(b); String(b, Charsets.UTF_8) } else ""
        return Resp(code, h, body)
    }

    private fun send(method: String, u: String, extra: String) {
        cseq++
        val sb = StringBuilder("$method $u RTSP/1.0\r\nCSeq: $cseq\r\nUser-Agent: SYED-CCTV\r\n")
        auth.header(method, u)?.let { sb.append("Authorization: $it\r\n") }
        session?.let { sb.append("Session: $it\r\n") }
        sb.append(extra).append("\r\n")
        synchronized(this) { out.write(sb.toString().toByteArray()); out.flush() }
    }

    /** Sends a request and waits for its answer (before video starts). Answers a login challenge once. */
    private fun request(method: String, u: String, extra: String = ""): Resp {
        for (attempt in 0..1) {
            send(method, u, extra)
            var first = inp.read()
            while (first == '$'.code) { skipFrame(); first = inp.read() }
            if (first < 0) throw IOException("Video connection closed")
            val r = readResponse(first)
            if (r.code == 401 && attempt == 0) {
                if (!auth.learn(r.headers["www-authenticate"]?.split("\n"))) throw IOException("The recorder refused the video login")
                continue
            }
            if (r.code == 401) throw IOException("The recorder refused the video login (401)")
            if (r.code == 404 || r.code == 454) throw NoRecording()
            if (r.code !in 200..299) throw RtspRefused(r.code, "Video request $method failed (${r.code})")
            return r
        }
        throw IOException("Video login failed")
    }

    private fun skipFrame() { inp.readUnsignedByte(); val len = inp.readUnsignedShort(); inp.skipBytes(len) }

    /**
     * [fast] asks the recorder to send recorded video as fast as it can (ONVIF replay "Rate-Control: no"), for saving
     * clips. 1 = with "Require: onvif-replay", 2 = the rate header alone. Recorders that don't know it refuse or ignore it.
     */
    fun open(fast: Int = 0) {
        val req = if (fast == 1) "Require: onvif-replay\r\n" else ""
        val s = factory.createSocket()
        sock = s
        s.connect(InetSocketAddress(host, port), if (remote) 15000 else 6000)
        s.soTimeout = 15000
        s.tcpNoDelay = true
        s.receiveBufferSize = 1 shl 20
        inp = DataInputStream(BufferedInputStream(s.getInputStream(), 256 * 1024))
        out = s.getOutputStream()
        val d = request("DESCRIBE", reqUrl, "Accept: application/sdp\r\n$req")
        baseUrl = (d.headers["content-base"] ?: d.headers["content-location"] ?: reqUrl)
        val control = parseSdp(d.body)
        fun track(c: String?) = when {
            c == null || c == "*" -> baseUrl
            c.startsWith("rtsp://", true) -> c
            else -> baseUrl.trimEnd('/') + "/" + c.trimStart('/')
        }
        val st = request("SETUP", track(control), "Transport: RTP/AVP/TCP;unicast;interleaved=0-1\r\n$req")
        session = st.headers["session"]?.substringBefore(';')?.trim() ?: throw IOException("No video session")
        // A recorder that refuses the sound still gives the pictures.
        val v = Voice.of(d.body)
        if (v != null) try { request("SETUP", track(v.control), "Transport: RTP/AVP/TCP;unicast;interleaved=2-3\r\n$req"); voice = v } catch (_: RtspRefused) {} catch (_: NoRecording) {}
        request("PLAY", baseUrl, "Range: npt=0.000-\r\n$req" + if (fast > 0) "Rate-Control: no\r\n" else "")
        lastKeep = System.currentTimeMillis()
    }

    /** Returns the media control of the video track and fills codec details. */
    private fun parseSdp(sdp: String): String? {
        var inVideo = false
        var control: String? = null
        var rtpmap = HashMap<Int, String>()
        var fmtp = HashMap<Int, String>()
        var pts = listOf<Int>()
        for (raw in sdp.lines()) {
            val l = raw.trim()
            if (l.startsWith("m=")) {
                if (inVideo) break
                inVideo = l.startsWith("m=video")
                if (inVideo) { pts = l.split(" ").drop(3).mapNotNull { it.toIntOrNull() }; rtpmap = HashMap(); fmtp = HashMap() }
                continue
            }
            if (!inVideo) continue
            when {
                l.startsWith("a=rtpmap:") -> { val p = l.substring(9).split(" ", limit = 2); p[0].toIntOrNull()?.let { rtpmap[it] = p.getOrElse(1) { "" } } }
                l.startsWith("a=fmtp:") -> { val p = l.substring(7).split(" ", limit = 2); p[0].toIntOrNull()?.let { fmtp[it] = p.getOrElse(1) { "" } } }
                l.startsWith("a=control:") -> control = l.substring(10).trim()
            }
        }
        if (pts.isEmpty()) throw IOException("The recorder sent no video track")
        val pt = pts.firstOrNull { (rtpmap[it] ?: "").uppercase().let { m -> m.startsWith("H264") || m.startsWith("H265") || m.startsWith("HEVC") } } ?: pts.first()
        videoPt = pt
        val codec = (rtpmap[pt] ?: "H264").uppercase()
        hevc = codec.startsWith("H265") || codec.startsWith("HEVC")
        val f = fmtp[pt] ?: ""
        val params = f.split(';').associate { val kv = it.trim().split('=', limit = 2); kv[0].lowercase() to kv.getOrElse(1) { "" } }
        fun b64(s: String) = runCatching { Base64.decode(s, Base64.DEFAULT) }.getOrNull()?.takeIf { it.isNotEmpty() }
        if (hevc) listOf("sprop-vps", "sprop-sps", "sprop-pps").forEach { k -> params[k]?.split(',')?.forEach { v -> b64(v)?.let { sdpParams += it } } }
        else params["sprop-parameter-sets"]?.split(',')?.forEach { v -> b64(v)?.let { sdpParams += it } }
        return control
    }

    // ---- RTP to access units ----
    private val nals = ArrayList<ByteArray>()
    private var curTs = -1L
    /** The pictures' running time so far, -1 before the first. */
    private var clock = -1L
    private val fu = ByteArrayOutputStream()
    private var fuOk = false
    private var lastSeq = -1

    private val ready = ArrayDeque<AccessUnit>()

    /** Blocks until the next full picture arrives. */
    fun next(): AccessUnit {
        while (!closed) {
            ready.removeFirstOrNull()?.let { return it }
            if (System.currentTimeMillis() - lastKeep > 25_000) { lastKeep = System.currentTimeMillis(); runCatching { send("GET_PARAMETER", baseUrl, "") } }
            val b = inp.read()
            if (b < 0) throw IOException("Video connection closed")
            if (b == 'R'.code) { readResponse(b); continue }
            if (b != '$'.code) continue
            val ch = inp.readUnsignedByte()
            val len = inp.readUnsignedShort()
            val pkt = ByteArray(len); inp.readFully(pkt)
            if (len < 12) continue
            if (ch == 2) { val f = onSound; if (f != null && clock >= 0) voice?.rtp(pkt, clock, f) }
            else if (ch == 0) onRtp(pkt)
        }
        throw IOException("Closed")
    }

    private fun onRtp(p: ByteArray) {
        val v0 = p[0].toInt() and 0xFF
        val pt = p[1].toInt() and 0x7F
        val marker = (p[1].toInt() and 0x80) != 0
        if (videoPt >= 0 && pt != videoPt) return
        val seq = ((p[2].toInt() and 0xFF) shl 8) or (p[3].toInt() and 0xFF)
        val raw = ((p[4].toLong() and 0xFF) shl 24) or ((p[5].toLong() and 0xFF) shl 16) or ((p[6].toLong() and 0xFF) shl 8) or (p[7].toLong() and 0xFF)
        val ts = if (clock < 0) raw else clock + (raw - (clock and 0xFFFFFFFFL)).toInt()
        clock = ts
        var off = 12 + 4 * (v0 and 0x0F)
        if ((v0 and 0x10) != 0 && p.size >= off + 4) off += 4 + 4 * (((p[off + 2].toInt() and 0xFF) shl 8) or (p[off + 3].toInt() and 0xFF))
        var end = p.size
        if ((v0 and 0x20) != 0) end -= (p[p.size - 1].toInt() and 0xFF)
        if (off >= end) return
        if (lastSeq >= 0 && seq != ((lastSeq + 1) and 0xFFFF)) fuOk = false // a packet was lost
        lastSeq = seq
        if (curTs >= 0 && ts != curTs && nals.isNotEmpty()) { ready.addLast(AccessUnit(ArrayList(nals), curTs)); nals.clear() }
        curTs = ts
        val pl = p.copyOfRange(off, end)
        if (hevc) h265(pl) else h264(pl)
        if (marker && nals.isNotEmpty()) { ready.addLast(AccessUnit(ArrayList(nals), ts)); nals.clear(); curTs = -1 }
    }

    private fun h264(b: ByteArray) {
        val t = b[0].toInt() and 0x1F
        when {
            t in 1..23 -> nals += b
            t == 24 -> { var i = 1; while (i + 2 <= b.size) { val n = ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF); i += 2; if (n <= 0 || i + n > b.size) break; nals += b.copyOfRange(i, i + n); i += n } }
            t == 28 && b.size > 2 -> {
                val h = b[1].toInt() and 0xFF
                if (h and 0x80 != 0) { fu.reset(); fu.write((b[0].toInt() and 0xE0) or (h and 0x1F)); fuOk = true }
                if (fuOk) fu.write(b, 2, b.size - 2)
                if (h and 0x40 != 0) { if (fuOk && fu.size() > 1) nals += fu.toByteArray(); fuOk = false; fu.reset() }
            }
        }
    }

    private fun h265(b: ByteArray) {
        if (b.size < 3) return
        val t = (b[0].toInt() shr 1) and 0x3F
        when {
            t < 48 -> nals += b
            t == 48 -> { var i = 2; while (i + 2 <= b.size) { val n = ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF); i += 2; if (n <= 0 || i + n > b.size) break; nals += b.copyOfRange(i, i + n); i += n } }
            t == 49 && b.size > 3 -> {
                val h = b[2].toInt() and 0xFF
                if (h and 0x80 != 0) { fu.reset(); fu.write((b[0].toInt() and 0x81) or ((h and 0x3F) shl 1)); fu.write(b[1].toInt()); fuOk = true }
                if (fuOk) fu.write(b, 3, b.size - 3)
                if (h and 0x40 != 0) { if (fuOk && fu.size() > 2) nals += fu.toByteArray(); fuOk = false; fu.reset() }
            }
        }
    }

    fun close() {
        if (closed) return
        closed = true
        runCatching { if (session != null) send("TEARDOWN", baseUrl, "") }
        runCatching { sock?.close() }
    }
}
