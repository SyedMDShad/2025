package bd.shad.cctv

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** A recorder offered by a sharing phone. */
data class SharedDvr(val serial: String, val model: String, val name: String, val user: String, val pass: String,
                     val cams: List<Cam> = emptyList(), /** known to that phone, but not at its place now */ val away: Boolean = false)

/** Sends a sealed note and waits for the matching reply in the same mailbox. */
object Signal {
    fun request(keys: Crypto.Keys, msg: JSONObject, want: String, id: String, timeoutMs: Long): JSONObject {
        val stop = AtomicBoolean(false)
        val ready = CountDownLatch(1)
        val got = LinkedBlockingQueue<JSONObject>()
        var no: MailRefused? = null
        val t = Thread {
            while (!stop.get()) {
                runCatching {
                    Mailbox.listen(keys.topic, System.currentTimeMillis() / 1000 - 5, stop, { ready.countDown() }) { text ->
                        val o = Crypto.open(keys, text) ?: return@listen
                        if (o.optString("from") == "r" && o.optString("t") == want && o.optString("id") == id) got.offer(o)
                    }
                }.onFailure { if (it is MailRefused) no = it; ready.countDown(); if (no != null) return@Thread; try { Thread.sleep(1500) } catch (_: InterruptedException) { return@Thread } }
            }
        }.apply { isDaemon = true; start() }
        try {
            ready.await(15, TimeUnit.SECONDS)
            no?.let { throw it } // asking again and again would only keep the door shut
            Mailbox.post(keys.topic, Crypto.seal(keys, msg.put("from", "v")))
            return got.poll(timeoutMs, TimeUnit.MILLISECONDS)
                ?: throw IOException("The sharing phone didn't answer. Is it on, with CCTV sharing turned on?")
        } finally {
            stop.set(true); Mailbox.cut(keys.topic, stop); t.interrupt()
        }
    }

    /** Asks a sharing phone which recorders it can reach. */
    fun hello(link: Link): List<SharedDvr> {
        val keys = Crypto.Keys(link.code)
        val id = UUID.randomUUID().toString()
        val o = request(keys, JSONObject().put("t", "hello").put("id", id), "here", id, 20_000)
        val a = o.optJSONArray("dvrs") ?: JSONArray()
        return (0 until a.length()).map { a.getJSONObject(it) }.map {
            SharedDvr(it.optString("serial"), it.optString("model"), it.optString("name"), it.optString("user"), it.optString("pass"),
                it.optJSONArray("cams")?.let { c -> (0 until c.length()).map { i -> Cam.of(c.getJSONObject(i)) } } ?: emptyList(), it.optBoolean("away"))
        }
    }
}
