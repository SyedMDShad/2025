package bd.shad.cam

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack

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
