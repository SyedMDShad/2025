package bd.shad.flash

import android.content.Context
import android.content.SharedPreferences
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The back LED. Always turns on at the level you chose, and puts it back if something else dims it. */
object Torch {
    private const val SETTLE_MS = 1200L
    private lateinit var cm: CameraManager
    lateinit var prefs: SharedPreferences
    private var id: String? = null
    private val main = Handler(Looper.getMainLooper())

    /** Highest strength level this phone allows (1 means only on or off). */
    var maxLevel = 1; private set
    val hasFlash get() = id != null

    private val _on = MutableStateFlow(false)
    val on: StateFlow<Boolean> = _on
    private val _level = MutableStateFlow(1)
    /** The level you chose. */
    val level: StateFlow<Int> = _level
    /** Set while SOS or strobe drives the LED, so the "put it back" check stays quiet. */
    @Volatile var blinking = false
    private val listeners = mutableListOf<() -> Unit>()

    fun init(ctx: Context) {
        if (::cm.isInitialized) return
        prefs = ctx.getSharedPreferences("flash", Context.MODE_PRIVATE)
        cm = ctx.getSystemService(CameraManager::class.java)
        find()
        cm.registerTorchCallback(object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                if (cameraId != id) return
                hw = enabled
                if (!blinking && !settling()) follow()
            }
            override fun onTorchModeUnavailable(cameraId: String) {
                // The camera took the LED, so the light is out.
                if (cameraId != id) return
                hw = false
                if (!blinking && !settling()) follow()
            }
            override fun onTorchStrengthLevelChanged(cameraId: String, newStrengthLevel: Int) {
                // Something else changed the level while your light is on: put yours back.
                if (cameraId != id || blinking || !mine || !keepLevel || newStrengthLevel == _level.value) return
                main.removeCallbacks(putBack)
                main.postDelayed(putBack, 120)
            }
        }, main)
    }

    /** What the phone last said about the LED, null until it says something. */
    private var hw: Boolean? = null
    /** True while the light was switched on by this app. */
    private var mine = false
    /** Right after a switch the phone can still report the old state; until then our own state counts. */
    private var settleUntil = 0L
    private fun settling() = SystemClock.elapsedRealtime() < settleUntil
    private val settled = Runnable { if (!blinking) follow() }
    private val putBack = Runnable { if (mine && _on.value && !blinking) light(_level.value) }

    private fun settle() {
        settleUntil = SystemClock.elapsedRealtime() + SETTLE_MS
        main.removeCallbacks(settled)
        main.postDelayed(settled, SETTLE_MS + 20)
    }

    private fun follow() {
        val now = hw ?: return
        if (_on.value == now) return
        if (!now) mine = false
        _on.value = now
        tell()
    }

    /** Looks up the back LED and its levels. Tried again later if the camera service was not ready. */
    private fun find() {
        if (id != null) return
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
            }
        }
        _level.value = prefs.getInt("level", maxLevel).coerceIn(1, maxLevel)
    }

    val keepLevel get() = prefs.getBoolean("keep_level", true)
    fun percent(l: Int = _level.value) = if (maxLevel <= 1) 100 else ((l * 100f) / maxLevel).toInt().coerceIn(1, 100)

    /** Raw LED on at a level, without touching state. Returns false if the LED could not be used. */
    fun light(l: Int): Boolean {
        val cid = id ?: return false
        if (Build.VERSION.SDK_INT >= 33 && maxLevel > 1) {
            val r = runCatching { cm.turnOnTorchWithStrengthLevel(cid, l.coerceIn(1, maxLevel)) }
            if (r.isSuccess) return true
            if (r.exceptionOrNull() is CameraAccessException) return false
        }
        return runCatching { cm.setTorchMode(cid, true) }.isSuccess
    }

    fun dark(): Boolean { val cid = id ?: return false; return runCatching { cm.setTorchMode(cid, false) }.isSuccess }

    /** False if this phone has no flash the app can use. */
    fun ready(): Boolean { find(); return hasFlash }

    fun turnOn(): Boolean {
        settle()
        val ok = light(_level.value)
        mine = ok
        if (ok) { _on.value = true; tell() }
        return ok
    }

    fun turnOff() {
        settle()
        mine = false
        dark(); _on.value = false; tell()
    }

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
