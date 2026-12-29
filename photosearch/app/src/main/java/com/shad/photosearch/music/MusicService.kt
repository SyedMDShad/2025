package com.shad.photosearch

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.shad.syed.core.*
import org.json.JSONArray
import org.json.JSONObject

/** A button of a headset while nothing plays: it goes on with the last song, and does nothing when there is none (Android would stop the app for a player that starts without a song). */
@OptIn(UnstableApi::class) class SoundButton : android.content.BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { Api.init(c.applicationContext); if ((MusicService.me?.p?.mediaItemCount ?: 0) > 0 || Jukebox.queue(c) != null) try { androidx.media3.session.MediaButtonReceiver().onReceive(c, i) } catch (_: Exception) { } } }

/** Keeps the music on while the screen is off or another app is open. It stops by itself when nothing plays. */
@OptIn(UnstableApi::class)
class MusicService : MediaSessionService() {
    companion object { @Volatile var me: MusicService? = null; /** a film of which only the sound plays */ @Volatile var film: Uri? = null
        /** the moment at which the music stops by itself; -1 = at the end of this song */ @Volatile var sleep = 0L }
    private var session: MediaSession? = null; lateinit var p: ExoPlayer; private var fading = 1f; private var counted = ""; private var beat = 0
    override fun onCreate() { super.onCreate(); Api.init(this); p = Players.make(this, false); options(); me = this; p.addListener(ear)
        session = MediaSession.Builder(this, p).setSessionActivity(android.app.PendingIntent.getActivity(this, 5, launchIntent(this).putExtra("music", true), android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)).setCallback(object : MediaSession.Callback {
            /** Android takes the address away on the way here; it comes back from the second place where it is written */
            override fun onAddMediaItems(s: MediaSession, c: MediaSession.ControllerInfo, l: MutableList<MediaItem>): ListenableFuture<MutableList<MediaItem>> = Futures.immediateFuture(l.map { x -> if (x.localConfiguration != null) x else x.buildUpon().setUri(x.requestMetadata.mediaUri ?: Song.known[x.mediaId]?.uri ?: Uri.EMPTY).build() }.toMutableList())
            /** the play button of a headset, or of the phone, long after the app was closed */
            override fun onPlaybackResumption(s: MediaSession, c: MediaSession.ControllerInfo): ListenableFuture<MediaSession.MediaItemsWithStartPosition> { val x = kept(this@MusicService); return if (x == null) Futures.immediateFailedFuture(UnsupportedOperationException()) else Futures.immediateFuture(x) } }).build()
        getSystemService(AudioManager::class.java).registerAudioDeviceCallback(plugs, mainHandler); mainHandler.postDelayed(idle, 600_000) }
    fun options() { p.skipSilenceEnabled = Opt.bool("song_skip", false); p.setHandleAudioBecomingNoisy(Opt.bool("song_unplug", true)) }
    override fun onGetSession(c: MediaSession.ControllerInfo) = session
    override fun onTaskRemoved(i: Intent?) { val p = session?.player; if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf() }
    override fun onDestroy() { keep(); mainHandler.removeCallbacks(tick); mainHandler.removeCallbacks(idle); getSystemService(AudioManager::class.java).unregisterAudioDeviceCallback(plugs); me = null; film = null; session?.run { player.release(); release() }; session = null; super.onDestroy() }

    private var wasIn = false; private var first = true
    private val plugs = object : AudioDeviceCallback() { private fun ears(l: Array<out AudioDeviceInfo>) = l.any { it.isSink && it.type in listOf(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET) }
        // the first call only tells what is there already
        override fun onAudioDevicesAdded(l: Array<out AudioDeviceInfo>) { if (first) { first = false; return }; if (ears(l) && wasIn && !p.isPlaying && p.mediaItemCount > 0 && Opt.bool("song_plug", false)) { wasIn = false; p.play() } }
        override fun onAudioDevicesRemoved(l: Array<out AudioDeviceInfo>) { if (ears(l)) wasIn = true } }

