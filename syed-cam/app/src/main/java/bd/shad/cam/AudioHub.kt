package bd.shad.cam

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.util.Log
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Decides when a sound is worth an alert. A sound has to stay loud for about 1.5 seconds.
 * Crying is told apart from other noise by its pitch (how often the wave crosses zero).
 */
class SoundDetector(private val chunkMs: Int = 20) {
    private val window = 3000 / chunkMs
    private val loud = BooleanArray(window)
    private val zcr = FloatArray(window)
    private var pos = 0

    /** dBFS level that counts as loud for a sensitivity of 1 (least) to 10 (most). */
    fun threshold(sens: Int) = -20.0 - sens.coerceIn(1, 10) * 3.5

    /** Returns "cry", "loud" or null for each piece of sound. */
    fun feed(db: Double, crossingsPerSec: Float, sens: Int): String? {
        loud[pos] = db > threshold(sens)
        zcr[pos] = crossingsPerSec
        pos = (pos + 1) % window
        val half = window / 2
        var count = 0; var z = 0f
        for (i in 1..half) {
            val k = (pos - i + window) % window
            if (loud[k]) { count++; z += zcr[k] }
        }
        if (count < half * 0.6) return null
        val avgZ = z / count
        java.util.Arrays.fill(loud, false)
        return if (avgZ in 500f..3500f) "cry" else "loud"
    }

    companion object {
        fun level(samples: ShortArray, n: Int): Pair<Double, Float> {
            if (n <= 0) return -100.0 to 0f
            var sum = 0.0; var cross = 0
            var prev = samples[0].toInt()
            for (i in 0 until n) {
                val v = samples[i].toInt()
                sum += v.toDouble() * v
                if ((v >= 0) != (prev >= 0)) cross++
                prev = v
            }
            val rms = sqrt(sum / n)
            val db = if (rms < 1) -100.0 else 20 * log10(rms / 32768.0)
            return db to cross.toFloat()
        }
    }
}

/** Reads the microphone once and shares it: live listening, the recording and the sound alert. */
class AudioHub {
    var rate = 32000; private set
    private var rec: AudioRecord? = null
    @Volatile private var on = false
    private var thread: Thread? = null
    val listeners = CopyOnWriteArrayList<(ShortArray, Int, Long) -> Unit>()
    var onLevel: ((Double, Float) -> Unit)? = null

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        for (r in intArrayOf(32000, 44100, 48000, 16000)) {
            val min = AudioRecord.getMinBufferSize(r, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            if (min <= 0) continue
            val ar = runCatching {
                AudioRecord(MediaRecorder.AudioSource.CAMCORDER, r, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, r / 5 * 2))
            }.getOrNull() ?: continue
            if (ar.state != AudioRecord.STATE_INITIALIZED) { ar.release(); continue }
            rate = r; rec = ar; break
        }
        val ar = rec ?: return false
        runCatching { ar.startRecording() }.onFailure { Log.w("SyedCam", "mic start failed", it); ar.release(); rec = null; return false }
        on = true
        thread = Thread({
            val n = rate / 50 // 20 ms
            val buf = ShortArray(n)
            while (on) {
                var got = 0
                while (got < n && on) {
                    val r = ar.read(buf, got, n - got)
                    if (r <= 0) { Thread.sleep(5); break }
                    got += r
                }
                if (got <= 0) continue
                val pts = System.nanoTime() / 1000 - got * 1_000_000L / rate
                val (db, cross) = SoundDetector.level(buf, got)
                onLevel?.invoke(db, cross * rate.toFloat() / got)
                for (l in listeners) runCatching { l(buf, got, pts) }
            }
        }, "mic").apply { priority = Thread.MAX_PRIORITY; start() }
        Log.i("SyedCam", "mic on at $rate Hz")
        return true
    }

    fun stop() {
        on = false
        runCatching { thread?.join(500) }
        runCatching { rec?.stop() }
        runCatching { rec?.release() }
        rec = null
    }
}

/** Plays the voice that a viewer sends ("hold to talk") on this phone's speaker. */
class TalkPlayer(private val rate: Int) {
    private val track: AudioTrack = AudioTrack.Builder()
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
        .setBufferSizeInBytes(maxOf(AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT) * 2, rate / 2))
        .setTransferMode(AudioTrack.MODE_STREAM).build()

    fun play(input: java.io.InputStream) {
        track.play()
        val buf = ByteArray(rate / 25 * 2)
        var have = 0
        try {
            while (true) {
                val r = input.read(buf, have, buf.size - have)
                if (r <= 0) break
                have += r
                val even = have - (have % 2)
                if (even > 0) track.write(buf, 0, even)
                if (have % 2 == 1) { buf[0] = buf[have - 1]; have = 1 } else have = 0
            }
        } finally {
            runCatching { track.stop() }
            track.release()
        }
    }
}
