package bd.shad.map

import android.app.Application
import org.mapsforge.map.android.graphics.AndroidGraphicFactory

class MapApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AndroidGraphicFactory.createInstance(this)
        Store.init(this)
        Packs.init(this)
        MapEngine.init(this)
    }
}
