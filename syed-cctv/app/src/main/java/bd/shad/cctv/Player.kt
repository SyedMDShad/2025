package bd.shad.cctv

import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaFormat
import android.util.Log
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import java.nio.ByteBuffer
import javax.net.SocketFactory

/**
 * Plays a recorder's RTSP video: our own RTSP client feeds the phone's hardware decoder directly.
 * Works with H.264 and H.265 from Hikvision recorders. For recorded video, frames are shown at their real pace.
 */
class RtspPlayer(private val url: String, private val factory: SocketFactory, private val remote: Boolean, private val live: Boolean) {
    var playing by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var aspect by mutableFloatStateOf(16f / 9f)
    /** For recorded video: milliseconds shown since the start. */
    var positionMs by mutableLongStateOf(0L)

    @Volatile private var surface: Surface? = null
    @Volatile private var running = false
    @Volatile private var session: RtspSession? = null
    private var thread: Thread? = null

    fun attach(s: Surface?) { surface = s }

    fun start() {
        if (running) return
        running = true; error = null; playing = false
        thread = Thread { loop() }.apply { name = "rtsp"; isDaemon = true; start() }
    }

    fun retry() { stop(); start() }
    fun pause() = stop()
    fun resume() = start()
    fun release() = stop()

    private fun stop() {
        running = false
        session?.close(); session = null
        thread?.interrupt(); thread = null
        playing = false
    }

    private fun loop() {
        var codec: MediaCodec? = null
        var codecSurface: Surface? = null
        val s = RtspSession(url, factory, remote)
        session = s
        try {
            s.open()
            if (!running) return
            val params = LinkedHashMap<Int, ByteArray>()
            fun type(n: ByteArray) = if (s.hevc) (n[0].toInt() shr 1) and 0x3F else n[0].toInt() and 0x1F
            fun isParam(t: Int) = if (s.hevc) t in 32..34 else t == 7 || t == 8
            fun isKey(t: Int) = if (s.hevc) t in 16..21 else t == 5
            for (p in s.sdpParams) if (p.isNotEmpty()) params[type(p)] = p
            var firstTs = -1L
            var wallStart = 0L
            var lastTs = -1L
            var wrap = 0L
            val info = MediaCodec.BufferInfo()
            var waitKey = true
            while (running) {
                val au = s.next()
                for (n in au.nals) if (n.isNotEmpty() && isParam(type(n))) params[type(n)] = n
                val key = au.nals.any { it.isNotEmpty() && isKey(type(it)) }
                // Restart the decoder when the picture surface changes.
                val surf = surface
                if (codec != null && surf !== codecSurface) { runCatching { codec?.stop(); codec?.release() }; codec = null; waitKey = true }
                if (surf == null) continue
                if (codec == null) {
                    if (!key) continue
                    val ready = if (s.hevc) params.containsKey(32) && params.containsKey(33) && params.containsKey(34) else params.containsKey(7) && params.containsKey(8)
                    if (!ready) continue
                    val size = runCatching { if (s.hevc) Sps.hevcSize(params[33]!!) else Sps.avcSize(params[7]!!) }.getOrNull()
                    val w = size?.first?.takeIf { it in 16..8192 } ?: 1920
                    val h = size?.second?.takeIf { it in 16..8192 } ?: 1080
                    val mime = if (s.hevc) MediaFormat.MIMETYPE_VIDEO_HEVC else MediaFormat.MIMETYPE_VIDEO_AVC
                    val f = MediaFormat.createVideoFormat(mime, w, h)
                    val sc = byteArrayOf(0, 0, 0, 1)
                    if (s.hevc) f.setByteBuffer("csd-0", ByteBuffer.wrap(sc + params[32]!! + sc + params[33]!! + sc + params[34]!!))
                    else { f.setByteBuffer("csd-0", ByteBuffer.wrap(sc + params[7]!!)); f.setByteBuffer("csd-1", ByteBuffer.wrap(sc + params[8]!!)) }
                    val c = MediaCodec.createDecoderByType(mime)
                    if (live) {
                        val lf = MediaFormat(f).apply { setInteger(MediaFormat.KEY_LOW_LATENCY, 1) }
                        try { c.configure(lf, surf, null, 0) } catch (_: Throwable) { c.configure(f, surf, null, 0) }
                    } else c.configure(f, surf, null, 0)
                    c.start()
                    codec = c; codecSurface = surf
                    aspect = (w.toFloat() / h).coerceIn(0.5f, 3f)
                    waitKey = false
                }
                val c = codec ?: continue
                if (waitKey && !key) continue
                waitKey = false
                // 32-bit RTP clock to a running time.
                if (lastTs >= 0 && au.ts < lastTs && lastTs - au.ts > 0x7FFFFFFFL) wrap += 0x100000000L
                lastTs = au.ts
                val t = au.ts + wrap
                if (firstTs < 0) { firstTs = t; wallStart = System.nanoTime() }
                val ptsUs = ((t - firstTs) * 100 / 9).coerceAtLeast(0)
                val idx = c.dequeueInputBuffer(200_000)
                if (idx >= 0) {
                    val buf = c.getInputBuffer(idx)!!
                    buf.clear()
                    var size = 0
                    for (n in au.nals) {
                        if (n.isEmpty() || isParam(type(n)) || n.size + 4 > buf.remaining()) continue
                        buf.put(0); buf.put(0); buf.put(0); buf.put(1); buf.put(n); size += n.size + 4
                    }
                    c.queueInputBuffer(idx, 0, size, ptsUs, if (key) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                }
                // Show what's decoded.
                while (true) {
                    val o = c.dequeueOutputBuffer(info, 0)
                    if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val of = c.outputFormat
                        val ow = if (of.containsKey("crop-right")) of.getInteger("crop-right") - of.getInteger("crop-left") + 1 else of.getInteger(MediaFormat.KEY_WIDTH)
                        val oh = if (of.containsKey("crop-bottom")) of.getInteger("crop-bottom") - of.getInteger("crop-top") + 1 else of.getInteger(MediaFormat.KEY_HEIGHT)
                        if (ow > 0 && oh > 0) aspect = (ow.toFloat() / oh).coerceIn(0.5f, 3f)
                        continue
                    }
                    if (o < 0) break
                    if (!live) {
                        val due = wallStart + info.presentationTimeUs * 1000
                        val wait = (due - System.nanoTime()) / 1_000_000
                        if (wait in 1..2000) Thread.sleep(wait)
                        positionMs = info.presentationTimeUs / 1000
                    }
                    c.releaseOutputBuffer(o, true)
                    if (!playing) { playing = true; error = null }
                }
            }
        } catch (t: Throwable) {
            if (running) {
                Log.w("SyedCctv", "video: ${t.javaClass.simpleName} ${t.message}")
                error = when (t) {
                    is java.net.SocketTimeoutException -> "The video stopped coming"
                    is java.net.ConnectException -> "Can't open the video port"
                    else -> t.message ?: "Video stopped"
                }
                playing = false
            }
        } finally {
            runCatching { codec?.stop() }; runCatching { codec?.release() }
            s.close()
            if (session === s) session = null
            running = false
        }
    }
}

