package bd.shad.speedmeter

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
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.IBinder
import android.os.SystemClock
import android.view.View
import android.widget.LinearLayout
import androidx.core.app.NotificationCompat
import org.json.JSONObject
import bd.shad.map.tools.Move
import bd.shad.map.tools.CostFields
import bd.shad.map.tools.PathLog
import bd.shad.map.tools.SpeedActivity
import bd.shad.map.tools.Trips
import bd.shad.map.tools.front
import bd.shad.steps.dialogs
import com.shad.syed.core.*


/** Live trip state, shared by the background service and the screen. */
object Trip {
    @Volatile var running = false
    var mode = "Bus"; var start = 0L; var dist = 0.0; var top = 0.0; var now = 0.0; var movingS = 0.0; val moving: Long get() = movingS.toLong(); var accuracy = 0f; var fix = false
    var last: Location? = null
    val MODES = listOf("Bus", "Train", "Bike", "Walk", "Car", "Other")
    fun reset(m: String) { mode = m; start = System.currentTimeMillis(); dist = 0.0; top = 0.0; now = 0.0; movingS = 0.0; last = null; fix = false }
    /** the way of this trip, for the replay and the other tools of trips */
    var log: PathLog? = null
    fun begin(c: Context) { log = PathLog(Trips.pathFile(c, start), start, mode) }
    /** the trip as it is saved */
    fun json(end: Long): JSONObject = JSONObject().put("id", start).put("mode", mode).put("start", start).put("end", end)
        .put("dist", dist).put("top", top).put("avg", avg()).put("moving", moving).put("notes", "")
    fun avg(): Double = if (movingS >= 1) dist / movingS * 3.6 else 0.0
    /** one GPS reading → speed (km/h), distance, top speed. Bad readings (accuracy worse than 40 m) are skipped. */
    fun feed(l: Location) {
        accuracy = l.accuracy; fix = true
        val p = last
        if (l.hasAccuracy() && l.accuracy > 40f) { now = if (l.hasSpeed()) l.speed * 3.6 else now; return }
        var kmh = if (l.hasSpeed()) l.speed * 3.6 else 0.0
        if (p != null) {
            val dt = (l.time - p.time) / 1000.0
            if (dt > 0) {
                val d = p.distanceTo(l).toDouble()
                // no speed from the GPS chip (or it says 0 while we clearly moved more than the GPS error): use distance ÷ time
                if ((!l.hasSpeed() || l.speed == 0f) && d > maxOf(l.accuracy, p.accuracy, 4f)) kmh = d / maxOf(dt, 1.0) * 3.6
                // ignore GPS jumps faster than 400 km/h and standing-still jitter
                if (d / dt * 3.6 < 400 && kmh >= 1.5) { dist += d; movingS += dt.coerceAtMost(30.0) }
            }
        }
        val prev = now
        now = if (kmh < 1.0) 0.0 else kmh
        // a record needs two readings in a row, so one GPS glitch cannot set a fake top speed
        val sure = minOf(now, prev); if (sure > top && sure < 400) top = sure
        last = l
        log?.add(l.time.let { if (kotlin.math.abs(it - System.currentTimeMillis()) < 60_000) it else System.currentTimeMillis() }, l.latitude, l.longitude, now)
    }
}

