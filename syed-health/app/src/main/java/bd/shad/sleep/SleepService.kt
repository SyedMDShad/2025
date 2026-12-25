package bd.shad.sleep

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

const val TAG = "SyedSleep"

/** What the sleeping screen shows while the microphone listens. */
data class Live(
    val running: Boolean = false,
    val nightId: Long = 0,
    val snores: Int = 0,
    val level: Float = -90f,
    val problem: String = ""
)

/**
 * Listens to the microphone through the night. Android only lets an app use the microphone with the
 * screen off while it shows a notification, so this runs as a "foreground service". The sound is
 * checked on the phone, only snore clips are saved, and nothing is sent anywhere.
 */
class SleepService : Service() {
    @Volatile private var running = false
    private var worker: Thread? = null
    private var wake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopListening(); return START_NOT_STICKY }
        val store = Store.get(this)
        val night = store.active
        if (night == null || worker != null) { if (worker == null) stopSelf(); return START_NOT_STICKY }
        val feed = intent?.getStringExtra(EXTRA_FEED)

        channel()
        val n = notification(night.start)
        try {
            if (Build.VERSION.SDK_INT >= 30) startForeground(NOTE_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            else startForeground(NOTE_ID, n)
        } catch (e: Exception) {
            Log.e(TAG, "could not start listening", e)
            store.update(night.id) { it.copy(problem = "Android did not let the app use the microphone, so snoring was not recorded.") }
            _live.value = Live(false, night.id, 0, -90f, "Microphone not allowed")
            stopSelf(); return START_NOT_STICKY
        }
        wake = (getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SyedSleep:night").apply {
            setReferenceCounted(false); acquire(14 * 3600_000L)
        }
        running = true
        _live.value = Live(true, night.id, night.snores, -90f, "")
        worker = Thread({ listen(night, feed) }, "snore-listener").apply { start() }
        return START_NOT_STICKY
    }

    private fun stopListening() {
        running = false
        worker?.join(5000)
        worker = null
        wake?.let { if (it.isHeld) it.release() }
        wake = null
        _live.value = _live.value.copy(running = false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        running = false
        worker?.join(3000)
        wake?.let { if (it.isHeld) it.release() }
        _live.value = _live.value.copy(running = false)
        super.onDestroy()
    }

    @SuppressLint("MissingPermission")
    private fun listen(night: Night, feed: String?) {
        val store = Store.get(this)
        val sink = ClipFiles(store.clipDir, night.id)
        // Clips and counts continue after the ones this night already has (if listening was restarted).
        val baseIndex = night.clips.size
        val startedAt = if (night.clips.isEmpty() && feed == null) night.start else System.currentTimeMillis()
        val timeOf = { sample: Long -> if (feed != null) night.start + sample * 1000 / SAMPLE_RATE else startedAt + sample * 1000 / SAMPLE_RATE }
        sink.indexOffset = baseIndex
        val engine = SnoreEngine(store.sensitivity, sink) { info ->
            val at = timeOf(info.startSample)
            val clip = Clip(sink.lastFile, at, (info.endSample - info.startSample) * 1000 / SAMPLE_RATE, info.snores.size, info.peakDb)
            store.update(night.id) { n ->
                val b = n.buckets.toMutableList()
                info.snores.forEach { s ->
                    val i = ((timeOf(s) - n.start) / BUCKET_MS).toInt().coerceAtLeast(0)
                    while (b.size <= i) b.add(0)
                    b[i] = b[i] + 1
                }
                n.copy(snores = n.snores + info.snores.size, snoreMs = n.snoreMs + clip.ms, clips = n.clips + clip, problem = "")
            }
            Log.i(TAG, "clip saved ${clip.file} snores=${clip.snores} secs=${clip.ms / 1000}")
        }
        val startSnores = night.snores
        val frame = ShortArray(FRAME)
        var lastBeat = 0L
        var lastUi = 0L
        try {
            if (feed != null) {
                // Test sound from a file (used only by the phone test), read a bit faster than real time.
                val bytes = File(feed).readBytes()
                val bb = ByteBuffer.wrap(bytes, 44, bytes.size - 44).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                while (running && bb.remaining() >= FRAME) {
                    bb.get(frame); engine.feed(frame)
                    _live.value = Live(true, night.id, startSnores + engine.snoreCount, engine.level.toFloat(), "")
                    Thread.sleep(8)
                }
                while (running) Thread.sleep(100)
            } else {
                val min = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                val rec = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, maxOf(min, FRAME * 8))
                if (rec.state != AudioRecord.STATE_INITIALIZED) {
                    rec.release()
                    problem(night.id, "The microphone could not be opened, so snoring was not recorded. Sleep time was still saved.")
                    while (running) Thread.sleep(500)
                    return
                }
                rec.startRecording()
                try {
                    var silentReads = 0
                    while (running) {
                        var got = 0
                        while (got < FRAME && running) {
                            val r = rec.read(frame, got, FRAME - got)
                            if (r <= 0) { Thread.sleep(20); silentReads++; if (silentReads > 500) break; continue }
                            got += r; silentReads = 0
                        }
                        if (silentReads > 500) {
                            problem(night.id, "Another app took the microphone, so part of the night was not recorded.")
                            silentReads = 0; Thread.sleep(2000); continue
                        }
                        if (got < FRAME) break
                        engine.feed(frame)
                        val now = System.currentTimeMillis()
                        if (now - lastUi > 250) {
                            lastUi = now
                            _live.value = Live(true, night.id, startSnores + engine.snoreCount, engine.level.toFloat(), "")
                        }
                        if (now - lastBeat > 60_000) { lastBeat = now; store.update(night.id) { it.copy(heartbeat = now) } }
                    }
                } finally {
                    runCatching { rec.stop() }; rec.release()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "listening stopped", e)
            problem(night.id, "Listening stopped early because of a phone error. Sleep time was still saved.")
        } finally {
            engine.finish()
            store.update(night.id) { it.copy(heartbeat = System.currentTimeMillis()) }
            Log.i(TAG, "night done snores=${engine.snoreCount} total=${store.night(night.id)?.snores} clips=${store.night(night.id)?.clips?.size}")
        }
    }

    private fun problem(id: Long, text: String) {
        Store.get(this).update(id) { it.copy(problem = text) }
        _live.value = _live.value.copy(problem = text)
    }

    private fun channel() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Sleep tracking", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shows while Sleep listens for snoring"
                setShowBadge(false)
            })
        }
    }

    private fun notification(start: Long): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(bd.shad.health.R.drawable.sleep_ic_note)
            .setContentTitle("Sleeping since ${Fmt.time(start)}")
            .setContentText("Listening for snoring. Tap when you wake up.")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(open)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        private const val CHANNEL = "sleep"
        private const val NOTE_ID = 7
        private const val ACTION_STOP = "stop"
        const val EXTRA_FEED = "feed"
        private val _live = MutableStateFlow(Live())
        val live: StateFlow<Live> = _live

        fun micAllowed(ctx: Context) = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

        fun start(ctx: Context, feed: String? = null) {
            val i = Intent(ctx, SleepService::class.java)
            if (feed != null) i.putExtra(EXTRA_FEED, feed)
            ContextCompat.startForegroundService(ctx, i)
        }

        fun stop(ctx: Context) {
            if (!_live.value.running) return
            ctx.startService(Intent(ctx, SleepService::class.java).setAction(ACTION_STOP))
        }

        /** Waits (up to a few seconds) for the last clip to be saved after stopping. */
        fun waitStopped(timeoutMs: Long = 6000) {
            val until = System.currentTimeMillis() + timeoutMs
            while (_live.value.running && System.currentTimeMillis() < until) Thread.sleep(50)
        }
    }
}

