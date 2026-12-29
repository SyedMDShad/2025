package bd.shad.map

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import bd.shad.map.route.LL
import bd.shad.map.route.Progress
import bd.shad.map.route.Route
import bd.shad.map.route.Spot
import bd.shad.map.route.Travel
import bd.shad.map.route.Turn
import bd.shad.map.route.distance
import bd.shad.map.route.say
import bd.shad.map.tools.MainBar
import bd.shad.map.tools.PathLog
import java.util.Locale
import java.util.concurrent.Executors

/** Guides along a trip: follows the position, speaks before each turn, finds a new way after a wrong one. */
object Guide {
    var on by mutableStateOf(false); private set
    var route by mutableStateOf<Route?>(null); private set
    var spot by mutableStateOf<Spot?>(null); private set
    var arrived by mutableStateOf(false); private set
    var searching by mutableStateOf(false); private set
    var goal by mutableStateOf(""); private set

    private lateinit var app: Context
    private var progress: Progress? = null
    private var stops = listOf<LL>()
    private val work = Executors.newSingleThreadExecutor()
    private val ui = Handler(Looper.getMainLooper())
    private var voice: Voice? = null
    /** Which announcements were made: step number * 4 + how close. */
    private val said = HashSet<Int>()
    private var lastNew = 0L
    /** the way he goes, for the trip tools; they take it in from files/guided */
    private var log: PathLog? = null
    private var logFile: java.io.File? = null
    private val hear: (Location) -> Unit = { moved(it) }

    /** [stops] are the places still to visit, the goal last. */
    fun start(ctx: Context, r: Route, stops: List<LL>, name: String) {
        app = ctx.applicationContext
        this.stops = stops
        goal = name
        take(r)
        arrived = false
        spot = null
        on = true
        if (log == null) {
            val now = System.currentTimeMillis()
            logFile = java.io.File(java.io.File(app.filesDir, "guided"), "$now.part")
            log = PathLog(logFile!!, now, when (r.travel) { Travel.CAR -> "Car"; Travel.BIKE -> "Motorbike"; Travel.CYCLE -> "Bike"; Travel.WALK -> "Walk" })
        }
        Engine.follow = true
        if (voice == null) voice = Voice(app)
        Locator.listen(hear)
        Locator.start(app, "guide")
        try {
            ContextCompat.startForegroundService(app, Intent(app, GuideService::class.java))
        } catch (e: Exception) {
            // Without it the guide still works while the app is on the screen
        }
        restAt = Locator.here; restSince = SystemClock.elapsedRealtime()
        ui.removeCallbacks(rest)
        ui.postDelayed(rest, 60_000L)
        r.steps.firstOrNull()?.let { voice?.say(it.say(true), it.say(false)) }
        Locator.last?.let { moved(it) }
    }

    private var restAt: LL? = null
    private var restSince = 0L

    /** GPS costs much battery: the guide ends by itself 5 minutes after arriving, or after 2 hours in one place. */
    private val rest = object : Runnable {
        override fun run() {
            if (!on) return
            val now = SystemClock.elapsedRealtime()
            val here = Locator.here
            val was = restAt
            if (!arrived && here != null && (was == null || distance(was, here) > 300)) {
                restAt = here
                restSince = now
            }
            if (now - restSince > (if (arrived) 5 else 120) * 60_000L) stop() else ui.postDelayed(this, 60_000L)
        }
    }

    fun stop() {
        if (!on) return
        ui.removeCallbacks(rest)
        on = false
        log?.flush()
        logFile?.let { it.renameTo(java.io.File(it.path.removeSuffix(".part") + ".txt")) }
        log = null
        Engine.follow = false
        Locator.quiet(hear)
        Locator.stop(app, "guide")
        voice?.close()
        voice = null
        app.stopService(Intent(app, GuideService::class.java))
        route = null
        spot = null
        progress = null
        Locator.way = null
    }

    /** The way of the road under the position. */
    fun way(): Double? = spot?.let { progress?.way(it) }

    private fun take(r: Route) {
        route = r
        progress = Progress(r)
        said.clear()
    }

