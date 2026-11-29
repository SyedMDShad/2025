package com.saad.netpulse

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

object NetTools {
    fun httpGet(url: String, timeout: Int = 12000): String? = try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = timeout
        c.readTimeout = timeout
        c.setRequestProperty("User-Agent", "NetPulse")
        val s = if (c.responseCode < 400) c.inputStream else c.errorStream
        s?.bufferedReader()?.use { it.readText() }
    } catch (t: Throwable) {
        null
    }

    suspend fun publicIp(emit: (String) -> Unit) = withContext(Dispatchers.IO) {
        val j = httpGet("https://ipinfo.io/json")
        if (j != null && j.contains("\"ip\"")) {
            emit(j.replace("{", "").replace("}", "").replace("\"", "").trim())
        } else {
            val t = httpGet("https://www.cloudflare.com/cdn-cgi/trace")
            emit(t ?: "Failed (no internet?)")
        }
    }

    suspend fun tcpLatency(host: String, emit: (String) -> Unit) = withContext(Dispatchers.IO) {
        val res = ArrayList<Long>()
        emit("TCP connect to $host:443 ...")
        for (i in 1..8) {
            val t0 = System.nanoTime()
            try {
                Socket().use { it.connect(InetSocketAddress(host, 443), 3000) }
                val ms = (System.nanoTime() - t0) / 1_000_000
                res.add(ms)
                emit("#$i  $ms ms")
            } catch (t: Throwable) {
                emit("#$i  failed: ${t.javaClass.simpleName}")
            }
            Thread.sleep(250)
        }
        if (res.isNotEmpty()) {
            val avg = res.average()
            val jit = res.zipWithNext { a, b -> Math.abs(a - b) }.let { if (it.isEmpty()) 0.0 else it.average() }
            emit(String.format(Locale.US, "min %d  avg %.0f  max %d  jitter %.0f ms  loss %d/8",
                res.min(), avg, res.max(), jit, 8 - res.size))
        }
    }

    private fun runPing(host: String, ttl: Int?, count: Int): String = try {
        val cmd = ArrayList<String>()
        cmd.add("ping"); cmd.add("-c"); cmd.add(count.toString()); cmd.add("-W"); cmd.add("2")
        if (ttl != null) { cmd.add("-t"); cmd.add(ttl.toString()) }
        cmd.add(host)
        val p = ProcessBuilder(cmd).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor()
        out
    } catch (t: Throwable) {
        "ping failed: ${t.message}"
    }

    /** Average TCP connect time in ms over 3 tries; 0 if unreachable. */
    suspend fun quickPing(host: String): Int = withContext(Dispatchers.IO) {
        val r = ArrayList<Long>()
        for (i in 1..3) {
            val t0 = System.nanoTime()
            try {
                Socket().use { it.connect(InetSocketAddress(host, 443), 2500) }
                r.add((System.nanoTime() - t0) / 1_000_000)
            } catch (t: Throwable) {
            }
        }
        if (r.isEmpty()) 0 else r.average().toInt()
    }

    /** Average ICMP round trip in ms (0 if no reply) and packet loss percent. */
    suspend fun pingStats(host: String, count: Int): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val o = runPing(host, null, count)
        val avg = Regex("= [0-9.]+/([0-9.]+)/").find(o)?.groupValues?.get(1)?.toDoubleOrNull()?.toInt() ?: 0
        val loss = Regex("([0-9]+)% packet loss").find(o)?.groupValues?.get(1)?.toIntOrNull() ?: 100
        avg to loss
    }

    suspend fun ping(host: String, count: Int, emit: (String) -> Unit) = withContext(Dispatchers.IO) {
        emit("ping $host x$count ...")
        emit(runPing(host, null, count).trim())
    }

    suspend fun traceroute(host: String, maxHops: Int, emit: (String) -> Unit) = withContext(Dispatchers.IO) {
        val target = try { InetAddress.getByName(host).hostAddress ?: host } catch (t: Throwable) { host }
        emit("traceroute to $host ($target)")
        val from = Regex("[Ff]rom ([0-9a-fA-F.:]+)")
        val bytesFrom = Regex("bytes from ([0-9a-fA-F.:]+)")
        val time = Regex("time=([0-9.]+) ms")
        for (ttl in 1..maxHops) {
            val o = runPing(host, ttl, 1)
            val reached = bytesFrom.find(o)
            val hop = reached?.groupValues?.get(1) ?: from.find(o)?.groupValues?.get(1)
            val ms = time.find(o)?.groupValues?.get(1)
            emit(String.format(Locale.US, "%2d  %s  %s", ttl, hop ?: "*", if (ms != null) "$ms ms" else ""))
            if (reached != null) break
        }
    }

    suspend fun dns(host: String, emit: (String) -> Unit) = withContext(Dispatchers.IO) {
        val t0 = System.nanoTime()
        try {
            val all = InetAddress.getAllByName(host)
            val ms = (System.nanoTime() - t0) / 1_000_000
            emit("Resolved in $ms ms")
            all.forEach { emit(it.hostAddress ?: "") }
        } catch (t: Throwable) {
            emit("DNS failed: ${t.javaClass.simpleName}")
        }
    }

    suspend fun port(hostPort: String, emit: (String) -> Unit) = withContext(Dispatchers.IO) {
        val parts = hostPort.split(":")
        val host = parts[0]
        val port = parts.getOrNull(1)?.toIntOrNull() ?: 443
        val t0 = System.nanoTime()
        try {
            Socket().use { it.connect(InetSocketAddress(host, port), 4000) }
            emit("$host:$port OPEN  (${(System.nanoTime() - t0) / 1_000_000} ms)")
        } catch (t: Throwable) {
            emit("$host:$port closed / unreachable (${t.javaClass.simpleName})")
        }
    }

    /** Multi-stream download. Speed is measured after a 1 s warm-up so slow start does not distort it. Returns Mbps. */
    suspend fun download(src: Src, secs: Int, streams: Int, capBytes: Long, onProgress: (Double, Long) -> Unit): Double = withContext(Dispatchers.IO) {
        val total = AtomicLong(0)
        val warmT = AtomicLong(0)
        val warmB = AtomicLong(0)
        val t0 = System.nanoTime()
        val deadline = t0 + secs * 1_000_000_000L
        fun rate(now: Long): Double {
            val w = warmT.get()
            return if (w != 0L && now - w > 400_000_000L) (total.get() - warmB.get()) * 8.0 / ((now - w) / 1e9) / 1e6
            else total.get() * 8.0 / ((now - t0) / 1e9).coerceAtLeast(0.001) / 1e6
        }
        coroutineScope {
            val jobs = (0 until streams).map { idx ->
                async {
                    var k = idx
                    var fails = 0
                    while (System.nanoTime() < deadline && (capBytes <= 0 || total.get() < capBytes) && fails < 6) {
                        try {
                            val c = Servers.open(src.urls[k % src.urls.size])
                            val buf = ByteArray(64 * 1024)
                            c.inputStream.use { ins ->
                                while (System.nanoTime() < deadline && (capBytes <= 0 || total.get() < capBytes)) {
                                    val n = ins.read(buf)
                                    if (n < 0) break
                                    total.addAndGet(n.toLong())
                                    val now = System.nanoTime()
                                    if (warmT.get() == 0L && now - t0 > 1_000_000_000L && warmT.compareAndSet(0L, now)) warmB.set(total.get())
                                    if (now - t0 > 300_000_000L) onProgress(rate(now), total.get())
                                }
                            }
                            c.disconnect()
                            fails = 0
                        } catch (t: Throwable) {
                            Servers.lastErr = t.javaClass.simpleName + (t.message?.let { ": " + it.take(60) } ?: "")
                            fails++
                            k++
                            Thread.sleep(150)
                        }
                    }
                }
            }
            jobs.forEach { it.await() }
        }
        if (total.get() <= 0L) 0.0 else rate(System.nanoTime())
    }

    suspend fun upload(secs: Int, streams: Int, capBytes: Long, onProgress: (Double, Long) -> Unit): Double = withContext(Dispatchers.IO) {
        val total = AtomicLong(0)
        val warmT = AtomicLong(0)
        val warmB = AtomicLong(0)
        val t0 = System.nanoTime()
        val deadline = t0 + secs * 1_000_000_000L
        fun rate(now: Long): Double {
            val w = warmT.get()
            return if (w != 0L && now - w > 400_000_000L) (total.get() - warmB.get()) * 8.0 / ((now - w) / 1e9) / 1e6
            else total.get() * 8.0 / ((now - t0) / 1e9).coerceAtLeast(0.001) / 1e6
        }
        coroutineScope {
            val jobs = (1..streams).map {
                async {
                    var fails = 0
                    try {
                        val chunk = ByteArray(32 * 1024) { (it * 31).toByte() }
                        val size = 2_000_000
                        while (System.nanoTime() < deadline && (capBytes <= 0 || total.get() < capBytes) && fails < 6) {
                            try {
                                val c = Servers.open("https://speed.cloudflare.com/__up")
                                c.requestMethod = "POST"
                                c.doOutput = true
                                c.setFixedLengthStreamingMode(size)
                                c.outputStream.use { os ->
                                    var sent = 0
                                    while (sent < size && System.nanoTime() < deadline && (capBytes <= 0 || total.get() < capBytes)) {
                                        val n = minOf(chunk.size, size - sent)
                                        os.write(chunk, 0, n)
                                        os.flush()
                                        sent += n
                                        total.addAndGet(n.toLong())
                                        val now = System.nanoTime()
                                        if (warmT.get() == 0L && now - t0 > 1_000_000_000L && warmT.compareAndSet(0L, now)) warmB.set(total.get())
                                        if (now - t0 > 300_000_000L) onProgress(rate(now), total.get())
                                    }
                                    if (sent < size) throw RuntimeException("stop")
                                }
                                c.responseCode
                                c.disconnect()
                                fails = 0
                            } catch (t: Throwable) {
                                if (t.message == "stop") break
                                Servers.lastErr = t.javaClass.simpleName
                                fails++
                                Thread.sleep(150)
                            }
                        }
                    } catch (t: Throwable) {
                    }
                }
            }
            jobs.forEach { it.await() }
        }
        if (total.get() <= 0L) 0.0 else rate(System.nanoTime())
    }

    data class SvcResult(val name: String, val host: String, val dns: Long, val http: Long, val code: Int, val err: String)

    suspend fun checkService(name: String, host: String): SvcResult = withContext(Dispatchers.IO) {
        val t0 = System.nanoTime()
        var dns = -1L
        try {
            InetAddress.getAllByName(host)
            dns = (System.nanoTime() - t0) / 1_000_000
        } catch (t: Throwable) {
            return@withContext SvcResult(name, host, -1, -1, 0, "DNS failed")
        }
        val t1 = System.nanoTime()
        try {
            val c = URL("https://$host/").openConnection() as HttpURLConnection
            c.requestMethod = "HEAD"
            c.instanceFollowRedirects = false
            c.connectTimeout = 6000
            c.readTimeout = 6000
            val code = c.responseCode
            c.disconnect()
            SvcResult(name, host, dns, (System.nanoTime() - t1) / 1_000_000, code, "")
        } catch (t: Throwable) {
            SvcResult(name, host, dns, -1, 0, t.javaClass.simpleName)
        }
    }
}
