package bd.shad.flash

import android.content.Context
import android.content.SharedPreferences
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The back LED. Always turns on at the level you chose, and puts it back if something else dims it. */
object Torch {
    private lateinit var cm: CameraManager
    lateinit var prefs: SharedPreferences
    private var id: String? = null
    private val main = Handler(Looper.getMainLooper())

    /** Highest strength level this phone allows (1 means only on or off). */
    var maxLevel = 1; private set
    var defaultLevel = 1; private set
    val hasFlash get() = id != null

    private val _on = MutableStateFlow(false)
    val on: StateFlow<Boolean> = _on
    private val _level = MutableStateFlow(1)
    /** The level you chose. */
    val level: StateFlow<Int> = _level
    /** Set while SOS or strobe drives the LED, so the "put it back" check stays quiet. */
    @Volatile var blinking = false
    private var listeners = mutableListOf<() -> Unit>()

    fun init(ctx: Context) {
        if (::cm.isInitialized) return
        prefs = ctx.getSharedPreferences("flash", Context.MODE_PRIVATE)
        cm = ctx.getSystemService(CameraManager::class.java)
        id = runCatching {
            cm.cameraIdList.firstOrNull { cid ->
                val c = cm.getCameraCharacteristics(cid)
                c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
        }.getOrNull()
        if (Build.VERSION.SDK_INT >= 33) id?.let { cid ->
            runCatching {
                val c = cm.getCameraCharacteristics(cid)
                maxLevel = (c.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1).coerceAtLeast(1)
                defaultLevel = (c.get(CameraCharacteristics.FLASH_INFO_STRENGTH_DEFAULT_LEVEL) ?: maxLevel).coerceIn(1, maxLevel)
            }
        }
        _level.value = prefs.getInt("level", maxLevel).coerceIn(1, maxLevel)
        cm.registerTorchCallback(object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                if (cameraId != id) return
                if (!blinking && _on.value != enabled) { _on.value = enabled; tell() }
            }
            override fun onTorchStrengthLevelChanged(cameraId: String, newStrengthLevel: Int) {
                if (cameraId != id || blinking || !_on.value) return
                // Something set another level (the phone's own torch often starts dim): put yours back.
                if (keepLevel && newStrengthLevel != _level.value) main.postDelayed({ if (_on.value && !blinking) light(_level.value) }, 120)
            }
        }, main)
    }

    val keepLevel get() = prefs.getBoolean("keep_level", true)
    fun percent(l: Int = _level.value) = if (maxLevel <= 1) 100 else ((l * 100f) / maxLevel).toInt().coerceIn(1, 100)

    /** Raw LED on at a level, without touching state. Returns false if the LED could not be used. */
    fun light(l: Int): Boolean {
        val cid = id ?: return false
        return runCatching {
            if (Build.VERSION.SDK_INT >= 33 && maxLevel > 1) cm.turnOnTorchWithStrengthLevel(cid, l.coerceIn(1, maxLevel))
            else cm.setTorchMode(cid, true)
        }.isSuccess
    }

    fun dark(): Boolean { val cid = id ?: return false; return runCatching { cm.setTorchMode(cid, false) }.isSuccess }

    fun turnOn(): Boolean { val ok = light(_level.value); if (ok) { _on.value = true; tell() }; return ok }
    fun turnOff() { blinking = false; dark(); _on.value = false; tell() }

    fun setLevel(l: Int) {
        val v = l.coerceIn(1, maxLevel)
        _level.value = v
        prefs.edit().putInt("level", v).apply()
        if (_on.value && !blinking) light(v)
        tell()
    }

    fun step(up: Boolean) = setLevel(_level.value + if (up) 1 else -1)

    fun onChange(f: () -> Unit) { listeners += f }
    fun removeListener(f: () -> Unit) { listeners.remove(f) }
    fun tellNow() = tell()
    private fun tell() = main.post { listeners.toList().forEach { runCatching { it() } } }
}
