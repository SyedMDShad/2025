package bd.shad.cctv

import java.io.Closeable
import java.io.IOException
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap

/** The recorder answered with its whole file (about 1 GB) instead of the asked minutes. */
class WholeFile : IOException("The recorder sends whole files only")
class NoRecording : IOException("No recording in this time")

/** The ways to get video out of a recorder. [live] throws when the work should stop; [hold] keeps what must be closed then. */
class PartGet(private val site: Site, private val ch: Int, private val live: () -> Unit, private val hold: (Closeable) -> Unit) {
    companion object {
        /** Which form of the "send it fast" request each recorder takes. */
        private val rtspMode = ConcurrentHashMap<String, Int>()
        fun secs(a: LocalDateTime, b: LocalDateTime) = Duration.between(a, b).toMillis() / 1000.0
    }

    /** One part from the recorder's playback stream, which starts at the asked time. */
    fun rtsp(ep: Endpoint, p: Part, last: Boolean) {
        val over = if (last) 0.3 else PartPlan.OVER.toDouble()
        val url = Conn.playbackUrl(site, ep, ch, p.a, if (last) p.b else p.b.plusSeconds(PartPlan.OVER + 2), hd = true)
        val rs = open(url, ep)
        try {
            var w: PartWriter? = null
            try {
                val o = PartWriter(p.tmp, rs.hevc, rs.sdpParams); w = o
                rs.onSound = { s -> o.add(s) }
                while (true) {
                    live()
                    val au = try { rs.next() } catch (e: IOException) { live(); if (p.got >= p.secs - 6) break else throw e }
                    o.add(Frame(au.ts, au.nals))
                    p.bytes = o.bytes; p.got = o.secs.coerceAtMost(p.secs)
                    if (o.secs >= p.secs + over) break
                }
            } finally { w?.close() }
        } finally { rs.close() }
    }

    fun streamHasSound(ep: Endpoint, p: Part): Boolean {
        val r = RtspSession(Conn.playbackUrl(site, ep, ch, p.a, p.b, hd = true), ep.factory, ep.remote)
        hold(Closeable { r.close() })
        // When this cannot be found out, the stream is taken as it is.
        return try { r.open(0); r.soundKind >= 0 } catch (_: Throwable) { true } finally { r.close() }
    }

    /** Looks for sound in the first 3 MB of the recorder's file. */
    fun fileHasSound(dvr: Dvr, seg: Seg): Boolean = runCatching {
        val o = dvr.openDownload(ch, seg.start, seg.start.plusSeconds(60), seg.uri.ifEmpty { null })
        o.resp.use { r ->
            hold(r)
            var yes = false
            val f = PsFrames(r.body) { yes = true }
            while (!yes && f.read < 3 shl 20) f.next() ?: break
            yes
        }
    }.getOrDefault(false)

    private fun open(url: String, ep: Endpoint): RtspSession {
        var err: Throwable? = null
        val known = rtspMode[site.serial]
        for (m in if (known != null) listOf(known) else listOf(1, 2, 0)) {
            live()
            val r = RtspSession(url, ep.factory, ep.remote)
            hold(Closeable { r.close() })
            try { r.open(m); rtspMode[site.serial] = m; return r }
            catch (e: Throwable) { r.close(); err = e; if (e is NoRecording) throw e }
        }
        if (known != null) rtspMode.remove(site.serial)
        throw err ?: IOException("Couldn't open the video")
    }

    /** One part as a file the recorder cuts itself. [sure] = this recorder is known to do that. */
    fun clip(dvr: Dvr, seg: Seg?, p: Part, last: Boolean, sure: Boolean) {
        val to = if (last) p.b else p.b.plusSeconds(PartPlan.OVER)
        val o = dvr.openDownload(ch, p.a, to, seg?.uri?.ifEmpty { null })
        o.resp.use { r ->
            hold(r)
            val size = seg?.size ?: 0L
            // About 8 Mbit/s, more than these recorders record.
            val most = ((secs(p.a, to) / 60 + 0.5) * 60).toLong() shl 20
            if (!sure && ((size > 0 && r.length >= size * 9 / 10) || r.length > most)) throw WholeFile()
            var w: PartWriter? = null
            val f = PsFrames(r.body) { s -> w?.add(s) }
            try {
                while (true) {
                    live()
                    val fr = f.next() ?: break
                    val out = w ?: PartWriter(p.tmp, f.hevc == true, emptyList()).also { n -> w = n; for (s in f.recent) n.add(s) }
                    out.add(fr)
                    p.bytes = out.bytes; p.got = out.secs.coerceAtMost(p.secs)
                    if (out.secs > secs(p.a, to) + 90) throw WholeFile()
                }
                if (r.length > 0 && f.read < r.length) throw IOException("The download stopped half way")
                if (w == null) throw NoRecording()
            } finally { w?.close() }
        }
    }

