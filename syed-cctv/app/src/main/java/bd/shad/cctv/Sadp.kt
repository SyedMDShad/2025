package bd.shad.cctv

import android.content.Context
import android.net.wifi.WifiManager
import java.net.DatagramPacket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** A recorder found on this Wi-Fi. */
data class Found(val ip: String, val model: String, val fullSerial: String, val serial: String,
                 val http: Int = 80, val activated: Boolean = true)

/** Finds Hikvision recorders on the Wi-Fi with SADP (the same search Hikvision's own tools use). */
object Sadp {
    private const val PORT = 37020
    private const val GROUP = "239.255.255.250"

    fun probe(ctx: Context, timeoutMs: Long = 3000): List<Found> {
        val net = Net.wifi() ?: return emptyList()
        val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val lock = wm.createMulticastLock("syed-cctv").apply { setReferenceCounted(false) }
        val out = LinkedHashMap<String, Found>()
        var sock: MulticastSocket? = null
        try {
            lock.acquire()
            val sk = MulticastSocket(null)
            sock = sk
            sk.reuseAddress = true
            sk.bind(InetSocketAddress(PORT))
            runCatching { net.bindSocket(sk) }
            val grp = InetAddress.getByName(GROUP)
            val iface = Net.wifiIface()
            runCatching {
                if (iface != null) { sk.networkInterface = iface; sk.joinGroup(InetSocketAddress(grp, PORT), iface) }
                else joinOld(sk, grp)
            }
            sk.soTimeout = 400
            val uuid = UUID.randomUUID().toString().uppercase()
            val msg = "<?xml version=\"1.0\" encoding=\"utf-8\"?><Probe><Uuid>$uuid</Uuid><Types>inquiry</Types></Probe>".toByteArray()
            val end = System.currentTimeMillis() + timeoutMs
            var sent = 0L
            val buf = ByteArray(8192)
            while (System.currentTimeMillis() < end) {
                if (System.currentTimeMillis() - sent > 1000) {
                    runCatching { sk.send(DatagramPacket(msg, msg.size, grp, PORT)) }
                    sent = System.currentTimeMillis()
                }
                val p = DatagramPacket(buf, buf.size)
                try { sk.receive(p) } catch (_: SocketTimeoutException) { continue }
                val t = String(p.data, 0, p.length, Charsets.UTF_8)
                if (!t.contains("ProbeMatch")) continue
                val ip = X.tag(t, "IPv4Address") ?: p.address.hostAddress ?: continue
                val full = X.tag(t, "DeviceSN") ?: ""
                out[ip] = Found(ip, X.tag(t, "DeviceDescription") ?: X.tag(t, "DeviceType") ?: "Hikvision",
                    full, Dvr.shortSerial(full), X.tag(t, "HttpPort")?.toIntOrNull() ?: 80,
                    X.tag(t, "Activated")?.equals("false", true) != true)
            }
        } catch (_: Throwable) {
        } finally {
            runCatching { sock?.close() }
            runCatching { lock.release() }
        }
        return out.values.toList()
    }

    @Suppress("DEPRECATION")
    private fun joinOld(s: MulticastSocket, g: InetAddress) = s.joinGroup(g)

    /** Backup search: looks for devices with Hikvision's service port (8000) open on this Wi-Fi. */
    fun scan(): List<String> {
        val net = Net.wifi() ?: return emptyList()
        val me = Net.myIp() ?: return emptyList()
        val base = me.substringBeforeLast('.')
        val hits = ConcurrentLinkedQueue<String>()
        val pool = Executors.newFixedThreadPool(48)
        for (i in 1..254) {
            val ip = "$base.$i"
            if (ip == me) continue
            pool.execute {
                runCatching {
                    net.socketFactory.createSocket().use { s: Socket ->
                        s.connect(InetSocketAddress(ip, 8000), 500); hits += ip
                    }
                }
            }
        }
        pool.shutdown()
        pool.awaitTermination(15, TimeUnit.SECONDS)
        return hits.toList().sortedBy { it.substringAfterLast('.').toIntOrNull() ?: 0 }
    }
}
