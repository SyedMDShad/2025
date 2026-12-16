package bd.shad.cloud

import android.app.Application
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

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Bus.app = this
        Prefs.init(this)
        Vault.init(this)
        Tg.init(this)
        Drive.init()
        Spaces.all.forEach { it.init(this) }
        Transfers.init(this)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(Transfers.CHANNEL, "Uploads and downloads", NotificationManager.IMPORTANCE_LOW))
        if (Tg.hasApi() && !Prefs.demo) Tg.start()
        Transfers.kick()
    }
}
