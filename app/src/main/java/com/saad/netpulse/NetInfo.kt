package com.saad.netpulse

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.telephony.CellInfo
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.CellIdentityNr
import android.telephony.CellSignalStrengthNr
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit

data class CellRow(
    val title: String, val plmn: String, val tech: String, val band: String, val registered: Boolean,
    val rsrp: Int?, val rsrq: Int?, val snr: Int?, val rssi: Int?, val pci: Int?,
    val ci: String, val enb: String, val tac: String, val chan: String, val bw: String, val freq: String,
    val sim: String = "", val mcc: String = "", val mnc: String = "", val ciRaw: Long = -1L,
    val tacRaw: Int = -1, val taM: Int? = null
)

data class WifiRow(val ssid: String, val bssid: String, val level: Int, val freq: Int, val chan: Int, val sec: String)

object NetInfo {
    fun has(ctx: Context, p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED
    fun hasLocation(ctx: Context) = has(ctx, Manifest.permission.ACCESS_FINE_LOCATION)
    fun hasPhone(ctx: Context) = has(ctx, Manifest.permission.READ_PHONE_STATE)

    private fun ok(i: Int): Int? = if (i == Int.MAX_VALUE || i == Int.MIN_VALUE) null else i

    fun opName(mcc: String, mnc: String): String = when ("$mcc-$mnc") {
        "470-01" -> "Grameenphone"
        "470-02" -> "Robi"
        "470-03" -> "Banglalink"
        "470-04" -> "Teletalk"
        "470-05" -> "Citycell"
        "470-07" -> "Airtel (Robi)"
        else -> ""
    }

    // band, downlink low MHz, N offset low, N high
    private val lte = listOf(
        arrayOf(1, 2110.0, 0, 599), arrayOf(2, 1930.0, 600, 1199), arrayOf(3, 1805.0, 1200, 1949),
        arrayOf(4, 2110.0, 1950, 2399), arrayOf(5, 869.0, 2400, 2649), arrayOf(7, 2620.0, 2750, 3449),
        arrayOf(8, 925.0, 3450, 3799), arrayOf(12, 729.0, 5010, 5179), arrayOf(13, 746.0, 5180, 5279),
        arrayOf(17, 734.0, 5730, 5849), arrayOf(18, 860.0, 5850, 5999), arrayOf(19, 875.0, 6000, 6149),
        arrayOf(20, 791.0, 6150, 6449), arrayOf(25, 1930.0, 8040, 8689), arrayOf(26, 859.0, 8690, 9039),
        arrayOf(28, 758.0, 9210, 9659), arrayOf(38, 2570.0, 37750, 38249), arrayOf(39, 1880.0, 38250, 38649),
        arrayOf(40, 2300.0, 38650, 39649), arrayOf(41, 2496.0, 39650, 41589), arrayOf(42, 3400.0, 41590, 43589),
        arrayOf(66, 2110.0, 66436, 67335), arrayOf(71, 617.0, 68586, 68935)
    )

    /** Returns (band number or 0, frequency MHz or 0.0) for an LTE EARFCN. */
    fun lteBand(earfcn: Int?): Pair<Int, Double> {
        if (earfcn == null) return 0 to 0.0
        for (b in lte) {
            val lo = b[2] as Int
            val hi = b[3] as Int
            if (earfcn in lo..hi) return (b[0] as Int) to ((b[1] as Double) + 0.1 * (earfcn - lo))
        }
        return 0 to 0.0
    }

    fun nrFreq(n: Int?): Double {
        if (n == null) return 0.0
        return when {
            n < 600000 -> 0.005 * n
            n < 2016667 -> 3000.0 + 0.015 * (n - 600000)
            else -> 24250.08 + 0.06 * (n - 2016667)
        }
    }

    fun quality(rsrp: Int?): String = when {
        rsrp == null -> "-"
        rsrp >= -80 -> L.t("Excellent", "চমৎকার")
        rsrp >= -90 -> L.t("Good", "ভালো")
        rsrp >= -100 -> L.t("Fair", "মোটামুটি")
        rsrp >= -110 -> L.t("Poor", "দুর্বল")
        else -> L.t("Very poor", "খুব দুর্বল")
    }

    fun netTypeName(t: Int): String = when (t) {
        TelephonyManager.NETWORK_TYPE_LTE -> "LTE"
        TelephonyManager.NETWORK_TYPE_NR -> "5G NR"
        TelephonyManager.NETWORK_TYPE_HSPAP -> "HSPA+"
        TelephonyManager.NETWORK_TYPE_HSPA, TelephonyManager.NETWORK_TYPE_HSDPA, TelephonyManager.NETWORK_TYPE_HSUPA -> "HSPA"
        TelephonyManager.NETWORK_TYPE_UMTS -> "UMTS 3G"
        TelephonyManager.NETWORK_TYPE_EDGE -> "EDGE"
        TelephonyManager.NETWORK_TYPE_GPRS -> "GPRS"
        TelephonyManager.NETWORK_TYPE_UNKNOWN -> "-"
        else -> "type $t"
    }

    @SuppressLint("MissingPermission", "NewApi")
    fun parseCells(list: List<CellInfo>, sim: String): List<CellRow> {
        val out = ArrayList<CellRow>()
        for (ci in list) {
            try {
                when (ci) {
                    is CellInfoLte -> {
                        val id = ci.cellIdentity
                        val ss = ci.cellSignalStrength
                        val mcc = id.mccString ?: ""
                        val mnc = id.mncString ?: ""
                        val earfcn = ok(id.earfcn)
                        val (band, f) = lteBand(earfcn)
                        val cid = ok(id.ci)
                        val bw = ok(id.bandwidth)
                        out.add(CellRow(
                            title = opName(mcc, mnc).ifEmpty { id.operatorAlphaLong?.toString() ?: "LTE" },
                            plmn = "$mcc $mnc", tech = "4G LTE", band = if (band > 0) "B$band" else "",
                            registered = ci.isRegistered,
                            rsrp = ok(ss.rsrp), rsrq = ok(ss.rsrq), snr = ok(ss.rssnr),
                            rssi = if (Build.VERSION.SDK_INT >= 29) ok(ss.rssi) else null,
                            pci = ok(id.pci), ci = cid?.toString() ?: "-",
                            enb = cid?.let { "${it shr 8}:${it and 255}" } ?: "-",
                            tac = ok(id.tac)?.toString() ?: "-", chan = earfcn?.toString() ?: "-",
                            bw = if (bw != null) "${bw / 1000} MHz" else "-",
                            freq = if (f > 0) String.format(Locale.US, "%.1f MHz", f) else "-",
                            sim = sim, mcc = mcc, mnc = mnc, ciRaw = cid?.toLong() ?: -1L,
                            tacRaw = ok(id.tac) ?: -1, taM = ok(ss.timingAdvance)?.let { (it * 78.12).toInt() }
                        ))
                    }
                    is CellInfoNr -> {
                        val id = ci.cellIdentity as CellIdentityNr
                        val ss = ci.cellSignalStrength as CellSignalStrengthNr
                        val mcc = id.mccString ?: ""
                        val mnc = id.mncString ?: ""
                        val n = ok(id.nrarfcn)
                        val f = nrFreq(n)
                        val bands = if (Build.VERSION.SDK_INT >= 30) id.bands.joinToString("/") { "n$it" } else ""
                        out.add(CellRow(
                            title = opName(mcc, mnc).ifEmpty { "5G NR" }, plmn = "$mcc $mnc", tech = "5G NR",
                            band = bands, registered = ci.isRegistered,
                            rsrp = ok(ss.ssRsrp), rsrq = ok(ss.ssRsrq), snr = ok(ss.ssSinr), rssi = null,
                            pci = ok(id.pci), ci = if (id.nci == Long.MAX_VALUE) "-" else id.nci.toString(),
                            enb = "-", tac = ok(id.tac)?.toString() ?: "-", chan = n?.toString() ?: "-",
                            bw = "-", freq = if (f > 0) String.format(Locale.US, "%.1f MHz", f) else "-",
                            sim = sim, mcc = mcc, mnc = mnc, ciRaw = if (id.nci == Long.MAX_VALUE) -1L else id.nci,
                            tacRaw = ok(id.tac) ?: -1
                        ))
                    }
                    is CellInfoWcdma -> {
                        val id = ci.cellIdentity
                        val ss = ci.cellSignalStrength
                        val mcc = id.mccString ?: ""
                        val mnc = id.mncString ?: ""
                        out.add(CellRow(
                            title = opName(mcc, mnc).ifEmpty { "3G" }, plmn = "$mcc $mnc", tech = "3G WCDMA",
                            band = "", registered = ci.isRegistered, rsrp = null, rsrq = null, snr = null,
                            rssi = ok(ss.dbm), pci = ok(id.psc), ci = ok(id.cid)?.toString() ?: "-", enb = "-",
                            tac = ok(id.lac)?.toString() ?: "-", chan = ok(id.uarfcn)?.toString() ?: "-",
                            bw = "-", freq = "-", sim = sim, mcc = mcc, mnc = mnc
                        ))
                    }
                    is CellInfoGsm -> {
                        val id = ci.cellIdentity
                        val ss = ci.cellSignalStrength
                        val mcc = id.mccString ?: ""
                        val mnc = id.mncString ?: ""
                        out.add(CellRow(
                            title = opName(mcc, mnc).ifEmpty { "2G" }, plmn = "$mcc $mnc", tech = "2G GSM",
                            band = "", registered = ci.isRegistered, rsrp = null, rsrq = null, snr = null,
                            rssi = ok(ss.dbm), pci = ok(id.bsic), ci = ok(id.cid)?.toString() ?: "-", enb = "-",
                            tac = ok(id.lac)?.toString() ?: "-", chan = ok(id.arfcn)?.toString() ?: "-",
                            bw = "-", freq = "-", sim = sim, mcc = mcc, mnc = mnc
                        ))
                    }
                }
            } catch (t: Throwable) {
            }
        }
        return out.sortedWith(compareByDescending<CellRow> { it.registered }.thenByDescending { it.rsrp ?: it.rssi ?: -999 })
    }

    @SuppressLint("MissingPermission", "NewApi")
    fun readCells(ctx: Context): List<CellRow> {
        if (!hasLocation(ctx)) return emptyList()
        val base = ctx.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return emptyList()
        val targets = ArrayList<Pair<String, TelephonyManager>>()
        try {
            if (hasPhone(ctx)) {
                val sm = ctx.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as SubscriptionManager
                for (s in sm.activeSubscriptionInfoList ?: emptyList()) {
                    targets.add("SIM${s.simSlotIndex + 1}" to base.createForSubscriptionId(s.subscriptionId))
                }
            }
        } catch (t: Throwable) {
        }
        if (targets.isEmpty()) targets.add("" to base)
        val out = ArrayList<CellRow>()
        for ((label, tm) in targets) {
            var list: List<CellInfo>? = null
            if (Build.VERSION.SDK_INT >= 29) {
                val latch = CountDownLatch(1)
                try {
                    tm.requestCellInfoUpdate(Executor { it.run() }, object : TelephonyManager.CellInfoCallback() {
                        override fun onCellInfo(cellInfo: MutableList<CellInfo>) { list = cellInfo; latch.countDown() }
                        override fun onError(errorCode: Int, detail: Throwable?) { latch.countDown() }
                    })
                    latch.await(1500, TimeUnit.MILLISECONDS)
                } catch (t: Throwable) {
                }
            }
            if (list == null) list = try { tm.allCellInfo } catch (t: Throwable) { null }
            out.addAll(parseCells(list ?: emptyList(), label))
        }
        return out
    }

    @SuppressLint("MissingPermission", "NewApi")
    fun sims(ctx: Context): List<String> {
        if (!hasPhone(ctx)) return emptyList()
        return try {
            val sm = ctx.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as SubscriptionManager
            (sm.activeSubscriptionInfoList ?: emptyList()).map {
                val plmn = if (Build.VERSION.SDK_INT >= 29) "${it.mccString}-${it.mncString}" else "${it.mcc}-${it.mnc}"
                "SIM${it.simSlotIndex + 1}: ${it.displayName} (${it.carrierName}) $plmn"
            }
        } catch (t: Throwable) {
            emptyList()
        }
    }

    @SuppressLint("MissingPermission")
    fun telephonyKv(ctx: Context): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        try {
            val tm = ctx.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            out.add(L.t("Operator", "অপারেটর") to tm.networkOperatorName.orEmpty())
            if (hasPhone(ctx)) {
                out.add(L.t("Data network", "ডেটা নেটওয়ার্ক") to netTypeName(tm.dataNetworkType))
            }
            out.add(L.t("Roaming", "রোমিং") to tm.isNetworkRoaming.toString())
            if (Build.VERSION.SDK_INT >= 28) {
                val lvl = tm.signalStrength?.level
                if (lvl != null) out.add(L.t("Signal level", "সিগন্যাল লেভেল") to "$lvl / 4")
            }
        } catch (t: Throwable) {
        }
        return out
    }

