package bd.shad.cloud

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlin.coroutines.cancellation.CancellationException

/** One place that holds pieces: the Telegram channel, one Google account, or the demo folder. */
interface PartStore {
    val id: String
    val label: String
    /** Uploads one piece and returns its reference (message id or Drive file id). */
    suspend fun put(file: File, name: String, mime: String, progress: (Long) -> Unit): String
    suspend fun get(ref: String, size: Long, dest: File, progress: (Long) -> Unit)
    suspend fun delete(refs: List<String>)
    /** Free space in bytes; Long.MAX_VALUE when there is no limit (Telegram). */
    suspend fun freeBytes(): Long
}

class StopException : CancellationException("Stopped")

/** Everything needed to carry on with an upload after the app or phone restarts. */
data class UpPlan(
    val nodeId: String,
    val name: String,
    val size: Long,
    val mime: String,
    val enc: Boolean,
    val key: ByteArray,
    val nonce: ByteArray,
    val partPlain: Long,          // plain bytes per piece (a whole number of 1 MiB segments)
    val done: List<Part> = emptyList(),
) {
    val seg get() = Seg.SIZE
    val partCount: Int get() {
        val p = if (enc) {
            val segs = Seg.count(size); val per = partPlain / seg
            (segs + per - 1) / per
        } else if (size <= 0) 1 else (size + partPlain - 1) / partPlain
        return maxOf(1, p.toInt())
    }

    companion object {
        /** Piece size must be a whole number of segments. */
        fun pieceSize(mib: Int) = maxOf(1, mib).toLong() * Seg.SIZE

        fun new(name: String, size: Long, mime: String, enc: Boolean, pieceMiB: Int) =
            UpPlan(Node.newId(), name, size, mime, enc, Crypto.random(32), Crypto.random(7), pieceSize(pieceMiB))
    }
}

object Engine {
    private const val BUF = 256 * 1024

    private fun pieceName(plan: UpPlan, i: Int): String = when {
        plan.enc -> "p_" + Crypto.random(8).joinToString("") { "%02x".format(it) } + ".bin"
        plan.partCount == 1 -> plan.name
        else -> plan.name + ".part" + (i + 1)
    }

    /**
     * Encrypts (or copies) the source piece by piece into a temp file and uploads each piece.
     * Pieces already in [UpPlan.done] are skipped, so a stopped upload carries on where it stopped.
     */
    suspend fun upload(
        plan: UpPlan,
        open: () -> InputStream,
        pick: suspend (Long) -> PartStore,
        tmpDir: File,
        onPart: (Part) -> Unit,
        progress: (Long) -> Unit,
        stopped: () -> Boolean,
    ): List<Part> {
        val parts = plan.done.toMutableList()
        val count = plan.partCount
        if (parts.size >= count) return parts
        tmpDir.mkdirs()
        val per = plan.partPlain / plan.seg
        val totalSegs = Seg.count(plan.size)
        open().buffered(BUF).use { input ->
            input.skipFully(parts.size * plan.partPlain)
            val buf = ByteArray(plan.seg)
            for (i in parts.size until count) {
                if (stopped()) throw StopException()
                val tmp = File(tmpDir, "up_${plan.nodeId}_$i.tmp")
                val base = i * plan.partPlain
                try {
                    tmp.outputStream().buffered(BUF).use { out ->
                        if (plan.enc) {
                            val first = i * per
                            val last = minOf(totalSegs, first + per)
                            for (s in first until last) {
                                if (stopped()) throw StopException()
                                val len = Seg.plainLen(plan.size, s)
                                if (input.readFully(buf, len) != len) throw java.io.EOFException("The file got shorter while it was being uploaded")
                                out.write(Seg.encrypt(plan.key, plan.nonce, plan.size, s, buf, len))
                            }
                        } else {
                            var left = minOf(plan.partPlain, plan.size - base)
                            while (left > 0) {
                                val n = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                                if (n < 0) throw java.io.EOFException("The file got shorter while it was being uploaded")
                                out.write(buf, 0, n); left -= n
                            }
                        }
                    }
                    val len = tmp.length()
                    val store = pick(len)
                    val plainInPart = minOf(plan.partPlain, maxOf(0, plan.size - base))
                    val ref = store.put(tmp, pieceName(plan, i), if (plan.enc) "application/octet-stream" else plan.mime) { sent ->
                        if (stopped()) throw StopException()
                        progress(base + if (len > 0) sent * plainInPart / len else 0)
                    }
                    val p = Part(store.id, ref, len)
                    parts.add(p); onPart(p)
                    progress(base + plainInPart)
                } finally { tmp.delete() }
            }
        }
        return parts
    }

