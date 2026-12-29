package bd.shad.map.tools

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import bd.shad.map.R
import bd.shad.map.route.LL
import bd.shad.map.route.distance
import bd.shad.steps.*
import com.shad.syed.core.*

/** The alarm that rings some kilometres before his stop. */
object Arrival {
    /** 0 off, 1 waiting for the place, 2 ringing */
    @Volatile var state = 0
    @Volatile var goal: Spot? = null
    @Volatile var before = 5.0
    @Volatile var here: LL? = null
    /** km in a straight line, -1 = no position yet */
    @Volatile var left = -1.0
    /** km/h toward the stop over the last minutes, 0 = not known */
    @Volatile var pace = 0.0
    private val past = ArrayDeque<Pair<Long, Double>>()

    fun reset(g: Spot, km: Double) { goal = g; before = km; left = -1.0; pace = 0.0; here = null; past.clear() }
    /** true when it has to ring now */
    fun feed(at: LL, now: Long): Boolean { val g = goal ?: return false; here = at; left = distance(at, g.at) / 1000; past.addLast(now to left); while (past.size > 2 && now - past.first().first > 10 * 60_000L) past.removeFirst()
        val (t, d) = past.first(); pace = if (now - t > 60_000) maxOf(0.0, (d - left) / ((now - t) / 3600_000.0)) else 0.0; return left <= before }
    /** minutes until it rings, null = not known yet */
    fun minutes(): Int? = if (left < 0 || pace < 3) null else Math.round((left - before) / pace * 60).toInt().coerceAtLeast(1)
    /** how long until the next look at the GPS: far away seldom, close by often */
    fun pause(): Long { val km = left - before; if (left < 0) return 5_000; val v = maxOf(pace, 60.0); return (km / v * 3600_000 / 4).toLong().coerceIn(4_000, 120_000) }
}

