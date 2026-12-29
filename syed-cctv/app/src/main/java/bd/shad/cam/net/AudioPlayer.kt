package bd.shad.cam

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import java.net.Socket

/** Plays the sound from a camera's microphone. */
class AudioPlayer(private val cam: () -> SavedCam, private val onLevel: (Float) -> Unit = {}) {
    @Volatile private var on = false
    @Volatile private var sock: java.net.Socket? = null
    private var thread: Thread? = null
    @Volatile var muted = false
    val running get() = on

    fun start() {
        if (on) return
        on = true
        thread = Thread({ run() }, "listen").apply { start() }
    }

    fun stop() { on = false; runCatching { sock?.close() } }

    private fun run() {
        while (on) {
            var track: AudioTrack? = null
            try {
                val c = cam()
                val r = Net.request(c.host, c.port, c.pin, "GET", "/audio.wav", 10_000)
                sock = r.sock
                if (r.code != 200) { r.close(); throw java.io.IOException("HTTP ${r.code}") }
                val rate = r.headers["x-rate"]?.toIntOrNull() ?: 32000
                val i = r.body
                var skip = 44
                while (skip > 0) { val n = i.skip(skip.toLong()).toInt(); if (n <= 0) { if (i.read() < 0) throw java.io.EOFException(); skip-- } else skip -= n }
                val min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
                track = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(maxOf(min * 2, rate / 4 * 2))
                    .setTransferMode(AudioTrack.MODE_STREAM).build()
                track.play()
                val buf = ByteArray(rate / 25 * 2)
                var have = 0
                while (on) {
                    val n = i.read(buf, have, buf.size - have)
                    if (n <= 0) throw java.io.EOFException()
                    have += n
                    val even = have - have % 2
                    if (even > 0) {
                        var peak = 0
                        var k = 0
                        while (k < even) { val v = (buf[k].toInt() and 0xff) or (buf[k + 1].toInt() shl 8); val a = kotlin.math.abs(v.toShort().toInt()); if (a > peak) peak = a; k += 2 }
                        onLevel(peak / 32768f)
                        if (muted) java.util.Arrays.fill(buf, 0, even, 0)
                        track.write(buf, 0, even)
                    }
                    if (have % 2 == 1) { buf[0] = buf[have - 1]; have = 1 } else have = 0
                }
                r.close()
            } catch (t: Throwable) {
                if (!on) break
                runCatching { Thread.sleep(1500) }
            } finally {
                track?.let { runCatching { it.stop() }; it.release() }
            }
        }
    }
}

/** Hold to talk: sends this phone's microphone to the camera's speaker. */
class TalkSender(private val cam: SavedCam) {
    @Volatile private var on = false
    @Volatile private var sock: java.net.Socket? = null
    private val rate = 16000

    @SuppressLint("MissingPermission")
    fun start(onError: (String) -> Unit) {
        if (on) return
        on = true
        Thread({
            var rec: AudioRecord? = null
            try {
                val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                rec = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, rate / 5))
                if (rec.state != AudioRecord.STATE_INITIALIZED) throw IllegalStateException("mic")
                runCatching { if (AcousticEchoCanceler.isAvailable()) AcousticEchoCanceler.create(rec.audioSessionId)?.enabled = true }
                runCatching { if (NoiseSuppressor.isAvailable()) NoiseSuppressor.create(rec.audioSessionId)?.enabled = true }
                rec.startRecording()
                val s = Net.connect(cam.host, cam.port)
                sock = s
                s.tcpNoDelay = true
                val out = s.getOutputStream()
                out.write(("POST /talk?rate=$rate HTTP/1.1\r\nHost: ${cam.host}\r\nX-Key: ${cam.pin}\r\n" +
                    "Transfer-Encoding: chunked\r\nContent-Type: application/octet-stream\r\nConnection: close\r\n\r\n").toByteArray())
                val buf = ByteArray(rate / 25 * 2)
                while (on) {
                    val n = rec.read(buf, 0, buf.size)
                    if (n <= 0) continue
                    out.write("${Integer.toHexString(n)}\r\n".toByteArray()); out.write(buf, 0, n); out.write("\r\n".toByteArray())
                    out.flush()
                }
                out.write("0\r\n\r\n".toByteArray()); out.flush()
                runCatching { s.soTimeout = 3000; s.getInputStream().read() }
            } catch (t: Throwable) {
                if (on) onError(if (t is IllegalStateException) "Could not use the microphone" else "Could not talk to the camera")
            } finally {
                on = false
                rec?.let { runCatching { it.stop() }; it.release() }
                runCatching { sock?.close() }
            }
        }, "talk").start()
    }

    fun stop() { on = false }
}
