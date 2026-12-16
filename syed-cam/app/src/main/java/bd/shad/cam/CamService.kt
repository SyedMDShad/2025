package bd.shad.cam

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Rect
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import android.util.Size
import android.view.OrientationEventListener
import android.view.Surface
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

/**
 * Runs the camera phone: the camera, the microphone, recording, alerts and the small web server that
 * the viewer phone connects to. It only runs after the user presses Start, and always shows a notification.
 */
class CamService : LifecycleService() {
    companion object {
        const val TAG = "SyedCam"
        const val ACTION_START = "bd.shad.cam.START"
        const val ACTION_STOP = "bd.shad.cam.STOP"
        const val CH_CAM = "camera"
        const val CH_ALERTS = "alerts"
        private const val NOTE_ID = 41
        @Volatile var instance: CamService? = null; private set

        fun start(ctx: Context) {
            ContextCompat.startForegroundService(ctx, Intent(ctx, CamService::class.java).setAction(ACTION_START))
        }
        fun stop(ctx: Context) {
            instance?.let { ctx.startService(Intent(ctx, CamService::class.java).setAction(ACTION_STOP)) }
        }

        fun channels(ctx: Context) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CH_CAM, "Camera running", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shows while this phone works as a camera"
            })
            nm.createNotificationChannel(NotificationChannel(CH_ALERTS, "Motion and sound alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Motion, crying and other alerts from your cameras"
            })
            nm.createNotificationChannel(NotificationChannel(ViewerService.CH_WATCH, "Watching cameras", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shows while SYED Cam keeps listening to a camera"
            })
        }
    }

    var mode: Mode = Mode.CCTV; private set
    var audio: AudioHub? = null; private set
    private var server: CamServer? = null
    var serverPort = 0; private set
    private val engine by lazy { Engine(this) }
    private var frameExec: ExecutorService? = null
    private var provider: ProcessCameraProvider? = null
    private var analysis: ImageAnalysis? = null
    private var camera: Camera? = null
    private var wake: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var nsd: NsdManager? = null
    private var nsdListener: NsdManager.RegistrationListener? = null
    private var orientation: OrientationEventListener? = null
    private var rotation = Surface.ROTATION_90
    private var lm: LocationManager? = null
    private var sensors: SensorManager? = null
    private val main = Handler(Looper.getMainLooper())
    private val sound = SoundDetector()
    private var startedAt = 0L

    // Recording
    @Volatile private var recorder: Recorder? = null
    @Volatile var manual: Boolean? = null
    @Volatile private var lastMotion = 0L
    @Volatile private var lastSound = 0L
    private var motionHits = 0
    private var segStart = 0L
    @Volatile private var storageFull = false
    private var lastPrune = 0L
    @Volatile private var lastClosed: File? = null
    @Volatile private var lastClosedAt = 0L
    private val lastAlert = HashMap<String, Long>()
    private var nightOn = false
    private var nightSince = 0L
    private var lowBatterySent = false
    private var lastBump = 0L

    override fun onCreate() {
        super.onCreate()
        Prefs.init(this); Data.init(this)
        channels(this)
        instance = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_STOP -> { stopEverything(); return START_NOT_STICKY }
            else -> if (!Live.running.value && !Live.starting.value) begin()
        }
        return START_NOT_STICKY
    }

    private fun has(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

    private fun begin() {
        mode = Prefs.mode
        Live.mode.value = mode
        Live.starting.value = true
        Live.error.value = ""
        Live.nightOverride.value = null
        Live.torch.value = false
        manual = null
        startedAt = System.currentTimeMillis()
        var types = 0
        if (has(Manifest.permission.CAMERA)) types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
        if (has(Manifest.permission.RECORD_AUDIO)) types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        val wantGps = mode == Mode.DASH && Prefs.dashSpeed && has(Manifest.permission.ACCESS_FINE_LOCATION)
        if (wantGps) types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        if (types and ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA == 0) {
            Live.error.value = "SYED Cam needs the camera permission."
            Live.starting.value = false
            // Must still call startForeground once before stopping.
            runCatching { ServiceCompat.startForeground(this, NOTE_ID, note(), 0) }
            stopSelf(); return
        }
        try {
            ServiceCompat.startForeground(this, NOTE_ID, note(), types)
        } catch (t: Throwable) {
            Log.w(TAG, "startForeground failed", t)
            Live.error.value = "Android did not let the camera start. Open SYED Cam and press Start again."
            Live.starting.value = false
            stopSelf(); return
        }
        wake = (getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SyedCam:camera").apply {
            setReferenceCounted(false); acquire()
        }
        wifiLock = runCatching {
            (applicationContext.getSystemService(WIFI_SERVICE) as WifiManager)
                .createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "SyedCam:wifi").apply { setReferenceCounted(false); acquire() }
        }.getOrNull()

        // Microphone
        Live.noMic.value = true
        if (has(Manifest.permission.RECORD_AUDIO)) {
            val a = AudioHub()
            if (a.start()) {
                audio = a; Live.noMic.value = false
                a.onLevel = { db, cross -> onSoundLevel(db, cross) }
                a.listeners.add { s, n, pts -> recorder?.feedAudio(s, n, pts) }
            }
        }
        // Web server for viewers
        server = CamServer(this).also { serverPort = it.start(Prefs.port) }
        Log.i(TAG, "server port $serverPort")
        if (serverPort <= 0) Live.error.value = "Could not open the network port. Viewers cannot connect."
        else registerNsd()
        // Camera
        frameExec = Executors.newSingleThreadExecutor { r -> Thread(r, "frames").apply { priority = Thread.MAX_PRIORITY - 1 } }
        setupOrientation()
        bindCamera()
        if (mode == Mode.DASH) {
            if (wantGps) startGps()
            if (Prefs.dashBumpLock) startBumpSensor()
            if (!Prefs.dashAutoRec) manual = null
        }
        registerReceiver(battery, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        Live.running.value = true
        Live.starting.value = false
        main.postDelayed(watchdog, 5000)
    }

    private val watchdog = object : Runnable {
        override fun run() {
            if (!Live.running.value) return
            val now = System.currentTimeMillis()
            if (engine.lastFrameAt > 0 && now - engine.lastFrameAt > 8000 && provider != null) {
                Log.w(TAG, "no camera pictures for 8 s, starting the camera again")
                bindCamera()
                engine.lastFrameAt = now
            }
            if (Live.speedKmh.value >= 0 && now - lastFix > 6000) Live.speedKmh.value = -1f
            updateNote()
            main.postDelayed(this, 5000)
        }
    }

    // ---------- Camera ----------

    private fun targetRotation(): Int = when (Prefs.orient) {
        1 -> Surface.ROTATION_0
        2 -> Surface.ROTATION_90
        else -> rotation
    }

    private fun setupOrientation() {
        rotation = if (Prefs.orient == 1) Surface.ROTATION_0 else Surface.ROTATION_90
        orientation = object : OrientationEventListener(this) {
            override fun onOrientationChanged(deg: Int) {
                if (deg == ORIENTATION_UNKNOWN) return
                val r = when (deg) {
                    in 45 until 135 -> Surface.ROTATION_270
                    in 135 until 225 -> Surface.ROTATION_180
                    in 225 until 315 -> Surface.ROTATION_90
                    else -> Surface.ROTATION_0
                }
                if (r != rotation) {
                    rotation = r
                    if (Prefs.orient == 0) analysis?.targetRotation = r
                }
            }
        }.also { if (it.canDetectOrientation()) it.enable() }
    }

    fun bindCamera() {
        val fut = ProcessCameraProvider.getInstance(this)
        fut.addListener({
            try {
                val p = fut.get(); provider = p
                p.unbindAll()
                val hasBack = runCatching { p.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false)
                val hasFront = runCatching { p.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) }.getOrDefault(false)
                val sel = when {
                    Prefs.front && hasFront -> CameraSelector.DEFAULT_FRONT_CAMERA
                    hasBack -> CameraSelector.DEFAULT_BACK_CAMERA
                    hasFront -> CameraSelector.DEFAULT_FRONT_CAMERA
                    else -> { Live.error.value = "No camera found on this phone."; return@addListener }
                }
                val size = when (Prefs.quality) { 0 -> Size(640, 480); 2 -> Size(1920, 1080); else -> Size(1280, 720) }
                val rs = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(if (Prefs.quality == 0) AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY else AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(ResolutionStrategy(size, ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                    .build()
                val a = ImageAnalysis.Builder()
                    .setResolutionSelector(rs)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageRotationEnabled(true)
                    .setTargetRotation(targetRotation())
                    .build()
                a.setAnalyzer(frameExec!!, engine)
                analysis = a
                camera = p.bindToLifecycle(this, sel, a)
                Live.torch.value = false
                nightApplied = null
                Log.i(TAG, "camera bound, front=${sel == CameraSelector.DEFAULT_FRONT_CAMERA}")
            } catch (t: Throwable) {
                Log.w(TAG, "camera bind failed", t)
                Live.error.value = "The camera could not start: ${t.message ?: t.javaClass.simpleName}. Close other camera apps and try again."
            }
        }, ContextCompat.getMainExecutor(this))
    }

    fun switchCamera() { Prefs.front = !Prefs.front; main.post { bindCamera() } }

    fun setTorch(on: Boolean) {
        val c = camera ?: return
        if (c.cameraInfo.hasFlashUnit()) { c.cameraControl.enableTorch(on); Live.torch.value = on }
    }

    fun hasTorch() = camera?.cameraInfo?.hasFlashUnit() == true

    private var nightApplied: Boolean? = null

    private fun nightSetting(): Int = when (mode) { Mode.CCTV -> Prefs.cctvNight; Mode.BABY -> Prefs.babyNight; Mode.DASH -> Prefs.dashNight }

    /** Called for each picture with its light level (0..255). */
    fun nightActive(bright: Int, now: Long): Boolean {
        val o = Live.nightOverride.value
        val on = when {
            o != null -> o
            nightSetting() == 0 -> false
            nightSetting() == 2 -> true
            else -> {
                if (!nightOn && bright < 55) { nightOn = true; nightSince = now }
                else if (nightOn && bright > 120 && now - nightSince > 60_000) nightOn = false
                nightOn
            }
        }
        if (Live.night.value != on) Live.night.value = on
        if (nightApplied != on) {
            nightApplied = on
            main.post {
                runCatching {
                    val c = camera ?: return@post
                    val range = c.cameraInfo.exposureState.exposureCompensationRange
                    if (c.cameraInfo.exposureState.isExposureCompensationSupported)
                        c.cameraControl.setExposureCompensationIndex(if (on) range.upper else 0)
                }
            }
        }
        return on
    }

    // ---------- Motion and sound ----------

    fun wantsMotion() = mode == Mode.CCTV || (mode == Mode.BABY && Prefs.babyMotion)
    fun motionSens() = Prefs.motionSens

    fun onMotion(frac: Float, now: Long) {
        if (!wantsMotion()) { if (Live.motion.value != 0f) Live.motion.value = 0f; return }
        val trig = engine.motion.trigger(Prefs.motionSens)
        Live.motion.value = (frac / (trig * 2)).coerceIn(0f, 1f)
        if (now - startedAt < 4000) return
        if (frac > trig) motionHits++ else motionHits = 0
        if (motionHits >= 2) {
            lastMotion = now
            if (mode == Mode.CCTV && Prefs.motionAlert) alert("motion", "Motion seen", 30_000)
            if (mode == Mode.BABY) alert("motion", "Your baby is moving", 60_000)
        }
    }

    private fun onSoundLevel(db: Double, cross: Float) {
        Live.sound.value = ((db + 70) / 70).toFloat().coerceIn(0f, 1f)
        if (mode != Mode.BABY) return
        if (System.currentTimeMillis() - startedAt < 3000) return
        if (Live.talking.value) return
        when (sound.feed(db, cross, Prefs.soundSens)) {
            "cry" -> { lastSound = System.currentTimeMillis(); alert("cry", "Your baby may be crying", 30_000) }
            "loud" -> { lastSound = System.currentTimeMillis(); alert("sound", "Sound in the baby's room", 30_000) }
        }
    }

    /** Saves an alert with a picture and sends it to every viewer that listens for alerts. */
    fun alert(type: String, text: String, gapMs: Long) {
        val now = System.currentTimeMillis()
        synchronized(lastAlert) {
            if (now - (lastAlert[type] ?: 0L) < gapMs) return
            lastAlert[type] = now
        }
        var done = false
        val finish = { jpeg: ByteArray? ->
            synchronized(this) {
                if (!done) {
                    done = true
                    var name = ""
                    if (jpeg != null) {
                        name = "ev_$now.jpg"
                        runCatching { File(Data.eventsDir, name).writeBytes(jpeg) }.onFailure { name = "" }
                    }
                    val e = CamEvent(now, type, text, name)
                    Data.addEvent(e)
                    Live.lastEvent.value = e
                    EventHub.publish(e)
                    Log.i(TAG, "alert $type: $text")
                }
            }
        }
        engine.snapJobs.add { finish(it) }
        main.postDelayed({ finish(null) }, 2500)
    }

    /** A picture of the camera now (for the viewer's snapshot button). */
    fun snapshot(timeoutMs: Long = 3000): ByteArray? {
        val latch = java.util.concurrent.CountDownLatch(1)
        var got: ByteArray? = null
        engine.snapJobs.add { got = it; latch.countDown() }
        latch.await(timeoutMs, TimeUnit.MILLISECONDS)
        return got ?: FrameHub.latest()
    }

    // ---------- Recording ----------

    private fun segMs(): Long = if (mode == Mode.DASH) Prefs.dashSegMin.coerceIn(1, 10) * 60_000L else 5 * 60_000L

    fun autoWants(now: Long): Boolean = when (mode) {
        Mode.CCTV -> when (Prefs.cctvRecord) { 2 -> true; 1 -> lastMotion > 0 && now - lastMotion < 15_000; else -> false }
        Mode.BABY -> when (Prefs.babyRecord) {
            2 -> true
            1 -> (lastSound > 0 && now - lastSound < 30_000) || (Prefs.babyMotion && lastMotion > 0 && now - lastMotion < 15_000)
            else -> false
        }
        Mode.DASH -> Prefs.dashAutoRec
    }

    fun wantsRecording(now: Long) = (manual ?: autoWants(now)) && !storageFull

    /** Record button: turns recording on or off by hand (until the camera is stopped). */
    fun setManual(on: Boolean) {
        manual = on
        if (on) storageFull = false
    }

    /** Runs on the camera thread for every finished picture. */
    fun onFrame(bmp: Bitmap, rect: Rect, now: Long) {
        val want = wantsRecording(now)
        var r = recorder
        if (want && r == null) r = openRecorder(bmp.width, bmp.height, now)
        else if (!want && r != null) { closeRecorder(); r = null }
        else if (r != null && now - segStart > segMs()) { closeRecorder(); r = openRecorder(bmp.width, bmp.height, now) }
        if (r == null) return
        try {
            r.drawFrame(bmp, rect)
        } catch (t: Throwable) {
            if (!Recorder.surfaceBroken && r.frames == 0) {
                Log.w(TAG, "fast recording does not work on this phone, using the safe way", t)
                Recorder.surfaceBroken = true
                recorder = null
                r.stop()
            } else Log.w(TAG, "recording frame failed", t)
        }
    }

    private fun bitrate(w: Int, h: Int): Int {
        val px = w * h
        return when {
            px >= 1920 * 1000 -> 6_000_000
            px >= 1280 * 700 -> 3_000_000
            else -> 1_500_000
        }
    }

    private fun openRecorder(w: Int, h: Int, now: Long): Recorder? {
        if (now - lastPrune > 30_000) {
            lastPrune = now
            val removed = Clips.prune(this, Prefs.limitGb * (1L shl 30))
            if (removed > 0) Log.i(TAG, "loop recording removed $removed old clips")
        }
        if (Clips.freeBytes(this) < (400L shl 20)) {
            storageFull = true
            alert("storage", "Phone storage is full. Recording stopped.", 600_000)
            return null
        }
        val f = Clips.newFile(this, mode, now)
        Clips.active.add(f.name)
        val withAudio = Prefs.recordAudio && audio != null
        val r = Recorder.create(f, w, h, bitrate(w, h), audio?.rate ?: 32000, withAudio) { rec, ok -> onClipDone(rec, ok) }
        if (r == null) {
            Clips.active.remove(f.name)
            Live.error.value = "Recording could not start on this phone."
            manual = false
            return null
        }
        recorder = r
        segStart = now
        if (!Live.recording.value) { Live.recording.value = true; Live.recSince.value = now; updateNote() }
        return r
    }

    private fun closeRecorder() {
        val r = recorder ?: return
        recorder = null
        r.stop()
        main.postDelayed({ if (recorder == null && Live.recording.value) { Live.recording.value = false; updateNote() } }, 300)
    }

    private fun onClipDone(r: Recorder, ok: Boolean) {
        var f = r.file
        if (ok && r.lockOnDone) Clips.parse(f)?.let { f = Clips.setLocked(this, it, true) }
        Clips.active.remove(r.file.name)
        if (ok) { lastClosed = f; lastClosedAt = System.currentTimeMillis(); Log.i(TAG, "clip saved ${f.name} ${f.length()}") }
        if (ok) Thread { runCatching { Clips.thumb(this, f) } }.start()
    }

    /** Keeps the clip being recorded (and the one just before it) safe from loop recording. */
    fun lockClip(auto: Boolean = false): Boolean {
        var any = false
        recorder?.let { it.lockOnDone = true; any = true }
        val lc = lastClosed
        if (lc != null && System.currentTimeMillis() - lastClosedAt < 90_000 && lc.exists()) {
            Clips.parse(lc)?.let { c -> if (!c.locked) { lastClosed = Clips.setLocked(this, c, true); any = true } }
        }
        if (!any && recorder == null) {
            Clips.list(this).firstOrNull()?.let { c -> if (!c.locked) { Clips.setLocked(this, c, true); any = true } }
        }
        if (any) alert(if (auto) "bump" else "lock", if (auto) "Hard bump. The clip was locked." else "Clip locked", 5_000)
        return any
    }

    // ---------- Dashcam extras ----------

    @Volatile private var lastFix = 0L
    private val gps = LocationListener { loc: Location ->
        lastFix = System.currentTimeMillis()
        Live.speedKmh.value = if (loc.hasSpeed()) loc.speed * 3.6f else 0f
    }

    @SuppressLint("MissingPermission")
    private fun startGps() {
        val m = getSystemService(LOCATION_SERVICE) as LocationManager
        lm = m
        runCatching {
            if (m.isProviderEnabled(LocationManager.GPS_PROVIDER))
                m.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, gps, Looper.getMainLooper())
            else Live.error.value = "Turn on Location to see the speed on the dashcam video."
        }
    }

    private val bump = object : SensorEventListener {
        override fun onSensorChanged(e: SensorEvent) {
            val g = sqrt(e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2])
            val now = System.currentTimeMillis()
            if (g > 2.6f * SensorManager.GRAVITY_EARTH && now - lastBump > 15_000 && now - startedAt > 5000) {
                lastBump = now
                if (recorder != null) lockClip(auto = true)
            }
        }
        override fun onAccuracyChanged(s: Sensor?, a: Int) {}
    }

    private fun startBumpSensor() {
        val sm = getSystemService(SENSOR_SERVICE) as SensorManager
        sensors = sm
        sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sm.registerListener(bump, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    private val battery = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val pct = if (level >= 0 && scale > 0) level * 100 / scale else -1
            val plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            Live.battery.value = pct; Live.charging.value = plugged
            if (pct in 0..15 && !plugged && !lowBatterySent) { lowBatterySent = true; alert("battery", "Camera battery is low ($pct%)", 600_000) }
            if (plugged || pct > 25) lowBatterySent = false
        }
    }

    // ---------- Finding this camera on the Wi-Fi ----------

    private fun registerNsd() {
        val m = getSystemService(NSD_SERVICE) as NsdManager
        nsd = m
        val info = NsdServiceInfo().apply {
            serviceName = "SYED Cam ${Prefs.camName}".take(60)
            serviceType = "_syedcam._tcp."
            port = serverPort
            setAttribute("token", Prefs.token)
            setAttribute("mode", mode.key)
            setAttribute("name", Prefs.camName.take(40))
        }
        val l = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(s: NsdServiceInfo) { Log.i(TAG, "nsd registered ${s.serviceName}") }
            override fun onRegistrationFailed(s: NsdServiceInfo, e: Int) { Log.w(TAG, "nsd register failed $e") }
            override fun onServiceUnregistered(s: NsdServiceInfo) {}
            override fun onUnregistrationFailed(s: NsdServiceInfo, e: Int) {}
        }
        nsdListener = l
        runCatching { m.registerService(info, NsdManager.PROTOCOL_DNS_SD, l) }
    }

    // ---------- Notification ----------

    private fun note(): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop = PendingIntent.getService(this, 1, Intent(this, CamService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val rec = Live.recording.value
        val viewers = Live.viewers.value
        val text = buildString {
            append(if (rec) "Recording" else "Live, not recording")
            if (viewers > 0) append(" · $viewers watching")
        }
        return NotificationCompat.Builder(this, CH_CAM)
            .setSmallIcon(R.drawable.ic_note)
            .setContentTitle(if (rec) "● REC  SYED Cam ${mode.label}" else "SYED Cam ${mode.label} is on")
            .setContentText(text)
            .setColor(0xFFFF3B30.toInt())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(0, "Stop camera", stop)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private var lastNoteKey = ""
    fun updateNote() {
        if (!Live.running.value) return
        val key = "${Live.recording.value}/${Live.viewers.value}"
        if (key == lastNoteKey) return
        lastNoteKey = key
        runCatching { getSystemService(NotificationManager::class.java).notify(NOTE_ID, note()) }
    }

    // ---------- Stop ----------

    private fun stopEverything() {
        if (!Live.running.value && !Live.starting.value) { stopSelf(); return }
        teardown()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private var tornDown = false
    private fun teardown() {
        if (tornDown) return
        tornDown = true
        main.removeCallbacks(watchdog)
        Live.running.value = false
        Live.starting.value = false
        val r = recorder
        recorder = null
        r?.let { it.stop(); runCatching { it.finished.await(4, TimeUnit.SECONDS) } }
        Live.recording.value = false
        runCatching { provider?.unbindAll() }
        analysis?.clearAnalyzer()
        frameExec?.shutdown()
        orientation?.disable()
        audio?.stop(); audio = null
        server?.stop(); server = null
        runCatching { nsdListener?.let { nsd?.unregisterService(it) } }
        runCatching { lm?.removeUpdates(gps) }
        runCatching { sensors?.unregisterListener(bump) }
        runCatching { unregisterReceiver(battery) }
        runCatching { wake?.release() }
        runCatching { wifiLock?.release() }
        Live.preview.value = null
        Live.motion.value = 0f; Live.sound.value = 0f; Live.viewers.value = 0
        Live.speedKmh.value = -1f; Live.torch.value = false; Live.night.value = false
        FrameHub.clear()
        Log.i(TAG, "camera stopped")
    }

    override fun onDestroy() {
        teardown()
        instance = null
        super.onDestroy()
    }
}