/** Runs only while the alarm is on. Rings, then turns the GPS off. */
class AlarmService : Service(), LocationListener {
    companion object {
        const val ID = 33; private const val CH = "arrival"; private const val RING = "arrival_ring"
        fun start(c: Context) = androidx.core.content.ContextCompat.startForegroundService(c, Intent(c, AlarmService::class.java))
        fun stop(c: Context) { Arrival.state = 0; c.stopService(Intent(c, AlarmService::class.java)) }
    }
    private var lm: LocationManager? = null; private var gap = 0L; private var player: MediaPlayer? = null; private var volume = -1; private var began = 0L; private var lock: PowerManager.WakeLock? = null
    override fun onBind(i: Intent?) = null
    private fun note(ring: Boolean): Notification { val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, "Arrival alarm", NotificationManager.IMPORTANCE_LOW))
        // the sound comes from the service itself, so that it can be loud and be stopped
        nm.createNotificationChannel(NotificationChannel(RING, "Arrival alarm rings", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null); enableVibration(false); lockscreenVisibility = Notification.VISIBILITY_PUBLIC })
        val open = PendingIntent.getActivity(this, ID, front(this, ToolActivity::class.java).setAction("alarm").putExtra("tool", "alarm"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val end = PendingIntent.getService(this, ID, Intent(this, AlarmService::class.java).setAction("end"), PendingIntent.FLAG_IMMUTABLE)
        val g = Arrival.goal?.name ?: ""; val m = Arrival.minutes()
        return Notification.Builder(this, if (ring) RING else CH).setSmallIcon(R.drawable.ic_note).setContentTitle(if (ring) "Your stop is near: $g" else "Alarm before $g").setContentText(if (ring) "${Say.km(Arrival.left * 1000)} to go" else if (Arrival.left < 0) "Waiting for the position" else "${Say.km(Arrival.left * 1000)} to go" + if (m != null) ", rings in about ${Say.time(m.toDouble())}" else "")
            .setOngoing(true).setOnlyAlertOnce(!ring).setContentIntent(open).setCategory(if (ring) Notification.CATEGORY_ALARM else Notification.CATEGORY_NAVIGATION).setVisibility(Notification.VISIBILITY_PUBLIC).addAction(Notification.Action.Builder(null, if (ring) "Stop" else "Turn off", end).build()).build() }
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        // started again by the phone with nothing to do: no GPS without his alarm
        if (i == null || i.action == "end" || Arrival.goal == null) { Arrival.state = 0; stopSelf(); return START_NOT_STICKY }
        try { if (Build.VERSION.SDK_INT >= 29) startForeground(ID, note(false), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION) else startForeground(ID, note(false)) } catch (_: Exception) { Arrival.state = 0; stopSelf(); return START_NOT_STICKY }
        Arrival.state = 1; began = SystemClock.elapsedRealtime(); hush(); mainHandler.removeCallbacks(late); mainHandler.postDelayed(late, 14 * 60 * 60_000L); ask(5_000); return START_NOT_STICKY }
    /** forgotten: after 14 hours it ends by itself */
    private val late = Runnable { Arrival.state = 0; stopSelf() }
    @SuppressLint("MissingPermission")
    private fun ask(ms: Long) { if (ms == gap || checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return; gap = ms; val m = lm ?: getSystemService(LocationManager::class.java).also { lm = it }
        try { m.removeUpdates(this); for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) if (p in m.allProviders) m.requestLocationUpdates(p, ms, 0f, this) } catch (_: Exception) { } }
    override fun onLocationChanged(l: Location) { if (Arrival.state != 1) return
        // a VPN app may give a place in another country, and a rough place of the network must not ring too early
        if (l.latitude !in 20.0..27.0 || l.longitude !in 87.5..93.0 || l.hasAccuracy() && l.accuracy > 1500) return
        if (Arrival.feed(LL(l.latitude, l.longitude), System.currentTimeMillis())) ring() else { val p = Arrival.pause(); if (gap == 0L || p > gap * 1.6 || p < gap / 1.6) ask(p); getSystemService(NotificationManager::class.java).notify(ID, note(false)) } }
    private fun ring() { Arrival.state = 2; mainHandler.removeCallbacks(late); try { lm?.removeUpdates(this) } catch (_: Exception) { }; gap = 0; getSystemService(NotificationManager::class.java).notify(ID, note(true))
        // without it the phone could fall asleep between two rounds of the sound; it ends with the ringing
        try { lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bdmap:arrival").apply { acquire(5 * 60_000L) } } catch (_: Exception) { }
        val loud = Api.sp.getBoolean("arr_loud", true); val am = getSystemService(AudioManager::class.java)
        if (loud) try { volume = am.getStreamVolume(AudioManager.STREAM_ALARM); am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0) } catch (_: Exception) { volume = -1 }
        val attr = AudioAttributes.Builder().setUsage(if (loud) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION_RINGTONE).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        if (loud || am.ringerMode == AudioManager.RINGER_MODE_NORMAL) for (kind in listOf(if (loud) RingtoneManager.TYPE_ALARM else RingtoneManager.TYPE_RINGTONE, RingtoneManager.TYPE_RINGTONE, RingtoneManager.TYPE_NOTIFICATION)) { val u = RingtoneManager.getDefaultUri(kind) ?: continue; try { player = MediaPlayer().apply { setAudioAttributes(attr); setDataSource(this@AlarmService, u); isLooping = true; prepare(); start() }; break } catch (_: Exception) { player = null } }
        try { @Suppress("DEPRECATION") getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 500), 0), attr) } catch (_: Exception) { }
        mainHandler.postDelayed(tired, 4 * 60_000L) }
    /** nobody touched it: quiet after 4 minutes, the line stays readable */
    private val tired = Runnable { val g = Arrival.goal?.name ?: ""; val km = Arrival.left; Arrival.state = 0; stopSelf(); toolNotify(this, "arrival_done", "Arrival alarm, after it rang", 34, "Your stop was near: $g", "It rang at ${Say.km(km * 1000)} and nobody stopped it.", intent = front(this, ToolActivity::class.java).putExtra("tool", "alarm"), icon = R.drawable.ic_note) }
    private fun hush() { mainHandler.removeCallbacks(tired); try { player?.stop(); player?.release() } catch (_: Exception) { }; player = null; try { getSystemService(Vibrator::class.java).cancel() } catch (_: Exception) { }; if (volume >= 0) try { getSystemService(AudioManager::class.java).setStreamVolume(AudioManager.STREAM_ALARM, volume, 0) } catch (_: Exception) { }; volume = -1; try { if (lock?.isHeld == true) lock?.release() } catch (_: Exception) { }; lock = null }
    @Deprecated("x") override fun onStatusChanged(p: String?, s: Int, e: android.os.Bundle?) {}
    override fun onProviderEnabled(p: String) {}
    override fun onProviderDisabled(p: String) {}
    override fun onDestroy() { mainHandler.removeCallbacks(late); hush(); try { lm?.removeUpdates(this) } catch (_: Exception) { }; Arrival.state = 0; super.onDestroy() }
}

