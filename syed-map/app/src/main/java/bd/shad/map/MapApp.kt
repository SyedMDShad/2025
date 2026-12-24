package bd.shad.map

import android.app.Application

class MapApp : Application() {
    override fun onCreate() {
        super.onCreate()
        app = this
        Store.init(this)
        Pack.init(this)
        Updater.init(this)
        Engine.init(this)
        Ui.init()
    }

    companion object { lateinit var app: MapApp; private set }
}
