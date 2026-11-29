package com.saad.netpulse

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.telephony.SubscriptionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Locale

/** Which link is carrying traffic: "Wi-Fi: name" or "SIM2 · Airtel", plus VPN flag and a short kind. */
data class LinkInfo(val label: String, val kind: String, val vpn: Boolean)

object FullTest {
    @SuppressLint("MissingPermission", "NewApi")
    @Suppress("DEPRECATION")
    fun link(ctx: Context): LinkInfo {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        var vpn = false
        var wifi = false
        var cell = false
        try {
            for (n in cm.allNetworks) {
                val c = cm.getNetworkCapabilities(n) ?: continue
                if (c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) vpn = true
                else if (c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                    if (c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) wifi = true
                    if (c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) cell = true
                }
            }
        } catch (t: Throwable) {
        }
        if (wifi) {
            val ssid = try {
                val w = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                w.connectionInfo?.ssid?.trim('"') ?: ""
            } catch (t: Throwable) { "" }
            val name = if (ssid.isEmpty() || ssid == "<unknown ssid>") "" else ssid
            return LinkInfo("Wi-Fi" + if (name.isNotEmpty()) ": $name" else "", "Wi-Fi", vpn)
        }
        if (cell) {
            var label = "Mobile"
            try {
                val sm = ctx.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as SubscriptionManager
                val id = SubscriptionManager.getDefaultDataSubscriptionId()
                val info = sm.getActiveSubscriptionInfo(id)
                if (info != null) label = "SIM${info.simSlotIndex + 1} · ${info.displayName}"
            } catch (t: Throwable) {
            }
            return LinkInfo(label, "Mobile", vpn)
        }
        return LinkInfo("Offline", "Offline", vpn)
    }

    class IpInfo(val ip: String, val isp: String, val loc: String, val link: LinkInfo, val extra: List<Pair<String, String>> = emptyList())

    /** Public IP, ISP, country/city, VPN flag and the active link. Used by the standalone IP card and the full test. */
    fun ipInfo(ctx: Context): IpInfo {
        var ip = ""
        var isp = ""
        var loc = ""
        val extra = ArrayList<Pair<String, String>>()
        val j = NetTools.httpGet("https://ipinfo.io/json", 8000)
        try {
            if (j != null) {
                val o = JSONObject(j)
                for (k in o.keys()) if (k != "readme") extra.add(k to o.optString(k))
                ip = o.optString("ip")
                isp = o.optString("org")
                loc = listOf(o.optString("city"), o.optString("region"), o.optString("country")).filter { it.isNotEmpty() }.joinToString(", ")
            }
        } catch (t: Throwable) {
        }
        if (ip.isEmpty()) {
            val t = NetTools.httpGet("https://www.cloudflare.com/cdn-cgi/trace", 6000) ?: ""
            ip = Regex("ip=(\\S+)").find(t)?.groupValues?.get(1) ?: ""
            loc = Regex("loc=(\\S+)").find(t)?.groupValues?.get(1) ?: ""
        }
        return IpInfo(ip, isp, loc, link(ctx), extra)
    }

    class Cfg(val dur: Int, val streams: Int, val capBytes: Long, val pingN: Int, val hops: Int)

    fun cfg(ctx: Context) = Cfg(
        Prefs.i(ctx, "dur", 10), Prefs.i(ctx, "streams", 4), Prefs.i(ctx, "capMb", 0) * 1_000_000L,
        Prefs.i(ctx, "pingN", 5), Prefs.i(ctx, "hops", 24)
    )