    fun nodeFor(plan: UpPlan, parent: String, parts: List<Part>, modified: Long, origin: String = "") = Node(
        id = plan.nodeId, parent = parent, name = plan.name, folder = false, size = plan.size, mime = plan.mime,
        modified = modified, enc = plan.enc, key = if (plan.enc) Crypto.b64(plan.key) else "",
        nonce = if (plan.enc) Crypto.b64(plan.nonce) else "", seg = Seg.SIZE, parts = parts, origin = origin
    )

    /** Downloads every piece, decrypts it and writes the original file into [out]. */
    suspend fun download(
        node: Node,
        store: (String) -> PartStore?,
        out: OutputStream,
        tmpDir: File,
        progress: (Long) -> Unit,
        stopped: () -> Boolean,
    ) {
        tmpDir.mkdirs()
        val key = if (node.enc) Crypto.unb64(node.key) else ByteArray(0)
        val nonce = if (node.enc) Crypto.unb64(node.nonce) else ByteArray(0)
        val seg = node.seg
        var segIndex = 0L
        var written = 0L
        val total = Seg.count(node.size, seg)
        for ((i, part) in node.parts.withIndex()) {
            if (stopped()) throw StopException()
            val st = store(part.store) ?: throw IllegalStateException("The account that holds a piece of this file is not connected")
            val tmp = File(tmpDir, "down_${node.id}_$i.tmp")
            try {
                val base = written
                st.get(part.ref, part.size, tmp) { got ->
                    if (stopped()) throw StopException()
                    val plainPart = maxOf(0L, minOf(part.size, node.size - base))
                    progress(base + if (part.size > 0) minOf(got, part.size) * plainPart / part.size else 0)
                }
                if (tmp.length() != part.size) throw java.io.IOException("A piece came back with the wrong size (${tmp.length()} of ${part.size})")
                tmp.inputStream().buffered(BUF).use { input ->
                    if (node.enc) {
                        val buf = ByteArray(seg + Crypto.TAG)
                        var left = part.size
                        while (left > 0) {
                            if (segIndex >= total) throw BadKeyException("This file has extra data")
                            val el = Seg.encLen(node.size, segIndex, seg)
                            if (input.readFully(buf, el) != el) throw BadKeyException("A piece of this file is cut short")
                            val plain = Seg.decrypt(key, nonce, node.size, segIndex, buf, el, seg)
                            out.write(plain); written += plain.size; left -= el; segIndex++
                        }
                    } else {
                        val buf = ByteArray(BUF)
                        while (true) { val n = input.read(buf); if (n < 0) break; out.write(buf, 0, n); written += n }
                    }
                }
                progress(written)
            } finally { tmp.delete() }
        }
        if (node.enc && segIndex != total) throw BadKeyException("Some pieces of this file are missing")
        if (written != node.size) throw java.io.IOException("Got $written of ${node.size} bytes")
        out.flush()
    }

    /** Deletes the pieces of these files from wherever they are kept. */
    suspend fun deleteParts(nodes: List<Node>, store: (String) -> PartStore?) {
        nodes.flatMap { it.parts }.groupBy { it.store }.forEach { (sid, ps) ->
            store(sid)?.let { s -> ps.chunked(90).forEach { c -> s.delete(c.map { it.ref }) } }
        }
    }

    /** For Google Drive: the account with the most free space that can take this piece. */
    suspend fun pickByFree(stores: List<PartStore>, need: Long, reserved: MutableMap<String, Long>): PartStore {
        var best: PartStore? = null; var bestFree = Long.MIN_VALUE
        for (s in stores) {
            val f = runCatching { s.freeBytes() }.getOrDefault(0L) - (reserved[s.id] ?: 0L)
            if (f > bestFree) { best = s; bestFree = f }
        }
        val b = best ?: throw IllegalStateException("No account is connected")
        if (bestFree < need) throw IllegalStateException("Not enough free space: the fullest-free account has ${Fmt.size(maxOf(0, bestFree))}, this piece needs ${Fmt.size(need)}")
        reserved[b.id] = (reserved[b.id] ?: 0L) + need
        return b
    }
}

object Fmt {
    fun size(b: Long): String {
        if (b < 1024) return "$b B"
        val u = listOf("KB", "MB", "GB", "TB", "PB")
        var v = b / 1024.0; var i = 0
        while (v >= 1024 && i < u.size - 1) { v /= 1024; i++ }
        return if (v >= 100) "%.0f %s".format(v, u[i]) else if (v >= 10) "%.1f %s".format(v, u[i]) else "%.2f %s".format(v, u[i])
    }
}
