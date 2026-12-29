package bd.shad.cctv

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import java.net.Inet4Address
import java.net.NetworkInterface
import javax.net.SocketFactory

/**
 * The phone's own Wi-Fi, found even when a VPN (like Surfshark) is the main network.
 * Every connection to a recorder on the Wi-Fi is opened on the Wi-Fi itself, so the VPN never gets in the way.
 */
object Net {
    lateinit var app: Context

    fun init(ctx: Context) { if (!::app.isInitialized) app = ctx.applicationContext }

    private fun cm() = app.getSystemService(ConnectivityManager::class.java)

    @Suppress("DEPRECATION")
    fun wifi(): Network? {
        val cm = cm() ?: return null
        var best: Network? = null
        for (n in cm.allNetworks) {
            val c = cm.getNetworkCapabilities(n) ?: continue
            if (c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
            if (c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return n
            if (c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) best = n
        }
        return best
    }

    fun onWifi(): Boolean = wifi() != null

    fun wifiFactory(): SocketFactory = wifi()?.socketFactory ?: SocketFactory.getDefault()

    fun myIp(): String? = runCatching {
        val n = wifi() ?: return null
        cm()?.getLinkProperties(n)?.linkAddresses?.map { it.address }
            ?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }?.hostAddress
    }.getOrNull()

    fun wifiIface(): NetworkInterface? = runCatching {
        val n = wifi() ?: return null
        cm()?.getLinkProperties(n)?.interfaceName?.let { NetworkInterface.getByName(it) }
    }.getOrNull()

    /** Something that stands for the network in use now, VPN or not. Stays inside the app. */
    fun name(): String = runCatching {
        val cm = cm() ?: return ""
        cm.allNetworks.map { it.networkHandle }.sorted().joinToString("-")
    }.getOrDefault("")

    fun online(): Boolean = runCatching {
        val cm = cm() ?: return false
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }.getOrDefault(false)
}
