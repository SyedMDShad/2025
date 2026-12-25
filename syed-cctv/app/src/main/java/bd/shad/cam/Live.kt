package bd.shad.cam

import android.graphics.Bitmap
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.CopyOnWriteArrayList

/** What the camera on this phone is doing right now. The screens and the web server read it. */
object Live {
    val running = MutableStateFlow(false)
    val starting = MutableStateFlow(false)
    val mode = MutableStateFlow(Mode.CCTV)
    val recording = MutableStateFlow(false)
    val recSince = MutableStateFlow(0L)
    val preview = MutableStateFlow<Bitmap?>(null)
    val motion = MutableStateFlow(0f)
    val sound = MutableStateFlow(0f)
    val viewers = MutableStateFlow(0)
    val night = MutableStateFlow(false)
    /** null = automatic, true = always on, false = off (for this session) */
    val nightOverride = MutableStateFlow<Boolean?>(null)
    val torch = MutableStateFlow(false)
    val speedKmh = MutableStateFlow(-1f)
    val error = MutableStateFlow("")
    val lastEvent = MutableStateFlow<CamEvent?>(null)
    val talking = MutableStateFlow(false)
    val battery = MutableStateFlow(-1)
    val charging = MutableStateFlow(false)
    val noMic = MutableStateFlow(false)
    @Volatile var previewWanted = false
}

/** The newest JPEG picture for the live video stream. */
object FrameHub {
    private val lock = Object()
    private var jpeg: ByteArray? = null
    private var seq = 0L
    @Volatile var clients = 0

    fun publish(b: ByteArray) = synchronized(lock) { jpeg = b; seq++; lock.notifyAll() }

    fun latest(): ByteArray? = synchronized(lock) { jpeg }

    /** Waits for a picture newer than [after]. */
    fun next(after: Long, timeoutMs: Long): Pair<Long, ByteArray>? = synchronized(lock) {
        val end = System.currentTimeMillis() + timeoutMs
        while (seq <= after) {
            val left = end - System.currentTimeMillis()
            if (left <= 0) return null
            lock.wait(left)
        }
        val j = jpeg ?: return null
        seq to j
    }

    fun clear() = synchronized(lock) { jpeg = null; lock.notifyAll() }
}

/** Alerts that viewers listening on /events receive. */
object EventHub {
    val listeners = CopyOnWriteArrayList<(CamEvent) -> Unit>()
    fun publish(e: CamEvent) = listeners.forEach { runCatching { it(e) } }
}