class TripService : Service(), LocationListener {
    private var lm: LocationManager? = null
    override fun onBind(i: Intent?): IBinder? = null
    private fun notif(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("trip", "Speed meter", NotificationManager.IMPORTANCE_LOW))
        val pi = PendingIntent.getActivity(this, 31, front(this, SpeedActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, "trip").setSmallIcon(android.R.drawable.ic_menu_mylocation).setOngoing(true).setOnlyAlertOnce(true).setContentIntent(pi)
            .setContentTitle("${Trip.mode}: %.0f km/h".format(Trip.now)).setContentText("%.2f km · top %.0f km/h · %s".format(Trip.dist / 1000, Trip.top, dur((System.currentTimeMillis() - Trip.start) / 1000))).build()
    }
    @SuppressLint("MissingPermission")
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        // Started again by the phone after it closed the app: the trip is gone, so nothing may keep the GPS on
        if (i == null || i.action == "stop") { stopSelf(); return START_NOT_STICKY }
        try {
            if (android.os.Build.VERSION.SDK_INT >= 29) startForeground(31, notif(), android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION) else startForeground(31, notif())
        } catch (_: Exception) { stopSelf(); return START_NOT_STICKY }
        if (lm == null && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            lm = getSystemService(LocationManager::class.java)
            try { lm?.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, this) } catch (_: Exception) { }
        }
        Trip.running = true
        stillAt = Trip.dist; stillSince = SystemClock.elapsedRealtime(); mainHandler.removeCallbacks(still); mainHandler.postDelayed(still, 5 * 60_000L)
        return START_NOT_STICKY
    }
    private var stillAt = 0.0; private var stillSince = 0L
    /** GPS costs much battery: a trip that nobody stopped ends by itself after 2 hours in one place, and is saved */
    private val still = object : Runnable { override fun run() {
        if (!Trip.running) return
        val now = SystemClock.elapsedRealtime()
        if (Trip.dist - stillAt > 300) { stillAt = Trip.dist; stillSince = now }
        if (now - stillSince < 2 * 60 * 60_000L) { mainHandler.postDelayed(this, 5 * 60_000L); return }
        Trip.running = false; Trip.log?.flush(); Trip.log = null
        if (Trip.dist >= 20) Store.add(this@TripService, "trips", Trip.json(System.currentTimeMillis() - (now - stillSince)))
        toolNotify(this@TripService, "trip_end", "Trip ended", 32, "Trip ended", (if (Trip.dist >= 20) "%.2f km saved. ".format(Trip.dist / 1000) else "") + "You were in one place for 2 hours, so GPS is off now.", intent = front(this@TripService, SpeedActivity::class.java))
        stopSelf()
    } }
    private var lastNotif = 0L
    override fun onLocationChanged(l: Location) {
        Trip.feed(l)
        if (System.currentTimeMillis() - lastNotif > 2000) { lastNotif = System.currentTimeMillis(); getSystemService(NotificationManager::class.java).notify(31, notif()) }
    }
    @Deprecated("x") override fun onStatusChanged(p: String?, s: Int, e: android.os.Bundle?) {}
    override fun onProviderEnabled(p: String) {}
    override fun onProviderDisabled(p: String) {}
    override fun onDestroy() { mainHandler.removeCallbacks(still); try { lm?.removeUpdates(this) } catch (_: Exception) { }; Trip.running = false; Trip.log?.flush(); super.onDestroy() }
}

class SpeedMeterScreen(private val a: Host) : Screen {
    private val box = vbox(a)
    override val view: View = scroll(a, box)
    private val gauge = GaugeView(a).apply { max = 120.0; colors = intArrayOf(0xFF2EE6C5.toInt(), 0xFF3D8BFF.toInt(), 0xFFB45CFF.toInt()) }
    private val modes = hbox(a); private val stats = vbox(a); private val btns = hbox(a); private val gps = Ui.label(a, "", 12f, Ui.muted)
    private val top = vbox(a); private val totals = Ui.card(a); private val list = Ui.card(a)
    @Volatile private var live = false
    private var btnState: Boolean? = null
    private val cells = ArrayList<android.widget.TextView>()
    private var mode = Api.sp.getString("trip_mode", "Bus") ?: "Bus"

