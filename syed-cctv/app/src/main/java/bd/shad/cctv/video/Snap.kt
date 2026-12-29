package bd.shad.cctv

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.IOException

/** Fresh pictures from the recorder's web interface, used for the camera grid (light on data, works everywhere). */
class SnapState {
    var bmp by mutableStateOf<Bitmap?>(null)
    var error by mutableStateOf<String?>(null)
}

object Snap {
    private val pathOk = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val gates = java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.Semaphore>()
    fun gate(serial: String, remote: Boolean) = gates.getOrPut(serial + remote) { java.util.concurrent.Semaphore(if (remote) 2 else 4) }

    fun fetch(site: Site, ep: Endpoint, auth: Auth, ch: Int, maxW: Int): Bitmap {
        val key = site.serial + ch
        val tries = pathOk[key]?.let { listOf(it) } ?: listOf(
            "/ISAPI/Streaming/channels/${ch}02/picture", "/ISAPI/Streaming/channels/${ch}01/picture",
            "/ISAPI/ContentMgmt/StreamingProxy/channels/${ch}02/picture")
        var last: Throwable? = null
        for (path in tries) {
            try {
                val r = Http.call(ep, auth, "GET", path, timeoutMs = 15000)
                val b = r.bytes(6 shl 20)
                if (r.code == 401) throw Dvr.LoginError()
                if (r.code !in 200..299 || b.size < 100) { last = IOException("Picture refused (${r.code})"); continue }
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(b, 0, b.size, o)
                var sample = 1
                while (o.outWidth / (sample * 2) >= maxW) sample *= 2
                val bmp = BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = sample })
                if (bmp == null) { last = IOException("Not a picture"); continue }
                pathOk[key] = path
                return bmp
            } catch (e: Dvr.LoginError) { throw e } catch (t: Throwable) { last = t }
        }
        throw last ?: IOException("No picture")
    }
}