/** Saves each snore clip as a small AAC (.m4a) file; falls back to WAV if the phone's encoder fails. */
class ClipFiles(private val dir: File, private val nightId: Long) : ClipSink {
    var indexOffset = 0
    var lastFile = ""
    private var file: File? = null
    private var codec: MediaCodec? = null
    private var muxer: MediaMuxer? = null
    private var track = -1
    private var muxing = false
    private var written = 0L
    private var wav: RandomAccessFile? = null
    private val info = MediaCodec.BufferInfo()

    override fun open(index: Int, startSample: Long) {
        written = 0; track = -1; muxing = false
        val name = "${nightId}_${index + indexOffset}"
        try {
            val f = File(dir, "$name.m4a"); file = f
            val fmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, SAMPLE_RATE, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 32000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }
            val c = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            c.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            c.start()
            codec = c
            muxer = MediaMuxer(f.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        } catch (e: Exception) {
            Log.w(TAG, "AAC encoder failed, saving WAV", e)
            release(); file?.delete()
            val f = File(dir, "$name.wav"); file = f
            wav = RandomAccessFile(f, "rw").apply { setLength(0); write(ByteArray(44)) }
        }
        lastFile = file!!.name
    }

    override fun write(buf: ShortArray, off: Int, len: Int) {
        wav?.let { w ->
            val bb = ByteBuffer.allocate(len * 2).order(ByteOrder.LITTLE_ENDIAN)
            for (i in off until off + len) bb.putShort(buf[i])
            w.write(bb.array()); written += len; return
        }
        val c = codec ?: return
        var o = off; var left = len
        while (left > 0) {
            val idx = c.dequeueInputBuffer(10_000)
            if (idx >= 0) {
                val ib = c.getInputBuffer(idx)!!
                ib.clear(); ib.order(ByteOrder.LITTLE_ENDIAN)
                val cnt = minOf(left, ib.remaining() / 2)
                for (i in 0 until cnt) ib.putShort(buf[o + i])
                c.queueInputBuffer(idx, 0, cnt * 2, written * 1_000_000 / SAMPLE_RATE, 0)
                written += cnt; o += cnt; left -= cnt
            }
            drain(false)
        }
    }

