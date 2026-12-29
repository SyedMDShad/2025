package bd.shad.cctv

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.util.Log
import java.net.InetSocketAddress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.Job as Work

/**
 * Keeps [Nav.reach] true for every recorder while the app is on the screen, and joins again after a drop. How often a try may go
 * out to a sharing phone is decided in [Remote] alone. Off the screen it does nothing: downloads look after their own way.
 */
object LinkKeeper {
    private var scope: CoroutineScope? = null
    private val works = HashMap<String, Work>()
    private val wake = HashMap<String, Channel<Unit>>()
    private var net: ConnectivityManager.NetworkCallback? = null
    @Volatile private var freshAt = 0L
    private lateinit var app: Context

    /** Called on the main thread when the app comes to the front. */
    fun start(ctx: Context) {
        app = ctx.applicationContext
        if (scope != null) return
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        listen()
        sync()
        Downloads.wakeUp(app)
        scope?.launch { withContext(Dispatchers.IO) { Pairing.fill(app) }; sync() }
    }

    fun stop() {
        scope?.cancel(); scope = null
        works.clear(); wake.clear()
        net?.let { n -> runCatching { app.getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(n) } }; net = null
        // A link that nobody looks at only costs battery on both phones. A running download keeps it.
        if (!Downloads.busy()) Remote.later { if (scope == null && !Downloads.busy()) Remote.dropAll() }
    }

    /** Starts looking after recorders that were added and forgets removed ones. */
    fun sync() {
        val s = scope ?: return
        val now = Store.sites.map { it.serial }.toSet()
        (works.keys - now).toList().forEach { works.remove(it)?.cancel(); wake.remove(it); Nav.reach.remove(it) }
        for (serial in now) if (works[serial]?.isActive != true) {
            val w = Channel<Unit>(Channel.CONFLATED); wake[serial] = w
            works[serial] = s.launch { keep(serial, w) }
        }
    }

    /** Looks again soon, for one recorder or for all. */
    fun kick(serial: String? = null) {
        if (serial != null) Remote.hurry(serial)
        scope?.launch { if (serial == null) wake.values.forEach { it.trySend(Unit) } else wake[serial]?.trySend(Unit) }
    }

    private suspend fun keep(serial: String, w: Channel<Unit>) {
        var gone = 0; var camsAt = System.currentTimeMillis()
        while (true) {
            val e = Nav.reach[serial]?.ep
            val ok = e != null && withContext(Dispatchers.IO) { good(serial, e) }
            // A short gap in a link heals by itself.
            gone = if (ok || e?.remote != true) 0 else gone + 1
            if (!ok && gone !in 1..2) {
                gone = 0
                val tried = Nav.reach[serial]?.tried ?: false
                if (Remote.restLeft(serial) == 0L || Nav.reach[serial] == null) Nav.reach[serial] = Reach(null, true, tried)
                else if (e != null) Nav.reach[serial] = Reach(null, false)
                val ep = withContext(Dispatchers.IO) { runCatching { Conn.suspect(serial); Conn.resolve(app, serial) }.getOrNull() }
                Nav.reach[serial] = Reach(ep, false, server = ep?.remote == true && Remote.overServer(serial))
                if (ep != null && Nav.camsChecked.add(serial)) scope?.launch(Dispatchers.IO) { refreshCams(serial, ep) }
            }
            else if (e?.remote == true) {
                val sv = withContext(Dispatchers.IO) { Remote.overServer(serial) }
                Nav.reach[serial]?.let { if (it.ep != null && it.server != sv) { Nav.reach[serial] = it.copy(server = sv); Log.d(TAG, if (sv) "link: now over the server" else "link: now straight") } }
            }
            // The cameras of a new recorder could not be read the first time: once more, after a pause.
            if (ok && e != null && Store.site(serial)?.cams?.isEmpty() == true && serial !in Nav.camsChecked && System.currentTimeMillis() - camsAt > 15_000) {
                camsAt = System.currentTimeMillis(); Nav.camsChecked.add(serial)
                scope?.launch(Dispatchers.IO) { refreshCams(serial, e) }
            }
            val now = Nav.reach[serial]?.ep
            val wait = when { now == null -> Remote.restLeft(serial).coerceIn(5000L, 30_000L); now.remote -> 3000L; else -> 60_000L }
            withTimeoutOrNull(wait) { w.receive() }
        }
    }

    private fun good(serial: String, e: Endpoint): Boolean =
        if (e.remote) Remote.alive(serial, e)
        else Net.onWifi() && runCatching { e.factory.createSocket().use { it.connect(InetSocketAddress(e.host, e.http), 2500) }; true }.getOrDefault(false)

    /** Another network: look again at once. Links that still work are left alone, a dead one is noticed by itself. */
    private fun listen() {
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(n: Network) {
                val now = System.currentTimeMillis()
                if (now - freshAt > 60_000) { freshAt = now; Remote.fresh() }
                kick()
            }
            override fun onLost(n: Network) { kick() }
        }
        if (runCatching { app.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(cb) }.isSuccess) net = cb
    }
}
