package bd.shad.cam

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Log
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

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

    /** Asks an address whether a SYED Cam camera is there. */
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

/** Finds cameras on the same Wi-Fi with Android's network service discovery. */
class Discovery(ctx: Context, private val onFound: (Net.Found) -> Unit) {
    private val nsd = ctx.getSystemService(NsdManager::class.java)
    private val wifi = ctx.applicationContext.getSystemService(WifiManager::class.java)
    private var lock: WifiManager.MulticastLock? = null
    private var listener: NsdManager.DiscoveryListener? = null
    private val queue = java.util.concurrent.LinkedBlockingQueue<NsdServiceInfo>()
    private val busy = AtomicBoolean(false)
    @Volatile private var on = false

    fun start() {
        if (on) return
        on = true
        lock = runCatching { wifi.createMulticastLock("SyedCam:find").apply { setReferenceCounted(false); acquire() } }.getOrNull()
        val l = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(t: String) {}
            override fun onDiscoveryStopped(t: String) {}
            override fun onStartDiscoveryFailed(t: String, e: Int) { Log.w("SyedCam", "discovery failed $e") }
            override fun onStopDiscoveryFailed(t: String, e: Int) {}
            override fun onServiceFound(s: NsdServiceInfo) { queue.offer(s); resolveNext() }
            override fun onServiceLost(s: NsdServiceInfo) {}
        }
        listener = l
        runCatching { nsd.discoverServices("_syedcam._tcp.", NsdManager.PROTOCOL_DNS_SD, l) }
    }

    @Suppress("DEPRECATION")
    private fun resolveNext() {
        if (!on || !busy.compareAndSet(false, true)) return
        val s = queue.poll() ?: run { busy.set(false); return }
        runCatching {
            nsd.resolveService(s, object : NsdManager.ResolveListener {
                override fun onResolveFailed(si: NsdServiceInfo, e: Int) { busy.set(false); resolveNext() }
                override fun onServiceResolved(si: NsdServiceInfo) {
                    val host = si.host?.hostAddress
                    if (host != null && si.host is Inet4Address) {
                        val a = si.attributes
                        fun attr(k: String) = a[k]?.let { String(it, Charsets.UTF_8) } ?: ""
                        onFound(Net.Found(attr("name").ifBlank { si.serviceName.removePrefix("SYED Cam ") }, host, si.port, attr("token"), attr("mode")))
                    }
                    busy.set(false); resolveNext()
                }
            })
        }.onFailure { busy.set(false) }
    }

    fun stop() {
        on = false
        listener?.let { runCatching { nsd.stopServiceDiscovery(it) } }
        listener = null
        runCatching { lock?.release() }
    }
}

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

/** Plays the sound from a camera's microphone. */
class AudioPlayer(private val cam: () -> SavedCam, private val onLevel: (Float) -> Unit = {}) {
    @Volatile private var on = false
    @Volatile private var sock: java.net.Socket? = null
    private var thread: Thread? = null
    @Volatile var muted = false
    val running get() = on

    fun start() {
        if (on) return
        on = true
        thread = Thread({ run() }, "listen").apply { start() }
    }

    fun stop() { on = false; runCatching { sock?.close() } }

    private fun run() {
        while (on) {
            var track: AudioTrack? = null
            try {
                val c = cam()
                val r = Net.request(c.host, c.port, c.pin, "GET", "/audio.wav", 10_000)
                sock = r.sock
                if (r.code != 200) { r.close(); throw java.io.IOException("HTTP ${r.code}") }
                val rate = r.headers["x-rate"]?.toIntOrNull() ?: 32000
                val i = r.body
                var skip = 44
                while (skip > 0) { val n = i.skip(skip.toLong()).toInt(); if (n <= 0) { if (i.read() < 0) throw java.io.EOFException(); skip-- } else skip -= n }
                val min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
                track = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(maxOf(min * 2, rate / 4 * 2))
                    .setTransferMode(AudioTrack.MODE_STREAM).build()
                track.play()
                val buf = ByteArray(rate / 25 * 2)
                var have = 0
                while (on) {
                    val n = i.read(buf, have, buf.size - have)
                    if (n <= 0) throw java.io.EOFException()
                    have += n
                    val even = have - have % 2
                    if (even > 0) {
                        var peak = 0
                        var k = 0
                        while (k < even) { val v = (buf[k].toInt() and 0xff) or (buf[k + 1].toInt() shl 8); val a = kotlin.math.abs(v.toShort().toInt()); if (a > peak) peak = a; k += 2 }
                        onLevel(peak / 32768f)
                        if (muted) java.util.Arrays.fill(buf, 0, even, 0)
                        track.write(buf, 0, even)
                    }
                    if (have % 2 == 1) { buf[0] = buf[have - 1]; have = 1 } else have = 0
                }
                r.close()
            } catch (t: Throwable) {
                if (!on) break
                runCatching { Thread.sleep(1500) }
            } finally {
                track?.let { runCatching { it.stop() }; it.release() }
            }
        }
    }
}

