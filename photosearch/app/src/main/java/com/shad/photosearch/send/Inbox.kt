package com.shad.photosearch

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.security.MessageDigest

/** One file that comes in. It gets its name and its place only after every byte of it was checked. */
class Got(val name: String, val size: Long, val from: String) { @Volatile var state = Give.WAIT; @Volatile var out = 0L; @Volatile var file: File? = null }

/** Takes files from other phones and computers: from Gallery, SYED Drop and SyedPlus after a question, and from any browser that knows the code.
 *  [save] puts a finished file in its place and says where that is; its name can have folders in front, "Trip/Day 1/a.jpg". */
class Inbox(private val part: File, private val me: String, private val id: String, private val page: () -> ByteArray, private val ask: (String, Int, Long) -> Boolean, private val save: (File, String, Long) -> File, val code: String = Round.newCode()) : Door() {
    private val l = ArrayList<Got>(); private val allowed = HashMap<String, Long>(); private val asking = Any(); private var wrong = 0; private val ups = HashMap<String, Up>()
    val gots: List<Got> get() = synchronized(l) { l.toList() }
    private class Up(val g: Got, val f: File, val time: Long) { val have = java.util.BitSet(); val pieces get() = maxOf(1L, (g.size + Round.PIECE - 1) / Round.PIECE).toInt() }
    private fun add(g: Got) = synchronized(l) { l.removeAll { it.state != Give.ARRIVED && it.name == g.name && it.from == g.from }; l += g; while (l.size > 5000) l.removeAt(0) }
    private fun room(n: Long) = part.usableSpace > n + (200L shl 20)
    private fun json(o: OutputStream, code: Int, j: JSONObject) = say(o, code, j.toString(), "application/json; charset=utf-8")

    override fun answer(i: InputStream, o: OutputStream) {
        val first = (Round.line(i) ?: return).split(" "); if (first.size < 2) return; val h = Round.headers(i); val way = first[0]; val path = first[1].substringBefore('?'); val q = Round.query(first[1]); val len = h["content-length"]?.toLongOrNull() ?: 0L
        when {
            path == "/hello" -> json(o, 200, JSONObject().put("name", me).put("id", id).put("app", "SyedPlus"))
            path == "/nearby" && way != "GET" -> nearby(q, len, i, o)
            path == "/" && way == "GET" -> { val b = page(); head(o, 200, "text/html; charset=utf-8", b.size.toLong()); o.write(b); o.flush() }
            else -> { val k = q["k"] ?: ""; val shut = synchronized(this) { wrong >= 12 }
                if (shut || !MessageDigest.isEqual(k.toByteArray(), code.toByteArray())) { if (k.isNotEmpty()) synchronized(this) { wrong++ }; say(o, 403, if (shut) "A wrong code was tried too often. Turn receiving off and on again on the phone" else "That code is not right"); return }
                lastAt = System.currentTimeMillis(); web(path, q, len, i, o) } } }

    // ── a phone with Gallery, SYED Drop or SyedPlus: one file after the other, answered with the SHA-256 of what was written ──
    private fun nearby(q: Map<String, String>, len: Long, i: InputStream, o: OutputStream) { val from = (q["from"] ?: "").trim().take(60).ifEmpty { "A phone" }; val who = q["fid"] ?: from
        val yes = synchronized(asking) { val t = allowed[who]; if (t != null && System.currentTimeMillis() - t < 120_000) true else ask(from, q["n"]?.toIntOrNull() ?: 1, q["total"]?.toLongOrNull() ?: len).also { if (it) allowed[who] = System.currentTimeMillis() } }
        if (!yes) { json(o, 403, JSONObject().put("declined", true)); drain(i, len); return }
        if (!room(len)) { json(o, 507, JSONObject().put("error", "Not enough space")); drain(i, len); return }
        val g = Got(clean(q["name"] ?: ""), len, from); add(g); val f = File(part, "in-${System.nanoTime()}"); val md = MessageDigest.getInstance("SHA-256")
        try { FileOutputStream(f).use { w -> val b = ByteArray(65536); var left = len; while (left > 0) { val n = i.read(b, 0, minOf(b.size.toLong(), left).toInt()); if (n < 0) throw IOException("broke off"); w.write(b, 0, n); md.update(b, 0, n); left -= n; g.out += n; count(n); synchronized(asking) { allowed[who] = System.currentTimeMillis() } }; w.fd.sync() }
            g.file = save(f, places(q["in"] ?: "") + g.name, 0L); g.state = Give.ARRIVED } catch (e: Exception) { f.delete(); g.state = Give.FAILED; throw e }
        synchronized(asking) { allowed[who] = System.currentTimeMillis() }; json(o, 200, JSONObject().put("ok", true).put("sha256", Round.hex(md.digest()))) }

