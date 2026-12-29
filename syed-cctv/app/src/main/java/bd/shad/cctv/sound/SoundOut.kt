package bd.shad.cctv

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The sound of a saved clip: takes the recorder's sound, lays it beside the pictures ([SoundLine]), makes the background quieter
 * ([Quiet]) and gives it on as AAC, which every phone plays. [write] gets each finished piece with its time in microseconds.
 */
class SoundOut(kind: Int, private val level: Int, private val write: (ByteBuffer, MediaCodec.BufferInfo) -> Unit) {
    private val src = SoundIn(kind)
    private var line: SoundLine? = null
    private var quiet: Quiet? = null
    private var res: Resample? = null
    // Android's own maker first: how far it lags is known (LAG).
    private val enc = runCatching { MediaCodec.createByCodecName("c2.android.aac.encoder") }.getOrElse { MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC) }
    private var fed = 0L
    private var lastUs = -1L
    private val info = MediaCodec.BufferInfo()
    /** Seconds of sound written so far. */
    var secs = 0.0; private set

    init {
        val f = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, RATE, 1)
        f.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
        f.setInteger(MediaFormat.KEY_BIT_RATE, 64_000)
        f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16 * 1024)
        enc.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); enc.start()
    }

    /** [s] with its time counted from the first picture. */
    fun add(s: Sound) { for (p in src.add(s)) lay(p) }

    private fun lay(p: SoundIn.Pcm) {
        val l = line ?: SoundLine(src.rate).also { line = it; quiet = Quiet(src.rate, level); res = Resample(src.rate, RATE) }
        val d = l.add(p.ts, p.data) { pass(it) }
        if (d.isNotEmpty()) pass(d)
    }

    private fun pass(x: ShortArray) = feed(res!!.add(quiet!!.add(x)))

    private fun feed(x: ShortArray) {
        var o = 0
        while (o < x.size) {
            val i = enc.dequeueInputBuffer(10_000)
            if (i >= 0) {
                val b = enc.getInputBuffer(i)!!; b.clear()
                val n = minOf(x.size - o, b.remaining() / 2)
                b.order(ByteOrder.nativeOrder()).asShortBuffer().put(x, o, n)
                enc.queueInputBuffer(i, 0, n * 2, fed * 1_000_000 / RATE, 0)
                fed += n; o += n
            }
            drain(false)
        }
    }

    private fun drain(last: Boolean) {
        while (true) {
            val o = enc.dequeueOutputBuffer(info, if (last) 500_000 else 0)
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) continue
            if (o < 0) return
            if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                val us = info.presentationTimeUs - LAG * 1_000_000L / RATE
                if (us >= 0 && us > lastUs) {
                    lastUs = us; secs = us / 1e6
                    val b = enc.getOutputBuffer(o)!!; b.position(info.offset); b.limit(info.offset + info.size)
                    val i2 = MediaCodec.BufferInfo().apply { set(0, info.size, us, MediaCodec.BUFFER_FLAG_KEY_FRAME) }
                    write(b.slice(), i2)
                }
            }
            val end = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
            enc.releaseOutputBuffer(o, false)
            if (end) return
        }
    }

    fun end() {
        for (p in src.end()) lay(p)
        quiet?.let { feed(res!!.add(it.end())); feed(res!!.end()) }
        val i = enc.dequeueInputBuffer(500_000)
        if (i >= 0) { enc.queueInputBuffer(i, 0, 0, fed * 1_000_000 / RATE, MediaCodec.BUFFER_FLAG_END_OF_STREAM); drain(true) }
    }

    fun close() { src.close(); runCatching { enc.stop() }; runCatching { enc.release() } }

    companion object {
        const val RATE = 16000
        /** The AAC maker puts this many empty samples in front (measured on a test phone, see SoundCheck). */
        private const val LAG = 2048
        /** The two bytes that describe plain AAC to a player. */
        fun config(rateIndex: Int, channels: Int) = byteArrayOf(((2 shl 3) or (rateIndex shr 1)).toByte(), (((rateIndex and 1) shl 7) or (channels shl 3)).toByte())
        fun format(): MediaFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, RATE, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setByteBuffer("csd-0", ByteBuffer.wrap(config(Frames.RATES.indexOf(RATE), 1)))
        }
    }
}
