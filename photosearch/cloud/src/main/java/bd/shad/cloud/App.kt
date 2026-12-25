package bd.shad.cloud

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Handler
import android.os.Looper

/** Shared app context and a way to run small things on the main thread. */
object Bus {
    lateinit var app: Context
    private val h by lazy { Handler(Looper.getMainLooper()) }
    fun main(f: () -> Unit) { if (Looper.myLooper() == Looper.getMainLooper()) f() else h.post(f) }
}

/** Cloud sleeps until its page, an upload or a backup needs it; then this wakes it once. */
object CloudPart {
    private var on = false
    @Synchronized fun start(ctx: Context) {
        if (on) return; on = true
        val app = ctx.applicationContext
        Bus.app = app
        Prefs.init(app)
        Vault.init(app)
        Tg.init(app)
        Drive.init()
        Spaces.all.forEach { it.init(app) }
        Transfers.init(app)
        app.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(Transfers.CHANNEL, "Uploads and downloads", NotificationManager.IMPORTANCE_LOW))
        if (Tg.hasApi() && !Prefs.demo) Tg.start()
        Transfers.kick()
        Bus.main {
            androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.addObserver(object : androidx.lifecycle.DefaultLifecycleObserver {
                override fun onStart(owner: androidx.lifecycle.LifecycleOwner) { seen = true; h.removeCallbacks(rest) }
                override fun onStop(owner: androidx.lifecycle.LifecycleOwner) { seen = false; restSoon() }
            })
            if (!seen) restSoon()
        }
    }
    @Volatile private var seen = false
    private val h by lazy { Handler(Looper.getMainLooper()) }
    /** jobs that need Telegram now, also while no page is open */
    val busy = java.util.concurrent.atomic.AtomicInteger()
    private val rest = Runnable { if (!seen) { if (busy.get() > 0) restSoon() else Tg.sleep() } }
    fun restSoon() { h.removeCallbacks(rest); h.postDelayed(rest, 120_000) }
    /** what the old Cloud app kept locked with this phone's key store, written here with a new lock */
    fun bring(ctx: Context, texts: Map<String, String>) { for ((n, t) in texts) Secure.write(java.io.File(ctx.partFiles, n), t) }
}
