package bd.shad.cam

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.util.Log
import java.net.Inet4Address
import java.util.concurrent.atomic.AtomicBoolean

/** Finds cameras on the same Wi-Fi with Android's network service discovery. */
class Discovery(ctx: Context, private val onFound: (Net.Found) -> Unit) {
    private val nsd = ctx.getSystemService(NsdManager::class.java)
    private val wifi = ctx.applicationContext.getSystemService(WifiManager::class.java)
    private var lock: WifiManager.MulticastLock? = null
    private var listener: NsdManager.DiscoveryListener? = null
    private val queue = java.util.concurrent.LinkedBlockingQueue<NsdServiceInfo>()
    private val busy = AtomicBoolean(false)
    @Volatile private var on = false

    fun start() {
        if (on) return
        on = true
        lock = runCatching { wifi.createMulticastLock("SyedCam:find").apply { setReferenceCounted(false); acquire() } }.getOrNull()
        val l = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(t: String) {}
            override fun onDiscoveryStopped(t: String) {}
            override fun onStartDiscoveryFailed(t: String, e: Int) { Log.w("SyedCam", "discovery failed $e") }
            override fun onStopDiscoveryFailed(t: String, e: Int) {}
            override fun onServiceFound(s: NsdServiceInfo) { queue.offer(s); resolveNext() }
            override fun onServiceLost(s: NsdServiceInfo) {}
        }
        listener = l
        runCatching { nsd.discoverServices("_syedcam._tcp.", NsdManager.PROTOCOL_DNS_SD, l) }
    }

    @Suppress("DEPRECATION")
    private fun resolveNext() {
        if (!on || !busy.compareAndSet(false, true)) return
        val s = queue.poll() ?: run { busy.set(false); return }
        runCatching {
            nsd.resolveService(s, object : NsdManager.ResolveListener {
                override fun onResolveFailed(si: NsdServiceInfo, e: Int) { busy.set(false); resolveNext() }
                override fun onServiceResolved(si: NsdServiceInfo) {
                    val host = si.host?.hostAddress
                    if (host != null && si.host is Inet4Address) {
                        val a = si.attributes
                        fun attr(k: String) = a[k]?.let { String(it, Charsets.UTF_8) } ?: ""
                        onFound(Net.Found(attr("name").ifBlank { si.serviceName.removePrefix("SYED Cam ") }, host, si.port, attr("token"), attr("mode")))
                    }
                    busy.set(false); resolveNext()
                }
            })
        }.onFailure { busy.set(false) }
    }

    fun stop() {
        on = false
        listener?.let { runCatching { nsd.stopServiceDiscovery(it) } }
        listener = null
        runCatching { lock?.release() }
    }
}
