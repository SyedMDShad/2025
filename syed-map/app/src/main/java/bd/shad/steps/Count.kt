package bd.shad.steps

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.core.app.NotificationCompat
import bd.shad.map.R
import bd.shad.map.tools.Move
import com.shad.syed.core.*
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Reads the step sensor, keeps the numbers and saves them. Everything goes through one thread and one lock, so no two readings can mix. */
object Count {
    private lateinit var app: Context
    private val thread by lazy { HandlerThread("steps").apply { start() } }
    val h by lazy { Handler(thread.looper) }
    private var o: JSONObject? = null
    private val months = HashMap<String, JSONObject>(); private val changed = HashSet<String>()
    private var walkNow: JSONObject? = null; private var walkDirty = false
    private var dirty = false; private var lastSave = 0L; private var saveWaits = false
    private var profile: DoubleArray? = null; private var profileDay = ""
    @Volatile private var on = false; @Volatile private var live = false; private var first = true
    /** pages that show live numbers */
    val watchers = java.util.concurrent.CopyOnWriteArraySet<() -> Unit>()
    private val zone get() = ZoneId.systemDefault()

    fun init(ctx: Context) { if (!::app.isInitialized) app = ctx.applicationContext ?: ctx; Api.init(app) }
    private fun sm() = app.getSystemService(SensorManager::class.java)
    fun sensor(): Sensor? = sm().getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    fun has() = sensor() != null || Fake.on(app)
    fun allowed() = Build.VERSION.SDK_INT < 29 || app.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
    fun boots(): Int = Settings.Global.getInt(app.contentResolver, Settings.Global.BOOT_COUNT, 0)

    // ───────── the numbers ─────────
    @Synchronized private fun file(): JSONObject = o ?: Store.read(app, "steps").also { o = it; walkNow = Store.read(app, "walk_now").takeIf { w -> w.has("s") } }
    @Synchronized fun days(): Map<String, Double> { val d = file().optJSONObject("days") ?: return emptyMap(); val m = HashMap<String, Double>(); for (k in d.keys()) m[k] = d.optDouble(k, 0.0); return m }
    @Synchronized fun of(d: LocalDate): Double = file().optJSONObject("days")?.optDouble(d.toString(), 0.0) ?: 0.0
    fun today(): Double = of(LocalDate.now())
    private fun mkey(d: LocalDate) = d.toString().substring(0, 7)
    private fun month(k: String): JSONObject = months.getOrPut(k) { Store.read(app, "hours-$k") }
    class Day(val hours: DoubleArray, val active: Int, val brisk: Int)
    /** steps per hour and active minutes of a day (kept since version 2.0) */
    @Synchronized fun day(d: LocalDate): Day { val x = month(mkey(d)).optJSONObject("${d.dayOfMonth}"); val a = x?.optJSONArray("h"); return Day(DoubleArray(24) { a?.optDouble(it, 0.0) ?: 0.0 }, x?.optInt("a") ?: 0, x?.optInt("b") ?: 0) }
    private fun slot(d: LocalDate): JSONObject { val k = mkey(d); changed += k; val m = month(k); return m.optJSONObject("${d.dayOfMonth}") ?: JSONObject().also { m.put("${d.dayOfMonth}", it) } }
    @Synchronized fun lastReading(): Long = file().optJSONObject("x")?.optLong("w", 0L) ?: 0L
    @Synchronized fun total(): Double = days().values.sum()
    /** the hours this person usually walks in, from the last 4 weeks */
    @Synchronized fun profile(): DoubleArray { val t = LocalDate.now(); profile?.let { if (profileDay == t.toString()) return it }
        val p = DoubleArray(24); for (i in 1L..28L) { val x = day(t.minusDays(i)).hours; for (k in 0..23) p[k] += x[k] }; profile = p; profileDay = t.toString(); return p }

    // ───────── reading ─────────
    private val listener = object : SensorEventListener {
        override fun onSensorChanged(e: SensorEvent) { try { reading(e.values[0].toDouble(), e.timestamp / 1_000_000) } catch (_: Exception) { } }
        override fun onAccuracyChanged(s: Sensor?, a: Int) {}
    }
    /** [liveNow]: every step at once, while a page is open. Otherwise the phone collects them for some minutes, which costs almost no battery. */
    @Synchronized fun listen(liveNow: Boolean) {
        if (!allowed()) return
        if (Fake.on(app)) { on = true; live = liveNow; Fake.start(app); return }
        val s = sensor() ?: return
        if (on && live == liveNow && !first) return
        if (on) sm().unregisterListener(listener)
        on = sm().registerListener(listener, s, if (liveNow) SensorManager.SENSOR_DELAY_UI else SensorManager.SENSOR_DELAY_NORMAL, if (liveNow) 0 else 4 * 60_000_000, h)
        live = liveNow
    }
    @Synchronized fun stop() { if (on && !Fake.on(app)) sm().unregisterListener(listener); on = false; first = true; save() }
    /** a page closed: go back to the quiet way, or stop when nothing keeps the app awake */
    fun quiet() { if (CountService.running) listen(false) else stop() }
    fun flush() { if (on) try { sm().flush(listener) } catch (_: Exception) { } }

