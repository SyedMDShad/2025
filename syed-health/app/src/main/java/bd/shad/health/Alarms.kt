package bd.shad.health

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** One dose that is ringing or snoozed right now. */
data class Ring(val medId: String, val at: Long, val repeats: Int = 0) {
    val key get() = "$medId@$at"
}

/**
 * Medicine alarms. Uses Android's alarm-clock alarms, which ring on time even when the phone is asleep or in
 * battery saving (Doze), and are set again after a restart, an app update or a change of time zone.
 */
object Alarms {
    const val CH_ALARM = "dose_alarm"
    const val CH_LOUD = "dose_alarm_sound"
    const val CH_MISSED = "dose_missed"
    const val CH_REFILL = "refill"
    const val NOTE_RING = 7001
    const val NOTE_MISSED = 7002
    /** Medicine id used by the "Test the alarm" button. */
    const val TEST_ID = "__test__"

    /** Rings a test alarm through the real alarm path in about [seconds] seconds. */
    fun test(ctx: Context, seconds: Int = 10) {
        val fire = System.currentTimeMillis() + seconds * 1000L
        val rest = snoozes(ctx).filter { it.first.medId != TEST_ID }
        saveSnoozes(ctx, rest + (Ring(TEST_ID, fire) to fire))
        reschedule(ctx)
    }

    /** Doses on screen right now (read by the alarm page). */
    val ringing = MutableStateFlow<List<Ring>>(emptyList())

    private fun prefs(ctx: Context) = Store.get(ctx).prefs

    fun canExact(ctx: Context): Boolean {
        val am = ctx.getSystemService(AlarmManager::class.java)
        return Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
    }

    // ---------- Snoozed doses are kept in settings so they survive a restart.
    fun snoozes(ctx: Context): List<Pair<Ring, Long>> = runCatching {
        val a = JSONArray(prefs(ctx).getString("snoozes", "[]"))
        (0 until a.length()).map { i -> val o = a.getJSONObject(i); Ring(o.getString("m"), o.getLong("a"), o.optInt("r")) to o.getLong("f") }
    }.getOrDefault(emptyList())

    private fun saveSnoozes(ctx: Context, l: List<Pair<Ring, Long>>) {
        val a = JSONArray()
        l.forEach { (r, f) -> a.put(JSONObject().put("m", r.medId).put("a", r.at).put("r", r.repeats).put("f", f)) }
        prefs(ctx).edit().putString("snoozes", a.toString()).commit()
    }

    fun snooze(ctx: Context, rings: List<Ring>, minutes: Int, auto: Boolean = false) {
        val fire = System.currentTimeMillis() + minutes * 60_000L
        val keys = rings.map { it.key }.toSet()
        val rest = snoozes(ctx).filter { it.first.key !in keys }
        saveSnoozes(ctx, rest + rings.map { (if (auto) it.copy(repeats = it.repeats + 1) else it) to fire })
        reschedule(ctx)
    }

    fun dropSnooze(ctx: Context, keys: Set<String>) {
        val l = snoozes(ctx)
        if (l.any { it.first.key in keys }) { saveSnoozes(ctx, l.filter { it.first.key !in keys }); reschedule(ctx) }
    }

