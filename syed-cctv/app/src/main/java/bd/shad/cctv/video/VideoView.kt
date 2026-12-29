package bd.shad.cctv

import android.graphics.SurfaceTexture
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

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

/** Turns the sound of the running video on and off. */
@Composable
fun SoundButton(p: RtspPlayer?, on: Boolean, size: Int = 38, onChange: (Boolean) -> Unit) {
    androidx.compose.runtime.LaunchedEffect(p, on) { p?.hear(on) }
    RoundIcon(if (on) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff, if (on) "Turn the sound off" else "Turn the sound on", { onChange(!on) }, size = size)
}
