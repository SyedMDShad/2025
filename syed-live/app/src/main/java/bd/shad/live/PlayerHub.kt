package bd.shad.live

import android.content.ComponentName
import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch

/** What is playing now. */
sealed class Playing {
    data class Tv(val channel: Channel, val streamIndex: Int) : Playing()
    data class Radio(val station: Station) : Playing()
}

/** The app's side of playback: talks to the PlaybackService and keeps the screen's state. */
object PlayerHub {
    var controller by mutableStateOf<MediaController?>(null); private set
    var now by mutableStateOf<Playing?>(null); private set
    var isPlaying by mutableStateOf(false); private set
    var buffering by mutableStateOf(false); private set
    var error by mutableStateOf("")
    /** Video size, so the player can use the right shape. */
    var videoW by mutableIntStateOf(16); private set
    var videoH by mutableIntStateOf(9); private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var connecting: Job? = null
    private val pending = ArrayList<(MediaController) -> Unit>()
    private var stallJob: Job? = null

    fun connect(ctx: Context) {
        if (controller != null || connecting?.isActive == true) return
        val app = ctx.applicationContext
        connecting = scope.launch {
            runCatching {
                val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
                val c = MediaController.Builder(app, token).buildAsync().await()
                c.addListener(listener)
                controller = c
                isPlaying = c.isPlaying
                val todo = pending.toList(); pending.clear()
                todo.forEach { it(c) }
            }.onFailure { Log.e(TAG, "controller", it) }
        }
    }

    private fun withController(ctx: Context, action: (MediaController) -> Unit) {
        val c = controller
        if (c != null) action(c) else { pending.add(action); connect(ctx) }
    }

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) {
            isPlaying = playing
            if (playing) { error = ""; stallJob?.cancel() }
        }

        override fun onPlaybackStateChanged(state: Int) {
            buffering = state == Player.STATE_BUFFERING
            if (state == Player.STATE_BUFFERING) watchStall()
            if (state == Player.STATE_READY) stallJob?.cancel()
        }

        override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                videoW = (videoSize.width * videoSize.pixelWidthHeightRatio).toInt().coerceAtLeast(1)
                videoH = videoSize.height
            }
        }

        override fun onPlayerError(e: PlaybackException) {
            Log.w(TAG, "hub error ${e.errorCodeName}")
            if (e.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) return
            failed()
        }
    }

    /** A stream that stays stuck loading for 25 seconds counts as not working. */
    private fun watchStall() {
        stallJob?.cancel()
        stallJob = scope.launch {
            delay(25_000)
            val c = controller ?: return@launch
            if (c.playbackState == Player.STATE_BUFFERING && !c.isPlaying) failed()
        }
    }

    private var appCtx: Context? = null

    /** The stream did not play: try the channel's next stream, or tell the user. */
    private fun failed() {
        stallJob?.cancel()
        val n = now
        val ctx = appCtx
        if (n is Playing.Tv && ctx != null && n.streamIndex + 1 < n.channel.streams.size) {
            Log.i(TAG, "trying stream ${n.streamIndex + 2} of ${n.channel.streams.size} for ${n.channel.id}")
            playChannel(ctx, n.channel, n.streamIndex + 1)
            return
        }
        error = when (n) {
            is Playing.Tv -> "This channel isn't streaming right now. Try again later or pick another channel."
            is Playing.Radio -> "This station isn't streaming right now. Try another station."
            null -> ""
        }
    }

    fun playChannel(ctx: Context, c: Channel, streamIndex: Int = 0) {
        appCtx = ctx.applicationContext
        val idx = streamIndex.coerceIn(0, (c.streams.size - 1).coerceAtLeast(0))
        val st = c.streams.getOrNull(idx) ?: return
        now = Playing.Tv(c, idx)
        error = ""; videoW = 16; videoH = 9
        HeaderBook.set(st.url, st.referrer, st.userAgent)
        val sub = listOfNotNull(Catalog.countryName(c.country).takeIf { it.isNotBlank() },
            c.categories.firstOrNull()?.let { Catalog.categoryName(it) }).joinToString(" · ")
        val item = mediaItemFor(c.id, st.url, c.name, sub, c.logo, "tv")
        if (streamIndex == 0) Store.played(c)
        Log.i(TAG, "play tv ${c.id} stream ${idx + 1}/${c.streams.size}")
        withController(ctx) { p ->
            p.volume = 1f
            p.setMediaItem(item); p.prepare(); p.play()
        }
    }

    fun playStation(ctx: Context, s: Station) {
        appCtx = ctx.applicationContext
        now = Playing.Radio(s)
        error = ""
        HeaderBook.set(s.url, "", "")
        Store.played(s)
        RadioApi.click(s)
        Log.i(TAG, "play radio ${s.id} ${s.name}")
        val item = mediaItemFor(s.id, s.url, s.name, s.subtitle, s.favicon, "radio")
        withController(ctx) { p ->
            p.volume = 1f
            p.setMediaItem(item); p.prepare(); p.play()
        }
    }

    fun retry(ctx: Context) {
        when (val n = now) {
            is Playing.Tv -> playChannel(ctx, n.channel, 0)
            is Playing.Radio -> playStation(ctx, n.station)
            null -> {}
        }
    }

    fun toggle() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            // A live stream that was paused goes back to "now", not to where it stopped.
            if (c.isCurrentMediaItemLive) c.seekToDefaultPosition()
            c.play()
        }
    }

    fun pause() { controller?.pause() }

    fun stop() {
        stallJob?.cancel()
        controller?.let { it.stop(); it.clearMediaItems() }
        now = null; isPlaying = false; buffering = false; error = ""
        SleepTimer.cancel()
    }

    val isTv: Boolean get() = now is Playing.Tv
}
