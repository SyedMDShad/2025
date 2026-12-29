package bd.shad.cctv

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

private const val MAGIC = 0x43505431

/** Writes one part of a download: its pictures with their times, counted from the part's first full picture. */
class PartWriter(f: File, private val hevc: Boolean, params: List<ByteArray>) : Closeable {
    private val o = DataOutputStream(BufferedOutputStream(FileOutputStream(f), 256 * 1024))
    private var base = -1L
    var bytes = 0L; private set
    /** Length so far, in seconds. */
    var secs = 0.0; private set

    init {
        o.writeInt(MAGIC); o.writeBoolean(hevc); o.writeInt(params.size)
        for (p in params) { o.writeInt(p.size); o.write(p) }
    }

    /** Adds a picture. Pictures before the first full one are left out, because nothing can be shown from them. */
    fun add(f: Frame) {
        val key = Nal.isKey(f.nals, hevc)
        if (base < 0) { if (!key) return; base = f.ts }
        val ts = (f.ts - base).coerceAtLeast(0)
        o.writeLong(ts); o.writeBoolean(key); o.writeInt(if (key) Nal.mark(f.nals, hevc) else 0)
        o.writeInt(f.nals.size); o.writeInt(f.nals.sumOf { it.size + 4 })
        for (n in f.nals) { o.writeInt(n.size); o.write(n); bytes += n.size }
        secs = ts / 90000.0
    }

    override fun close() = o.close()
}

/** Reads a part back, picture by picture. */
class PartReader(f: File) : Closeable {
    class Head(val ts: Long, val key: Boolean, val mark: Int, val count: Int, val size: Int)
    private val i = DataInputStream(BufferedInputStream(FileInputStream(f), 256 * 1024))
    val hevc: Boolean
    val params: List<ByteArray>

    init {
        require(i.readInt() == MAGIC)
        hevc = i.readBoolean()
        params = List(i.readInt()) { ByteArray(i.readInt()).also { b -> i.readFully(b) } }
    }

    fun head(): Head? = try { Head(i.readLong(), i.readBoolean(), i.readInt(), i.readInt(), i.readInt()) } catch (_: EOFException) { null }
    fun nals(h: Head): List<ByteArray> = List(h.count) { ByteArray(i.readInt()).also { b -> i.readFully(b) } }
    fun skip(h: Head) { var n = h.size; while (n > 0) { val k = i.skipBytes(n); if (k <= 0) { i.readByte(); n-- } else n -= k } }
    override fun close() = i.close()
}
