package bd.shad.cam

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import java.util.concurrent.CopyOnWriteArrayList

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