    private val ear = object : Player.Listener {
        override fun onMediaItemTransition(m: MediaItem?, why: Int) { if ((why == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || why == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) && sleep == -1L) { sleep = 0; p.pause() }; if (m?.mediaId?.startsWith("film") != true) film = null; keep() }
        override fun onIsPlayingChanged(on: Boolean) { mainHandler.removeCallbacks(tick); mainHandler.removeCallbacks(idle); if (on) mainHandler.post(tick) else { keep(); mainHandler.postDelayed(idle, 600_000) } }
        override fun onPositionDiscontinuity(a: Player.PositionInfo, b: Player.PositionInfo, why: Int) { if (a.mediaItemIndex != b.mediaItemIndex) place(a.mediaItem, if (why == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) Long.MAX_VALUE else a.positionMs) }
        override fun onPlayerError(e: PlaybackException) { android.util.Log.w("SyedGallery", "song", e); if (p.hasNextMediaItem()) { p.seekToNextMediaItem(); p.prepare(); p.play() } } }
    /** remembers the place in a long recording */
    private fun place(m: MediaItem?, t: Long) { val s = Song.known[m?.mediaId ?: return] ?: return; if (s.long && Opt.bool("song_place", true)) Watch.put(s.key, minOf(t, s.dur), s.dur) }
    private fun keep() { if (!::p.isInitialized || p.mediaItemCount == 0 || film != null) return; place(p.currentMediaItem, p.currentPosition); val n = p.mediaItemCount; val i = p.currentMediaItemIndex; val a = (i - 200).coerceAtLeast(0); val l = JSONArray(); for (k in a until minOf(n, a + 500)) l.put(p.getMediaItemAt(k).mediaId); Api.sp.edit().putString("song_queue", JSONObject().put("l", l).put("i", i - a).put("t", p.currentPosition).put("r", p.repeatMode).put("s", p.shuffleModeEnabled).toString()).apply() }
    /** quiet at the end of one song and at the beginning of the next, the timer, and the count of what was heard */
    private val tick = object : Runnable { override fun run() { val on = p.isPlaying; if (on) { val f = Api.sp.getInt("song_fade", 0) * 1000L; val t = p.currentPosition; val d = p.duration; var v = 1f; if (f > 0 && d > f * 3) { if (t < f) v = minOf(v, 0.08f + 0.92f * t / f); if (d - t < f && p.hasNextMediaItem()) v = minOf(v, 0.05f + 0.95f * (d - t) / f) }
            if (sleep > 0) { val left = sleep - System.currentTimeMillis(); if (left <= 0) { sleep = 0; p.pause(); v = 1f } else if (left < 20_000) v *= left / 20_000f }; if (v != fading) { fading = v; p.volume = v }
            val id = p.currentMediaItem?.mediaId ?: ""; if (id != counted && (t > 30_000 || d in 1..60_000 && t > d / 2)) { counted = id; if (film == null) Lists.played(id) }; if (++beat % 40 == 0) keep(); mainHandler.postDelayed(this, 250) } } }
    /** ten minutes without a song: the player goes away, and the place is kept */
    private val idle = Runnable { if (!p.isPlaying && !Opt.bool("song_plug", false)) { keep(); stopSelf() } }

    private fun kept(c: Context): MediaSession.MediaItemsWithStartPosition? = Jukebox.queue(c)?.let { MediaSession.MediaItemsWithStartPosition(it.first, it.second, it.third) }
}

/** The way to the running music from anywhere in the app. */
@OptIn(UnstableApi::class)
object Jukebox {
    fun connect(c: Context, then: (MediaController) -> Unit): ListenableFuture<MediaController> { val f = MediaController.Builder(c, SessionToken(c, ComponentName(c, MusicService::class.java))).buildAsync(); f.addListener({ try { then(f.get()) } catch (_: Exception) { } }, c.mainExecutor); return f }
    /** does one thing and lets go again; the music itself goes on */
    private fun once(c: Context, act: (MediaController) -> Unit) { var f: ListenableFuture<MediaController>? = null; f = connect(c) { act(it); mainHandler.postDelayed({ f?.let { x -> MediaController.releaseFuture(x) } }, 4000) } }
    fun film(c: Context, u: Uri, name: String, at: Long, speed: Float) = once(c) { m -> MusicService.film = u; m.setMediaItems(listOf(MediaItem.Builder().setMediaId("film").setUri(u).setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(u).build()).setMediaMetadata(MediaMetadata.Builder().setTitle(name).setArtist("Only the sound").build()).build()), 0, at); m.setPlaybackSpeed(speed); MusicService.me?.p?.let { it.trackSelectionParameters = it.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build() }; m.prepare(); m.play() }
    /** the film comes back into its window: where is it now? */
    fun back(u: Uri, then: (Long, Boolean) -> Unit) { val s = MusicService.me ?: return; if (MusicService.film != u || s.p.mediaItemCount == 0) return; val t = s.p.currentPosition; val on = s.p.playWhenReady; s.p.stop(); s.p.clearMediaItems(); MusicService.film = null; then(t, on) }
    /** the songs that were on when the app was closed */
    fun queue(c: Context): Triple<List<MediaItem>, Int, Long>? = try { val o = JSONObject(Api.sp.getString("song_queue", null) ?: ""); if (Song.known.isEmpty()) Song.all(c); val a = o.getJSONArray("l"); val i = o.getInt("i"); var at = 0; val l = ArrayList<MediaItem>(); for (k in 0 until a.length()) { if (k == i) at = l.size; Song.known[a.getString(k)]?.let { l += it.item() } }; if (l.isEmpty()) null else Triple(l, at.coerceIn(0, l.size - 1), o.optLong("t")) } catch (_: Exception) { null }
    /** plays [l] from [i] on; a very long list is given in part, around the chosen song */
    fun play(c: Player, l: List<Song>, i: Int) { val s = l.getOrNull(i) ?: return; val from = (i - 400).coerceAtLeast(0); val part = l.subList(from, (from + 1000).coerceAtMost(l.size)); val t = if (s.long && Opt.bool("song_place", true)) (Watch.of(s.key)?.pos ?: 0).let { if (it > 15_000) it - 2000 else 0 } else 0; c.setMediaItems(part.map { it.item() }, i - from, t); c.prepare(); c.play() }
}
