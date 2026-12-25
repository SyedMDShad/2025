package bd.shad.cam

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Log
import android.view.Surface
import java.io.File
import java.nio.ByteOrder

/**
 * Writes one MP4 clip: H.264 video drawn from the camera pictures (with the time / speed stamp on them)
 * and AAC sound from the shared microphone.
 * Two ways to feed the video encoder: drawing on its surface (fast), or handing it YUV pictures
 * (works on every phone). If the fast way fails once, the app uses the other way from then on.
 */
class Recorder private constructor(
    val file: File, val width: Int, val height: Int, private val audioRate: Int, withAudio: Boolean,
    private val surfaceMode: Boolean, private val onDone: (Recorder, Boolean) -> Unit
) {
    companion object {
        private const val TAG = "SyedCam"
        private const val AVC = "video/avc"
        @Volatile var surfaceBroken = false

        fun create(file: File, w: Int, h: Int, bitrate: Int, audioRate: Int, withAudio: Boolean, onDone: (Recorder, Boolean) -> Unit): Recorder? {
            val (ew, eh) = encoderSize(w, h)
            val surface = !surfaceBroken
            val r = runCatching { Recorder(file, ew, eh, audioRate, withAudio, surface, onDone).also { it.open(bitrate) } }
            r.exceptionOrNull()?.let { Log.w(TAG, "recorder open failed (surface=$surface)", it) }
            return r.getOrNull()
        }

        /** A size the phone's H.264 encoder accepts, close to the camera picture size. */
        fun encoderSize(w: Int, h: Int): Pair<Int, Int> {
            var ew = (w / 16) * 16; var eh = (h / 16) * 16
            val caps = runCatching {
                MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
                    .firstOrNull { it.isEncoder && it.supportedTypes.any { t -> t.equals(AVC, true) } }
                    ?.getCapabilitiesForType(AVC)?.videoCapabilities
            }.getOrNull()
            if (caps != null) {
                var tries = 0
                while (!caps.isSizeSupported(ew, eh) && tries++ < 8) {
                    ew = ((ew * 3 / 4) / 16) * 16; eh = ((eh * 3 / 4) / 16) * 16
                }
            }
            return maxOf(ew, 176) to maxOf(eh, 144)
        }
    }

    private val lock = Object()
    private lateinit var video: MediaCodec
    private var audio: MediaCodec? = null
    private var input: Surface? = null
    private lateinit var muxer: MediaMuxer
    private var useAudio = withAudio
    private var vTrack = -1
    private var aTrack = -1
    private var muxing = false
    private var firstVideoAt = 0L
    private val pending = ArrayList<Triple<Boolean, ByteArray, MediaCodec.BufferInfo>>()
    @Volatile private var stopping = false
    private var stopDeadline = 0L
    private var vDone = false
    private var aDone = !withAudio
    private var lastV = -1L
    private var lastA = -1L
    private var drain: Thread? = null
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var scratch: Bitmap? = null
    private var px: IntArray? = null
    @Volatile var frames = 0; private set
    @Volatile var lockOnDone = false
    val startedAt = System.currentTimeMillis()
    val finished = java.util.concurrent.CountDownLatch(1)

    private fun open(bitrate: Int) {
        muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            val vf = MediaFormat.createVideoFormat(AVC, width, height)
            vf.setInteger(MediaFormat.KEY_COLOR_FORMAT,
                if (surfaceMode) MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
                else MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            vf.setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
            vf.setInteger(MediaFormat.KEY_FRAME_RATE, 30)
            vf.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            video = MediaCodec.createEncoderByType(AVC)
            video.configure(vf, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            if (surfaceMode) input = video.createInputSurface()
            video.start()
            if (useAudio) {
                val af = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, audioRate, 1)
                af.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                af.setInteger(MediaFormat.KEY_BIT_RATE, 96_000)
                af.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 32 * 1024)
                val a = runCatching {
                    MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).also {
                        it.configure(af, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); it.start()
                    }
                }.getOrNull()
                if (a == null) { useAudio = false; aDone = true } else audio = a
            }
        } catch (t: Throwable) {
            runCatching { input?.release() }
            runCatching { video.release() }
            runCatching { audio?.release() }
            runCatching { muxer.release() }
            file.delete()
            throw t
        }
        drain = Thread({ drainLoop() }, "rec-drain").apply { start() }
        Log.i(TAG, "recording ${file.name} ${width}x$height surface=$surfaceMode audio=$useAudio")
    }

    private fun fit(sw: Int, sh: Int): Rect {
        val s = minOf(width.toFloat() / sw, height.toFloat() / sh)
        val w = (sw * s).toInt(); val h = (sh * s).toInt()
        val x = (width - w) / 2; val y = (height - h) / 2
        return Rect(x, y, x + w, y + h)
    }

    /** Adds one picture. Throws if the fast surface way does not work on this phone. */
    fun drawFrame(bmp: Bitmap, src: Rect) {
        synchronized(lock) {
            if (stopping) return
            val dst = fit(src.width(), src.height())
            if (surfaceMode) {
                val s = input ?: return
                val c = s.lockHardwareCanvas()
                try {
                    c.drawColor(Color.BLACK)
                    c.drawBitmap(bmp, src, dst, paint)
                } finally { s.unlockCanvasAndPost(c) }
            } else {
                val idx = video.dequeueInputBuffer(8_000)
                if (idx < 0) return
                val sc = scratch ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { scratch = it }
                val cv = Canvas(sc)
                cv.drawColor(Color.BLACK)
                cv.drawBitmap(bmp, src, dst, paint)
                val img = video.getInputImage(idx)
                if (img == null) { video.queueInputBuffer(idx, 0, 0, System.nanoTime() / 1000, 0); return }
                val p = px ?: IntArray(width * height).also { px = it }
                sc.getPixels(p, 0, width, 0, 0, width, height)
                fillYuv(img, p, width, height)
                video.queueInputBuffer(idx, 0, width * height * 3 / 2, System.nanoTime() / 1000, 0)
            }
            frames++
        }
    }

    private fun fillYuv(img: Image, p: IntArray, w: Int, h: Int) {
        val y = img.planes[0]; val u = img.planes[1]; val v = img.planes[2]
        val yb = y.buffer; val ub = u.buffer; val vb = v.buffer
        val yrs = y.rowStride; val yps = y.pixelStride
        val urs = u.rowStride; val ups = u.pixelStride
        val vrs = v.rowStride; val vps = v.pixelStride
        for (j in 0 until h) {
            val row = j * w
            val yRow = j * yrs
            for (i in 0 until w) {
                val c = p[row + i]
                val r = (c shr 16) and 0xff; val g = (c shr 8) and 0xff; val b = c and 0xff
                yb.put(yRow + i * yps, (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).toByte())
            }
        }
        for (j in 0 until h / 2) {
            for (i in 0 until w / 2) {
                val c = p[(j * 2) * w + i * 2]
                val r = (c shr 16) and 0xff; val g = (c shr 8) and 0xff; val b = c and 0xff
                ub.put(j * urs + i * ups, (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).toByte())
                vb.put(j * vrs + i * vps, (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).toByte())
            }
        }
    }

    fun feedAudio(s: ShortArray, n: Int, ptsUs: Long) {
        synchronized(lock) {
            val a = audio ?: return
            if (stopping || !useAudio) return
            var off = 0; var t = ptsUs
            runCatching {
                while (off < n) {
                    val idx = a.dequeueInputBuffer(4_000)
                    if (idx < 0) return
                    val buf = a.getInputBuffer(idx) ?: return
                    buf.clear()
                    val count = minOf(n - off, buf.capacity() / 2)
                    buf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(s, off, count)
                    a.queueInputBuffer(idx, 0, count * 2, t, 0)
                    off += count; t += count * 1_000_000L / audioRate
                }
            }
        }
    }

    /** Finishes the file. The work ends on its own thread; [finished] counts down when the file is ready. */
    fun stop() {
        synchronized(lock) {
            if (stopping) return
            stopping = true
            stopDeadline = System.currentTimeMillis() + 5000
            runCatching {
                if (surfaceMode) video.signalEndOfInputStream()
                else {
                    val idx = video.dequeueInputBuffer(20_000)
                    if (idx >= 0) video.queueInputBuffer(idx, 0, 0, System.nanoTime() / 1000, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    else vDone = true
                }
            }.onFailure { vDone = true }
            audio?.let { a ->
                runCatching {
                    val idx = a.dequeueInputBuffer(20_000)
                    if (idx >= 0) a.queueInputBuffer(idx, 0, 0, System.nanoTime() / 1000, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    else aDone = true
                }.onFailure { aDone = true }
            }
        }
    }

    private fun drainLoop() {
        val info = MediaCodec.BufferInfo()
        try {
            while (true) {
                var did = drainOne(video, true, info)
                audio?.let { if (!aDone && drainOne(it, false, info)) did = true }
                if (!muxing && vTrack >= 0 && useAudio && aTrack < 0 && firstVideoAt > 0 &&
                    System.currentTimeMillis() - firstVideoAt > 2500) {
                    Log.w(TAG, "no sound from encoder, recording video only")
                    useAudio = false; aDone = true
                    startMuxer()
                }
                if (vDone && aDone) break
                if (stopping && System.currentTimeMillis() > stopDeadline) { Log.w(TAG, "recorder stop timed out"); break }
                if (!did) Thread.sleep(4)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "recorder drain error", t)
        }
        finish()
    }

    private fun drainOne(codec: MediaCodec, isVideo: Boolean, info: MediaCodec.BufferInfo): Boolean {
        if (isVideo && vDone) return false
        val idx = codec.dequeueOutputBuffer(info, 0)
        when {
            idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                synchronized(pending) {
                    if (isVideo) vTrack = muxer.addTrack(codec.outputFormat)
                    else if (useAudio && !muxing) aTrack = muxer.addTrack(codec.outputFormat)
                    if (vTrack >= 0 && (!useAudio || aTrack >= 0)) startMuxer()
                }
                return true
            }
            idx >= 0 -> {
                val buf = codec.getOutputBuffer(idx)
                val eos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                if (buf != null && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.size > 0) {
                    if (isVideo && firstVideoAt == 0L) firstVideoAt = System.currentTimeMillis()
                    write(isVideo, buf, info)
                }
                codec.releaseOutputBuffer(idx, false)
                if (eos) { if (isVideo) vDone = true else aDone = true }
                return true
            }
            else -> return false
        }
    }

    private fun startMuxer() = synchronized(pending) {
        if (muxing) return@synchronized
        muxer.start()
        muxing = true
        for ((v, data, i) in pending) {
            val bb = java.nio.ByteBuffer.wrap(data)
            writeNow(v, bb, i)
        }
        pending.clear()
    }

    private fun write(isVideo: Boolean, buf: java.nio.ByteBuffer, info: MediaCodec.BufferInfo) = synchronized(pending) {
        if (!isVideo && !useAudio) return@synchronized
        if (!muxing) {
            if (pending.size < 600) {
                val copy = ByteArray(info.size)
                buf.position(info.offset); buf.limit(info.offset + info.size); buf.get(copy)
                val i = MediaCodec.BufferInfo().apply { set(0, info.size, info.presentationTimeUs, info.flags) }
                pending.add(Triple(isVideo, copy, i))
            }
            return@synchronized
        }
        buf.position(info.offset); buf.limit(info.offset + info.size)
        writeNow(isVideo, buf, info)
    }

    private fun writeNow(isVideo: Boolean, buf: java.nio.ByteBuffer, info: MediaCodec.BufferInfo) {
        val track = if (isVideo) vTrack else aTrack
        if (track < 0) return
        val last = if (isVideo) lastV else lastA
        if (info.presentationTimeUs <= last) info.presentationTimeUs = last + 1
        if (isVideo) lastV = info.presentationTimeUs else lastA = info.presentationTimeUs
        runCatching { muxer.writeSampleData(track, buf, info) }.onFailure { Log.w(TAG, "mux write failed", it) }
    }

    private fun finish() {
        runCatching { video.stop() }; runCatching { video.release() }
        runCatching { input?.release() }
        audio?.let { runCatching { it.stop() }; runCatching { it.release() } }
        var ok = false
        if (muxing) ok = runCatching { muxer.stop(); true }.getOrDefault(false)
        runCatching { muxer.release() }
        if (!ok || frames == 0 || lastV <= 0) { ok = false; file.delete() }
        Log.i(TAG, "clip ${file.name} done ok=$ok frames=$frames")
        finished.countDown()
        runCatching { onDone(this, ok) }
    }
}
