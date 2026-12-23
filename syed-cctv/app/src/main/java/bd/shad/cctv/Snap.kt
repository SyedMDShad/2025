package bd.shad.cctv

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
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

@Composable
fun rememberSnaps(site: Site, ep: Endpoint, ch: Int, everyMs: Long, maxW: Int = 640): SnapState {
    val st = remember(site.serial, ch, ep) { SnapState() }
    LaunchedEffect(site.serial, ch, ep, site.passEnc) {
        val auth = Conn.auth(site)
        var fails = 0
        while (isActive) {
            // A few pictures at a time per recorder, so tiles don't block each other or the live video.
            val gate = Snap.gate(site.serial, ep.remote)
            val r = withContext(Dispatchers.IO) { gate.acquire(); try { runCatching { Snap.fetch(site, ep, auth, ch, maxW) } } finally { gate.release() } }
            r.onSuccess { st.bmp = it; st.error = null; fails = 0 }
                .onFailure { fails++; st.error = if (it is Dvr.LoginError) "Login refused" else "No picture" }
            if (r.exceptionOrNull() is Dvr.LoginError) break // never hammer a recorder with a refused login
            delay(if (fails > 0) minOf(everyMs * (fails + 1), 15_000) else everyMs)
        }
    }
    return st
}

@Composable
fun SnapView(st: SnapState, modifier: Modifier = Modifier, crop: Boolean = true) {
    Box(modifier) {
        st.bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = if (crop) ContentScale.Crop else ContentScale.Fit) }
    }
}