    @Synchronized fun reading(c: Double, at: Long) {
        val now = SystemClock.elapsedRealtime(); val x = file().optJSONObject("x"); val prev = if (x != null && x.optInt("bc", -1) == boots()) x.optLong("el", 0) else 0L
        // the time of the step, when the phone gives a sensible one
        val was = file().optDouble("counter", 0.0)
        val el = if (at in (now - 3_600_000)..(now + 500) && at >= prev && at > 0 && c - was <= 60 + 5.0 * (at - prev) / 1000) minOf(at, now) else now
        val r = Engine.read(file(), Engine.Reading(c, System.currentTimeMillis() - (now - el), el, boots(), !first), zone, profile()); first = false
        took(r.adds); for (e in r.events) log(e); dirty = true; soon()
    }
    private val minutes = Minutes({ m, n -> val d = Engine.day(m * 60_000, zone); val s = slot(d); s.put("a", s.optInt("a") + 1); if (n >= 100) s.put("b", s.optInt("b") + 1); dirty = true },
        { a, b, n -> autoWalk(a, b, n) })
    private fun took(adds: List<Engine.Add>) {
        if (adds.isEmpty()) return
        for (a in adds) {
            for ((d, hrs) in Engine.split(a, zone, profile())) { val s = slot(d); val arr = s.optJSONArray("h") ?: JSONArray(IntArray(24)).also { s.put("h", it) }; for (k in 0..23) if (hrs[k] > 0) arr.put(k, arr.optInt(k) + hrs[k].toInt()) }
            minutes.add(a)
            walkNow?.let { w -> if (a.to > w.optLong("s")) { w.put("n", w.optInt("n") + a.n).put("l", a.to); walkDirty = true } }
        }
        minutes.settle(System.currentTimeMillis() - 6 * 60_000)
        val t = today(); val g = Body.goal()
        if (t >= g && Api.sp.getString("st_done", "") != LocalDate.now().toString()) { Api.sp.edit().putString("st_done", LocalDate.now().toString()).apply(); if (Api.sp.getBoolean("st_cheer", true)) Notes.goal(app, t, g) }
        val w = watchers; if (w.isNotEmpty()) mainHandler.post { for (f in w) try { f() } catch (_: Exception) { } }
        CountService.show()
    }
    private fun soon() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastSave > 30_000) save() else if (!saveWaits) { saveWaits = true; h.postDelayed({ synchronized(this) { saveWaits = false; save() } }, 12_000) }
    }
    @Synchronized fun save() {
        lastSave = SystemClock.elapsedRealtime(); val f = o ?: return
        if (dirty) { dirty = false; Store.write(app, "steps", f) }
        for (k in changed) Store.write(app, "hours-$k", month(k)); changed.clear()
        if (walkDirty) { walkDirty = false; Store.write(app, "walk_now", walkNow ?: JSONObject()) }
        Widgets.soon(app)
    }
    /** joins the old Steps app's copy into ours (tools/Tools.kt, Move) */
    fun merge(ctx: Context, files: JSONObject): Boolean { init(ctx); return synchronized(this) {
        val p = files.optString("steps").takeIf { it.isNotEmpty() }?.let { try { JSONObject(it) } catch (_: Exception) { null } }
        if (p == null) return@synchronized days().isNotEmpty()
        val now = SystemClock.elapsedRealtime(); val adds = ArrayList<Engine.Add>()
        val more = Engine.merge(file(), p, Engine.Reading(0.0, System.currentTimeMillis(), now, boots(), on && !first), zone, adds)
        if (adds.isEmpty()) mainHandler.post { for (f in watchers) try { f() } catch (_: Exception) { } }
        took(adds); dirty = true; save(); more } }
    /** every quarter of an hour, when the screen goes on and at midnight */
    @Synchronized fun tick() { flush(); forgotten(); minutes.settle(System.currentTimeMillis() - 6 * 60_000); if (dirty || changed.isNotEmpty()) save(); CountService.show(true); Widgets.soon(app) }

    /** after a restore: put what is higher */
    @Synchronized fun restore(steps: JSONObject, hours: Map<String, JSONObject>) {
        val mine = file().optJSONObject("days") ?: JSONObject().also { file().put("days", it) }; val t = steps.optJSONObject("days") ?: JSONObject(); val now = LocalDate.now().toString()
        for (k in t.keys()) if (k <= now && t.optDouble(k, 0.0) > mine.optDouble(k, 0.0)) mine.put(k, t.optDouble(k))
        for ((k, m) in hours) { val x = month(k); for (d in m.keys()) { val a = m.optJSONObject(d) ?: continue; val b = x.optJSONObject(d); if (sum(a) > sum(b)) { x.put(d, a); changed += k } } }
        dirty = true; save()
    }

    private fun sum(j: JSONObject?): Int { val r = j?.optJSONArray("h") ?: return -1; var n = 0; for (i in 0 until r.length()) n += r.optInt(i); return n }

    // ───────── walks ─────────
    @Synchronized fun walkNow(): JSONObject? { file(); return walkNow }
    @Synchronized fun startWalk() { flush(); file(); if (walkNow != null) return; walkNow = JSONObject().put("s", System.currentTimeMillis()).put("n", 0); walkDirty = true; save(); CountService.show(true) }
    @Synchronized fun endWalk(keep: Boolean) { val w = walkNow ?: return; walkNow = null; walkDirty = true
        if (keep && w.optInt("n") > 0) Walks.add(app, w.optLong("s"), System.currentTimeMillis(), w.optInt("n"), true)
        save(); CountService.show(true) }
    /** a walk that nobody finished ends by itself where the steps ended, half an hour later */
    private fun forgotten() { file(); val w = walkNow ?: return; val l = maxOf(w.optLong("l"), w.optLong("s")); if (System.currentTimeMillis() - l < 30 * 60_000L) return
        walkNow = null; walkDirty = true; if (w.optInt("n") >= 50) Walks.add(app, w.optLong("s"), l, w.optInt("n"), true) }
    private fun autoWalk(a: Long, b: Long, n: Int) { if (walkNow?.let { it.optLong("s") < b } != true) Walks.add(app, a, b, n, false) }

    fun log(s: String) = Store.update(app, "steps_log") { j -> val a = j.optJSONArray("items") ?: JSONArray(); a.put(JSONObject().put("t", System.currentTimeMillis()).put("s", s)); while (a.length() > 60) a.remove(0); j.put("items", a); true }
}