    @Suppress("DEPRECATION")
    fun signalPercent(ctx: Context): Int? = try {
        if (FullTest.link(ctx).kind == "Wi-Fi") {
            val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val r = wm.connectionInfo?.rssi ?: -127
            if (r <= -127) null else WifiManager.calculateSignalLevel(r, 101)
        } else if (Build.VERSION.SDK_INT >= 28) {
            val tm = ctx.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            tm.signalStrength?.level?.let { it * 25 }
        } else null
    } catch (t: Throwable) {
        null
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission", "NewApi")
    fun wifiKv(ctx: Context): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        try {
            val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            if (!wm.isWifiEnabled) return listOf("Wi-Fi" to L.t("Off", "বন্ধ"))
            val i = wm.connectionInfo ?: return out
            val f = i.frequency
            val ch = when {
                f in 2400..2500 -> (f - 2407) / 5
                f in 5000..5900 -> (f - 5000) / 5
                f >= 5925 -> (f - 5950) / 5
                else -> 0
            }
            val band = when { f < 3000 -> "2.4 GHz"; f < 5900 -> "5 GHz"; else -> "6 GHz" }
            out.add("SSID" to i.ssid.orEmpty().trim('"'))
            out.add("BSSID" to i.bssid.orEmpty())
            out.add("RSSI" to "${i.rssi} dBm")
            out.add(L.t("Link speed", "লিংক স্পিড") to "${i.linkSpeed} Mbps")
            if (Build.VERSION.SDK_INT >= 29) {
                out.add("TX / RX" to "${i.txLinkSpeedMbps} / ${i.rxLinkSpeedMbps} Mbps")
            }
            out.add(L.t("Frequency", "ফ্রিকোয়েন্সি") to "$f MHz ($band)")
            out.add(L.t("Channel", "চ্যানেল") to ch.toString())
            if (Build.VERSION.SDK_INT >= 30) {
                val std = when (i.wifiStandard) {
                    4 -> "Wi-Fi 4 (802.11n)"; 5 -> "Wi-Fi 5 (802.11ac)"; 6 -> "Wi-Fi 6 (802.11ax)"
                    7 -> "Wi-Fi 7 (802.11be)"; 1 -> "Legacy (a/b/g)"; else -> "?"
                }
                out.add(L.t("Standard", "স্ট্যান্ডার্ড") to std)
            }
            if (i.ssid == "<unknown ssid>" && !hasLocation(ctx)) {
                out.add("!" to L.t("Allow Location permission to see SSID", "SSID দেখতে Location permission দিন"))
            }
        } catch (t: Throwable) {
        }
        return out
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    fun wifiScan(ctx: Context): List<WifiRow> {
        if (!hasLocation(ctx)) return emptyList()
        return try {
            val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            wm.scanResults.sortedByDescending { it.level }.map {
                val f = it.frequency
                val ch = when {
                    f in 2400..2500 -> (f - 2407) / 5
                    f in 5000..5900 -> (f - 5000) / 5
                    else -> (f - 5950) / 5
                }
                WifiRow(it.SSID.ifEmpty { "(hidden)" }, it.BSSID, it.level, f, ch,
                    when {
                        it.capabilities.contains("WPA3") || it.capabilities.contains("SAE") -> "WPA3"
                        it.capabilities.contains("WPA2") -> "WPA2"
                        it.capabilities.contains("WPA") -> "WPA"
                        it.capabilities.contains("WEP") -> "WEP"
                        else -> "Open"
                    })
            }
        } catch (t: Throwable) {
            emptyList()
        }
    }

    fun connKv(ctx: Context): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        try {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val n = cm.activeNetwork ?: return listOf(L.t("Status", "অবস্থা") to L.t("Not connected", "সংযোগ নেই"))
            val c = cm.getNetworkCapabilities(n)
            val lp = cm.getLinkProperties(n)
            if (c != null) {
                val t = ArrayList<String>()
                if (c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) t.add("Wi-Fi")
                if (c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) t.add("Mobile")
                if (c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) t.add("VPN")
                if (c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) t.add("Ethernet")
                out.add(L.t("Transport", "ট্রান্সপোর্ট") to t.joinToString(" + "))
                out.add(L.t("Internet validated", "ইন্টারনেট যাচাই") to
                    c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED).toString())
                out.add(L.t("Metered", "মিটারড") to
                    (!c.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)).toString())
                out.add(L.t("Est. down / up", "আনুমানিক ডাউন / আপ") to
                    "${c.linkDownstreamBandwidthKbps / 1000} / ${c.linkUpstreamBandwidthKbps / 1000} Mbps")
            }
            if (lp != null) {
                out.add(L.t("Interface", "ইন্টারফেস") to lp.interfaceName.orEmpty())
                lp.linkAddresses.forEach { out.add("IP" to (it.address.hostAddress ?: "")) }
                lp.routes.firstOrNull { it.isDefaultRoute && it.gateway != null }?.let {
                    out.add(L.t("Gateway", "গেটওয়ে") to (it.gateway?.hostAddress ?: ""))
                }
                lp.dnsServers.forEach { out.add("DNS" to (it.hostAddress ?: "")) }
                if (Build.VERSION.SDK_INT >= 29 && lp.mtu > 0) out.add("MTU" to lp.mtu.toString())
                if (Build.VERSION.SDK_INT >= 28) {
                    out.add("Private DNS" to if (lp.isPrivateDnsActive) (lp.privateDnsServerName ?: "auto") else "off")
                }
            }
        } catch (t: Throwable) {
        }
        return out
    }
}