    /** what is already on its way is read and dropped, or the other phone would see a broken line in place of the answer */
    private fun drain(i: InputStream, len: Long) { val b = ByteArray(65536); var left = minOf(len, 12L shl 20); while (left > 0) { val n = i.read(b, 0, minOf(b.size.toLong(), left).toInt()); if (n < 0) return; left -= n } }

    // ── any browser: pieces of 4 MB, each one checked; a connection that broke goes on with the piece that is missing ──
    private fun web(path: String, q: Map<String, String>, len: Long, i: InputStream, o: OutputStream) {
        if (path == "/info") { json(o, 200, JSONObject().put("name", me).put("piece", Round.PIECE)); return }
        if (path == "/new") { val name = clean(q["name"] ?: ""); val size = q["size"]?.toLongOrNull() ?: -1; val time = q["time"]?.toLongOrNull() ?: 0; if (size < 0) { say(o, 400, "No size"); return }
            val u = Round.hex(Round.sha("$name|$size|$time|${q["from"]}".toByteArray())).take(24)
            val up = synchronized(ups) { ups[u]?.takeIf { if (it.g.state == Give.ARRIVED) it.g.file?.isFile == true else it.f.exists() } ?: run { if (!room(size)) null else Up(Got(name, size, "A browser"), File(part, "up-$u"), time).also { it.f.delete(); it.f.createNewFile(); ups[u] = it; add(it.g) } } }
            if (up == null) { say(o, 507, "The phone has not enough space"); return }
            json(o, 200, JSONObject().put("u", u).put("done", up.g.state == Give.ARRIVED).put("have", JSONArray().apply { synchronized(up) { var k = up.have.nextSetBit(0); while (k >= 0) { put(k); k = up.have.nextSetBit(k + 1) } } })); return }
        val up = synchronized(ups) { ups[q["u"]] }; if (up == null) { say(o, 404, "Not found"); return }
        when (path) {
            "/piece" -> { val c = q["c"]?.toIntOrNull() ?: -1; val want = if (c in 0 until up.pieces) minOf(Round.PIECE.toLong(), up.g.size - c.toLong() * Round.PIECE) else -1L; if (want < 0 || want != len) { say(o, 400, "Wrong piece"); return }
                val b = ByteArray(want.toInt()); var n = 0; while (n < b.size) { val k = i.read(b, n, minOf(65536, b.size - n)); if (k < 0) throw IOException("broke off"); n += k; count(k) }
                if (q["sum"] != Round.hex(Round.sha(b))) { say(o, 409, "The check did not match, send it again"); return }
                synchronized(up) { if (up.g.state != Give.ARRIVED && !up.have[c]) { RandomAccessFile(up.f, "rw").use { it.seek(c.toLong() * Round.PIECE); it.write(b) }; up.have.set(c); up.g.out += b.size } }; say(o, 200, "ok") }
            "/end" -> { synchronized(up) { if (up.g.state != Give.ARRIVED) { if (up.g.size > 0 && up.have.cardinality() < up.pieces || up.f.length() != up.g.size) { say(o, 409, "Pieces are missing"); return }
                    RandomAccessFile(up.f, "rw").use { it.fd.sync() }; up.g.file = save(up.f, up.g.name, up.time); up.g.state = Give.ARRIVED } }; say(o, 200, "ok") }
            else -> say(o, 404, "Not found") } }

    companion object {
        /** the folder a file came with, made harmless: every part of it is only a name; "" or it ends with a stroke */
        fun places(s: String): String = s.replace('\\', '/').split('/').filter { x -> x.any { it != '.' && it != ' ' } }.take(20).joinToString("") { clean(it) + "/" }
        /** only a name: no folders, no signs a phone or a computer cannot keep, never hidden, not too long */
        fun clean(s: String): String { val t = s.replace('\\', '/').substringAfterLast('/').map { if (it < ' ' || it in ":*?\"<>|") '_' else it }.joinToString("").trim().trimStart('.').trim(); val e = t.substringAfterLast('.', "").take(12); val b = (if (e.isEmpty()) t else t.substringBeforeLast('.')).take(70).trim().ifEmpty { "File" }; return if (e.isEmpty()) b else "$b.$e" }
    }
}
