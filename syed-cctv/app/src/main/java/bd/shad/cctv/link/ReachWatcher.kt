package bd.shad.cctv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Keeps [Nav.reach] fresh for every recorder while the home screen is open. */
@Composable
fun ReachWatcher() {
    val ctx = LocalContext.current
    val sites = Store.sites.map { it.serial }
    LaunchedEffect(sites) {
        for (s in sites) launch {
            while (true) {
                val cur = Nav.reach[s]
                val e = cur?.ep
                if (e == null) {
                    Nav.reach[s] = Reach(null, true, cur?.tried ?: false)
                    val ep = withContext(Dispatchers.IO) { runCatching { Conn.resolve(ctx, s) }.getOrNull() }
                    Nav.reach[s] = Reach(ep, false)
                    if (ep != null && Nav.camsChecked.add(s)) launch(Dispatchers.IO) { refreshCams(s, ep) }
                    delay(if (ep == null) 30_000 else 60_000)
                } else {
                    // Check the way still works.
                    val ok = withContext(Dispatchers.IO) {
                        if (e.remote) Remote.endpoint(ctx, s) != null
                        else runCatching { e.factory.createSocket().use { it.connect(java.net.InetSocketAddress(e.host, e.http), 2500) }; true }.getOrDefault(false)
                    }
                    if (!ok) { Conn.forget(s); Nav.reach[s] = Reach(null, false) } else delay(60_000)
                }
            }
        }
    }
}
