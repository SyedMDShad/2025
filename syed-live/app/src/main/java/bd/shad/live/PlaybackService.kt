package bd.shad.live

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Interceptor
import java.util.concurrent.ConcurrentHashMap

/** Extra request headers that some free streams need (a referrer or a browser name), by web host. */
object HeaderBook {
    private val byHost = ConcurrentHashMap<String, Pair<String, String>>()
    private var current: Pair<String, String>? = null

    fun set(url: String, referrer: String, userAgent: String) {
        val p = referrer to userAgent
        current = if (referrer.isBlank() && userAgent.isBlank()) null else p
        val host = Uri.parse(url).host ?: return
        if (current == null) byHost.remove(host) else byHost[host] = p
    }

    /** Headers for a request: the host's own, or the playing stream's (segments are often on another host). */
    fun forHost(host: String?): Pair<String, String>? = host?.let { byHost[it] } ?: current
}

/** The sleep timer: playback stops at this time (0 = off). Lives in the app process, which the service keeps alive. */
object SleepTimer {
    val endAt = MutableStateFlow(0L)
    fun set(minutes: Int) { endAt.value = if (minutes <= 0) 0L else System.currentTimeMillis() + minutes * 60_000L }
    fun cancel() { endAt.value = 0L }
}

const val EXTRA_KIND = "kind"     // "tv" or "radio"
const val EXTRA_MIME = "mime"

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        val ua = "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"
        val client = Net.client.newBuilder().addInterceptor(Interceptor { chain ->
            val req = chain.request()
            val h = HeaderBook.forHost(req.url.host)
            val b = req.newBuilder()
            if (h != null) {
                if (h.first.isNotBlank()) b.header("Referer", h.first)
                if (h.second.isNotBlank()) b.header("User-Agent", h.second)
            }
            chain.proceed(b.build())
        }).build()
        val dataSource = OkHttpDataSource.Factory(client).setUserAgent(ua)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 50_000, 1_500, 3_000)
            .build()
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource))
            .setLoadControl(loadControl)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                Log.i(TAG, "state=" + when (state) {
                    Player.STATE_IDLE -> "IDLE"; Player.STATE_BUFFERING -> "BUFFERING"
                    Player.STATE_READY -> "READY"; else -> "ENDED"
                } + " playing=" + player.isPlaying)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                Log.i(TAG, "isPlaying=$isPlaying kind=" + player.currentMediaItem?.mediaMetadata?.extras?.getString(EXTRA_KIND))
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.w(TAG, "player error ${error.errorCodeName}: ${error.message}")
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    player.seekToDefaultPosition(); player.prepare()
                }
            }
        })

        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        session = MediaSession.Builder(this, player)
            .setSessionActivity(open)
            .setCallback(object : MediaSession.Callback {
                override fun onAddMediaItems(
                    mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>
                ): ListenableFuture<MutableList<MediaItem>> =
                    Futures.immediateFuture(mediaItems.map { rebuild(it) }.toMutableList())
            })
            .build()

        setMediaNotificationProvider(DefaultMediaNotificationProvider.Builder(this).build().apply {
            setSmallIcon(R.drawable.ic_note)
        })

        // Sleep timer: lower the sound for the last 20 seconds, then stop.
        scope.launch {
            while (isActive) {
                delay(1000)
                val end = SleepTimer.endAt.value
                val p = session?.player ?: continue
                if (end == 0L) { if (p.volume < 1f) p.volume = 1f; continue }
                val left = end - System.currentTimeMillis()
                if (left <= 0) {
                    SleepTimer.cancel()
                    p.pause(); p.volume = 1f
                    Log.i(TAG, "sleep timer stopped playback")
                } else if (left < 20_000) {
                    p.volume = (left / 20_000f).coerceIn(0.05f, 1f)
                }
            }
        }
    }

    private fun rebuild(item: MediaItem): MediaItem {
        if (item.localConfiguration != null) return item
        val uri = item.requestMetadata.mediaUri ?: return item
        val mime = item.requestMetadata.extras?.getString(EXTRA_MIME)
        return item.buildUpon().setUri(uri).apply { if (!mime.isNullOrBlank()) setMimeType(mime) }.build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) {
            stopSelf()
        } else if (p.currentMediaItem?.mediaMetadata?.extras?.getString(EXTRA_KIND) == "tv" && !Store.settings.tvInBackground) {
            p.stop(); stopSelf()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        session?.run { player.release(); release() }
        session = null
        super.onDestroy()
    }
}

fun mimeFor(url: String): String? {
    val u = url.lowercase().substringBefore('?')
    return when {
        u.endsWith(".m3u8") || url.contains("m3u8", true) -> "application/x-mpegURL"
        u.endsWith(".mpd") -> "application/dash+xml"
        else -> null
    }
}

fun mediaItemFor(id: String, url: String, title: String, subtitle: String, art: String, kind: String): MediaItem {
    val mime = mimeFor(url)
    val extras = Bundle().apply { putString(EXTRA_KIND, kind); if (mime != null) putString(EXTRA_MIME, mime) }
    val meta = MediaMetadata.Builder().setTitle(title).setArtist(subtitle).setDisplayTitle(title)
        .setStation(title).setIsPlayable(true).setIsBrowsable(false).setExtras(extras)
        .apply { if (art.startsWith("http")) setArtworkUri(Uri.parse(art)) }
        .setMediaType(if (kind == "radio") MediaMetadata.MEDIA_TYPE_RADIO_STATION else MediaMetadata.MEDIA_TYPE_TV_CHANNEL)
        .build()
    return MediaItem.Builder()
        .setMediaId("$kind:$id")
        .setUri(url)
        .apply { if (mime != null) setMimeType(mime) }
        .setMediaMetadata(meta)
        .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(Uri.parse(url)).setExtras(extras).build())
        .setLiveConfiguration(MediaItem.LiveConfiguration.Builder().setMaxPlaybackSpeed(1.02f).build())
        .build()
}
