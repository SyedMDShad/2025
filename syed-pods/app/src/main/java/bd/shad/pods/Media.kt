package bd.shad.pods

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.SystemClock
import android.view.KeyEvent
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.sin

/** Phone-side actions: media keys, volume, voice assistant and the find-my-bud tone. */
object Media {
    private fun am(ctx: Context) = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun key(ctx: Context, code: Int) {
        val a = am(ctx)
        val t = SystemClock.uptimeMillis()
        a.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0))
        a.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, code, 0))
    }

    fun playing(ctx: Context) = am(ctx).isMusicActive
    fun pause(ctx: Context) = key(ctx, KeyEvent.KEYCODE_MEDIA_PAUSE)
    fun play(ctx: Context) = key(ctx, KeyEvent.KEYCODE_MEDIA_PLAY)

    fun run(ctx: Context, action: Int) {
        when (action) {
            Actions.PLAY_PAUSE -> key(ctx, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            Actions.NEXT -> key(ctx, KeyEvent.KEYCODE_MEDIA_NEXT)
            Actions.PREVIOUS -> key(ctx, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            Actions.VOL_UP -> am(ctx).adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
            Actions.VOL_DOWN -> am(ctx).adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
            Actions.ASSISTANT -> assistant(ctx)
            Actions.NOISE -> PodsHub.setMode(ctx, PodsHub.nextMode(ctx))
        }
    }

    private fun assistant(ctx: Context) {
        val tries = listOf(
            Intent(Intent.ACTION_VOICE_COMMAND),
            Intent(Intent.ACTION_ASSIST),
            Intent(SearchManager.INTENT_ACTION_GLOBAL_SEARCH)
        )
        for (i in tries) {
            try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (_: Throwable) { }
        }
    }

    // ---------- lower the music while you talk ----------
    private var savedVolume = -1

    fun duck(ctx: Context, percent: Int) {
        val a = am(ctx)
        if (savedVolume >= 0) return
        val cur = a.getStreamVolume(AudioManager.STREAM_MUSIC)
        savedVolume = cur
        val target = (cur * percent / 100f).toInt().coerceAtLeast(1).coerceAtMost(cur)
        a.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
    }

    fun unduck(ctx: Context) {
        if (savedVolume < 0) return
        am(ctx).setStreamVolume(AudioManager.STREAM_MUSIC, savedVolume, 0)
        savedVolume = -1
    }

    // ---------- find my AirPods ----------
    @Volatile private var track: AudioTrack? = null
    val toneOn get() = track != null

    /** side: -1 left only, 1 right only, 0 both. Plays a rising chirp until stopped (max 60 s). */
    fun tone(ctx: Context, side: Int) {
        stopTone()
        val rate = 44100
        val a = am(ctx)
        val max = a.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        a.setStreamVolume(AudioManager.STREAM_MUSIC, (max * 0.8f).toInt(), 0)
        val seconds = 1
        val frames = rate * seconds
        val pcm = ShortArray(frames * 2)
        for (i in 0 until frames) {
            val t = i.toDouble() / rate
            val env = if (t % 0.25 < 0.17) 1.0 else 0.0
            val f = 2200 + 1400 * ((t * 4) % 1.0)
            val v = (sin(2 * PI * f * t) * env * 0.9 * Short.MAX_VALUE).toInt().toShort()
            pcm[i * 2] = if (side <= 0) v else 0
            pcm[i * 2 + 1] = if (side >= 0) v else 0
        }
        val tr = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(pcm.size * 2)
            .build()
        tr.write(pcm, 0, pcm.size)
        tr.setLoopPoints(0, frames, -1)
        track = tr
        tr.play()
        thread {
            Thread.sleep(60_000)
            if (track === tr) stopTone()
        }
    }

    fun stopTone() {
        val t = track ?: return
        track = null
        runCatching { t.stop(); t.release() }
    }
}
