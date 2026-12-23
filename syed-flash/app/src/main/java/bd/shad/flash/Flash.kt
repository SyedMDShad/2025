package bd.shad.flash

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.widget.Toast
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Torch.init(this)
        Look.load()
        Torch.onChange { Flash.sync(); Widgets.updateAll(this) }
    }
}

/** What the LED does while it is on. */
enum class Mode(val title: String) { STEADY("Steady"), SOS("SOS"), STROBE("Strobe") }

/** One place that switches the light, used by the app, the widget, the tile and the side key. */
object Flash {
    private val _mode = MutableStateFlow(Mode.STEADY)
    val mode: StateFlow<Mode> = _mode
    /** When the auto off timer ends, as elapsedRealtime, or 0. */
    private val _offAt = MutableStateFlow(0L)
    val offAt: StateFlow<Long> = _offAt

    private val thread by lazy { HandlerThread("blink").apply { start() } }
    private val blink by lazy { Handler(thread.looper) }
    private val main = Handler(android.os.Looper.getMainLooper())
    private val timerEnd = Runnable { off(appCtx ?: return@Runnable) }
    private var appCtx: Context? = null

    val timerMin get() = Torch.prefs.getInt("timer_min", 0)
    val strobeHz get() = Torch.prefs.getInt("strobe_hz", 6).coerceIn(1, 15)

    fun isLit() = Torch.on.value || Torch.blinking
    private val _lit = MutableStateFlow(false)
    /** True while the LED is on, blinking included. */
    val lit: StateFlow<Boolean> = _lit
    fun sync() {
        _lit.value = isLit()
        // Something else put the light out (the camera, the phone's own button): the timer ends with it.
        if (!isLit()) stopTimer()
    }

    /** Picks a mode; it only lights up if the light is already on. */
    fun pick(ctx: Context, m: Mode) { if (isLit()) on(ctx, m) else _mode.value = m }

    fun toggle(ctx: Context) { if (isLit()) off(ctx) else on(ctx) }

    fun on(ctx: Context, m: Mode = Mode.STEADY): Boolean {
        Torch.init(ctx); appCtx = ctx.applicationContext
        stopBlink()
        _mode.value = m
        val ok = if (!Torch.ready()) false else if (m == Mode.STEADY) Torch.turnOn() else { startBlink(m); true }
        if (ok) { armTimer(); keepAlive(ctx) }
        else Toast.makeText(ctx.applicationContext, if (Torch.hasFlash) "The flash is busy. Close the camera and try again." else "No flashlight found on this phone.", Toast.LENGTH_SHORT).show()
        return ok
    }

    fun off(ctx: Context) {
        Torch.init(ctx)
        stopBlink(); Torch.turnOff()
        _mode.value = Mode.STEADY
        stopTimer()
        // TorchService sees that the light is out and ends itself. Stopping it from here could hit it before it has started.
    }

    private fun stopTimer() { main.removeCallbacks(timerEnd); _offAt.value = 0 }

    fun setTimer(min: Int) {
        Torch.prefs.edit().putInt("timer_min", min).apply()
        if (isLit()) { armTimer(); Torch.tellNow() }
    }

    fun setStrobe(hz: Int) { Torch.prefs.edit().putInt("strobe_hz", hz.coerceIn(1, 15)).apply() }

    private fun armTimer() {
        main.removeCallbacks(timerEnd)
        val m = timerMin
        if (m <= 0) { _offAt.value = 0; return }
        _offAt.value = SystemClock.elapsedRealtime() + m * 60_000L
        main.postDelayed(timerEnd, m * 60_000L)
    }

    /** A small notification keeps the light from going out when the app is closed, and gives you an Off button. */
    private fun keepAlive(ctx: Context) {
        runCatching { ctx.applicationContext.startForegroundService(Intent(ctx, TorchService::class.java)) }
    }

    // SOS: ... --- ...  (unit 200 ms)
    private val sos = listOf(1, 1, 1, 1, 1, 3, 3, 1, 3, 1, 3, 3, 1, 1, 1, 1, 1, 7)

    private fun startBlink(m: Mode) {
        Torch.blinking = true
        val gen = ++generation
        blink.post(object : Runnable {
            var i = 0
            override fun run() {
                synchronized(lock) {
                    if (gen != generation) return
                    if (i % 2 == 0) Torch.light(Torch.level.value) else Torch.dark()
                }
                val wait = if (m == Mode.SOS) sos[i % sos.size] * 200L else (500L / strobeHz)
                i++
                blink.postDelayed(this, wait)
            }
        })
        Torch.tellNow()
    }

    /** Keeps a flash that is just starting from lighting the LED after it was switched off. */
    private val lock = Any()
    @Volatile private var generation = 0
    private fun stopBlink() {
        if (!Torch.blinking) return
        synchronized(lock) { generation++; Torch.dark() }
        blink.removeCallbacksAndMessages(null)
        Torch.blinking = false
    }
}
