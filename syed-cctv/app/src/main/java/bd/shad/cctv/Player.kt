package bd.shad.cctv

import android.content.Context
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import javax.net.SocketFactory

/** One RTSP player (live or recorded video from the recorder). */
class RtspPlayer(ctx: Context, private val url: String, private val factory: SocketFactory, private val lowLatency: Boolean) {
    val exo: ExoPlayer = ExoPlayer.Builder(ctx)
        .setLoadControl(
            if (lowLatency) DefaultLoadControl.Builder().setBufferDurationsMs(600, 3000, 300, 600).build()
            else DefaultLoadControl.Builder().setBufferDurationsMs(2000, 15000, 800, 1500).build()
        ).build()

    var playing by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var aspect by mutableFloatStateOf(16f / 9f)
    private var started = false

    init {
        exo.volume = 0f
        exo.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                playing = state == Player.STATE_READY
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) { if (isPlaying) { playing = true; error = null } }
            override fun onPlayerError(e: PlaybackException) {
                playing = false
                error = when {
                    e.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                        e.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "No video connection"
                    e.message?.contains("401") == true -> "The recorder refused the login"
                    else -> "Video stopped"
                }
            }
            override fun onVideoSizeChanged(v: VideoSize) {
                if (v.width > 0 && v.height > 0) aspect = v.width * v.pixelWidthHeightRatio / v.height
            }
        })
    }

    fun start() {
        error = null
        val src = RtspMediaSource.Factory()
            .setForceUseRtpTcp(true)
            .setSocketFactory(factory)
            .setTimeoutMs(12_000)
            .createMediaSource(MediaItem.fromUri(url))
        exo.setMediaSource(src)
        exo.prepare()
        exo.playWhenReady = true
        started = true
    }

    fun retry() { exo.stop(); start() }
    fun pause() { if (started) exo.stop() }
    fun resume() { if (started) start() }
    fun release() { runCatching { exo.release() } }
}

@Composable
fun rememberRtsp(url: String?, factory: SocketFactory?, lowLatency: Boolean = true): RtspPlayer? {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val p = remember(url) { if (url == null || factory == null) null else RtspPlayer(ctx, url, factory, lowLatency).also { it.start() } }
    DisposableEffect(p) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_STOP -> p?.pause()
                Lifecycle.Event.ON_START -> if (p != null && !p.exo.isPlaying) p.resume()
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
            val inner = if (fit) Modifier.aspectRatio(player.aspect.coerceIn(0.5f, 3f)) else Modifier.fillMaxSize()
            AndroidView(
                factory = { TextureView(it) },
                update = { tv -> player.exo.setVideoTextureView(tv) },
                onRelease = { tv -> runCatching { player.exo.clearVideoTextureView(tv) } },
                modifier = inner.graphicsLayer { scaleX = scale; scaleY = scale; translationX = off.x; translationY = off.y },
            )
        }
    }
}