    /** How a whole file comes: which request works, whether it can start in the middle, and how fast (bytes a second). */
    class Speed(val uri: String, val method: String, val ranged: Boolean, val bps: Double)

    fun probe(dvr: Dvr, seg: Seg, from: LocalDateTime): Speed? = runCatching {
        val o = dvr.openDownload(ch, from, from.plusSeconds(60), seg.uri.ifEmpty { null }); o.resp.close()
        val off = seg.size / 2
        val r = dvr.openUri(o.uri, o.method, "bytes=$off-")
        r.use {
            hold(it)
            if (it.code !in 200..299) return null
            val buf = ByteArray(128 * 1024); var n = 0L
            val t0 = System.nanoTime(); var dt = 0.0
            while (dt < 2.5) { live(); val k = it.body.read(buf); if (k < 0) break; n += k; dt = (System.nanoTime() - t0) / 1e9 }
            if (n < 1 shl 20) return null
            Speed(o.uri, o.method, it.code == 206, n / dt)
        }
    }.getOrNull()

    /** Bytes to read for [a]..[b] out of the whole file. */
    fun bytesFor(seg: Seg, s: Speed, a: LocalDateTime, b: LocalDateTime): Double {
        val len = secs(seg.start, seg.end).coerceAtLeast(1.0)
        val start = if (s.ranged) (secs(seg.start, a) - 45).coerceAtLeast(0.0) else 0.0
        return seg.size * ((secs(seg.start, b) + PartPlan.OVER - start) / len)
    }

    /** Reads the recorder's own file once and takes all of [todo] (parts of this file, in order) out of it. */
    fun whole(dvr: Dvr, seg: Seg, s: Speed, todo: List<Part>, isLast: (Part) -> Boolean) {
        val len = secs(seg.start, seg.end).coerceAtLeast(1.0)
        val first = secs(seg.start, todo.first().a)
        var base: Long? = null; var off = 0L
        if (s.ranged && first > 90) {
            // The time code of the file's first picture, so a read from the middle knows where it is.
            base = dvr.openUri(s.uri, s.method, "bytes=0-524287").use { if (it.code != 206) null else PsFrames.firstPts(it.bytes(1 shl 20)) }
            if (base != null) off = (seg.size * ((first - 45) / len)).toLong().coerceAtLeast(0)
        }
        for (round in 1..5) {
            val again = read(dvr, seg, s, todo, isLast, off, if (off > 0) base else null)
            if (!again) return
            off = (off - seg.size / 8).let { if (it < seg.size / 40) 0L else it }
        }
    }

    /** True when the read started too late in the file and has to begin earlier. */
    private fun read(dvr: Dvr, seg: Seg, s: Speed, todo: List<Part>, isLast: (Part) -> Boolean, off: Long, base0: Long?): Boolean {
        val r = dvr.openUri(s.uri, s.method, if (off > 0) "bytes=$off-" else null)
        if (r.code !in 200..299) { r.close(); throw IOException("The recorder refused the download (${r.code})") }
        val open = HashMap<Part, PartWriter>()
        try {
            r.use {
                hold(it)
                var base = if (off > 0 && it.code == 206) base0 else null
                val f = PsFrames(it.body) { s -> for (w in open.values) w.add(s) }
                var seen = false
                while (todo.any { p -> !p.done }) {
                    live()
                    val fr = f.next() ?: break
                    val b = base ?: fr.ts.also { t -> base = t }
                    val at = (fr.ts - b) / 90000.0
                    val hevc = f.hevc == true
                    if (!seen) { seen = true; if (off > 0 && at > secs(seg.start, todo.first { p -> !p.done }.a) + 1) return true }
                    val key = Nal.isKey(fr.nals, hevc)
                    for (p in todo) {
                        if (p.done) continue
                        val from = secs(seg.start, p.a)
                        if (at < from) break
                        val w = open[p] ?: if (key) PartWriter(p.tmp, hevc, emptyList()).also { n -> open[p] = n; for (s in f.recent) n.add(s) } else continue
                        w.add(fr)
                        p.bytes = w.bytes; p.got = w.secs.coerceAtMost(p.secs)
                        if (at >= from + p.secs + (if (isLast(p)) 0.3 else PartPlan.OVER.toDouble())) { w.close(); open.remove(p); p.finish() }
                    }
                }
            }
            // The file ended: a part that has nearly all of its time is complete.
            for ((p, w) in open.toMap()) if (w.secs >= p.secs - 6) { w.close(); open.remove(p); p.finish() }
            return false
        } finally { open.values.forEach { runCatching { it.close() } } }
    }
}