    private fun pi(ctx: Context): PendingIntent = PendingIntent.getBroadcast(ctx, 1,
        Intent(ctx, AlarmReceiver::class.java).setAction("bd.shad.health.RING"), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** Sets the one alarm for the next dose (or snooze) due. Safe to call any time. */
    fun reschedule(ctx: Context) {
        runCatching {
            val st = Store.get(ctx)
            val now = System.currentTimeMillis()
            val last = prefs(ctx).getLong("lastFired", 0L)
            val next = Schedule.next(st.d.meds, maxOf(now, last), Fmt.zone)
            val snz = snoozes(ctx).minOfOrNull { it.second }
            // A course that starts more than a week from now: wake up on its first day and set the real alarm then.
            val wake = if (next != null) null else st.d.meds.filter { it.active && !it.asNeeded && it.startDay > 0 }
                .map { Fmt.startOfDay(java.time.LocalDate.ofEpochDay(it.startDay)) }.filter { it > now }.minOrNull()
            val t = listOfNotNull(next, snz, wake).minOrNull()
            val am = ctx.getSystemService(AlarmManager::class.java)
            if (t == null) { am.cancel(pi(ctx)); prefs(ctx).edit().putLong("nextAlarm", 0).apply(); Log.i(TAG, "no alarm needed"); return }
            val at = maxOf(t, now + 1000)
            if (canExact(ctx)) {
                val show = PendingIntent.getActivity(ctx, 2, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
                am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), pi(ctx))
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(ctx))
            }
            prefs(ctx).edit().putLong("nextAlarm", at).apply()
            Log.i(TAG, "alarm set for ${Fmt.dayTime(at)}")
        }.onFailure { Log.e(TAG, "could not set alarm", it) }
    }

    fun nextAlarm(ctx: Context): Long = prefs(ctx).getLong("nextAlarm", 0L)

    /** The alarm went off: find every dose due now and ring for them. */
    fun onFire(ctx: Context) {
        val st = Store.get(ctx)
        val now = System.currentTimeMillis()
        val last = prefs(ctx).getLong("lastFired", 0L)
        val from = maxOf(last, now - 15 * 60_000L)
        val logs = st.logsByKey()
        val due = Schedule.between(st.d.meds, from, now + 60_000L, Fmt.zone)
            .filter { logs[it.key] == null }.map { Ring(it.med.id, it.at) }
        val sn = snoozes(ctx)
        val snDue = sn.filter { it.second <= now + 60_000L }.map { it.first }
            .filter { it.medId == TEST_ID || (logs[it.key] == null && st.d.med(it.medId) != null) }
        saveSnoozes(ctx, sn.filter { it.second > now + 60_000L })
        prefs(ctx).edit().putLong("lastFired", now + 60_000L).commit()
        val all = (due + snDue).distinctBy { it.key }
        Log.i(TAG, "alarm fired: ${all.size} doses due")
        if (all.isNotEmpty()) ring(ctx, all)
        reschedule(ctx)
    }

    fun ring(ctx: Context, rings: List<Ring>) {
        val merged = (ringing.value + rings).distinctBy { it.key }
        ringing.value = merged
        prefs(ctx).edit().putString("ringing", JSONArray().apply {
            merged.forEach { put(JSONObject().put("m", it.medId).put("a", it.at).put("r", it.repeats)) }
        }.toString()).commit()
        try {
            ContextCompat.startForegroundService(ctx, Intent(ctx, AlarmService::class.java))
        } catch (e: Exception) {
            // Android did not let the sound service start: ring with the notification's own alarm sound instead.
            Log.w(TAG, "sound service not allowed, using notification sound", e)
            Notes.post(ctx, NOTE_RING, Notes.ringNote(ctx, merged, loud = true))
            runCatching { ctx.startActivity(Intent(ctx, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    /** Reads the doses that were ringing, also after Android restarted the app. */
    fun loadRinging(ctx: Context): List<Ring> {
        if (ringing.value.isNotEmpty()) return ringing.value
        val l = runCatching {
            val a = JSONArray(prefs(ctx).getString("ringing", "[]"))
            (0 until a.length()).map { val o = a.getJSONObject(it); Ring(o.getString("m"), o.getLong("a"), o.optInt("r")) }
        }.getOrDefault(emptyList())
        ringing.value = l
        return l
    }

    /** One dose was answered (taken, skipped or snoozed). Stops the alarm when nothing is left. */
    fun answered(ctx: Context, keys: Set<String>) {
        val left = loadRinging(ctx).filter { it.key !in keys }
        ringing.value = left
        prefs(ctx).edit().putString("ringing", JSONArray().apply {
            left.forEach { put(JSONObject().put("m", it.medId).put("a", it.at).put("r", it.repeats)) }
        }.toString()).commit()
        if (left.isEmpty()) {
            AlarmService.stop(ctx)
            Notes.cancel(ctx, NOTE_RING)
            Notes.cancel(ctx, NOTE_MISSED)
        } else {
            Notes.post(ctx, NOTE_RING, Notes.ringNote(ctx, left, loud = false))
        }
    }

    fun takeAll(ctx: Context) {
        val l = loadRinging(ctx)
        val st = Store.get(ctx)
        l.forEach { st.markDose(it.medId, it.at, "taken") }
        dropSnooze(ctx, l.map { it.key }.toSet())
        answered(ctx, l.map { it.key }.toSet())
    }

    fun snoozeAll(ctx: Context) {
        val l = loadRinging(ctx)
        snooze(ctx, l, Store.get(ctx).snoozeMinutes)
        answered(ctx, l.map { it.key }.toSet())
    }

    /** The alarm rang for its full time and nobody answered. */
    fun timedOut(ctx: Context) {
        val st = Store.get(ctx)
        val l = loadRinging(ctx)
        if (l.isEmpty()) return
        val again = if (st.remindAgain) l.filter { it.repeats < 3 && it.medId != TEST_ID } else emptyList()
        if (again.isNotEmpty()) snooze(ctx, again, 10, auto = true)
        ringing.value = emptyList()
        prefs(ctx).edit().putString("ringing", "[]").commit()
        Notes.cancel(ctx, NOTE_RING)
        Notes.post(ctx, NOTE_MISSED, Notes.missedNote(ctx, l, again.isNotEmpty()))
    }

    fun setupChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val alarmAttrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        nm.createNotificationChannel(NotificationChannel(CH_ALARM, "Medicine alarms", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Shows the medicine to take. The app itself plays the alarm sound."
            setSound(null, null); enableVibration(false); lockscreenVisibility = Notification.VISIBILITY_PUBLIC; setBypassDnd(true)
        })
        nm.createNotificationChannel(NotificationChannel(CH_LOUD, "Medicine alarms (backup sound)", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Used only if the phone stops the app from playing its alarm sound."
            setSound(alarmSound(), alarmAttrs); enableVibration(true); vibrationPattern = longArrayOf(0, 800, 600, 800)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC; setBypassDnd(true)
        })
        nm.createNotificationChannel(NotificationChannel(CH_MISSED, "Missed doses", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "When an alarm rang and nobody answered."
        })
        nm.createNotificationChannel(NotificationChannel(CH_REFILL, "Refill reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "When a medicine is running low."
        })
    }

    fun alarmSound(): Uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE) ?: Settings.System.DEFAULT_ALARM_ALERT_URI
}

/** Builds and shows the app's notifications. */
object Notes {
    fun allowed(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun post(ctx: Context, id: Int, n: Notification) {
        if (!allowed(ctx)) return
        runCatching { ctx.getSystemService(NotificationManager::class.java).notify(id, n) }
    }

    fun cancel(ctx: Context, id: Int) = ctx.getSystemService(NotificationManager::class.java).cancel(id)

    private fun action(ctx: Context, what: String, code: Int): PendingIntent = PendingIntent.getBroadcast(ctx, code,
        Intent(ctx, ActionReceiver::class.java).setAction(what), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun describe(ctx: Context, rings: List<Ring>): Pair<String, String> {
        val d = Store.get(ctx).d
        val meds = rings.mapNotNull { d.med(it.medId) }
        if (meds.isEmpty()) return "Test alarm" to "This is how your medicine alarm looks and sounds."
        val title = if (meds.size == 1) "Time for ${meds[0].name}" else "Time for ${meds.size} medicines"
        val text = meds.joinToString("\n") { m ->
            val who = d.person(m.personId)?.name?.let { "$it: " } ?: ""
            "$who${m.name} ${m.strength}".trim() + " - " + doseText(m) + (if (m.meal.isNotBlank()) ", ${m.meal.lowercase()}" else "")
        }
        return title to text
    }

    fun ringNote(ctx: Context, rings: List<Ring>, loud: Boolean): Notification {
        Alarms.setupChannels(ctx)
        val (title, text) = describe(ctx, rings)
        val full = PendingIntent.getActivity(ctx, 3, Intent(ctx, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b = NotificationCompat.Builder(ctx, if (loud) Alarms.CH_LOUD else Alarms.CH_ALARM)
            .setSmallIcon(R.drawable.ic_note)
            .setColor(0xFFE8336D.toInt())
            .setContentTitle(title).setContentText(text.lineSequence().firstOrNull() ?: "")
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true).setAutoCancel(false)
            .setContentIntent(full).setFullScreenIntent(full, true)
            .addAction(0, if (rings.size > 1) "All taken" else "Taken", action(ctx, ActionReceiver.TAKEN, 11))
            .addAction(0, "Snooze ${Store.get(ctx).snoozeMinutes} min", action(ctx, ActionReceiver.SNOOZE, 12))
        val n = b.build()
        if (loud) n.flags = n.flags or Notification.FLAG_INSISTENT
        return n
    }

    fun missedNote(ctx: Context, rings: List<Ring>, again: Boolean): Notification {
        Alarms.setupChannels(ctx)
        val (_, text) = describe(ctx, rings)
        val open = PendingIntent.getActivity(ctx, 4, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(ctx, Alarms.CH_MISSED)
            .setSmallIcon(R.drawable.ic_note).setColor(0xFFE8336D.toInt())
            .setContentTitle("Not answered: " + if (rings.size == 1) "1 medicine" else "${rings.size} medicines")
            .setContentText(if (again) "I'll ring again in 10 minutes." else "Open the app to mark it.")
            .setStyle(NotificationCompat.BigTextStyle().bigText(text + "\n" + if (again) "I'll ring again in 10 minutes." else "Open the app to mark it."))
            .setContentIntent(open).setAutoCancel(true)
            .build()
    }

    fun refill(ctx: Context, m: Med, p: Person?) {
        Alarms.setupChannels(ctx)
        val open = PendingIntent.getActivity(ctx, 5, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val who = p?.name?.let { " for $it" } ?: ""
        post(ctx, 8000 + (m.id.hashCode() and 0xfff), NotificationCompat.Builder(ctx, Alarms.CH_REFILL)
            .setSmallIcon(R.drawable.ic_note).setColor(0xFFE8336D.toInt())
            .setContentTitle("Buy more ${m.name}$who")
            .setContentText(if (m.stock <= 0) "None left." else "Only ${num(m.stock)} ${unitWord(m, m.stock)} left.")
            .setContentIntent(open).setAutoCancel(true).build())
    }
}

/** "1 tablet", "2 tablets", "5 ml", "1 puff" */
fun unitWord(m: Med, n: Double): String {
    val one = when (m.form) {
        "Tablet" -> "tablet"; "Capsule" -> "capsule"; "Syrup", "Suspension" -> "ml"; "Drops" -> "drop"
        "Inhaler" -> "puff"; "Injection" -> "unit"; "Sachet" -> "sachet"; "Cream", "Ointment" -> "use"; else -> "dose"
    }
    return if (one == "ml" || n <= 1.0) one else one + "s"
}
fun doseText(m: Med): String = "${num(m.amount)} ${unitWord(m, m.amount)}"

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val pr = goAsync()
        val wl = ctx.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "syedhealth:fire")
        wl.acquire(20_000)
        Thread {
            try { Alarms.onFire(ctx) } catch (e: Exception) { Log.e(TAG, "alarm failed", e) }
            finally { wl.release(); pr.finish() }
        }.start()
    }
}

class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val pr = goAsync()
        Thread {
            try {
                when (i.action) {
                    TAKEN -> Alarms.takeAll(ctx)
                    SNOOZE -> Alarms.snoozeAll(ctx)
                }
            } finally { pr.finish() }
        }.start()
    }
    companion object {
        const val TAKEN = "bd.shad.health.TAKEN"
        const val SNOOZE = "bd.shad.health.SNOOZE"
    }
}

/** Sets the alarm again after the phone restarts, the app is updated or the clock changes. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        Log.i(TAG, "setting alarm again after ${i.action}")
        Alarms.reschedule(ctx)
    }
}

/** Plays the alarm sound (and vibrates) until someone answers, for up to the time set in Settings. */
class AlarmService : Service() {
    private var player: MediaPlayer? = null
    private var vib: Vibrator? = null
    private var oldVolume = -1
    private val handler = Handler(Looper.getMainLooper())
    private var wake: PowerManager.WakeLock? = null
    private val timeout = Runnable {
        Alarms.timedOut(this)
        stopSelf()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) { stopSelf(); return START_NOT_STICKY }
        val rings = Alarms.loadRinging(this)
        val note = Notes.ringNote(this, rings, loud = false)
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(Alarms.NOTE_RING, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            else startForeground(Alarms.NOTE_RING, note)
        } catch (e: Exception) {
            Log.w(TAG, "could not start alarm sound", e)
            Notes.post(this, Alarms.NOTE_RING, Notes.ringNote(this, rings, loud = true))
            stopSelf(); return START_NOT_STICKY
        }
        if (rings.isEmpty()) { stopSelf(); return START_NOT_STICKY }
        if (player == null) startSound()
        // Open the big alarm page straight away (Android allows this for alarm apps; otherwise the notification shows it).
        runCatching { startActivity(Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        handler.removeCallbacks(timeout)
        handler.postDelayed(timeout, Store.get(this).ringMinutes * 60_000L)
        return START_NOT_STICKY
    }

    private fun startSound() {
        val st = Store.get(this)
        wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "syedhealth:ring").apply { acquire(11 * 60_000L) }
        val am = getSystemService(AudioManager::class.java)
        if (st.fullVolume) runCatching {
            oldVolume = am.getStreamVolume(AudioManager.STREAM_ALARM)
            am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
        }
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                setDataSource(this@AlarmService, Alarms.alarmSound())
                isLooping = true
                prepare(); start()
            }
        }.onFailure { Log.e(TAG, "alarm sound failed", it) }.getOrNull()
        Log.i(TAG, "alarm ringing")
        if (st.vibrate) runCatching {
            vib = if (Build.VERSION.SDK_INT >= 31) getSystemService(VibratorManager::class.java).defaultVibrator
            else getSystemService(Vibrator::class.java)
            vib?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 900, 700), 0),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(timeout)
        runCatching { player?.stop() }; runCatching { player?.release() }; player = null
        runCatching { vib?.cancel() }
        if (oldVolume >= 0) runCatching { getSystemService(AudioManager::class.java).setStreamVolume(AudioManager.STREAM_ALARM, oldVolume, 0) }
        runCatching { wake?.release() }
        super.onDestroy()
    }

    companion object {
        const val STOP = "stop"
        fun stop(ctx: Context) { ctx.stopService(Intent(ctx, AlarmService::class.java)) }
    }
}
