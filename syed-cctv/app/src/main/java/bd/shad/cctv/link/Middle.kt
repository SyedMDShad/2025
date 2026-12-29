package bd.shad.cctv

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.util.Log
import computer.iroh.BiStream
import computer.iroh.Connection
import computer.iroh.Endpoint as Post
import computer.iroh.EndpointAddr
import computer.iroh.EndpointBuilder
import computer.iroh.EndpointId
import computer.iroh.IrohAndroid
import computer.iroh.RelayMode
import java.io.IOException
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job as Work
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** The free server can't be used right now. The message tells why, in words for the screen. */
class NoMiddle(msg: String) : IOException(msg)

/**
 * The second way between the two phones: iroh's free public servers. Used only when the direct way does not get through (see [Tunnel]).
 * It runs over ordinary HTTPS, so a VPN or a strict mobile network lets it pass. Everything is sealed from phone to phone, the server
 * only passes noise on. iroh itself moves to a direct path when it finds one.
 *
 * This phone is known to the server only while it is needed: the post is opened for a link and closed three minutes after the last one.
 */
object Middle {
    private val ALPN = "cctv/1".toByteArray()
    private val pool = Executors.newCachedThreadPool { r -> Thread(r, "middle").apply { isDaemon = true } }.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + pool)
    private val gate = Mutex()
    private var post: Post? = null
    private var resting: Work? = null
    private var net: ConnectivityManager.NetworkCallback? = null
    @Volatile private var ready = false
    private val users = AtomicInteger()

    /** What the other phone needs to find this one. */
    class Address(val id: String, val relay: String, val direct: List<String>)

    /** The phones that may come in, by their key, which reached this phone in a sealed note. */
    private class Guest(val until: Long, val connect: (String, Char) -> Socket?, val stream: (Int) -> Unit, val change: (Int) -> Unit)
    private val guests = ConcurrentHashMap<String, Guest>()

    /** Opens the post when it is not open yet and tells where this phone is. */
    fun address(ctx: Context): Address = runBlocking {
        val p = open(ctx)
        val a = p.addr()
        Address(p.id().toString(), a.relayUrl() ?: "", a.directAddresses())
    }

    private suspend fun open(ctx: Context): Post = gate.withLock {
        rest()
        post?.let { if (!it.isClosed()) return it }
        val p = try {
            if (!ready) { IrohAndroid.installAndroidContext(ctx.applicationContext); ready = true }
            val b = EndpointBuilder()
            b.applyMinimal(); b.relayMode(RelayMode.defaultMode()); b.alpns(listOf(ALPN))
            withTimeoutOrNull(10_000) { b.bind() } ?: throw NoMiddle("the free server didn't answer in time")
        } catch (t: Throwable) {
            Log.w(TAG, "middle: ${t.javaClass.simpleName} ${t.message}")
            throw t as? NoMiddle ?: NoMiddle("the free server can't be used on this phone")
        }
        if (withTimeoutOrNull(12_000) { p.online(); true } != true) {
            val s = runCatching { p.homeRelayStatus() }.getOrDefault(emptyList())
            Log.w(TAG, "middle: not online $s")
            runCatching { withTimeoutOrNull(3000) { p.shutdown() } }
            val told = s.firstNotNullOfOrNull { it.authDeniedReason ?: it.lastError } ?: ""
            throw NoMiddle(if (s.any { it.authDeniedReason != null } || LIMIT.containsMatchIn(told)) "the free server refuses this phone right now, most likely its limit for free use"
                else "the free server can't be reached from this network")
        }
        post = p
        listen(ctx, p)
        scope.launch { welcome(p) }
        p
    }
    private val LIMIT = Regex("429|rate|limit|too many", RegexOption.IGNORE_CASE)

    /** Closes the post after three quiet minutes. */
    private fun rest() {
        resting?.cancel()
        resting = scope.launch {
            do delay(180_000) while (users.get() > 0)
            gate.withLock {
                val p = post ?: return@withLock
                if (users.get() > 0) return@withLock
                post = null; guests.clear()
                net?.let { n -> runCatching { cm?.unregisterNetworkCallback(n) } }; net = null
                runCatching { withTimeoutOrNull(5000) { p.shutdown() } }
                Log.d(TAG, "middle: closed")
            }
        }
    }

    private var cm: ConnectivityManager? = null
    /** Android does not tell iroh about a new network by itself. */
    private fun listen(ctx: Context, p: Post) {
        cm = ctx.getSystemService(ConnectivityManager::class.java)
        net?.let { n -> runCatching { cm?.unregisterNetworkCallback(n) } }
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(n: Network) { scope.launch { runCatching { p.networkChange() } } }
        }
        if (runCatching { cm?.registerDefaultNetworkCallback(cb) }.isSuccess) net = cb
    }

    // ---- The sharing side ----

    /** Lets the phone with this key in, for the next minute to come and then as long as it stays. */
    fun expect(who: String, connect: (serial: String, kind: Char) -> Socket?, stream: (Int) -> Unit, change: (Int) -> Unit) {
        guests.entries.removeAll { it.value.until < System.currentTimeMillis() }
        guests[who] = Guest(System.currentTimeMillis() + 60_000, connect, stream, change)
    }

    private val inside: MutableSet<Connection> = ConcurrentHashMap.newKeySet()
    /** Sharing was turned off: nobody stays in. */
    fun dismiss() { guests.clear(); for (c in inside.toList()) scope.launch { runCatching { c.close(0, ByteArray(0)) } } }

    private suspend fun welcome(p: Post) {
        while (true) {
            val i = (try { p.acceptNext() } catch (t: Throwable) { if (p.isClosed()) null else { delay(1000); continue } }) ?: break
            scope.launch {
                val c = runCatching { withTimeoutOrNull(20_000) { i.accept().connect() } }.getOrNull() ?: return@launch
                val g = guests[c.remoteId().toString()]
                if (g == null || g.until < System.currentTimeMillis()) { runCatching { c.close(1, ByteArray(0)) }; return@launch }
                inside += c; users.incrementAndGet(); g.change(1)
                try {
                    while (true) { val s = c.acceptBi(); scope.launch { serve(s, g) } }
                } catch (_: Throwable) {
                } finally { inside -= c; users.decrementAndGet(); g.change(-1); runCatching { c.close(0, ByteArray(0)) } }
            }
        }
    }

    private suspend fun serve(s: BiStream, g: Guest) {
        val sock = runCatching {
            val r = s.recv()
            val h = r.readExact(2u)
            val serial = String(r.readExact(h[1].toUInt() and 0xFFu))
            g.connect(serial, h[0].toInt().toChar())
        }.getOrNull()
        if (sock == null) { runCatching { s.send().reset(1u) }; return }
        g.stream(1)
        try { pump(s, sock) } finally { g.stream(-1) }
    }

    /** Passes bytes both ways until one side ends. */
    private suspend fun pump(s: BiStream, sock: Socket) {
        val send = s.send(); val recv = s.recv()
        runCatching { sock.tcpNoDelay = true }
        val down = scope.launch {
            try {
                val o = sock.getOutputStream()
                while (true) { val a = recv.read(65536u); if (a.isEmpty()) break; o.write(a) }
            } catch (_: Throwable) {
            } finally { runCatching { sock.close() } }
        }
        try {
            val i = sock.getInputStream(); val buf = ByteArray(65536)
            while (true) { val n = i.read(buf); if (n < 0) break; send.writeAll(buf.copyOf(n)) }
        } catch (_: Throwable) {
        } finally {
            runCatching { send.finish() }
            runCatching { recv.stop(0u) }
            down.cancel(); runCatching { sock.close() }
        }
    }

    // ---- The viewing side ----

    /** An open way to a sharing phone. */
    class Way internal constructor(private val c: Connection, private val serial: String, private val gone: () -> Unit) {
        @Volatile var alive = true; private set
        init {
            users.incrementAndGet()
            scope.launch {
                val why = runCatching { c.closed() }.getOrNull()
                Log.d(TAG, "middle: ended $why")
                if (alive) { alive = false; users.decrementAndGet(); gone() }
            }
        }

        /** iroh found a way without the server in the meantime. */
        fun direct(): Boolean = runCatching { c.paths().any { it.isSelected && it.isIp } }.getOrDefault(false)

        fun carry(kind: Char, sock: Socket) {
            scope.launch {
                try {
                    val s = c.openBi()
                    val n = serial.toByteArray()
                    s.send().writeAll(byteArrayOf(kind.code.toByte(), n.size.toByte()) + n)
                    pump(s, sock)
                } catch (_: Throwable) { runCatching { sock.close() } }
            }
        }

        fun close() { if (alive) { alive = false; users.decrementAndGet(); scope.launch { runCatching { c.close(0, ByteArray(0)) } } } }
    }

    fun join(ctx: Context, a: Address, serial: String, gone: () -> Unit): Way = runBlocking {
        val p = open(ctx)
        val c = try {
            withTimeoutOrNull(20_000) { p.connect(EndpointAddr(EndpointId.fromString(a.id), a.relay.ifEmpty { null }, a.direct), ALPN) }
        } catch (t: Throwable) { Log.w(TAG, "middle: ${t.message}"); null }
        Way(c ?: throw NoMiddle("the free server didn't bring the two phones together"), serial, gone)
    }
}
