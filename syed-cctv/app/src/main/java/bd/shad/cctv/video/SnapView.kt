package bd.shad.cctv

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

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