@Composable
fun rememberRtsp(url: String?, ep: Endpoint?, live: Boolean = true): RtspPlayer? {
    val owner = LocalLifecycleOwner.current
    val p = remember(url) { if (url == null || ep == null) null else RtspPlayer(url, ep.factory, ep.remote, live).also { it.start() } }
    DisposableEffect(p) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_STOP -> p?.pause()
                Lifecycle.Event.ON_START -> p?.resume()
                else -> {}
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs); p?.release() }
    }
    return p
}

/** The video picture. With [zoom], pinch to zoom in and drag to look around; double-tap to reset. */
@Composable
fun VideoView(player: RtspPlayer?, modifier: Modifier = Modifier, zoom: Boolean = false, fit: Boolean = true) {
    var scale by remember { mutableFloatStateOf(1f) }
    var off by remember { mutableStateOf(Offset.Zero) }
    var m = modifier
    if (zoom) {
        m = m.pointerInput(Unit) {
            detectTransformGestures { _, pan, z, _ ->
                scale = (scale * z).coerceIn(1f, 6f)
                val maxX = (size.width * (scale - 1)) / 2f
                val maxY = (size.height * (scale - 1)) / 2f
                off = Offset((off.x + pan.x).coerceIn(-maxX, maxX), (off.y + pan.y).coerceIn(-maxY, maxY))
            }
        }.pointerInput(Unit) { detectTapGestures(onDoubleTap = { scale = 1f; off = Offset.Zero }) }
    }
    Box(m, contentAlignment = Alignment.Center) {
        if (player != null) {
            val inner = if (fit) Modifier.aspectRatio(player.aspect) else Modifier.fillMaxSize()
            androidx.compose.runtime.key(player) { AndroidView(
                factory = { ctx ->
                    TextureView(ctx).apply {
                        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            var surf: Surface? = null
                            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) { surf = Surface(st); player.attach(surf) }
                            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
                            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean { player.attach(null); surf?.release(); surf = null; return true }
                            override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                        }
                    }
                },
                modifier = inner.graphicsLayer { scaleX = scale; scaleY = scale; translationX = off.x; translationY = off.y },
            ) }
        }
    }
}
