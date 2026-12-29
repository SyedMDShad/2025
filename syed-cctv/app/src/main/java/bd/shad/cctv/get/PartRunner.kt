package bd.shad.cctv

import java.io.Closeable
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/** The recorder could not be reached for a long time. The parts that are here stay. */
class LinkLost : IOException("The recorder can't be reached. The parts already here stay.")

/** What the Downloads page shows while a clip is coming. */
class Progress(val parts: List<Float>, val bytes: Long, val active: Int, val speed: Double, val leftSec: Long, val link: String)

/**
 * Fetches the parts of one clip, several at once. It starts with a few and adds one more as long as that really makes the
 * whole faster and the recorder allows it. When the connection drops it waits and goes on with the parts that are missing.
 */
class PartRunner(private val serial: String, private val ch: Int, private val plan: PartPlan, private val segs: List<Seg>,
                 /** the way to the recorder right now, null when there is none */ private val reach: () -> Endpoint?,
                 private val check: () -> Unit, private val show: (Progress) -> Unit) {
    private class Quit : Exception()
    /** Workers started together are stopped together, also one that hangs a little longer. */
    private class Team { @Volatile var off = false; val open: MutableSet<Closeable> = ConcurrentHashMap.newKeySet() }

    private val left = ArrayDeque(plan.parts.filter { !it.done })
    private val busy = ConcurrentHashMap<Int, Thread>()
    private val tries = ConcurrentHashMap<Int, Int>()
    private val best = ConcurrentHashMap<Int, Double>()
    @Volatile private var team = Team()
    @Volatile private var fatal: Throwable? = null
    @Volatile private var remote = false
    /** 0 = the link is fine, else since when it is down. */
    @Volatile private var downSince = 0L
    @Volatile private var notBefore = 0L
    @Volatile private var wantWhole = false
    private var wholeTries = 0

    // how many parts at once
    @Volatile private var limit = 1
    @Volatile private var settled = false
    private var most = 8
    private var bestRate = 0.0
    private var bestN = 1
    private var winAt = 0L
    private var winGot = 0.0
    @Volatile private var speed = 0.0
    private val startAt = System.currentTimeMillis()

    private fun site() = Store.site(serial) ?: throw IOException("Recorder removed")
    private fun last(p: Part) = p.i == plan.parts.lastIndex
    private fun getter(t: Team) = PartGet(site(), ch, { if (t.off) throw Quit() }) { c -> t.open += c; if (t.off) runCatching { c.close() } }
    private fun mode() = Store.dlMode(serial)

    fun run() {
        try {
            limit = if (mode() == "") 1 else first()
            while (true) {
                check()
                fatal?.let { throw it }
                if (plan.parts.all { it.done }) { report(); return }
                voice()
                launch()
                tune()
                report()
                whole()
                Thread.sleep(400)
            }
        } finally { stopAll() }
    }

    private fun first(): Int = Store.getLong(key(), 0).toInt().let { if (it > 0) (it - 1).coerceAtLeast(2) else if (remote) 2 else 3 }
    private fun key() = "par_${serial}_${if (remote) "far" else "near"}"

    private var asked = false
    /**
     * Some recorders leave the sound out of the video stream though their file has it. Then the parts are taken out of the file.
     * Looked at once in a download, and remembered when the stream does carry the sound.
     */
    private fun voice() {
        if (asked || mode() != "rtsp" || downSince > 0) return
        val p = plan.parts.firstOrNull { !it.done } ?: return
        val k = "voice_${serial}_$ch"
        if (Store.getString(k) == "stream") { asked = true; return }
        val ep = reach() ?: return
        asked = true
        val g = getter(team)
        if (g.streamHasSound(ep, p)) { Store.putString(k, "stream"); return }
        val seg = segs.firstOrNull { it.size > 0 && !it.start.isAfter(p.a) && it.end.isAfter(p.a) } ?: return
        if (g.fileHasSound(Conn.dvr(site(), ep), seg)) { wantWhole = true; whole() }
    }

    private fun launch() {
        if (System.currentTimeMillis() < notBefore) return
        synchronized(left) {
            // While the link is down one part keeps trying, not all of them.
            val n = if (downSince > 0) 1 else limit
            while (busy.size < n && left.isNotEmpty()) {
                val p = left.removeFirst()
                val tm = team
                val t = Thread({ work(p, tm) }, "part-${p.i}")
                busy[p.i] = t; t.start()
            }
        }
    }

    private fun work(p: Part, t: Team) {
        var again = false
        try {
            p.got = 0.0; p.bytes = 0
            val ep = reach()
            if (t.off) return
            if (ep == null) { linkDown(); again = true; return }
            downSince = 0
            if (remote != ep.remote) { remote = ep.remote; most = if (ep.remote) 6 else 8; if (!settled && mode() != "") limit = first() }
            fetch(p, ep, t)
            p.finish()
        } catch (_: Quit) { p.got = 0.0
        } catch (e: Throwable) { if (t.off) p.got = 0.0 else again = failed(p, e)
        } finally {
            busy.remove(p.i, Thread.currentThread())
            if (again && !t.off) synchronized(left) { left.addFirst(p) }
        }
    }

    private fun fetch(p: Part, ep: Endpoint, t: Team) {
        val g = getter(t)
        val m = mode()
        if (m != "rtsp") {
            val seg = segs.firstOrNull { !it.start.isAfter(p.a) && it.end.isAfter(p.a) }
            try {
                g.clip(Conn.dvr(site(), ep), seg, p, last(p), m == "clip")
                if (m == "") { Store.setDlMode(serial, "clip"); limit = first() }
                return
            } catch (e: WholeFile) { Store.setDlMode(serial, "rtsp"); limit = maxOf(limit, first())
            } catch (e: Quit) { throw e
            } catch (e: Dvr.LoginError) { throw e
            } catch (e: IOException) { if (m == "clip" || p.got > 5) throw e } // unknown so far: try the video stream before giving up
            p.got = 0.0; p.bytes = 0
        }
        g.rtsp(ep, p, last(p))
        if (m == "") { Store.setDlMode(serial, "rtsp"); limit = maxOf(limit, first()) }
    }

    private fun linkDown() {
        val now = System.currentTimeMillis()
        if (downSince == 0L) downSince = now
        val gone = now - downSince
        if (gone > 30 * 60_000L) fatal = LinkLost()
        notBefore = now + when { gone < 15_000 -> 2000L; gone < 60_000 -> 5000L; gone < 300_000 -> 10_000L; else -> 30_000L }
    }

    /** True when the part has to be fetched again. */
    private fun failed(p: Part, e: Throwable): Boolean {
        val got = p.got
        val others = busy.size - 1
        when {
            e is Dvr.LoginError -> fatal = e
            e is NoRecording -> { if (got > 0) p.finish() else p.finishEmpty(); return false }
            "ENOSPC" in (e.message ?: "") || "No space" in (e.message ?: "") -> fatal = IOException("This phone is full. Free some space, then tap Go on.")
            // One video too many for this recorder: go on with the ones that run.
            e is RtspRefused && others > 0 -> { limit = others; settle(others) }
            else -> {
                Conn.suspect(serial)
                val b = best[p.i] ?: 0.0
                val n = if (got > b + 5) 0 else (tries[p.i] ?: 0) + 1
                best[p.i] = maxOf(b, got); tries[p.i] = n
                // The recording simply ends here each time: keep what there is.
                if (n >= 3 && got > 1 && got > b - 3 && p.tmp.length() > 0) { p.finish(); return false }
                if (e is RtspRefused) wantWhole = true
                if (n >= 6) fatal = e as? IOException ?: IOException(e.message ?: "Couldn't download")
                notBefore = System.currentTimeMillis() + 1200L * (n + 1)
            }
        }
        p.got = 0.0
        return true
    }

    /** Every few seconds: is it faster with one more at once? */
    private fun tune() {
        if (mode() == "") return
        val now = System.currentTimeMillis()
        val got = plan.parts.sumOf { it.got }
        if (winAt == 0L) { if (busy.isNotEmpty() && plan.parts.any { !it.done && it.got > 0 }) { winAt = now; winGot = got }; return }
        if (now - winAt < 6000) return
        val rate = (got - winGot) / ((now - winAt) / 1000.0)
        winAt = now; winGot = got
        if (rate < 0 || downSince > 0) return
        speed = if (speed <= 0) rate else speed * 0.4 + rate * 0.6
        if (settled || busy.size < limit) return
        if (rate > bestRate * 1.1) {
            bestRate = rate; bestN = limit
            if (limit < most) limit++ else settle(limit)
        } else { limit = bestN; settle(bestN) }
    }

    private fun settle(n: Int) { settled = true; bestN = n; Store.putLong(key(), n.toLong()) }

    /**
     * On the recorder's own Wi-Fi its whole file can come much faster than its video stream plays. When that is so for the
     * parts still missing, the file is read once and the parts are taken out of it.
     */
    private fun whole() {
        if (mode() != "rtsp" || wholeTries >= 2 || downSince > 0) return
        val must = wantWhole
        if (!must && (remote || !(settled || System.currentTimeMillis() - startAt > 25_000) || speed <= 0)) return
        val seg = segs.firstOrNull { s -> s.size > 0 && plan.parts.any { !it.done && !it.a.isBefore(s.start) && it.a.isBefore(s.end) } } ?: return
        val todo = plan.parts.filter { !it.done && !it.a.isBefore(seg.start) && it.a.isBefore(seg.end) }
        val need = todo.sumOf { it.secs - it.got }
        if (!must && need < 90) return
        wholeTries++
        val ep = reach() ?: return
        val dvr = Conn.dvr(site(), ep)
        val s = getter(team).probe(dvr, seg, todo.first().a) ?: return
        val time = getter(team).bytesFor(seg, s, todo.first().a, todo.last().b) / s.bps
        if (!must && time > need / speed * 0.7) return
        stopWorkers()
        val mine = plan.parts.filter { !it.done && it in todo }
        if (mine.isEmpty()) return
        winAt = 0; speed = 0.0
        var err: Throwable? = null
        val tm = team
        val t = Thread({ try { getter(tm).whole(dvr, seg, s, mine, ::last) } catch (e: Throwable) { err = e } }, "whole").apply { start() }
        while (t.isAlive) { check(); tune(); report(1); t.join(400) }
        if (err is Dvr.LoginError) throw err!!
        if (err != null) Conn.suspect(serial)
        wantWhole = false; winAt = 0; speed = 0.0
        for (p in mine) if (!p.done) p.got = 0.0
    }

    /** Stops the running parts; the unfinished ones go back into the row. */
    private fun stopWorkers() {
        stopAll()
        synchronized(left) { left.clear(); left.addAll(plan.parts.filter { !it.done }) }
        team = Team()
    }

    private fun stopAll() {
        val t = team
        t.off = true
        t.open.toList().forEach { runCatching { it.close() } }
        busy.values.toList().forEach { runCatching { it.join(4000) } }
        busy.clear()
    }

    private fun report(active: Int = busy.size) {
        val got = plan.parts.sumOf { it.got }
        val sec = if (speed > 0.05) ((plan.total - got) / speed).toLong().coerceAtLeast(0) else -1
        show(Progress(plan.parts.map { (it.got / it.secs.coerceAtLeast(0.1)).toFloat().coerceIn(0f, 1f) }, plan.parts.sumOf { it.bytes },
            active, speed, sec, if (downSince > 0) "down" else if (remote) "far" else "wifi"))
    }
}
