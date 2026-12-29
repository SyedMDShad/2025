package bd.shad.cctv

import android.content.Context
import android.net.Uri
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap

/** Finds the best way to a recorder: straight over this Wi-Fi first, then through the encrypted link. */
object Conn {
    private val okLocal = ConcurrentHashMap<String, Long>()

    private fun reach(ip: String, port: Int, ms: Int = 1500): Boolean = runCatching {
        Net.wifiFactory().createSocket().use { it.connect(InetSocketAddress(ip, port), ms) }; true
    }.getOrDefault(false)

    @Volatile private var sadpAt = 0L
    @Volatile private var sadpList: List<Found> = emptyList()
    /** One Wi-Fi search shared by all recorders being looked up at the same time (was one per recorder). */
    @Synchronized private fun sadp(ctx: Context): List<Found> {
        if (System.currentTimeMillis() - sadpAt < 20_000) return sadpList
        sadpList = runCatching { Sadp.probe(ctx, 2200) }.getOrDefault(emptyList())
        sadpAt = System.currentTimeMillis()
        return sadpList
    }

    fun local(site: Site) = Endpoint(site.ip, site.http, site.rtsp, Net.wifiFactory(), false)

    /** Blocking. Returns null when the recorder can't be reached right now. */
    fun resolve(ctx: Context, serial: String, allowRemote: Boolean = true): Endpoint? {
        val site = Store.site(serial) ?: return null
        if (Net.onWifi()) {
            val fresh = (okLocal[serial] ?: 0) > System.currentTimeMillis() - 20_000
            if (site.ip.isNotEmpty() && (fresh || reach(site.ip, site.http))) { okLocal[serial] = System.currentTimeMillis(); return local(site) }
            // The recorder may have a new address on this Wi-Fi.
            val f = sadp(ctx).firstOrNull { it.serial == serial }
            if (f != null) {
                Store.updateSite(serial) { it.copy(ip = f.ip, http = f.http) }
                okLocal[serial] = System.currentTimeMillis()
                return Endpoint(f.ip, f.http, site.rtsp, Net.wifiFactory(), false)
            }
        }
        okLocal.remove(serial)
        if (!allowRemote || Store.links.isEmpty()) return null
        return Remote.endpoint(ctx, serial)
    }

    /** Something went wrong on the way: check the Wi-Fi way again before it is used next. */
    fun suspect(serial: String) { okLocal.remove(serial) }

    fun forget(serial: String) { okLocal.remove(serial); Remote.drop(serial) }

    // One login helper per recorder: the recorder's login challenge is learned once and reused, so each request
    // needs one trip instead of two (much quicker from afar).
    private val auths = ConcurrentHashMap<String, Auth>()
    fun auth(site: Site): Auth = auths.getOrPut(site.serial + "|" + site.user + "|" + site.pass.hashCode()) { Auth(site.user, site.pass) }
    fun dvr(site: Site, ep: Endpoint) = Dvr(ep, auth(site))

    private fun ui(s: String) = Uri.encode(s)

    fun liveUrl(site: Site, ep: Endpoint, ch: Int, main: Boolean): String =
        "rtsp://${ui(site.user)}:${ui(site.pass)}@${ep.host}:${ep.rtsp}/Streaming/Channels/${ch}0${if (main) 1 else 2}"

    fun playbackUrl(site: Site, ep: Endpoint, ch: Int, from: java.time.LocalDateTime, to: java.time.LocalDateTime, hd: Boolean = true): String =
        "rtsp://${ui(site.user)}:${ui(site.pass)}@${ep.host}:${ep.rtsp}/Streaming/tracks/${ch}0${if (hd) 1 else 2}/?starttime=${Dvr.compactZ(from)}&endtime=${Dvr.compactZ(to)}"
}