    private fun drain(end: Boolean) {
        val c = codec ?: return
        val m = muxer ?: return
        var waits = 0
        while (true) {
            val idx = c.dequeueOutputBuffer(info, if (end) 10_000 else 0)
            when {
                idx == MediaCodec.INFO_TRY_AGAIN_LATER -> { if (!end || ++waits > 200) return }
                idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> { track = m.addTrack(c.outputFormat); m.start(); muxing = true }
                idx >= 0 -> {
                    val ob = c.getOutputBuffer(idx)!!
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                    if (info.size > 0 && muxing) {
                        ob.position(info.offset); ob.limit(info.offset + info.size)
                        m.writeSampleData(track, ob, info)
                    }
                    c.releaseOutputBuffer(idx, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                }
            }
        }
    }

    override fun close(keep: Boolean) {
        wav?.let { w ->
            if (keep) {
                val h = ByteBuffer.wrap(wavBytes(ShortArray(0))).order(ByteOrder.LITTLE_ENDIAN)
                h.putInt(4, 36 + (written * 2).toInt()); h.putInt(40, (written * 2).toInt())
                w.seek(0); w.write(h.array())
            }
            w.close(); wav = null
            if (!keep) file?.delete()
            return
        }
        try {
            codec?.let { c ->
                val idx = c.dequeueInputBuffer(20_000)
                if (idx >= 0) c.queueInputBuffer(idx, 0, 0, written * 1_000_000 / SAMPLE_RATE, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                drain(true)
            }
        } catch (e: Exception) { Log.w(TAG, "closing clip", e) }
        release()
        if (!keep) file?.delete()
    }

    private fun release() {
        runCatching { codec?.stop() }; runCatching { codec?.release() }; codec = null
        runCatching { if (muxing) muxer?.stop() }; runCatching { muxer?.release() }; muxer = null
        muxing = false
    }
}
