package bd.shad.cctv

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import java.util.concurrent.LinkedBlockingDeque
import java.util.concurrent.TimeUnit

/** Lets the sound of a running video be heard. What comes too fast or too late is dropped, so it never lags behind the picture for long. */
class Speaker(private val kind: Int, private val rate: Int) {
    private val q = LinkedBlockingDeque<Sound>()
    @Volatile private var on = true

    init { Thread { run() }.apply { name = "speaker"; isDaemon = true }.start() }

    fun add(s: Sound) {
        q.offer(s)
        if (s.ts - (q.peek()?.ts ?: s.ts) > 90_000) q.clear()
    }

    fun close() { on = false }

    private fun run() {
        // How fast G.726 runs is not told rightly by a stream, so it is measured.
        val src = SoundIn(kind, if (kind == SoundKind.G726) 0 else rate)
        var track: AudioTrack? = null; var quiet: Quiet? = null
        try {
            while (on) {
                val s = q.poll(300, TimeUnit.MILLISECONDS) ?: continue
                for (p in src.add(s)) {
                    val t = track ?: AudioTrack.Builder()
                        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                        .setAudioFormat(AudioFormat.Builder().setSampleRate(src.rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                        .setBufferSizeInBytes(maxOf(src.rate / 2, AudioTrack.getMinBufferSize(src.rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)))
                        .build().also { it.play(); track = it; quiet = Quiet(src.rate, Store.quietLevel()) }
                    val x = quiet!!.add(p.data)
                    if (x.isNotEmpty()) t.write(x, 0, x.size)
                }
            }
        } catch (t: Throwable) { Log.w(TAG, "speaker: ${t.message}") }
        finally { src.close(); runCatching { track?.stop() }; runCatching { track?.release() } }
    }
}
