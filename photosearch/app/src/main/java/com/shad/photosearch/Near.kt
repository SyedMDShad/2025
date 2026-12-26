package com.shad.photosearch

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import android.system.StructTimeval
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicLong

// ───────────── The transfer itself, without anything of the phone, so every build can try it for real ─────────────

/** One file on its way. It counts as arrived only after the other side sent back the right check sum. */
class Give(val i: Int, val file: File, val name: String) {
    val size = file.length(); val time = file.lastModified(); val sums = HashMap<Int, ByteArray>()
    @Volatile var state = WAIT; @Volatile var out = 0L; @Volatile var why = ""
    fun same() = file.isFile && file.length() == size && file.lastModified() == time
    companion object { const val WAIT = 0; const val ARRIVED = 1; /** given to the other browser's own download, which sends no check */ const val HANDED = 2; const val FAILED = 3 }
}

interface Pipe { val input: InputStream; val output: OutputStream; fun close() }

/** Somebody on this phone who answers the connections of a [Lan.Gate]; what sending and receiving have in common. */
abstract class Door { val moved = AtomicLong(); @Volatile var lastAt = System.currentTimeMillis(); @Volatile var end: String? = null; val over get() = end != null; private val pipes = HashSet<Pipe>()
    fun close(why: String) { synchronized(this) { if (end != null) return; end = why }; val l = synchronized(pipes) { pipes.toList() }; if (l.isNotEmpty()) Thread { l.forEach { try { it.close() } catch (_: Exception) { } } }.start() }
    protected fun <T> held(p: Pipe, work: () -> T): T { synchronized(pipes) { pipes += p }; try { if (over) throw IOException("closed"); return work() } finally { synchronized(pipes) { pipes -= p }; try { p.close() } catch (_: Exception) { } } }
    fun serve(p: Pipe) { try { held(p) { answer(BufferedInputStream(p.input), p.output) } } catch (_: Exception) { } }
    protected abstract fun answer(i: InputStream, o: OutputStream)
    protected fun head(o: OutputStream, code: Int, type: String, len: Long, extra: String = "") = o.write("HTTP/1.1 $code ${if (code < 300) "OK" else "No"}\r\nContent-Type: $type\r\nContent-Length: $len\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nReferrer-Policy: no-referrer\r\n${extra}Connection: close\r\n\r\n".toByteArray())
    protected fun say(o: OutputStream, code: Int, t: String, type: String = "text/plain; charset=utf-8") { val b = t.toByteArray(); head(o, code, type, b.size.toLong()); o.write(b); o.flush() }
    protected fun count(n: Int) { if (over) throw IOException("closed"); moved.addAndGet(n.toLong()); lastAt = System.currentTimeMillis() }
}

/** A set of chosen files that is offered to one other device until it is done, cancelled or left alone. */
class Round(files: List<File>, val from: String, private val page: () -> ByteArray, val code: String = newCode()) : Door() {
    val gives: List<Give>; val bytes: Long; @Volatile var visitors = 0; private var wrong = 0; @Volatile var pushing = false
    init { val used = HashSet<String>(); gives = files.mapIndexed { i, f -> var nm = f.name; var k = 1; while (!used.add(nm.lowercase())) { nm = f.nameWithoutExtension + " ($k)" + (if (f.extension.isEmpty()) "" else "." + f.extension); k++ }; Give(i, f, nm) }; bytes = gives.sumOf { it.size } }
    val done get() = gives.count { it.state == Give.ARRIVED || it.state == Give.HANDED }
    val sent get() = gives.sumOf { if (it.state == Give.ARRIVED || it.state == Give.HANDED) it.size else minOf(it.out, it.size) }
    val checked get() = gives.isNotEmpty() && gives.all { it.state == Give.ARRIVED }

