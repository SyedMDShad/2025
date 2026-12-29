package bd.shad.cctv

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class UpdateState {
    var busy by mutableStateOf(false)
    var msg by mutableStateOf("")
    var newRelease by mutableStateOf<AppRelease?>(null)
    var progress by mutableFloatStateOf(-1f)

    fun check(scope: CoroutineScope, manual: Boolean) {
        if (busy) return
        busy = true; if (manual) msg = ""
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Updater.latest() } }
            busy = false
            r.onSuccess { rel ->
                if (rel != null && rel.build > BuildConfig.VERSION_CODE) newRelease = rel
                else if (manual) msg = "You have the newest version."
            }.onFailure { if (manual) msg = "Could not check right now. Try again later." }
        }
    }

    fun install(ctx: Context, scope: CoroutineScope) {
        val rel = newRelease ?: return
        if (!Updater.canInstall(ctx)) {
            msg = "Allow CCTV to install updates, then come back and press the button again."
            Updater.askInstallPermission(ctx); return
        }
        progress = 0f; msg = ""
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Updater.download(ctx, rel) { p -> progress = p } } }
            progress = -1f
            r.onSuccess { Updater.install(ctx, it) }.onFailure { msg = "Download failed. Check the internet and try again." }
        }
    }
}
