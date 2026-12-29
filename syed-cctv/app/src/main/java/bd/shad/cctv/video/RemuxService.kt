package bd.shad.cctv

import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Turns a recording into MP4 in a separate process. Android's MP4 writer is native code: if it fails hard on
 * some phone, only this helper process ends, and the app saves the clip in the recorder's own format instead
 * of closing.
 */
class RemuxService : Service() {
    private val thread = HandlerThread("remux").apply { start() }
    private val handler = Handler(thread.looper) { m ->
        val d = m.data
        val reply = m.replyTo
        var lastSent = -1
        val r = runCatching {
            Remux.psToMp4(File(d.getString("src")!!), File(d.getString("dst")!!), d.getInt("w"), d.getInt("h"), d.getInt("level")) { p ->
                val k = (p * 1000).toInt()
                if (k - lastSent >= 10) { lastSent = k; runCatching { reply.send(Message.obtain(null, 1, k, 0)) } }
            }
        }.getOrDefault(Remux.Done(false, Remux.NONE))
        runCatching { reply.send(Message.obtain(null, 2, if (r.ok) 1 else 0, r.sound)) }
        true
    }
    private val messenger = Messenger(handler)

    override fun onBind(intent: Intent?): IBinder = messenger.binder
    override fun onDestroy() { thread.quitSafely(); super.onDestroy() }

    companion object {
        /** What the helper says, or null if the helper process stopped before it finished. */
        fun run(ctx: Context, src: File, dst: File, w: Int, h: Int, level: Int, progress: (Float) -> Unit): Remux.Done? {
            val latch = CountDownLatch(1)
            var result: Remux.Done? = null
            val ht = HandlerThread("remux-client").apply { start() }
            val replies = Handler(ht.looper) { m ->
                when (m.what) {
                    1 -> runCatching { progress(m.arg1 / 1000f) }
                    2 -> { result = Remux.Done(m.arg1 == 1, m.arg2); latch.countDown() }
                }
                true
            }
            val conn = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName?, b: IBinder?) {
                    val msg = Message.obtain(null, 1)
                    msg.data = Bundle().apply { putString("src", src.absolutePath); putString("dst", dst.absolutePath); putInt("w", w); putInt("h", h); putInt("level", level) }
                    msg.replyTo = Messenger(replies)
                    runCatching { Messenger(b).send(msg) }.onFailure { latch.countDown() }
                }
                override fun onServiceDisconnected(name: ComponentName?) { latch.countDown() }
                override fun onBindingDied(name: ComponentName?) { latch.countDown() }
                override fun onNullBinding(name: ComponentName?) { latch.countDown() }
            }
            val bound = runCatching { ctx.bindService(Intent(ctx, RemuxService::class.java), conn, Context.BIND_AUTO_CREATE) }.getOrDefault(false)
            try {
                if (!bound) return runCatching { Remux.psToMp4(src, dst, w, h, level, progress) }.getOrNull()
                latch.await(3, TimeUnit.HOURS)
            } finally {
                if (bound) runCatching { ctx.unbindService(conn) }
                ht.quitSafely()
            }
            return result
        }
    }
}
