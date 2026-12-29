package bd.shad.cctv

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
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
 * Keeps the way to every recorder open while the app is on the screen, and opens it again at once after a drop or when the
 * phone changes its network. Off the screen it does nothing: downloads look after their own way, and nothing else needs one.
 */
object LinkKeeper {
    private var scope: CoroutineScope? = null
    private val works = HashMap<String, Work>()
    private val wake = HashMap<String, Channel<Unit>>()
    private var net: ConnectivityManager.NetworkCallback? = null
    private var lastNet: String? = null
    private lateinit var app: Context

    /** Called on the main thread when the app comes to the front. */
    fun start(ctx: Context) {
        app = ctx.applicationContext
        if (scope != null) return
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        listen()
        sync()
        Downloads.wakeUp(app)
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

    /** Looks again right now, for one recorder or for all. */
    fun kick(serial: String? = null) { scope?.launch { if (serial == null) wake.values.forEach { it.trySend(Unit) } else wake[serial]?.trySend(Unit) } }

    private suspend fun keep(serial: String, w: Channel<Unit>) {
        var fails = 0
        while (true) {
            val e = Nav.reach[serial]?.ep
            val ok = e != null && withContext(Dispatchers.IO) { good(serial, e) }
            if (!ok) {
                Nav.reach[serial] = Reach(null, true, Nav.reach[serial]?.tried ?: false)
                val ep = withContext(Dispatchers.IO) { runCatching { Conn.suspect(serial); Conn.resolve(app, serial) }.getOrNull() }
                Nav.reach[serial] = Reach(ep, false)
                if (ep != null) {
                    fails = 0
                    if (Nav.camsChecked.add(serial)) scope?.launch(Dispatchers.IO) { refreshCams(serial, ep) }
                } else fails++
            }
            val wait = when { Nav.reach[serial]?.ep != null -> 20_000L; fails <= 3 -> 3000L; fails <= 8 -> 10_000L; else -> 30_000L }
            withTimeoutOrNull(wait) { w.receive() }
        }
    }

    private fun good(serial: String, e: Endpoint): Boolean =
        if (e.remote) Remote.alive(serial, e)
        else Net.onWifi() && runCatching { e.factory.createSocket().use { it.connect(InetSocketAddress(e.host, e.http), 2500) }; true }.getOrDefault(false)

    /** The phone moved to another network: old ways are dead even if nobody noticed yet. */
    private fun listen() {
        lastNet = null
        val cb = object : ConnectivityManager.NetworkCallback() {
            private var addrs = ""
            // With a VPN on, the main network stays the same while the Wi-Fi under it changes, so the Wi-Fi counts too.
            private fun look(n: Network) {
                val id = "$n $addrs ${Net.wifi()}"
                val old = lastNet; lastNet = id
                if (old != null && old != id) { Remote.dropAll(); kick() }
            }
            override fun onLinkPropertiesChanged(n: Network, l: LinkProperties) {
                addrs = l.linkAddresses.filter { !it.address.isLinkLocalAddress && it.address is java.net.Inet4Address }.map { it.address.hostAddress }.toString(); look(n)
            }
            override fun onCapabilitiesChanged(n: Network, c: NetworkCapabilities) { if (addrs.isNotEmpty()) look(n) }
            override fun onAvailable(n: Network) { kick() }
            override fun onLost(n: Network) { kick() }
        }
        if (runCatching { app.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(cb) }.isSuccess) net = cb
    }
}
