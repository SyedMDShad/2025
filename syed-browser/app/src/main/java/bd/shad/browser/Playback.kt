package bd.shad.browser

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import android.view.View
import android.webkit.WebView
import androidx.compose.ui.graphics.asAndroidBitmap

/**
 * A WebView that keeps playing when the app is hidden or the screen is off, if background play is on
 * and its page is playing something. Android normally tells a hidden WebView to stop video.
 */
class SyedWebView(ctx: Context, val tab: Tab) : WebView(ctx) {
    private val keepAlive: Boolean get() = Browser.prefs.bgPlay && tab.playing

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(if (visibility != View.VISIBLE && keepAlive) View.VISIBLE else visibility)
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, if (visibility != View.VISIBLE && keepAlive) View.VISIBLE else visibility)
    }
}

/** Knows which tab is playing and drives the lock-screen and notification controls. */
object Playback {
    var tab: Tab? = null
        private set

    fun state(t: Tab, playing: Boolean, video: Boolean, pos: Double, dur: Double, title: String) {
        t.playing = playing
        t.playingVideo = video
        t.mediaPos = pos
        t.mediaDur = if (dur.isFinite()) dur else 0.0
        if (title.isNotBlank()) t.mediaTitle = title
        if (playing) tab = t
        if (tab === t) PlaybackService.update()
        Browser.syncActive()
    }

    fun pageChanged(t: Tab) {
        if (!t.playing && tab !== t) return
        t.playing = false
        if (tab === t) { tab = null; PlaybackService.stop() }
    }

    fun tabClosed(t: Tab) {
        t.playing = false
        if (tab === t) { tab = null; PlaybackService.stop() }
    }

    fun stopAll() {
        tab?.let { control(it, "pause") }
        tab = null
        PlaybackService.stop()
    }

    /** cmd: play, pause, toggle, fwd, back, seek:<seconds> */
    fun control(t: Tab, cmd: String) {
        val wv = t.webView ?: return
        if (cmd == "play" || cmd == "toggle") try { wv.onResume() } catch (_: Exception) {}
        val js = """(function(){var m=window.__syedMedia||document.querySelector('video,audio');if(!m)return;
var c=${org.json.JSONObject.quote(cmd)};
if(c==='play')m.play();else if(c==='pause')m.pause();else if(c==='toggle'){if(m.paused)m.play();else m.pause();}
else if(c==='fwd')m.currentTime=Math.min((m.duration||1e9),m.currentTime+10);else if(c==='back')m.currentTime=Math.max(0,m.currentTime-10);
else if(c.indexOf('seek:')===0)m.currentTime=parseFloat(c.substring(5));})();"""
        wv.evaluateJavascript(js, null)
    }
}

class PlaybackService : Service() {
    companion object {
        private const val CH = "playback"
        private const val ID = 4101
        @Volatile private var instance: PlaybackService? = null
        private var started = false

        fun update() {
            val t = Playback.tab ?: return
            val s = instance
            if (s != null) { s.refresh(); return }
            if (!t.playing || started) return
            started = true
            val ctx = Browser.app
            try { androidx.core.content.ContextCompat.startForegroundService(ctx, Intent(ctx, PlaybackService::class.java)) }
            catch (e: Exception) { started = false; Log.w("SyedBrowser", "play service: $e") }
        }

        fun stop() {
            started = false
            instance?.let { it.stopForeground(Service.STOP_FOREGROUND_REMOVE); it.stopSelf() }
        }
    }

    private var session: MediaSession? = null
    private var lock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CH, "Playing media", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        session = MediaSession(this, "SYED Browser").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() { cmd("play") }
                override fun onPause() { cmd("pause") }
                override fun onFastForward() { cmd("fwd") }
                override fun onRewind() { cmd("back") }
                override fun onSkipToNext() { cmd("fwd") }
                override fun onSkipToPrevious() { cmd("back") }
                override fun onSeekTo(pos: Long) { cmd("seek:" + pos / 1000.0) }
                override fun onStop() { Playback.stopAll() }
            })
            setSessionActivity(PendingIntent.getActivity(this@PlaybackService, 2,
                Intent(this@PlaybackService, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE))
            isActive = true
        }
    }

    private fun cmd(c: String) { Browser.handler.post { Playback.tab?.let { Playback.control(it, c) } } }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "play" -> cmd("play"); "pause" -> cmd("pause"); "fwd" -> cmd("fwd"); "back" -> cmd("back")
            "stop" -> { Browser.handler.post { Playback.stopAll() }; return START_NOT_STICKY }
        }
        val n = build()
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(ID, n)
        } catch (e: Exception) { Log.w("SyedBrowser", "play foreground: $e"); stopSelf() }
        refresh()
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        Playback.stopAll()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        instance = null
        started = false
        session?.release(); session = null
        lock?.let { if (it.isHeld) it.release() }; lock = null
        super.onDestroy()
    }

    private fun action(icon: Int, title: String, act: String, code: Int) = Notification.Action.Builder(
        Icon.createWithResource(this, icon), title,
        PendingIntent.getService(this, code, Intent(this, PlaybackService::class.java).setAction(act), PendingIntent.FLAG_IMMUTABLE)).build()

    private fun build(): Notification {
        val t = Playback.tab
        val playing = t?.playing == true
        val title = t?.mediaTitle?.takeIf { it.isNotBlank() } ?: t?.title?.takeIf { it.isNotBlank() } ?: "Playing"
        val b = Notification.Builder(this, CH)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(t?.let { Browser.host(it.url) } ?: "SYED Browser")
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setContentIntent(session?.controller?.sessionActivity)
            .addAction(action(android.R.drawable.ic_media_rew, "Back 10 seconds", "back", 11))
            .addAction(if (playing) action(android.R.drawable.ic_media_pause, "Pause", "pause", 12) else action(android.R.drawable.ic_media_play, "Play", "play", 13))
            .addAction(action(android.R.drawable.ic_media_ff, "Forward 10 seconds", "fwd", 14))
            .addAction(action(android.R.drawable.ic_menu_close_clear_cancel, "Stop", "stop", 15))
            .setStyle(Notification.MediaStyle().setMediaSession(session?.sessionToken).setShowActionsInCompactView(0, 1, 2))
        try { t?.favicon?.asAndroidBitmap()?.let { b.setLargeIcon(it) } } catch (_: Exception) {}
        return b.build()
    }

    fun refresh() {
        val t = Playback.tab ?: return
        val playing = t.playing
        session?.setPlaybackState(PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SEEK_TO or
                PlaybackState.ACTION_FAST_FORWARD or PlaybackState.ACTION_REWIND or PlaybackState.ACTION_STOP or
                PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS)
            .setState(if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, (t.mediaPos * 1000).toLong(), if (playing) 1f else 0f)
            .build())
        session?.setMetadata(MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, t.mediaTitle.ifBlank { t.title })
            .putString(MediaMetadata.METADATA_KEY_ARTIST, Browser.host(t.url))
            .putLong(MediaMetadata.METADATA_KEY_DURATION, (t.mediaDur * 1000).toLong())
            .build())
        // Hold the CPU only while something plays, so a locked phone doesn't cut the sound.
        if (playing && Browser.prefs.bgPlay) {
            if (lock == null) lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "syed:play").apply { setReferenceCounted(false) }
            lock?.takeIf { !it.isHeld }?.acquire(3 * 60 * 60 * 1000L)
        } else lock?.let { if (it.isHeld) it.release() }
        try { getSystemService(NotificationManager::class.java).notify(ID, build()) } catch (_: Exception) {}
    }
}