/** Hold to talk: sends this phone's microphone to the camera's speaker. */
class TalkSender(private val cam: SavedCam) {
    @Volatile private var on = false
    @Volatile private var sock: java.net.Socket? = null
    private val rate = 16000

    @SuppressLint("MissingPermission")
    fun start(onError: (String) -> Unit) {
        if (on) return
        on = true
        Thread({
            var rec: AudioRecord? = null
            try {
                val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                rec = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, rate / 5))
                if (rec.state != AudioRecord.STATE_INITIALIZED) throw IllegalStateException("mic")
                runCatching { if (AcousticEchoCanceler.isAvailable()) AcousticEchoCanceler.create(rec.audioSessionId)?.enabled = true }
                runCatching { if (NoiseSuppressor.isAvailable()) NoiseSuppressor.create(rec.audioSessionId)?.enabled = true }
                rec.startRecording()
                val s = Net.connect(cam.host, cam.port)
                sock = s
                s.tcpNoDelay = true
                val out = s.getOutputStream()
                out.write(("POST /talk?rate=$rate HTTP/1.1\r\nHost: ${cam.host}\r\nX-Key: ${cam.pin}\r\n" +
                    "Transfer-Encoding: chunked\r\nContent-Type: application/octet-stream\r\nConnection: close\r\n\r\n").toByteArray())
                val buf = ByteArray(rate / 25 * 2)
                while (on) {
                    val n = rec.read(buf, 0, buf.size)
                    if (n <= 0) continue
                    out.write("${Integer.toHexString(n)}\r\n".toByteArray()); out.write(buf, 0, n); out.write("\r\n".toByteArray())
                    out.flush()
                }
                out.write("0\r\n\r\n".toByteArray()); out.flush()
                runCatching { s.soTimeout = 3000; s.getInputStream().read() }
            } catch (t: Throwable) {
                if (on) onError(if (t is IllegalStateException) "Could not use the microphone" else "Could not talk to the camera")
            } finally {
                on = false
                rec?.let { runCatching { it.stop() }; it.release() }
                runCatching { sock?.close() }
            }
        }, "talk").start()
    }

    fun stop() { on = false }
}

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

/** Saved cameras: finding them again when their Wi-Fi address changes. */
object Cams {
    /** Updates the saved address of a camera found again on the Wi-Fi (same token). */
    fun refresh(f: Net.Found): SavedCam? {
        val old = Data.cams.firstOrNull { it.id == f.token } ?: return null
        if (old.host == f.host && old.port == f.port) return old
        val n = old.copy(host = f.host, port = f.port)
        Data.saveCam(n)
        return n
    }

    /** Looks for a camera that moved to another address. Returns the updated camera or null. */
    fun relocate(ctx: Context, cam: SavedCam): SavedCam? {
        var hit: SavedCam? = null
        val latch = java.util.concurrent.CountDownLatch(1)
        val d = Discovery(ctx) { f -> if (f.token == cam.id) { hit = refresh(f); latch.countDown() } }
        d.start()
        latch.await(4, TimeUnit.SECONDS)
        d.stop()
        if (hit != null) return hit
        val lock = Any()
        Net.scan(cam.port) { f -> if (f.token == cam.id) synchronized(lock) { if (hit == null) hit = refresh(f) } }
        return hit
    }
}
