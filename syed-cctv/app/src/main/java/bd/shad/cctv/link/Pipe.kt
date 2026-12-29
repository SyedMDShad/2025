package bd.shad.cctv

import android.util.Log
import org.webrtc.DataChannel
import java.io.IOException
import java.net.Socket
import java.nio.ByteBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** Joins one TCP connection with one data channel, both ways, with flow control. */
object Pipe {
    private val EOF = ByteArray(0)
    private const val CHUNK = 16 * 1024
    private const val HIGH = 2L shl 20

    /** [connect] opens the socket; on the sharing phone it reaches the recorder, on the viewing phone it is already open. */
    fun join(dc: DataChannel, connect: () -> Socket, onEnd: () -> Unit = {}) {
        val q = LinkedBlockingQueue<ByteArray>()
        val open = CountDownLatch(1)
        val closed = AtomicBoolean(false)
        dc.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(prev: Long) {}
            override fun onStateChange() {
                when (dc.state()) {
                    DataChannel.State.OPEN -> open.countDown()
                    DataChannel.State.CLOSED, DataChannel.State.CLOSING -> { open.countDown(); q.offer(EOF) }
                    else -> {}
                }
            }
            override fun onMessage(b: DataChannel.Buffer) {
                val a = ByteArray(b.data.remaining()); b.data.get(a); q.offer(a)
            }
        })
        if (dc.state() == DataChannel.State.OPEN) open.countDown()
        Thread {
            var sock: Socket? = null
            fun finish() {
                if (closed.compareAndSet(false, true)) {
                    runCatching { sock?.close() }
                    runCatching { dc.close() }
                    q.offer(EOF)
                    onEnd()
                }
            }
            try {
                val s = connect(); sock = s
                s.tcpNoDelay = true
                // channel -> socket
                Thread {
                    try {
                        val out = s.getOutputStream()
                        while (true) {
                            val a = q.take()
                            if (a === EOF) break
                            out.write(a)
                        }
                    } catch (_: Throwable) {
                    } finally { finish() }
                }.apply { isDaemon = true; name = "pipe-w" }.start()
                // socket -> channel
                if (!open.await(20, TimeUnit.SECONDS) || dc.state() != DataChannel.State.OPEN) throw IOException("channel not open")
                val inp = s.getInputStream()
                val buf = ByteArray(CHUNK)
                while (!closed.get()) {
                    val n = inp.read(buf)
                    if (n < 0) break
                    var waited = 0
                    while (dc.bufferedAmount() > HIGH && !closed.get() && dc.state() == DataChannel.State.OPEN) {
                        Thread.sleep(8); waited += 8
                        if (waited > 60_000) throw IOException("stalled")
                    }
                    if (dc.state() != DataChannel.State.OPEN) break
                    if (!dc.send(DataChannel.Buffer(ByteBuffer.wrap(buf.copyOf(n)), true))) break
                }
            } catch (t: Throwable) {
                Log.d(TAG, "pipe ended: ${t.message}")
            } finally {
                // Let the last bytes leave before closing the channel.
                var w = 0
                while (!closed.get() && dc.state() == DataChannel.State.OPEN && dc.bufferedAmount() > 0 && w < 5000) { Thread.sleep(20); w += 20 }
                finish()
            }
        }.apply { isDaemon = true; name = "pipe-r" }.start()
    }
}
