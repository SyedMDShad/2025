package bd.shad.map

import android.app.Application

class MapApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Pack.init(this)
        Engine.init(this)
        Ui.init()
    }
}