/** Walks of 10 minutes or more, found by themselves, and those started by hand. */
object Walks {
    class W(val s: Long, val e: Long, val n: Int, val hand: Boolean) { val min get() = ((e - s) / 60_000).toInt().coerceAtLeast(1) }
    @Synchronized fun all(ctx: Context): List<W> { val a = Store.list(ctx, "walks"); return (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { W(it.optLong("s"), it.optLong("e"), it.optInt("n"), it.optBoolean("m")) }.sortedByDescending { it.s } }
    fun add(ctx: Context, s: Long, e: Long, n: Int, hand: Boolean) = Store.update(ctx, "walks") { o ->
        val a = o.optJSONArray("items") ?: JSONArray(); val keep = JSONArray(); var ok = true
        for (i in 0 until a.length()) { val x = a.getJSONObject(i); val over = x.optLong("s") < e && x.optLong("e") > s
            if (over && hand && !x.optBoolean("m")) continue        // the walk started by hand takes the place of the one found by itself
            if (over && !hand) ok = false; keep.put(x) }
        if (ok) keep.put(JSONObject().put("s", s).put("e", e).put("n", n).put("m", hand)); o.put("items", keep); true }
    fun remove(ctx: Context, s: Long) = Store.update(ctx, "walks") { o -> val a = o.optJSONArray("items") ?: JSONArray(); val keep = JSONArray(); for (i in 0 until a.length()) if (a.getJSONObject(i).optLong("s") != s) keep.put(a.getJSONObject(i)); o.put("items", keep); true }
}

/** Keeps the app awake enough to be told about steps: Android gives them to an app in the background only while it shows a notification. */
class CountService : Service() {
    companion object {
        @Volatile var running = false; private var me: CountService? = null; private var lastShow = 0L
        fun wanted() = Api.sp.getBoolean("st_always", true)
        fun start(ctx: Context): Boolean { Count.init(ctx); if (running) return true; if (!wanted() || !Count.has() || !Count.allowed()) return false
            return try { ctx.startForegroundService(Intent(ctx, CountService::class.java)); true } catch (_: Exception) { false } }
        fun stop(ctx: Context) { ctx.stopService(Intent(ctx, CountService::class.java)) }
        fun show(now: Boolean = false) { val s = me ?: return; val t = SystemClock.elapsedRealtime(); if (!now && t - lastShow < 4000) return; lastShow = t; try { s.getSystemService(NotificationManager::class.java).notify(1, s.note()) } catch (_: Exception) { } }
    }
    private val rec = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) {
        if (i.action == Intent.ACTION_SHUTDOWN) { Count.flush(); Count.h.postDelayed({ Count.save() }, 250) } else Count.h.post { Count.tick() } } }
    private val loop = object : Runnable { override fun run() { Count.tick(); Count.h.postDelayed(this, 5 * 60_000L) } }
    private fun note(): android.app.Notification {
        val t = Count.today(); val g = Body.goal(); val w = Count.walkNow(); val nf = "%,.0f"
        val pi = PendingIntent.getActivity(this, 1, launchIntent(this), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, "count").setSmallIcon(R.drawable.ic_steps_note).setContentTitle(nf.format(t) + " steps")
            .setContentText(if (w != null) "Walk: ${((System.currentTimeMillis() - w.optLong("s")) / 60_000)} min, " + nf.format(w.optInt("n").toDouble()) + " steps" else (if (t >= g) "Goal reached" else Body.left(t)) + " · " + Body.km(t))
            .setProgress(1000, (t / g * 1000).toInt().coerceIn(0, 1000), false).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).setSilent(true).setContentIntent(pi)
            .setCategory(NotificationCompat.CATEGORY_STATUS).setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE).build()
    }
    override fun onBind(i: Intent?): IBinder? = null
    override fun onCreate() {
        super.onCreate(); Count.init(this)
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("count", "Step counting", NotificationManager.IMPORTANCE_LOW).apply { description = "Shows today's steps and keeps the counting on"; setShowBadge(false) })
        try { if (Build.VERSION.SDK_INT >= 34) startForeground(1, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH) else startForeground(1, note()) } catch (_: Exception) { stopSelf(); return }
        running = true; me = this; Count.listen(App.open)
        val f = IntentFilter().apply { for (a in listOf(Intent.ACTION_SCREEN_ON, Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_SHUTDOWN)) addAction(a) }
        registerReceiver(rec, f); Count.h.postDelayed(loop, 60_000)
        Move.bring(this)
    }
    override fun onStartCommand(i: Intent?, f: Int, id: Int) = START_STICKY
    override fun onDestroy() { if (running) { running = false; me = null; try { unregisterReceiver(rec) } catch (_: Exception) { }; Count.h.removeCallbacks(loop); if (!App.open) Count.stop() else Count.save() }; super.onDestroy() }
}