    // ── the other device takes the files itself, with any browser ──
    override fun answer(i: InputStream, o: OutputStream) {
        val first = (line(i) ?: return).split(" "); if (first.size < 2) return; val h = headers(i); val way = first[0]
        val path = first[1].substringBefore('?'); val q = query(first[1])
        if (path == "/" && way == "GET") { val b = page(); head(o, 200, "text/html; charset=utf-8", b.size.toLong()); o.write(b); o.flush(); return }
        val k = q["k"] ?: ""
        if (!MessageDigest.isEqual(k.toByteArray(), code.toByteArray())) { if (k.isNotEmpty() && synchronized(this) { ++wrong } >= 12) close("Closed, because a wrong code was tried too often"); say(o, 403, "That code is not right"); return }
        lastAt = System.currentTimeMillis(); val part = path.split('/'); val g = part.getOrNull(2)?.toIntOrNull()?.let { gives.getOrNull(it) }
        when {
            path == "/list" -> { visitors++; val a = JSONArray(); for (x in gives) a.put(JSONObject().put("i", x.i).put("name", x.name).put("size", x.size).put("type", type(x.name)).put("state", if (x.state == Give.ARRIVED) 1 else 0)); say(o, 200, JSONObject().put("from", from).put("piece", PIECE).put("files", a).toString(), "application/json; charset=utf-8") }
            g == null -> say(o, 404, "Not found")
            !g.same() -> { if (g.state != Give.ARRIVED) { g.state = Give.FAILED; g.why = "changed or gone since it was chosen" }; say(o, 409, "This file changed or is gone on the other phone") }
            part[1] == "p" && way == "GET" -> { val c = q["c"]?.toIntOrNull() ?: -1; val at = c.toLong() * PIECE; if (c < 0 || (at >= g.size && c > 0)) { say(o, 404, "Not found"); return }
                val b = ByteArray(minOf(PIECE.toLong(), g.size - at).toInt()); RandomAccessFile(g.file, "r").use { it.seek(at); it.readFully(b) }; val s = sha(b)
                head(o, 200, "application/octet-stream", b.size.toLong(), "X-Sum: ${hex(s)}\r\n"); var n = 0; while (n < b.size) { val m = minOf(65536, b.size - n); o.write(b, n, m); n += m; count(m) }; o.flush()
                synchronized(g) { if (g.sums.put(c, s) == null) g.out += b.size } }
            part[1] == "ok" && way == "POST" -> { val all = MessageDigest.getInstance("SHA-256"); val n = maxOf(1L, (g.size + PIECE - 1) / PIECE).toInt(); val full = synchronized(g) { (0 until n).all { c -> g.sums[c]?.let { all.update(it); true } ?: false } }
                if (full && q["sum"] == hex(all.digest())) { g.state = Give.ARRIVED; g.why = ""; say(o, 200, "ok") } else say(o, 409, "The check did not match, take it again") }
            part[1] == "d" -> { val tag = "\"${g.size}-${g.time}\""; var a = 0L; var z = g.size - 1; var some = false; val r = h["range"]
                if (r != null && r.startsWith("bytes=") && ',' !in r && (h["if-range"] ?: tag) == tag) { val x = r.substring(6).split('-'); val s = x[0].toLongOrNull(); val e = x.getOrNull(1)?.toLongOrNull(); if (s != null) { a = s; if (e != null) z = minOf(z, e) } else if (e != null) a = maxOf(0L, g.size - e); some = true }
                if (some && (a > z || a >= g.size)) { head(o, 416, "text/plain", 0, "Content-Range: bytes */${g.size}\r\n"); o.flush(); return }
                head(o, if (some) 206 else 200, "application/octet-stream", z - a + 1, "Accept-Ranges: bytes\r\nETag: $tag\r\n" + (if (some) "Content-Range: bytes $a-$z/${g.size}\r\n" else "") + "Content-Disposition: attachment; filename*=UTF-8''${enc(g.name)}\r\n"); if (way == "HEAD") { o.flush(); return }
                RandomAccessFile(g.file, "r").use { f -> f.seek(a); val b = ByteArray(65536); var left = z - a + 1; while (left > 0) { val n = f.read(b, 0, minOf(b.size.toLong(), left).toInt()); if (n < 0) throw IOException("short"); o.write(b, 0, n); left -= n; count(n); g.out = maxOf(g.out, z + 1 - left) } }; o.flush()
                if (z == g.size - 1 && g.state != Give.ARRIVED) g.state = Give.HANDED }
            else -> say(o, 404, "Not found") } }