    private fun moved(l: Location) {
        val r = route ?: return
        val p = progress ?: return
        if (l.hasAccuracy() && l.accuracy > 120) return
        val here = LL(l.latitude, l.longitude)
        if (!arrived && (!l.hasAccuracy() || l.accuracy <= 40)) log?.add(System.currentTimeMillis(), l.latitude, l.longitude, if (l.hasSpeed()) l.speed * 3.6 else 0.0)
        val s = p.update(here, l.accuracy.toDouble(), if (l.hasBearing() && l.speed > 1.5f) l.bearing.toDouble() else null, l.speed.toDouble())
        spot = s
        if (arrived) return
        // A place on the way was reached
        if (stops.size > 1 && distance(here, stops.first()) < 60) stops = stops.drop(1)
        if (s.left < 25 || s.left < 60 && distance(here, stops.last()) < 35) {
            arrived = true
            restSince = SystemClock.elapsedRealtime()
            voice?.say("আপনি পৌঁছে গেছেন", "You have arrived")
            GuideService.update(app)
            return
        }
        if (s.offRoute) {
            again(l, here)
            return
        }
        announce(s, l.speed.toDouble(), r)
        GuideService.update(app)
    }

    private fun announce(s: Spot, speed: Double, r: Route) {
        val n = s.next ?: return
        if (n.turn == Turn.START) return
        val v = maxOf(speed, if (r.travel == Travel.WALK) 1.2 else 6.0)
        // Far: about half a minute before. Near: just in time to turn.
        val near = if (r.travel == Travel.WALK) 18.0 else (v * 6).coerceIn(35.0, 130.0)
        val far = if (r.travel == Travel.WALK) 60.0 else (v * 28).coerceIn(200.0, 900.0)
        val stage = when {
            s.toNext <= near -> 2
            s.toNext <= far -> 1
            else -> return
        }
        val key = s.nextNo * 4 + stage
        if (!said.add(key)) return
        if (stage == 2) {
            said.add(s.nextNo * 4 + 1)
            if (n.turn != Turn.ARRIVE) voice?.say(n.say(true), n.say(false))
        } else if (s.toNext > near * 1.6) {
            val m = roundly(s.toNext)
            val bn = if (m >= 1000) "${digits(trim(m / 1000.0))} কিলোমিটার" else "${digits(m.toString())} মিটার"
            val en = if (m >= 1000) "${trim(m / 1000.0)} kilometres" else "$m metres"
            if (n.turn == Turn.ARRIVE) voice?.say("$bn পরে আপনার গন্তব্য", "In $en you will arrive")
            else voice?.say("$bn পরে ${n.say(true)}", "In $en, ${n.say(false).replaceFirstChar { it.lowercase() }}")
        }
    }

    private fun trim(d: Double) = "%.1f".format(Locale.US, d).removeSuffix(".0")
    private fun roundly(m: Double) = when {
        m > 950 -> (Math.round(m / 100) * 100).toInt()
        m > 300 -> (Math.round(m / 50) * 50).toInt()
        else -> maxOf(10, (Math.round(m / 10) * 10).toInt())
    }

    private fun digits(s: String) = s.map { if (it in '0'..'9') '০' + (it - '0') else it }.joinToString("").replace(".", " দশমিক ")

    private fun again(l: Location, here: LL) {
        val now = System.currentTimeMillis()
        if (searching || now - lastNew < 6000) return
        lastNew = now
        searching = true
        val travel = route!!.travel
        val to = stops
        work.execute {
            val r = runCatching {
                Atlas.router()?.routes(listOf(here) + to, travel, if (l.hasBearing() && l.speed > 2) l.bearing.toDouble() else null, 0)?.firstOrNull()
            }.getOrNull()
            ui.post {
                searching = false
                if (on && r != null) {
                    take(r)
                    voice?.say("নতুন রাস্তা ঠিক করা হয়েছে", "New route")
                    Locator.last?.let { moved(it) }
                }
            }
        }
    }

