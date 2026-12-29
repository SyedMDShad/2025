package bd.shad.cctv

import android.content.Context
import java.util.concurrent.ConcurrentHashMap

/** Keeps open links per recorder and finds a way to reach a recorder from far away. */
object Remote {
    private val tunnels = ConcurrentHashMap<String, Tunnel>()
    private val locks = ConcurrentHashMap<String, Any>()

    fun endpoint(ctx: Context, serial: String): Endpoint? {
        tunnels[serial]?.let { if (it.alive()) { it.lastUse = System.currentTimeMillis(); return it.endpoint } else { it.close(); tunnels.remove(serial) } }
        if (!Net.online()) return null
        val lock = locks.getOrPut(serial) { Any() }
        synchronized(lock) {
            tunnels[serial]?.let { if (it.alive()) return it.endpoint }
            val links = Store.links.toList().sortedByDescending { serial in it.serials }
            var last: Throwable? = null
            for (l in links) {
                val t = Tunnel(ctx, l, serial)
                try {
                    t.open()
                    tunnels[serial] = t
                    lastError.remove(serial)
                    return t.endpoint
                } catch (e: Throwable) {
                    last = e; t.close()
                }
            }
            last?.let { lastError[serial] = it.message ?: "Couldn't connect" }
            return null
        }
    }

    val lastError = ConcurrentHashMap<String, String>()

    /** The link this way belongs to is still up. */
    fun alive(serial: String, e: Endpoint): Boolean = tunnels[serial]?.let { it.alive() && it.endpoint.http == e.http } == true

    /** Runs [f] two minutes from now, so a short look at another app does not cost a new link. */
    fun later(f: () -> Unit) { android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(f, 120_000) }

    fun drop(serial: String) { tunnels.remove(serial)?.close() }
    fun adopt(t: Tunnel) { tunnels.put(t.serial, t)?.let { if (it !== t) it.close() } }
    fun dropAll() { tunnels.values.forEach { it.close() }; tunnels.clear() }
}
