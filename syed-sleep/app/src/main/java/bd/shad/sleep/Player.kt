package bd.shad.sleep

import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

/** Plays one snore clip at a time. */
class ClipPlayer {
    var playing by mutableStateOf("")
    var progress by mutableFloatStateOf(0f)
    var error by mutableStateOf("")
    private var mp: MediaPlayer? = null
    private var ticker: Job? = null

    fun toggle(file: File, scope: CoroutineScope) {
        if (playing == file.name) { stop(); return }
        stop()
        error = ""
        try {
            val p = MediaPlayer()
            p.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            p.setDataSource(file.absolutePath)
            p.setOnCompletionListener { stop() }
            p.prepare(); p.start()
            mp = p; playing = file.name; progress = 0f
            ticker = scope.launch {
                while (isActive) {
                    val m = mp ?: break
                    runCatching { if (m.duration > 0) progress = m.currentPosition.toFloat() / m.duration }
                    delay(100)
                }
            }
        } catch (e: Exception) {
            stop(); error = "This recording could not be played."
        }
    }

    fun stop() {
        ticker?.cancel(); ticker = null
        mp?.let { runCatching { it.stop() }; it.release() }
        mp = null; playing = ""; progress = 0f
    }
}