/** After a restart of the phone or an update of the app: count on. */
class WakeReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { Count.init(c); CountService.start(c); Clock.set(c); Widgets.now(c) }
}

/** Battery saving on the phone can stop the counting; here is how it stands and where to change it. */
object Battery {
    fun free(c: Context) = c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)
    @android.annotation.SuppressLint("BatteryLife") fun ask(c: Context) { val p = android.net.Uri.parse("package:" + c.packageName)
        for (i in listOf(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, p), Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))) try { c.startActivity(i); return } catch (_: Exception) { } }
    private val brand = (Build.MANUFACTURER + " " + Build.BRAND).lowercase()
    val xiaomi = listOf("xiaomi", "redmi", "poco").any { it in brand }; val samsung = "samsung" in brand
    fun autostart(c: Context) { for (i in listOf(Intent().setClassName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"), Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + c.packageName)))) try { c.startActivity(i); return } catch (_: Exception) { } }
}

/** Alerts, all of them quiet and all of them the owner's choice. */
object Notes {
    fun goal(c: Context, t: Double, g: Double) = toolNotify(c, "goal", "Goal reached", 11, "Goal reached", "%,.0f steps, %s today. Your goal was %s.".format(t, Body.km(t), Body.goalName()))
    fun evening(c: Context) { val left = Body.goal() - Count.today(); if (left > 0) toolNotify(c, "remind", "Reminders", 12, Body.left(Count.today()), "That is about ${Body.mins(left)} minutes of walking. You have %,.0f so far today.".format(Count.today())) }
    fun move(c: Context) = toolNotify(c, "remind", "Reminders", 13, "Time for a short walk", "Few steps in the last hour.")
}

/** The two reminders. Both are off until the owner turns them on. */
object Clock {
    private fun pi(c: Context, k: String) = PendingIntent.getBroadcast(c, k.hashCode(), Intent(c, ClockReceiver::class.java).setAction(k), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    fun set(c: Context) { val am = c.getSystemService(AlarmManager::class.java); val now = java.time.ZonedDateTime.now()
        fun put(k: String, on: Boolean, t: java.time.ZonedDateTime) = if (on) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t.toInstant().toEpochMilli(), pi(c, k)) else am.cancel(pi(c, k))
        val m = Api.sp.getInt("st_eve_at", 20 * 60); var e = now.with(LocalTime.of(m / 60, m % 60)); if (!e.isAfter(now)) e = e.plusDays(1); put("eve", Api.sp.getBoolean("st_eve", false), e)
        put("move", Api.sp.getBoolean("st_move", false), now.withMinute(0).withSecond(0).withNano(0).plusHours(1)) }
}
class ClockReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { Count.init(c); val r = goAsync(); Count.flush()
        Count.h.postDelayed({ try {
            if (i.action == "eve") Notes.evening(c)
            if (i.action == "move") { val hr = LocalTime.now().hour; val a = Api.sp.getInt("st_move_a", 9); val b = Api.sp.getInt("st_move_b", 21); val inside = if (a <= b) hr in a..b else hr >= a || hr <= b
                val last = Count.day(java.time.LocalDateTime.now().minusMinutes(30).toLocalDate()).hours[java.time.LocalDateTime.now().minusMinutes(30).hour]
                if (inside && last < 250 && Count.walkNow() == null) Notes.move(c) }
        } catch (_: Exception) { } finally { Clock.set(c); r.finish() } }, 1500) }
}

/** Goal, body and the estimates made from them. */
object Body {
    private val sp get() = Api.sp
    private fun goals(): java.util.TreeMap<String, Int> { val m = java.util.TreeMap<String, Int>(); try { val o = JSONObject(sp.getString("st_goals", "{}")!!); for (k in o.keys()) m[k] = o.getInt(k) } catch (_: Exception) { }; return m }
    @Volatile private var cache: java.util.TreeMap<String, Int>? = null
    /** the goal that was set on that day, so a new goal never changes days that are over */
    fun goal(d: LocalDate = LocalDate.now()): Double { val g = cache ?: goals().also { cache = it }; return (g.floorEntry(d.toString())?.value ?: g.firstEntry()?.value ?: 5000).let { if (it < 0) -it / step() else it.toDouble() } }
    /** a goal in kilometres is kept as metres below zero; null = the goal is in steps */
    fun goalKm(d: LocalDate = LocalDate.now()): Double? { val g = cache ?: goals().also { cache = it }; val v = g.floorEntry(d.toString())?.value ?: g.firstEntry()?.value ?: 5000; return if (v < 0) -v / 1000.0 else null }
    fun kmText(k: Double) = "%.2f".format(k).trimEnd('0').trimEnd('.') + " km"
    fun goalName(d: LocalDate = LocalDate.now()) = goalKm(d)?.let { kmText(it) } ?: "%,.0f steps".format(goal(d))
    fun left(steps: Double, d: LocalDate = LocalDate.now()): String = goalKm(d)?.let { "%.2f km to go".format(maxOf(0.01, it - kmOf(steps))) } ?: "%,.0f steps to go".format(maxOf(1.0, goal(d) - steps))
    fun setGoalKm(m: Int) = put(-m.coerceIn(200, 100_000))
    fun setGoal(n: Int) = put(n.coerceIn(500, 100_000))
    private fun put(n: Int) { val g = goals(); val t = LocalDate.now().toString(); g[t] = n; cache = g; sp.edit().putString("st_goals", JSONObject(g as Map<*, *>).toString()).apply() }
    fun forget() { cache = null }
    val height get() = sp.getInt("st_height", 0); val weight get() = sp.getInt("st_weight", 0); val length get() = sp.getInt("st_len", 0)
    /** length of one step in metres: measured, or from the height, or the 75 cm the app always used */
    fun step(): Double = if (length > 0) length / 100.0 else if (height > 0) height * 0.414 / 100 else 0.75
    fun kmOf(steps: Double) = steps * step() / 1000
    fun km(steps: Double): String = kmOf(steps).let { if (it >= 100) "%,.0f km".format(it) else if (it >= 10) "%.1f km".format(it) else "%.2f km".format(it) }
    fun kcalOf(steps: Double) = if (weight > 0) kmOf(steps) * weight * 0.762 else steps * 0.04
    fun kcal(steps: Double) = "%,.0f kcal".format(kcalOf(steps))
    fun mins(steps: Double) = Math.ceil(steps / 105).toInt()
}