    init {
        box.addView(top); val c = Ui.card(a)
        c.addView(android.widget.HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; addView(modes) })
        c.addView(centered(gauge)); c.addView(gps.apply { gravity = android.view.Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(-1, -2) })
        c.addView(stats); c.addView(Ui.sp(a, 10)); c.addView(btns)
        box.addView(c); box.addView(totals); box.addView(list)
    }
    private fun drawModes() { modes.removeAllViews(); for (m in Trip.MODES) modes.addView(Ui.chip(a, m, m == (if (Trip.running) Trip.mode else mode)) { if (Trip.running) { a.toast("Stop the trip to change the type"); return@chip }; mode = m; Api.sp.edit().putString("trip_mode", m).apply(); drawModes(); gauge.max = maxFor(m); gauge.invalidate() }) }
    private fun maxFor(m: String) = when (m) { "Walk" -> 20.0; "Bike" -> 60.0; "Train" -> 160.0; else -> 120.0 }
    private fun drawLive() {
        val t = Trip
        gauge.max = maxFor(if (t.running) t.mode else mode)
        gauge.set(t.now, "%.0f".format(t.now), "km/h", if (t.running) t.mode else "")
        gps.text = if (!t.running) "Choose a type and tap Start" else if (!t.fix) "Waiting for GPS… go near a window or outside" else "GPS accuracy ±%.0f m".format(t.accuracy)
        val secs = if (t.running) (System.currentTimeMillis() - t.start) / 1000 else 0
        val vals = listOf("%.2f km".format(t.dist / 1000), "%.0f km/h".format(t.top), "%.0f km/h".format(t.avg()), dur(secs), dur(t.moving))
        if (cells.isEmpty()) {
            val r1 = statRow(a, "Distance" to "", "Top speed" to "", "Average" to ""); val r2 = statRow(a, "Time" to "", "Moving" to "")
            stats.addView(r1); stats.addView(r2)
            for (r in listOf(r1, r2)) for (i in 0 until r.childCount) cells.add((r.getChildAt(i) as LinearLayout).getChildAt(0) as android.widget.TextView)
        }
        vals.forEachIndexed { i, v -> if (cells[i].text != v) cells[i].text = v }
        if (btnState == t.running) return; btnState = t.running
        btns.removeAllViews()
        if (t.running) btns.addView(Ui.button(a, "Stop and save") { stopTrip() }) else btns.addView(Ui.button(a, "Start trip") { startTrip() })
    }
    private fun startTrip() {
        if (a.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            a.requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 41); a.toast("Allow precise location, then tap Start again"); return
        }
        val lm = a.getSystemService(LocationManager::class.java)
        if (!lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) { a.toast("Turn on Location"); try { a.startActivity(Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)) } catch (_: Exception) { }; return }
        if (android.os.Build.VERSION.SDK_INT >= 33 && a.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) a.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 42)
        Trip.reset(mode); Trip.begin(a)
        androidx.core.content.ContextCompat.startForegroundService(a, Intent(a, TripService::class.java))
        drawModes(); drawLive()
    }
    private fun stopTrip() {
        a.startService(Intent(a, TripService::class.java).setAction("stop"))
        val t = Trip; t.running = false; t.log?.flush(); t.log = null
        val o = t.json(System.currentTimeMillis())
        if (t.dist < 20) { android.app.AlertDialog.Builder(a, dialogs()).setTitle("Very short trip").setMessage("Only %.0f m were recorded. Save it anyway?".format(t.dist))
            .setPositiveButton("Save") { _, _ -> askNotes(o) }.setNegativeButton("Discard") { _, _ -> Trips.pathFile(a, o.optLong("id")).delete() }.show() } else askNotes(o)
        drawModes(); drawLive()
    }
    private fun askNotes(o: JSONObject, existing: Boolean = false) {
        val e = edit(a, "Notes (optional): route, seat…", o.optString("notes")).apply { setSingleLine(false); minLines = 2 }
        val cost = CostFields(a, o.optJSONObject("cost"))
        val wrap = vbox(a).apply { setPadding(Ui.dp(a, 20), Ui.dp(a, 6), Ui.dp(a, 20), 0); addView(e); addView(cost.view) }
        fun keep() { o.put("notes", e.text.toString().trim()).put("cost", cost.json()); if (existing) updateTrip(o) else Store.add(a, "trips", o); drawHistory() }
        android.app.AlertDialog.Builder(a, dialogs()).setTitle(if (existing) "Edit trip" else "Trip saved").setView(android.widget.ScrollView(a).apply { addView(wrap) })
            .setPositiveButton("Save") { _, _ -> keep() }
            .setNegativeButton(if (existing) "Cancel" else "Nothing to add") { _, _ -> if (!existing) { Store.add(a, "trips", o); drawHistory() } }.setCancelable(false).show()
    }
    private fun updateTrip(o: JSONObject) {
        Trips.change(a, o.optLong("id")) { x -> x.put("notes", o.optString("notes")).put("cost", o.optJSONObject("cost")) }
    }
    private fun drawHistory() {
        val arr = org.json.JSONArray().also { n -> val all = Store.list(a, "trips"); for (i in 0 until all.length()) if (!all.getJSONObject(i).optBoolean("guided")) n.put(all.getJSONObject(i)) }   // trips with directions are in the other tools
        totals.removeAllViews(); totals.addView(Ui.title(a, "Lifetime"))
        var km = 0.0; var top = 0.0; var secs = 0L; val per = LinkedHashMap<String, Double>()
        for (i in 0 until arr.length()) { val o = arr.getJSONObject(i); km += o.optDouble("dist") / 1000; top = maxOf(top, o.optDouble("top")); secs += o.optLong("moving"); per[o.optString("mode")] = (per[o.optString("mode")] ?: 0.0) + o.optDouble("dist") / 1000 }
        totals.addView(statRow(a, "Trips" to "${arr.length()}", "Distance" to "%.1f km".format(km), "Top ever" to "%.0f km/h".format(top)))
        if (per.isNotEmpty()) totals.addView(Ui.label(a, per.entries.joinToString("   ·   ") { "${it.key} %.1f km".format(it.value) }, 12f, Ui.muted).apply { setPadding(Ui.dp(a, 4), Ui.dp(a, 8), 0, 0) })
        list.removeAllViews(); list.addView(Ui.title(a, "Saved trips"))
        if (arr.length() == 0) list.addView(Ui.label(a, "No trips yet.", 13f, Ui.muted))
        for (i in arr.length() - 1 downTo maxOf(0, arr.length() - 60)) {
            val o = arr.getJSONObject(i)
            list.addView(vbox(a).apply {
                background = Ui.glass(a, 16); val p = Ui.dp(a, 12); setPadding(p, p, p, p); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(a, 8) }
                addView(hbox(a).apply { addView(Ui.label(a, o.optString("mode"), 15f, Ui.accent, true).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }); addView(Ui.label(a, ago(o.optLong("start")), 12f, Ui.muted)) })
                addView(Ui.label(a, "%.2f km  ·  top %.0f km/h  ·  avg %.0f km/h  ·  %s".format(o.optDouble("dist") / 1000, o.optDouble("top"), o.optDouble("avg"), dur((o.optLong("end") - o.optLong("start")) / 1000)), 13f, Ui.text).apply { setPadding(0, Ui.dp(a, 6), 0, 0) })
                val tk = o.optJSONObject("cost")?.let { x -> x.keys().asSequence().sumOf { x.optInt(it) } } ?: 0; if (tk > 0) addView(Ui.label(a, "Tk $tk", 13f, Ui.accent, true).apply { setPadding(0, Ui.dp(a, 4), 0, 0) })
                if (o.optString("notes").isNotEmpty()) addView(Ui.label(a, o.optString("notes"), 13f, Ui.muted).apply { setPadding(0, Ui.dp(a, 4), 0, 0) })
                setOnClickListener { askNotes(o, true) }
            })
        }
        if (arr.length() > 0) list.addView(Ui.label(a, "Touch a trip to change its notes and costs. Its way is in Trip replay.", 11f, Ui.muted))
    }
    private fun cards() { top.removeAllViews(); Move.card(a, Move.SPEED) { cards() }?.let { top.addView(it) } }
    override fun start() {
        cards()
        drawModes(); drawLive(); drawHistory()
        if (live) return; live = true
        bg { while (live) { if (Trip.running) ui { if (live) drawLive() } else if (btnState == true) ui { if (live) { drawModes(); drawLive(); drawHistory() } }; Thread.sleep(1000) } }
    }
    override fun stop() { live = false }
}
