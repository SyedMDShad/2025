package com.shad.photosearch

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.system.Os
import android.system.OsConstants
import android.system.StructTimeval
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface

/** The phone's own local networks: Wi-Fi, its hotspot, a USB cable. Every connection is tied to one of them, so it goes past a VPN and never over the SIM. */
object Lan {
    /** for the way beside the VPN */
    @Volatile var app: android.content.Context? = null
    class Net(val name: String, val index: Int, val me: Inet4Address, val bits: Int) { val ip: String get() = me.hostAddress ?: ""
        val word get() = when { name.startsWith("swlan") || name.startsWith("ap") || name.startsWith("softap") || name.startsWith("wlan") && name != "wlan0" -> "This phone's hotspot"; name.startsWith("wlan") -> "Wi-Fi"; name.startsWith("rndis") || name.startsWith("usb") || name.startsWith("ncm") -> "USB cable"; name.startsWith("bt") -> "Bluetooth"; name.startsWith("eth") -> "Network cable"; else -> "Local network" } }
    private const val SO_BINDTOIFINDEX = 62
    fun local(name: String) = listOf("tun", "ppp", "rmnet", "ccmni", "dummy", "ipsec", "wg", "v4-", "clat", "lo", "p2p", "ifb", "seth", "pdp").none { name.lowercase().startsWith(it) }
    private fun all() = try { NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp } } catch (_: Exception) { emptyList() }
    /** only for the build's own tests: no network at all */
    @Volatile internal var off = false
    fun nets(): List<Net> = if (off) emptyList() else all().filter { !it.isLoopback && local(it.name) }.flatMap { ni -> try { ni.interfaceAddresses.filter { it.address is Inet4Address && !it.address.isLinkLocalAddress && it.networkPrefixLength in 8..30 }.map { Net(ni.name, ni.index, it.address as Inet4Address, it.networkPrefixLength.toInt()) } } catch (_: Exception) { emptyList() } }.distinctBy { it.ip }
    fun vpn() = all().any { it.name.startsWith("tun") || it.name.startsWith("wg") || it.name.startsWith("ppp") }

    private class Wire(private val fd: java.io.FileDescriptor) : Pipe { private var shut = false; override val input = FileInputStream(fd); override val output = FileOutputStream(fd)
        @Synchronized override fun close() { if (shut) return; shut = true; try { Os.shutdown(fd, OsConstants.SHUT_RDWR) } catch (_: Exception) { }; try { Os.close(fd) } catch (_: Exception) { } } }
    /** through the Wi-Fi itself, where the VPN lets apps do that */
    private fun beside(fd: java.io.FileDescriptor, index: Int) { try { val name = NetworkInterface.getByIndex(index)?.name ?: return; val cm = app?.getSystemService(android.net.ConnectivityManager::class.java) ?: return; @Suppress("DEPRECATION") cm.allNetworks.firstOrNull { cm.getLinkProperties(it)?.interfaceName == name }?.bindSocket(fd) } catch (_: Exception) { } }
    private fun socket(index: Int, call: Boolean = false): java.io.FileDescriptor { val fd = Os.socket(OsConstants.AF_INET6, OsConstants.SOCK_STREAM, 0); try { Os.setsockoptInt(fd, OsConstants.SOL_SOCKET, SO_BINDTOIFINDEX, index) } catch (_: Exception) { if (call) beside(fd, index) /* some phones refuse this with a VPN on. A gate works without it, since answers go back the way they came; so does a call to a phone on this phone's hotspot. */ }; return fd }
    /** only a device of the same network may come in */
    private fun near(n: Net, c: java.io.FileDescriptor): Boolean = try { val b = (Os.getpeername(c) as InetSocketAddress).address.address.takeLast(4); val m = n.me.address.toList(); (0 until n.bits).all { i -> (b[i / 8].toInt() shr (7 - i % 8)) and 1 == (m[i / 8].toInt() shr (7 - i % 8)) and 1 } } catch (_: Exception) { false }
    private fun waits(fd: java.io.FileDescriptor, read: Long, write: Long) { Os.setsockoptTimeval(fd, OsConstants.SOL_SOCKET, OsConstants.SO_RCVTIMEO, StructTimeval.fromMillis(read)); Os.setsockoptTimeval(fd, OsConstants.SOL_SOCKET, OsConstants.SO_SNDTIMEO, StructTimeval.fromMillis(write)) }
    fun dial(n: Net, host: String, port: Int, ms: Long, wait: Long = 90_000): Pipe { val fd = socket(n.index, true); try { waits(fd, ms, ms); Os.bind(fd, n.me, 0); Os.connect(fd, InetAddress.getByName(host), port); waits(fd, wait, wait); Os.setsockoptInt(fd, OsConstants.IPPROTO_TCP, OsConstants.TCP_NODELAY, 1); return Wire(fd) } catch (e: Exception) { try { Os.close(fd) } catch (_: Exception) { }; throw e } }

    /** Listens on one of the networks and nowhere else. */
    class Gate(val net: Net, private val round: Door, ports: IntRange = 8765..8775, only: Boolean = false) { val port: Int; private val fd = socket(net.index); @Volatile private var open = true
        val link get() = "http://${net.ip}:$port/"
        init { var got = 0; try { Os.setsockoptInt(fd, OsConstants.SOL_SOCKET, OsConstants.SO_REUSEADDR, 1); for (p in ports) try { Os.bind(fd, net.me, p); got = p; break } catch (_: Exception) { }; if (got == 0 && only) throw IOException("taken"); if (got == 0) { Os.bind(fd, net.me, 0); got = (Os.getsockname(fd) as InetSocketAddress).port }; Os.listen(fd, 32); waits(fd, 1000, 1000) } catch (e: Exception) { try { Os.close(fd) } catch (_: Exception) { }; throw e }; port = got
            Thread { while (open && !round.over) { val c = try { Os.accept(fd, null as InetSocketAddress?) } catch (e: android.system.ErrnoException) { if (e.errno == OsConstants.EAGAIN || e.errno == OsConstants.EINTR || e.errno == OsConstants.ECONNABORTED) continue else break } catch (_: Exception) { break }
                if (!near(net, c)) { try { Os.close(c) } catch (_: Exception) { }; continue }; try { waits(c, 20_000, 60_000); Thread { round.serve(Wire(c)) }.start() } catch (_: Throwable) { try { Os.close(c) } catch (_: Exception) { } } }; open = false; try { Os.close(fd) } catch (_: Exception) { } }.start() }
        val alive get() = open
        fun close() { open = false } }

    // ── phones that wait for files ──
    const val DROP = 47801
    class Peer(val name: String, val host: String, val net: Net)
    /** Asks every address near this phone, the same way SYED Drop answers it. */
    fun peers(found: (Peer) -> Unit) { val jobs = ArrayList<Pair<Net, String>>(); for (n in nets()) { val p = n.ip.substringBeforeLast('.'); for (k in 1..254) { val h = "$p.$k"; if (h != n.ip) jobs += n to h } }
        val next = java.util.concurrent.atomic.AtomicInteger(); val l = List(48) { Thread { while (true) { val j = jobs.getOrNull(next.getAndIncrement()) ?: break; hello(j.first, j.second)?.let { found(Peer(it, j.second, j.first)) } } }.apply { start() } }; l.forEach { it.join() } }
    private fun hello(n: Net, h: String): String? { var p: Pipe? = null; return try { p = dial(n, h, DROP, 450, 2500); p.output.write("GET /hello HTTP/1.1\r\nHost: $h\r\nConnection: close\r\n\r\n".toByteArray()); val i = BufferedInputStream(p.input); if (Round.line(i)?.contains(" 200") != true) null else { Round.headers(i); val j = JSONObject(i.readBytes().take(4000).toByteArray().toString(Charsets.UTF_8)); if (j.optString("app") == "SyedPlus") j.optString("name", h).take(60).ifEmpty { h } else null } } catch (_: Exception) { null } finally { p?.close() } }
}

fun qr(t: String, size: Int): Bitmap { val m = com.google.zxing.qrcode.QRCodeWriter().encode(t, com.google.zxing.BarcodeFormat.QR_CODE, size, size, mapOf(com.google.zxing.EncodeHintType.MARGIN to 2)); val p = IntArray(size * size) { if (m[it % size, it / size]) Color.BLACK else Color.WHITE }; return Bitmap.createBitmap(p, size, size, Bitmap.Config.ARGB_8888) }
