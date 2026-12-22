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

    private fun makeCodec(hevc: Boolean, params: Map<Int, ByteArray>, surf: Surface): Pair<MediaCodec, Float> {
        val size = runCatching { if (hevc) Sps.hevcSize(params[33]!!) else Sps.avcSize(params[7]!!) }.getOrNull()
        val w = size?.first?.takeIf { it in 64..8192 } ?: 1920
        val h = size?.second?.takeIf { it in 64..8192 } ?: 1080
        val mime = if (hevc) MediaFormat.MIMETYPE_VIDEO_HEVC else MediaFormat.MIMETYPE_VIDEO_AVC
        fun format(lowLatency: Boolean): MediaFormat {
            val f = MediaFormat.createVideoFormat(mime, w, h)
            val sc = byteArrayOf(0, 0, 0, 1)
            if (hevc) f.setByteBuffer("csd-0", ByteBuffer.wrap(sc + params[32]!! + sc + params[33]!! + sc + params[34]!!))
            else { f.setByteBuffer("csd-0", ByteBuffer.wrap(sc + params[7]!!)); f.setByteBuffer("csd-1", ByteBuffer.wrap(sc + params[8]!!)) }
            if (lowLatency) f.setInteger(MediaFormat.KEY_LOW_LATENCY, 1)
            return f
        }
        // Some phones refuse the low-latency setting and leave that decoder unusable, so a fresh one is made for the retry.
        if (live) {
            val c = MediaCodec.createDecoderByType(mime)
            try { c.configure(format(true), surf, null, 0); c.start(); return c to w.toFloat() / h }
            catch (_: Throwable) { runCatching { c.release() } }
        }
        val c = MediaCodec.createDecoderByType(mime)
        try { c.configure(format(false), surf, null, 0); c.start() } catch (t: Throwable) { runCatching { c.release() }; throw t }
        return c to w.toFloat() / h
    }

    private fun loop() {
        var codec: MediaCodec? = null
        var codecSurface: Surface? = null
        val s = RtspSession(url, factory, remote)
        session = s
        var codecFails = 0
        fun dropCodec() { val c = codec; codec = null; codecSurface = null; runCatching { c?.stop() }; runCatching { c?.release() } }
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
            var sized = false
            var sessionFirst = -1L
            while (running) {
                val au = s.next()
                for (n in au.nals) if (n.isNotEmpty() && isParam(type(n))) params[type(n)] = n
                val key = au.nals.any { it.isNotEmpty() && isKey(type(it)) }
                // 32-bit RTP clock to a running time.
                if (lastTs >= 0 && au.ts < lastTs && lastTs - au.ts > 0x7FFFFFFFL) wrap += 0x100000000L
                lastTs = au.ts
                val t = au.ts + wrap
                if (firstTs < 0) { firstTs = t; wallStart = System.nanoTime() }
                if (sessionFirst < 0) sessionFirst = t
                if (!live) positionMs = (t - sessionFirst) / 90
                // Restart the decoder when the picture surface changes.
                val surf = surface
                if (codec != null && surf !== codecSurface) { dropCodec(); waitKey = true }
                if (surf == null || !surf.isValid) continue
                if (codec == null) {
                    if (!key) continue
                    val ready = if (s.hevc) params.containsKey(32) && params.containsKey(33) && params.containsKey(34) else params.containsKey(7) && params.containsKey(8)
                    if (!ready) continue
                    val made = try { makeCodec(s.hevc, params, surf) } catch (e: Throwable) {
                        codecFails++
                        if (codecFails > 6) throw java.io.IOException("This phone can't decode this video (${e.javaClass.simpleName})")
                        continue
                    }
                    codec = made.first; codecSurface = surf; sized = false
                    aspect = made.second.coerceIn(0.8f, 2.6f)
                    waitKey = false
                    // Real-time pace restarts with the new decoder.
                    firstTs = t; wallStart = System.nanoTime()
                }
                val c = codec ?: continue
                if (waitKey && !key) continue
                waitKey = false
                try {
                    val pts = ((t - firstTs) * 100 / 9).coerceAtLeast(0)
                    val idx = c.dequeueInputBuffer(100_000)
                    if (idx >= 0) {
                        val buf = c.getInputBuffer(idx)!!
                        buf.clear()
                        var size = 0
                        for (n in au.nals) {
                            if (n.isEmpty() || isParam(type(n)) || n.size + 4 > buf.remaining()) continue
                            buf.put(0); buf.put(0); buf.put(0); buf.put(1); buf.put(n); size += n.size + 4
                        }
                        c.queueInputBuffer(idx, 0, size, pts, if (key) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                    }
                    // Show what's decoded.
                    while (running) {
                        val o = c.dequeueOutputBuffer(info, if (live) 0 else 5_000)
                        if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { sized = updateAspect(c.outputFormat) || sized; continue }
                        if (o < 0) break
                        if (!sized) sized = updateAspect(c.outputFormat)
                        if (!live) {
                            val due = wallStart + info.presentationTimeUs * 1000
                            val wait = (due - System.nanoTime()) / 1_000_000
                            if (wait in 1..1500) Thread.sleep(wait)
                        }
                        c.releaseOutputBuffer(o, true)
                        codecFails = 0
                        if (!playing) { playing = true; error = null }
                    }
                } catch (e: IllegalStateException) {
                    // The decoder died (often when the screen's picture area was rebuilt). Make a new one at the next full picture.
                    if (!running) break
                    codecFails++
                    dropCodec(); waitKey = true
                    if (codecFails > 6) throw java.io.IOException("This phone's video decoder keeps stopping")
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
            dropCodec()
            s.close()
            if (session === s) session = null
            running = false
        }
    }

    private fun updateAspect(of: MediaFormat): Boolean = runCatching {
        val ow = if (of.containsKey("crop-right")) of.getInteger("crop-right") - of.getInteger("crop-left") + 1 else of.getInteger(MediaFormat.KEY_WIDTH)
        val oh = if (of.containsKey("crop-bottom")) of.getInteger("crop-bottom") - of.getInteger("crop-top") + 1 else of.getInteger(MediaFormat.KEY_HEIGHT)
        if (ow > 16 && oh > 16) { aspect = (ow.toFloat() / oh).coerceIn(0.8f, 2.6f); true } else false
    }.getOrDefault(false)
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
