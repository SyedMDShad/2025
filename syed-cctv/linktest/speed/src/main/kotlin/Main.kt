import computer.iroh.*
import kotlinx.coroutines.*

/** How fast the free server in the middle passes bytes: two posts on one machine, with and without a straight way. */
val ALPN = "cctv/speed".toByteArray()
suspend fun post(): Endpoint { val b = EndpointBuilder(); b.applyMinimal(); b.relayMode(RelayMode.defaultMode()); b.alpns(listOf(ALPN)); val e = b.bind(); withTimeout(15000) { e.online() }; return e }
fun main() { Thread { Thread.sleep(180_000); println("time is up"); Runtime.getRuntime().halt(1) }.apply { isDaemon = true }.start(); run() }
fun run(): Unit = runBlocking(Dispatchers.IO) {
    val a = post(); val b = post()
    println("relay ${a.addr().relayUrl()} / ${b.addr().relayUrl()}")
    launch { while (true) { val i = a.acceptNext() ?: break; launch { val c = i.accept().connect(); while (true) { val s = runCatching { c.acceptBi() }.getOrNull() ?: break; launch {
        runCatching { val h = s.recv().readExact(8u); val n = java.nio.ByteBuffer.wrap(h).int; val k = java.nio.ByteBuffer.wrap(h, 4, 4).int; val o = s.send(); var left = n; val buf = ByteArray(k)
            while (left > 0) { o.writeAll(if (left >= k) buf else ByteArray(left)); left -= k }; o.finish() }.onFailure { println("  send: $it") } } } } } }
    val t0 = System.currentTimeMillis()
    val c = withTimeout(20000) { b.connect(EndpointAddr(a.id(), a.addr().relayUrl(), emptyList()), ALPN) }
    println("joined in ${System.currentTimeMillis() - t0} ms")
    for ((n, k) in listOf(20000 to 16384, 2_000_000 to 65536, 6_000_000 to 65536, 6_000_000 to 8192)) {
        val t = System.currentTimeMillis(); var got = 0
        val s = c.openBi(); s.send().writeAll(java.nio.ByteBuffer.allocate(8).putInt(n).putInt(k).array()); s.send().finish(); val r = s.recv()
        val done = withTimeoutOrNull(60000) { var mark = 0; while (true) { val x = r.read(65536u); if (x.isEmpty()) break; got += x.size
            if (got - mark > 1_000_000) { mark = got; println("   $got at ${System.currentTimeMillis() - t} ms") } }; true }
        val ms = System.currentTimeMillis() - t
        println("$got of $n bytes, pieces of $k, in $ms ms = ${got / maxOf(1, ms)} KB/s ${if (done == null) "STOPPED" else ""} paths ${c.paths().map { "${it.isRelay} ${it.isSelected} rtt ${it.rttMs}" }}")
        println("   ${c.stats()}".take(600))
    }
    println("again on both: ${a.homeRelayStatus()} ")
    Runtime.getRuntime().halt(0)
}
