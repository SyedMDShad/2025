package com.saad.netpulse

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class Src(val name: String, val urls: List<String>)

/** Download test servers: Fast.com (Netflix) edge servers, Cloudflare and a few public mirrors. */
object Servers {
    @Volatile var lastErr = ""

    const val UA = "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/130 Mobile Safari/537.36"

    fun open(url: String, timeout: Int = 8000): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = timeout
        c.readTimeout = timeout
        c.setRequestProperty("User-Agent", UA)
        c.setRequestProperty("Accept-Encoding", "identity")
        return c
    }

    fun fast(): Src? {
        return try {
            val html = NetTools.httpGet("https://fast.com/", 6000) ?: return null
            val js = Regex("src=\"(/app-[A-Za-z0-9]+\\.js)\"").find(html)?.groupValues?.get(1) ?: return null
            val code = NetTools.httpGet("https://fast.com$js", 6000) ?: return null
            val tok = Regex("token:\"([A-Za-z0-9]+)\"").find(code)?.groupValues?.get(1) ?: return null
            val api = NetTools.httpGet("https://api.fast.com/netflix/speedtest/v2?https=true&token=$tok&urlCount=5", 6000) ?: return null
            val arr = JSONObject(api).getJSONArray("targets")
            val urls = ArrayList<String>()
            var place = ""
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                urls.add(o.getString("url").replace("/speedtest?", "/speedtest/range/0-25000000?"))
                if (place.isEmpty()) place = o.optJSONObject("location")?.optString("city").orEmpty()
            }
            if (urls.isEmpty()) null else Src("Fast.com" + if (place.isNotEmpty()) " ($place)" else "", urls)
        } catch (t: Throwable) {
            null
        }
    }

    val cloudflare = Src("Cloudflare", listOf("https://speed.cloudflare.com/__down?bytes=10000000"))
    val mirrors = Src("Public mirrors", listOf(
        "https://proof.ovh.net/files/100Mb.dat", "https://speed.hetzner.de/100MB.bin", "https://speedtest.tele2.net/100MB.zip"
    ))

    /** Quick probe: returns Mbps over ~300 KB (or -1 when the server does not answer). */
    private fun probe(s: Src): Double {
        return try {
            val t0 = System.nanoTime()
            val c = open(s.urls[0], 5000)
            var n = 0L
            c.inputStream.use { ins ->
                val buf = ByteArray(32 * 1024)
                while (n < 400_000 && (System.nanoTime() - t0) < 6_000_000_000L) {
                    val r = ins.read(buf)
                    if (r < 0) break
                    n += r
                }
            }
            c.disconnect()
            val el = (System.nanoTime() - t0) / 1e9
            if (n <= 0 || el <= 0) -1.0 else n * 8 / el / 1e6
        } catch (t: Throwable) {
            lastErr = t.javaClass.simpleName + (t.message?.let { ": " + it.take(60) } ?: "")
            -1.0
        }
    }

    /** mode: auto | fast | cf | other. Auto probes all and takes the best that works. */
    suspend fun pick(mode: String): Src = withContext(Dispatchers.IO) {
        val cands = ArrayList<Src>()
        if (mode == "auto" || mode == "fast") fast()?.let { cands.add(it) }
        if (mode == "auto" || mode == "cf" || cands.isEmpty()) cands.add(cloudflare)
        if (mode == "auto" || mode == "other") cands.add(mirrors)
        if (cands.size == 1) return@withContext cands[0]
        val scores = coroutineScope { cands.map { c -> async { probe(c) } }.awaitAll() }
        val best = scores.indices.maxByOrNull { scores[it] } ?: 0
        if (scores[best] < 0) cands[0] else cands[best]
    }
}