    // ── a phone with SYED Drop or SyedPlus: it takes one file after the other and answers with the SHA-256 of what it wrote ──
    /** [dial] opens a new connection. A file that broke off is sent again; the ones that arrived are not. */
    fun push(dial: () -> Pipe, host: String, me: String, id: String, pause: Long = 2000) { pushing = true; var accepted = false; val per = 5
        try { for (g in gives) { if (over) return; if (g.state == Give.ARRIVED) continue; var n = 0
            while (!over && g.state != Give.ARRIVED) { n++
                val r = try { if (!g.same()) { g.why = "changed or gone since it was chosen"; break }; one(dial, host, me, id, g) { accepted = true } } catch (e: Exception) { if (over) return; Answer(0, if (e is Refused) e.message!! else "the connection broke") }
                when (r.code) { 200 -> { accepted = true; if (r.text == "same") { g.state = Give.ARRIVED; g.why = "" } else g.why = "the copy was not the same" }
                    403 -> { fail("The other phone did not accept. It asks there with a notification"); return }
                    507 -> { fail("The other phone has not enough space"); return }
                    else -> { g.why = r.text; if (!accepted && r.text == "the connection broke") { fail("The other phone did not accept, or it closed the connection"); return } } }
                if (g.state == Give.ARRIVED) break; if (n >= per) { if (r.code == 0) { fail(if (r.text == "the connection broke") "The connection broke and did not come back" else r.text); return }; break }
                g.out = 0; Thread.sleep(pause * n) }
            if (g.state != Give.ARRIVED) g.state = Give.FAILED }
            close(if (done == gives.size) "done" else "") } finally { pushing = false; lastAt = System.currentTimeMillis() } }
    /** The owner's own computer takes the files, on several lines at once: a big file goes in pieces, small ones side by side. Nothing is written over there.
     *  [find] gives the way to it and is asked again when the connection broke: the pieces that arrived stay, only the broken one goes again. It waits [patience] for a network that is gone.
     *  A file counts as ARRIVED only when the computer's copy has the same SHA-256; HANDED means that it has the right size but no proof came (an old app there). */
    fun haul(to: String, find: () -> MacTalk?, dir: String, lines: Int = LINES, patience: Long = 180_000, pause: Long = 700, big: Int = BIG) { pushing = true; mac = to
        try { val lock = Any(); var way: MacTalk? = find(); if (way == null) { fail("$to was not found"); return }
            /** the way, looked for again after [broken] failed; null = it did not come back in time */
            fun road(broken: MacTalk?): MacTalk? { if (broken == null || way !== broken) way?.let { return it }
                synchronized(lock) { if (way !== broken) way?.let { return it }; val end = System.currentTimeMillis() + patience; waiting = true
                    try { while (!over) { find()?.let { way = it; return it }; if (System.currentTimeMillis() > end) break; Thread.sleep(pause * 2) } } finally { waiting = false }; return null } }
            val first = way!!; val used = first.folder(dir).mapTo(HashSet()) { it.name.lowercase() }; val pieces = first.pieces()
            class Trip(val g: Give, val name: String) { val job = java.util.UUID.randomUUID().toString(); val sum = HashMap<Long, Long>(); val left = java.util.concurrent.atomic.AtomicInteger(); var print = ""; @Volatile var there = name }
            val trips = gives.filter { it.state != Give.ARRIVED }.map { g -> var nm = Inbox.clean(g.name); var k = 1; val b = nm.substringBeforeLast('.'); val e = if ('.' in nm) "." + nm.substringAfterLast('.') else ""; while (!used.add(nm.lowercase())) nm = "$b (${k++})$e"; g.out = 0; Trip(g, nm) }
            fun lose(t: Trip, why: String) { t.g.why = why; t.g.state = Give.FAILED }
            /** one errand until it is done, refused, or the way is gone; what a broken try had counted is taken back */
            fun <T> keep(t: Trip, work: (MacTalk, (Int) -> Unit) -> T): T? { var bad: MacTalk? = null; var n = 0
                while (!over && t.g.state != Give.FAILED) { if (!t.g.same()) { lose(t, "changed or gone since it was chosen"); return null }
                    val w = road(bad) ?: run { if (!over) { lose(t, "the connection broke and did not come back"); fail("The connection to $to broke and did not come back") }; return null }; var c = 0L
                    try { return work(w) { k -> count(k); c += k; synchronized(t.g) { t.g.out += k } } } catch (x: Exception) { synchronized(t.g) { t.g.out -= c }; moved.addAndGet(-c); if (over) return null
                        if (x is MacTalk.No && (x.code in 400..499 || x.code == 507)) { lose(t, if (x.code == 507) "$to has not enough space" else x.message!!); return null }
                        if (++n >= 12) { lose(t, if (x is MacTalk.No) x.message!! else "the connection broke"); return null }; bad = if (x is MacTalk.No) null else w; if (x is MacTalk.No) Thread.sleep(pause * n) } }
                return null }
            fun piece(t: Trip, at: Long, len: Long) = keep(t) { w, m -> if (!w.piece(t.g.file, dir, t.name, t.job, t.g.size, at, len, m)) throw IOException("the copy was not the same"); true } == true
            /** the last piece is there: the computer puts the file together and says what it has */
            fun close(t: Trip) { for (k in 1..6) { val r = keep(t) { w, _ -> w.end(t.job) } ?: return; val miss = r.optJSONArray("missing")
                if (miss == null) { if (r.optLong("size", -1) == t.g.size) { t.there = r.optString("name", t.name); t.g.state = Give.ARRIVED; t.g.why = "" } else lose(t, r.optString("error").ifEmpty { "did not arrive whole" }); return }
                synchronized(t.g) { t.g.out = 0 }   // the app there was closed meanwhile and forgot some of it
                for (q in 0 until miss.length()) { var at = miss.getJSONArray(q).getLong(0); var len = miss.getJSONArray(q).getLong(1); if (len < 0) len = t.g.size - at; synchronized(t.g) { t.g.out = maxOf(0, t.g.size - len) }; while (len > 0) { val z = minOf(len, big.toLong()); if (!piece(t, at, z)) return; at += z; len -= z } } }
                lose(t, "did not arrive whole") }
            fun whole(t: Trip) { val r = keep(t) { w, m ->
                // an answer that got lost: the file may be there already, then it must not go twice
                if (t.print.isNotEmpty() && w.folder(dir).any { it.name == t.name && it.size == t.g.size }) "again" else { t.print = "?"; w.put(t.g.file, dir, t.name, { t.print = it }, m) } } ?: return
                if (r.isNotEmpty() && r != "again" && r != t.print) lose(t, "the copy was not the same") else { t.g.state = if (r == t.print) Give.ARRIVED else Give.HANDED; t.g.why = "" } }
            val work = java.util.concurrent.ConcurrentLinkedQueue<() -> Unit>()
            for (t in trips) if (pieces && t.g.size > big) { val l = (0 until t.g.size step big.toLong()).toList(); t.left.set(l.size); for (at in l) work += { val ok = t.g.state == Give.WAIT && piece(t, at, minOf(big.toLong(), t.g.size - at)); if (t.left.decrementAndGet() == 0 && ok && t.g.state == Give.WAIT) close(t) } } else work += { whole(t) }
            val crash = java.util.concurrent.atomic.AtomicReference<Throwable>()
            List(minOf(lines, work.size)) { Thread { try { while (!over) (work.poll() ?: break)() } catch (x: Throwable) { crash.compareAndSet(null, x); fail("Gallery made a mistake (${x.javaClass.simpleName}: ${x.message})") } }.apply { start() } }.forEach { it.join() }
            crash.get()?.let { throw it }
            // cancelled: the unfinished files do not stay there
            if (over) { for (t in trips) if (t.left.get() > 0 || t.g.state != Give.ARRIVED && pieces && t.g.size > big) try { way?.end(t.job, true) } catch (_: Exception) { }; return }
            // an app before 8.5 sends no proof with its answer, so it is asked for the finger print of each file; it reads the file for that
            for (t in trips) if (t.g.state == Give.HANDED && !over) { val p = keep(t) { w, _ -> val x = w.folder(dir).firstOrNull { it.name == t.name }; if (x?.size != t.g.size) "" else try { w.print(x.path) } catch (_: MacTalk.No) { "-" } }; if (p == null && t.g.state != Give.FAILED) break
                if (p == "") lose(t, "did not arrive whole") else if (p?.length == 64 && t.print.length == 64) { if (p == t.print) t.g.state = Give.ARRIVED else lose(t, "the copy was not the same") } }
            close(if (done == gives.size) "done" else "") } finally { pushing = false; lastAt = System.currentTimeMillis() } }
    /** the network is gone and it waits for it */
    @Volatile var waiting = false
    /** the name of the computer, when the files go there */
    @Volatile var mac = ""
    class Refused(t: String) : IOException(t)
    private class Answer(val code: Int, val text: String)
    private fun fail(why: String) { for (g in gives) if (g.state == Give.WAIT) { g.state = Give.FAILED; g.why = why }; close(why) }
    private fun one(dial: () -> Pipe, host: String, me: String, id: String, g: Give, taken: () -> Unit): Answer { val p = dial(); return held(p) { val o = p.output; val md = MessageDigest.getInstance("SHA-256")
        o.write("PUT /nearby?name=${enc(g.name)}&dir=&from=${enc(me)}&fid=${enc(id)}&n=${gives.size}&total=$bytes HTTP/1.1\r\nHost: $host\r\nContent-Length: ${g.size}\r\nConnection: close\r\n\r\n".toByteArray())
        var broke: IOException? = null
        try { FileInputStream(g.file).use { f -> val b = ByteArray(65536); var at = 0L; while (at < g.size) { val n = f.read(b, 0, minOf(b.size.toLong(), g.size - at).toInt()); if (n < 0) throw IOException("short"); o.write(b, 0, n); md.update(b, 0, n); at += n; count(n); g.out = at; if (at > 24L shl 20) taken() } }; o.flush() } catch (e: IOException) { broke = e }
        val i = BufferedInputStream(p.input); val l = try { line(i) } catch (e: IOException) { null } ?: throw broke ?: IOException("no answer"); val c = l.split(" ").getOrNull(1)?.toIntOrNull() ?: 0; val len = headers(i)["content-length"]?.toIntOrNull()?.coerceIn(0, 65536) ?: 0; val b = ByteArray(len); var n = 0; while (n < len) { val k = i.read(b, n, len - n); if (k < 0) break; n += k }
        if (c == 200) Answer(200, if (try { JSONObject(String(b, 0, n)).optString("sha256") } catch (_: Exception) { "" } == hex(md.digest())) "same" else "other") else Answer(c, "the other phone answered with $c") } }

