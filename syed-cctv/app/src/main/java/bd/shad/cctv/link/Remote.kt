package bd.shad.cctv

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateMapOf
import java.util.concurrent.ConcurrentHashMap

/**
 * Keeps open links per recorder and finds a way to reach a recorder from far away.
 *
 * Every try costs a note on the free message service, on both phones, and that service takes only a few hundred a day from one
 * internet connection. So this is the ONE place that decides when a try may go out: after a miss it rests, longer each time.
 */
object Remote {
    private val tunnels = ConcurrentHashMap<String, Tunnel>()
    private val locks = ConcurrentHashMap<String, Any>()

    private class Rest { @Volatile var misses = 0; @Volatile var last = 0L; @Volatile var until = 0L; @Volatile var opened = 0L }
    private val rests = ConcurrentHashMap<String, Rest>()
    private fun rest(serial: String) = rests.getOrPut(serial) { Rest() }
    /** The service itself said no: nothing goes out for any recorder until then. */
    @Volatile private var shutUntil = 0L
    @Volatile private var shutAt = 0L
    @Volatile private var shuts = 0

    /** For tests: how many tries went out. */
    @Volatile var tries = 0; private set

    fun endpoint(ctx: Context, serial: String): Endpoint? {
        val r = rest(serial)
        open(serial, r)?.let { return it }
        if (!Net.online() || restLeft(serial) > 0) return null
        synchronized(locks.getOrPut(serial) { Any() }) {
            open(serial, r)?.let { return it }
            if (restLeft(serial) > 0) return null // another part of the app has just tried
            val links = Store.links.toList().sortedByDescending { serial in it.serials }
            var last: Throwable? = null
            for (l in links) {
                val t = Tunnel(ctx, l, serial)
                try {
                    tries++
                    t.open { step[serial] = it }
                    tunnels[serial] = t
                    lastError.remove(serial)
                    r.misses = 0; r.until = 0; r.opened = now(); shuts = 0
                    return t.endpoint
                } catch (e: Throwable) {
                    last = e; t.close()
                    if (e is MailRefused) break
                } finally { step.remove(serial) }
            }
            last?.let { missed(r, it); lastError[serial] = if (it is NotThere) "The sharing phone answers, but it is not at this place now. A phone on this recorder's own Wi-Fi must share it." else it.message ?: "Couldn't connect" }
            return null
        }
    }

    /** What a try is doing right now, for the screen. */
    val step = mutableStateMapOf<String, String>()

    /** The video goes over the free server at the moment. */
    fun overServer(serial: String): Boolean = tunnels[serial]?.overServer() == true

    private fun open(serial: String, r: Rest): Endpoint? {
        val t = tunnels[serial] ?: return null
        if (t.alive()) { t.lastUse = now(); return t.endpoint }
        t.close(); tunnels.remove(serial, t)
        // A link that ran well is joined again at once. One that broke right away waits a little.
        if (now() - r.opened < 30_000) { r.misses++; r.last = now(); r.until = now() + 15_000 }
        return null
    }

    private fun missed(r: Rest, e: Throwable) {
        r.last = now()
        if (e is MailRefused) {
            shuts++; shutAt = now()
            shutUntil = now() + if (e.day) 30 * 60_000L else minOf(60_000L * shuts, 10 * 60_000L)
            return
        }
        val steps = if (e is NotThere) longArrayOf(60, 120, 300, 600) else longArrayOf(10, 20, 30, 60, 120, 300)
        r.until = now() + 1000 * steps[minOf(r.misses, steps.size - 1)]
        r.misses++
    }

    private fun now() = System.currentTimeMillis()

    /** Milliseconds until the next try may go out for this recorder, 0 when it may go now. */
    fun restLeft(serial: String): Long = (maxOf(rest(serial).until, shutUntil) - now()).coerceAtLeast(0)

    /** He opened a page of this recorder: try soon, but not on every tap. */
    fun hurry(serial: String) { rest(serial).let { it.until = minOf(it.until, it.last + 10_000) } }

    /** He asked for a try himself. */
    fun now(serial: String) { rest(serial).let { it.until = 0; it.misses = 0 }; Tunnel.fresh(); shutUntil = minOf(shutUntil, shutAt + 20_000) }

    /** Another internet connection, or a new pairing: what was learned before no longer counts. */
    fun fresh() { rests.values.forEach { it.until = 0; it.misses = 0 }; Tunnel.fresh(); shutUntil = 0; shuts = 0 }

    val lastError = ConcurrentHashMap<String, String>()

    /** The link this way belongs to is still up. */
    fun alive(serial: String, e: Endpoint): Boolean = tunnels[serial]?.let { it.alive() && it.endpoint.http == e.http } == true

    /** Runs [f] five minutes from now, so a look at another app does not cost a new link. */
    fun later(f: () -> Unit) { Handler(Looper.getMainLooper()).postDelayed(f, 5 * 60_000L) }

    fun drop(serial: String) { tunnels.remove(serial)?.close() }
    fun dropAll() { tunnels.values.forEach { it.close() }; tunnels.clear() }
}