    fun test(ctx: Context) {
        val v = Voice(ctx.applicationContext)
        v.say("২০০ মিটার পরে ডানে মোড় নিন", "In 200 metres, turn right")
        ui.postDelayed({ v.close() }, 9000)
    }
}

/** Speaks with the voice of the phone. Other sound gets quiet for a moment. */
private class Voice(ctx: Context) {
    private val am = ctx.getSystemService(AudioManager::class.java)
    private val attr = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attr).build()
    private var ready = false
    private var waiting: Pair<String, String>? = null
    private lateinit var tts: TextToSpeech

    init {
        tts = TextToSpeech(ctx) { ok ->
            if (ok == TextToSpeech.SUCCESS) {
                tts.setAudioAttributes(attr)
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) { am.abandonAudioFocusRequest(focus) }
                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) { am.abandonAudioFocusRequest(focus) }
                })
                ready = true
                waiting?.let { say(it.first, it.second) }
                waiting = null
            }
        }
    }

    fun say(bn: String, en: String) {
        if (!Store.speak) return
        if (!ready) {
            waiting = bn to en
            return
        }
        val bangla = Store.speakBangla && tts.isLanguageAvailable(Locale("bn", "BD")).let { it >= TextToSpeech.LANG_AVAILABLE }
        tts.language = if (bangla) Locale("bn", "BD") else Locale.ENGLISH
        am.requestAudioFocus(focus)
        tts.speak(if (bangla) bn else en, TextToSpeech.QUEUE_FLUSH, null, "g")
    }

    fun close() {
        runCatching {
            tts.stop()
            tts.shutdown()
            am.abandonAudioFocusRequest(focus)
        }
    }
}

/** Lets the guide go on with the screen off or another app open. The next turn shows in the notifications. */
class GuideService : Service() {
    companion object {
        private const val CH = "guide"
        private const val ID = 42
        private var last = ""

        private fun note(c: Context): Notification {
            val open = PendingIntent.getActivity(
                c, 1, MainBar.open(c, MainBar.MAP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val end = PendingIntent.getService(c, 2, Intent(c, GuideService::class.java).setAction("end"), PendingIntent.FLAG_IMMUTABLE)
            val s = Guide.spot
            val n = s?.next
            val title = when {
                Guide.arrived -> "You have arrived"
                n != null -> distanceText(s.toNext) + ": " + n.say(false)
                else -> "On the way"
            }
            val text = if (s != null && !Guide.arrived) "${timeText(s.secondsLeft)} · ${distanceText(s.left)} to ${Guide.goal}" else Guide.goal
            return Notification.Builder(c, CH).setSmallIcon(R.drawable.ic_note).setContentTitle(title).setContentText(text)
                .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open).setCategory(Notification.CATEGORY_NAVIGATION)
                .addAction(Notification.Action.Builder(null, "End", end).build()).build()
        }

        fun update(c: Context) {
            val s = Guide.spot
            val key = "${s?.nextNo} ${s?.let { distanceText(it.toNext) }} ${Guide.arrived}"
            if (key == last || !Guide.on) return
            last = key
            c.getSystemService(NotificationManager::class.java).notify(ID, note(c))
        }
    }

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CH, "Directions", NotificationManager.IMPORTANCE_LOW))
        if (intent?.action == "end") Guide.stop()
        if (!Guide.on) {
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            startForeground(ID, note(this), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } catch (e: Exception) {
            stopSelf()
        }
        return START_NOT_STICKY
    }
}

fun distanceText(m: Double): String = when {
    m < 95 -> "${maxOf(0, Math.round(m / 5) * 5)} m"
    m < 995 -> "${Math.round(m / 10) * 10} m"
    m < 99_500 -> "%.1f km".format(Locale.US, m / 1000)
    else -> "${Math.round(m / 1000)} km"
}

fun timeText(s: Double): String {
    val m = Math.round(s / 60).toInt()
    return when {
        m < 1 -> "1 min"
        m < 60 -> "$m min"
        m % 60 == 0 -> "${m / 60} h"
        else -> "${m / 60} h ${m % 60} min"
    }
}