    companion object {
        const val PIECE = 4 shl 20
        /** lines to the computer at once; from this size on a file goes in pieces of this size */
        const val LINES = 3; const val BIG = 32 shl 20
        private const val ABC = "abcdefghjkmnpqrstuvwxyz23456789"
        fun newCode(): String { val r = java.security.SecureRandom(); return String(CharArray(6) { ABC[r.nextInt(ABC.length)] }) }
        fun sha(b: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(b)
        fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
        fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
        fun line(i: InputStream): String? { val b = java.io.ByteArrayOutputStream(); while (true) { val c = i.read(); if (c < 0) return if (b.size() == 0) null else b.toString("UTF-8"); if (c == 10) return b.toString("UTF-8").trimEnd('\r'); b.write(c); if (b.size() > 8192) return null } }
        fun headers(i: InputStream): Map<String, String> { val h = HashMap<String, String>(); while (h.size < 100) { val l = line(i) ?: break; if (l.isEmpty()) break; val k = l.indexOf(':'); if (k > 0) h[l.substring(0, k).trim().lowercase()] = l.substring(k + 1).trim() }; return h }
        fun query(t: String): Map<String, String> = t.substringAfter('?', "").split('&').filter { '=' in it }.associate { it.substringBefore('=') to try { URLDecoder.decode(it.substringAfter('='), "UTF-8") } catch (_: Exception) { "" } }
        private val T = mapOf("jpg" to "image/jpeg", "jpeg" to "image/jpeg", "png" to "image/png", "webp" to "image/webp", "gif" to "image/gif", "heic" to "image/heic", "heif" to "image/heif", "mp4" to "video/mp4", "mov" to "video/quicktime", "webm" to "video/webm", "mkv" to "video/x-matroska", "3gp" to "video/3gpp", "pdf" to "application/pdf", "txt" to "text/plain")
        fun type(n: String) = T[n.substringAfterLast('.', "").lowercase()] ?: "application/octet-stream"
    }
}

// ───────────── The way out of the phone ─────────────

/** The phone's own local networks: Wi-Fi, its hotspot, a USB cable. Every connection is tied to one of them, so it goes past a VPN and never over the SIM. */
object Lan {
    /** for the way beside the VPN */
    @Volatile var app: android.content.Context? = null
    class Net(val name: String, val index: Int, val me: Inet4Address, val bits: Int) { val ip: String get() = me.hostAddress ?: ""
        val word get() = when { name.startsWith("swlan") || name.startsWith("ap") || name.startsWith("softap") || name.startsWith("wlan") && name != "wlan0" -> "This phone's hotspot"; name.startsWith("wlan") -> "Wi-Fi"; name.startsWith("rndis") || name.startsWith("usb") || name.startsWith("ncm") -> "USB cable"; name.startsWith("bt") -> "Bluetooth"; name.startsWith("eth") -> "Network cable"; else -> "Local network" } }
    private const val SO_BINDTOIFINDEX = 62
    fun local(name: String) = listOf("tun", "ppp", "rmnet", "ccmni", "dummy", "ipsec", "wg", "v4-", "clat", "lo", "p2p", "ifb", "seth", "pdp").none { name.lowercase().startsWith(it) }
    private fun all() = try { NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp } } catch (_: Exception) { emptyList() }
    fun nets(): List<Net> = all().filter { !it.isLoopback && local(it.name) }.flatMap { ni -> try { ni.interfaceAddresses.filter { it.address is Inet4Address && !it.address.isLinkLocalAddress && it.networkPrefixLength in 8..30 }.map { Net(ni.name, ni.index, it.address as Inet4Address, it.networkPrefixLength.toInt()) } } catch (_: Exception) { emptyList() } }.distinctBy { it.ip }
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