    /**
     * Runs every tool in order and returns the saved-ready record.
     * step(text) reports progress; liveDown/liveUp report Mbps and bytes used so far.
     */
    suspend fun runAll(
        ctx: Context, step: (String) -> Unit, done: (String) -> Unit,
        liveDown: (Double, Long) -> Unit, liveUp: (Double, Long) -> Unit, pingOut: (Int) -> Unit,
        svcOut: (List<NetTools.SvcResult>) -> Unit = {}
    ): SpeedRow = withContext(Dispatchers.IO) {
        val c = cfg(ctx)
        step(L.t("Finding IP and location…", "IP ও লোকেশন খোঁজা হচ্ছে…"))
        val info = ipInfo(ctx)
        val ip = info.ip
        val isp = info.isp
        val loc = info.loc
        val lk = info.link
        done("IP $ip · $loc · ${if (lk.vpn) "VPN" else "No VPN"} · ${lk.label}")

        step(L.t("Latency, jitter, loss…", "ল্যাটেন্সি, জিটার, লস…"))
        val rtt = ArrayList<Long>()
        for (i in 1..8) {
            val t0 = System.nanoTime()
            try {
                Socket().use { it.connect(InetSocketAddress("1.1.1.1", 443), 2500) }
                rtt.add((System.nanoTime() - t0) / 1_000_000)
            } catch (t: Throwable) {
            }
            Thread.sleep(120)
        }
        val ping = if (rtt.isEmpty()) 0 else rtt.average().toInt()
        val jitter = if (rtt.size < 2) 0 else rtt.zipWithNext { a, b -> Math.abs(a - b) }.average().toInt()
        val loss = (8 - rtt.size) * 100 / 8
        pingOut(ping)
        done("TCP $ping ms · jitter $jitter ms · loss $loss%")

        step("Ping (ICMP)…")
        val (icmp, icmpLoss) = NetTools.pingStats("8.8.8.8", c.pingN)
        done(if (icmp > 0) "ICMP $icmp ms · loss $icmpLoss%" else "ICMP blocked / no reply")

        step("DNS…")
        val t0 = System.nanoTime()
        var dnsMs = -1
        try {
            InetAddress.getAllByName("www.cloudflare.com")
            dnsMs = ((System.nanoTime() - t0) / 1_000_000).toInt()
        } catch (t: Throwable) {
        }
        done("DNS ${if (dnsMs >= 0) "$dnsMs ms" else "failed"}")

        step("Traceroute…")
        var hops = 0
        try {
            NetTools.traceroute("google.com", minOf(c.hops, 15)) { line -> if (Regex("^\\s*\\d+\\s").containsMatchIn(line)) hops++ }
        } catch (t: Throwable) {
        }
        done("Traceroute $hops hops")

        step(L.t("Checking Facebook, YouTube, …", "Facebook, YouTube ইত্যাদি চেক…"))
        val res = try {
            coroutineScope { services.map { (n, h) -> async { NetTools.checkService(n, h) } }.awaitAll() }
        } catch (t: Throwable) { emptyList() }
        svcOut(res)
        val ok = res.count { it.http >= 0 }
        val slow = res.filter { it.http > 1500 || it.http < 0 }.joinToString(",") { it.name }
        val svc = "$ok/${res.size}" + if (slow.isNotEmpty()) " · $slow" else ""
        done("Services $svc")

        step(L.t("Choosing best server…", "সেরা সার্ভার বাছাই…"))
        val src = Servers.pick(Prefs.s(ctx, "srv", "auto"))
        done("Server: ${src.name}")
        step(L.t("Testing download…", "ডাউনলোড টেস্ট…"))
        var used = 0L
        var lastPost = 0L
        Servers.lastErr = ""
        val d = NetTools.download(src, c.dur, c.streams, c.capBytes) { mbps, b ->
            val now = System.nanoTime()
            if (now - lastPost > 200_000_000L) { lastPost = now; liveDown(mbps, b) }
            used = b
        }
        liveDown(d, used)
        val base = used
        done(if (d > 0) "↓ ${fmtMbps(d)}" else "↓ failed ${Servers.lastErr}")

        step(L.t("Testing upload…", "আপলোড টেস্ট…"))
        var upBytes = 0L
        val u = NetTools.upload(c.dur, c.streams, c.capBytes) { mbps, b ->
            val now = System.nanoTime()
            if (now - lastPost > 200_000_000L) { lastPost = now; liveUp(mbps, base + b) }
            upBytes = b
        }
        liveUp(u, base + upBytes)
        done("↑ ${fmtMbps(u)}")

        val gen = try { NetInfo.readCells(ctx).firstOrNull { it.registered }?.tech ?: "" } catch (t: Throwable) { "" }
        SpeedRow(
            System.currentTimeMillis(), d, u, ping, base + upBytes, lk.kind, 0, ip, isp, loc, lk.vpn, lk.label,
            jitter, loss, maxOf(dnsMs, 0), hops, svc, if (lk.kind == "Mobile") gen else ""
        )
    }
}
