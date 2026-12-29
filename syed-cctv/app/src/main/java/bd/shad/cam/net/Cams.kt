package bd.shad.cam

import android.content.Context
import java.util.concurrent.TimeUnit

/** Saved cameras: finding them again when their Wi-Fi address changes. */
object Cams {
    /** Updates the saved address of a camera found again on the Wi-Fi (same token). */
    fun refresh(f: Net.Found): SavedCam? {
        val old = Data.cams.firstOrNull { it.id == f.token } ?: return null
        if (old.host == f.host && old.port == f.port) return old
        val n = old.copy(host = f.host, port = f.port)
        Data.saveCam(n)
        return n
    }

    /** Looks for a camera that moved to another address. Returns the updated camera or null. */
    fun relocate(ctx: Context, cam: SavedCam): SavedCam? {
        var hit: SavedCam? = null
        val latch = java.util.concurrent.CountDownLatch(1)
        val d = Discovery(ctx) { f -> if (f.token == cam.id) { hit = refresh(f); latch.countDown() } }
        d.start()
        latch.await(4, TimeUnit.SECONDS)
        d.stop()
        if (hit != null) return hit
        val lock = Any()
        Net.scan(cam.port) { f -> if (f.token == cam.id) synchronized(lock) { if (hit == null) hit = refresh(f) } }
        return hit
    }
}