class AlarmPage(private val a: ToolHost) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box); private val map = MiniMap(a, 314); private var on = false; private var drawn = -1
    private var goal: Spot? = Arrival.goal ?: Spot.of(Api.sp.getString("arr_goal", null)); private val steps = listOf(1.0, 3.0, 5.0, 10.0); private var km = Api.sp.getInt("arr_km", 5).toDouble(); private var upper: TextView? = null; private var lower: TextView? = null; private var fitted: LL? = null
    private val tick = object : Runnable { override fun run() { if (!on) return; if (drawn != Arrival.state) draw() else live(); mainHandler.postDelayed(this, 2000) } }
    override fun start() { on = true; draw(); mainHandler.removeCallbacks(tick); if (!MiniMap.sync) mainHandler.postDelayed(tick, 2000) }
    override fun stop() { on = false; mainHandler.removeCallbacks(tick) }
    private fun set(s: Spot) { goal = s; Api.sp.edit().putString("arr_goal", s.json().toString()).apply(); if (Arrival.state == 1) { Arrival.reset(s, km); AlarmService.start(a) }; draw() }
    private fun live() { val g = goal ?: return; val run = Arrival.state > 0; val d = if (run) Arrival.left else here()?.let { distance(it, g.at) / 1000 } ?: -1.0; upper?.text = if (d < 0) "Looking for the position" else "${Say.km(d * 1000)} to go"
        lower?.text = if (Arrival.state == 2) "It is ringing" else if (!run) (if (d in 0.0..km) "You are closer than that already" else "The alarm is off") else Arrival.minutes()?.let { "Rings in about ${Say.time(it.toDouble())}" } ?: "Rings ${Say.km(km * 1000)} before the stop"
        val me = if (run) Arrival.here else here(); map.me = me; map.pins = listOf(MiniMap.Pin(g.at, 0xFFE02B3C.toInt())); map.ring = g.at to km * 1000; map.words = listOf(MiniMap.Word(g.at, g.name))
        val f = fitted; if (f == null || me != null && distance(f, me) > 2000) { fitted = me; map.show(MiniMap.around(g.at, km * 1000) + listOfNotNull(me)) } else map.invalidate() }
    private fun here(): LL? = if (MiniMap.sync) Arrival.here else if (a.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) null else Quake.where(a).let { LL(it.first, it.second) }
    private fun draw() { drawn = Arrival.state; box.removeAllViews(); box.clipChildren = false; fitted = null; val g = goal; val l = AppTheme.look!!
        if (g == null) { box.addView(empty(a, "bell", "Rings before your stop", "Choose where you get off. You can sleep on the way: the phone rings some kilometres before. For a bus, train, launch or car, and no internet is needed.", "Choose the stop") { choose() }); return }
        (map.parent as? android.view.ViewGroup)?.removeView(map); box.addView(mapCard(a, map))
        box.addView(Ui.card(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL; addView(grow(vbox(a).apply { addView(Ui.label(a, "To ${g.name}", 13.5f, Ui.muted, true)); upper = one(big(a, ""), 27f).apply { layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(a, 48)) }; addView(upper); lower = Ui.label(a, "", 13f, Ui.accent, true); addView(lower) })); addView(IcoView(a, "bell", l.red, 40, 15f, 2.2f)); setOnClickListener { if (Arrival.state == 0) choose() } })
        box.addView(Ui.card(a).apply { addView(Ui.label(a, "Wake me", 14.5f, Ui.text, true).apply { setPadding(0, 0, 0, Ui.dp(a, 10)) }); addView(Pick4(a, steps.map { "%.0f km".format(it) }, steps.indexOf(km).coerceAtLeast(0)) { km = steps[it]; Api.sp.edit().putInt("arr_km", km.toInt()).apply(); Arrival.before = km; draw() })
            val loud = Api.sp.getBoolean("arr_loud", true); addView(hbox(a).apply { minimumHeight = Ui.dp(a, 56); addView(grow(Ui.label(a, "Loud, also when the phone is silent", 13.5f, Ui.text))); addView(FrameLayout(a).apply { background = if (loud) Ui.fillBg(a, 10) else Ui.holdBg(a, 10); if (loud) addView(IcoView(a, "check", Ui.onFill, 30, 6.5f, 2.3f), FrameLayout.LayoutParams(-1, -1)) }, LinearLayout.LayoutParams(Ui.dp(a, 30), Ui.dp(a, 30))); contentDescription = "Loud, also when the phone is silent" + if (loud) ", on" else ", off"; setOnClickListener { Api.sp.edit().putBoolean("arr_loud", !loud).apply(); draw() } }); addView(small(a, "GPS runs only until it rings, then stops by itself.")) })
        if (Arrival.state == 0) box.addView(wide(a, "Turn the alarm on", true) { begin() }) else box.addView(wide(a, if (Arrival.state == 2) "Stop" else "Turn the alarm off", Arrival.state == 2) { AlarmService.stop(a); draw() })
        if (Arrival.state == 0) box.addView(wide(a, "Another stop") { choose() }); box.addView(foot(a, "For a bus, train, launch or car. No internet needed. The distance is a straight line.")); live() }
    private fun choose() = a.open("Your stop", PlacePick(a, false) { set(it) })
    private fun begin() { val g = goal ?: return
        if (a.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) { a.requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 48); a.toast("Allow precise location, then touch again"); return }
        if (!a.getSystemService(LocationManager::class.java).isLocationEnabled) { a.toast("Turn on Location"); try { a.startActivity(Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)) } catch (_: Exception) { }; return }
        if (Build.VERSION.SDK_INT >= 33 && !Ask.notes(a)) a.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 42)
        Arrival.reset(g, km); Arrival.state = 1; try { AlarmService.start(a) } catch (_: Exception) { Arrival.state = 0; a.toast("The phone did not allow it. Try again.") }; draw() }
}
