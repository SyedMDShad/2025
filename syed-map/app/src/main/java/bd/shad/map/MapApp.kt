package bd.shad.map

import android.app.Application

class MapApp : Application() {
    override fun onCreate() {
        super.onCreate()
        app = this
        // steps, speed meter and weather run in their own process, without the map
        if (getProcessName().endsWith(":tools")) { bd.shad.map.tools.Tools.init(this); return }
        Store.init(this)
        Pack.init(this)
        Updater.init(this)
        Engine.init(this)
        Ui.init()
    }

    companion object { lateinit var app: MapApp; private set }
}
