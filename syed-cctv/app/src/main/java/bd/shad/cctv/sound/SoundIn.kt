package bd.shad.cctv

import android.media.MediaCodec
import android.media.MediaFormat
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javazoom.jl.decoder.Bitstream
import javazoom.jl.decoder.Decoder
import javazoom.jl.decoder.SampleBuffer

/** Turns a recorder's sound of one kind into plain samples (one channel). The rate is known once the first samples came. */
class SoundIn(private val kind: Int, private val given: Int = 0) {
    class Pcm(val ts: Long, val data: ShortArray)
    var rate = 0; private set
    private val wait = ArrayList<Sound>()
    private var g726: G726? = null
    private val frames = Frames(kind)
    private var aac: MediaCodec? = null
    private val mp = Decoder()

    fun add(s: Sound): List<Pcm> = if (SoundKind.framed(kind)) frames.add(s.ts, s.data).flatMap { if (kind == SoundKind.AAC) aac(it) else mpeg(it) } else flat(s)

    /** What still waits because the clip was too short to measure its rate, and what the decoder still holds. */
    fun end(): List<Pcm> {
        if (SoundKind.framed(kind)) return aac?.let { drain(it, true) } ?: emptyList()
        if (rate == 0 && wait.isNotEmpty()) { rate = 8000; if (kind == SoundKind.G726) g726 = G726(2); return wait.map(::plain).also { wait.clear() } }
        return emptyList()
    }

    /** These kinds do not say how fast they are; the bytes and times of the first pieces tell it. */
    private fun flat(s: Sound): List<Pcm> {
        if (rate == 0) {
            wait += s
            val span = wait.last().ts - wait.first().ts
            if (given == 0 && span < 90_000 && wait.size < 400) return emptyList()
            val bps = if (span > 0) wait.dropLast(1).sumOf { it.data.size } * 90000.0 / span else 8000.0
            when (kind) {
                SoundKind.G726 -> { rate = 8000; g726 = G726(Math.round(bps / 1000).toInt().coerceIn(2, 4)) }
                else -> rate = if (given > 0) given else listOf(8000, 16000, 32000, 44100, 48000).minBy { Math.abs(it - bps / (if (kind == SoundKind.PLAIN) 2 else 1)) }
            }
            return wait.map(::plain).also { wait.clear() }
        }
        return listOf(plain(s))
    }

    private fun plain(s: Sound) = Pcm(s.ts, when (kind) {
        SoundKind.PCMA -> G711.decode(s.data, true)
        SoundKind.PCMU -> G711.decode(s.data, false)
        SoundKind.G726 -> g726!!.decode(s.data)
        else -> ShortArray(s.data.size / 2).also { ByteBuffer.wrap(s.data).order(ByteOrder.BIG_ENDIAN).asShortBuffer().get(it) }
    })

    private fun mpeg(f: Frames.One): List<Pcm> = runCatching {
        val b = Bitstream(ByteArrayInputStream(f.data + ByteArray(8)))
        val h = b.readFrame() ?: return emptyList()
        val o = mp.decodeFrame(h, b) as SampleBuffer
        rate = o.sampleFrequency
        listOf(Pcm(f.ts, mono(o.buffer, o.bufferLength, o.channelCount)))
    }.getOrDefault(emptyList())

    private fun mono(b: ShortArray, len: Int, ch: Int) = if (ch <= 1) b.copyOf(len) else ShortArray(len / ch) { i -> var s = 0; for (c in 0 until ch) s += b[i * ch + c]; (s / ch).toShort() }

    private fun aac(f: Frames.One): List<Pcm> {
        val c = aac ?: MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).also {
            val m = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, f.rate, f.channels)
            m.setInteger(MediaFormat.KEY_IS_ADTS, 0)
            m.setByteBuffer("csd-0", ByteBuffer.wrap(SoundOut.config(Frames.RATES.indexOf(f.rate), f.channels)))
            it.configure(m, null, null, 0); it.start(); rate = f.rate; channels = f.channels; aac = it
        }
        val i = c.dequeueInputBuffer(200_000)
        if (i >= 0) {
            val head = if (f.data[1].toInt() and 1 == 0) 9 else 7
            c.getInputBuffer(i)!!.apply { clear(); put(f.data, head, f.data.size - head) }
            c.queueInputBuffer(i, 0, f.data.size - head, f.ts * 100 / 9, 0)
        }
        return drain(c, false)
    }

    private var channels = 1
    private fun drain(c: MediaCodec, last: Boolean): List<Pcm> {
        if (last) { val i = c.dequeueInputBuffer(200_000); if (i >= 0) c.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM) }
        val out = ArrayList<Pcm>(); val info = MediaCodec.BufferInfo()
        while (true) {
            val o = c.dequeueOutputBuffer(info, if (last) 200_000 else 0)
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { rate = c.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE); channels = c.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT); continue }
            if (o < 0) break
            if (info.size > 0) {
                val s = ShortArray(info.size / 2); c.getOutputBuffer(o)!!.apply { position(info.offset) }.order(ByteOrder.nativeOrder()).asShortBuffer().get(s)
                out += Pcm(info.presentationTimeUs * 9 / 100, mono(s, s.size, channels))
            }
            c.releaseOutputBuffer(o, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
        }
        return out
    }

    fun close() { runCatching { aac?.stop() }; runCatching { aac?.release() }; aac = null }
}
