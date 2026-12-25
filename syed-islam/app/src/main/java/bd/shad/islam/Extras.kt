package bd.shad.islam

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.*
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

// ======================= Meaning read aloud after each ayah

/**
 * Reads an ayah's translation aloud with the phone's own text-to-speech voice, after the recitation.
 * The words are the published translation shown on the page; nothing is translated here.
 */
object Speaker {
    private val main = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ready = false
    private var starting = false
    private var pending: (() -> Unit)? = null
    private var currentId = ""
    private var currentDone: (() -> Unit)? = null
    private var n = 0
    /** True when the phone has no voice for the app's language. */
    var missing by mutableStateOf(false)

    fun say(ctx: Context, text: String, bangla: Boolean, done: () -> Unit) {
        val go = { speakNow(text, bangla, done) }
        when {
            ready -> go()
            starting -> pending = go
            else -> {
                starting = true; pending = go
                tts = TextToSpeech(ctx.applicationContext) { st ->
                    main.post {
                        starting = false
                        ready = st == TextToSpeech.SUCCESS
                        if (ready) tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(id: String?) {}
                            override fun onDone(id: String?) { finish(id) }
                            @Deprecated("old api") override fun onError(id: String?) { finish(id) }
                        })
                        val p = pending; pending = null
                        if (ready) p?.invoke() else { missing = true; done() }
                    }
                }
            }
        }
    }

    private fun finish(id: String?) = main.post {
        if (id == currentId) { val d = currentDone; currentDone = null; d?.invoke() }
    }

    private fun speakNow(text0: String, bangla: Boolean, done: () -> Unit) {
        val t = tts ?: return done()
        val ok = runCatching {
            if (bangla) {
                var r = t.setLanguage(Locale("bn", "BD"))
                if (r < 0) r = t.setLanguage(Locale("bn", "IN"))
                if (r < 0) r = t.setLanguage(Locale("bn"))
                r >= 0
            } else t.setLanguage(Locale.US) >= 0
        }.getOrDefault(false)
        if (!ok) { missing = true; done(); return }
        missing = false
        // Footnote marks like [1] or (১) are not read out.
        val text = text0.replace(Regex("\\[[^\\]]{1,4}]"), " ").replace(Regex("<[^>]+>"), " ").trim()
        if (text.isBlank()) { done(); return }
        currentId = "m" + (++n); currentDone = done
        t.setSpeechRate(if (bangla) 0.95f else 1f)
        if (t.speak(text, TextToSpeech.QUEUE_FLUSH, null, currentId) != TextToSpeech.SUCCESS) { currentDone = null; done() }
    }

    fun stop() {
        pending = null; currentDone = null
        runCatching { tts?.stop() }
    }

    fun openVoiceSettings(ctx: Context) {
        runCatching { ctx.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    }
}

// ======================= Whole Quran recitation on the phone

/** Downloads every ayah of one reciter, four at a time, and keeps going when the app is in the background. */
object WholeQuran {
    var running by mutableStateOf(false); private set
    var done by mutableIntStateOf(0); private set
    var bytes by mutableLongStateOf(0L); private set
    var error by mutableStateOf("")
    var reciter by mutableStateOf("")
    private var job: Job? = null

    fun count(dir: java.io.File, r: String): Int {
        val d = java.io.File(dir, "audio/$r")
        return d.list()?.count { it.endsWith(".mp3") } ?: 0
    }

    fun sizeMb(dir: java.io.File, r: String): Long =
        (java.io.File(dir, "audio/$r").listFiles()?.sumOf { it.length() } ?: 0L) / 1048576

    fun start(ctx: Context, r: String) {
        if (running) return
        reciter = r
        val i = Intent(ctx, QuranDownloadService::class.java).putExtra("r", r)
        runCatching {
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
        }.onFailure { run(ctx.applicationContext, r, null) }
    }

    fun stop() { job?.cancel() }

    fun run(ctx: Context, r: String, onProgress: ((Int) -> Unit)?): Job? {
        if (running) return job
        val rec = Reciters.firstOrNull { it.id == r } ?: Reciters[0]
        reciter = rec.id; running = true; error = ""
        val dir = ctx.filesDir
        val all = (1..114).flatMap { s -> (1..Quran.surah(s).count).map { a -> s to a } }
        done = all.count { (s, a) -> AudioStore.file(dir, rec.id, s, a).length() > 0 }
        bytes = 0
        val counter = AtomicInteger(done)
        val fails = AtomicInteger(0)
        job = CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val left = all.filter { (s, a) -> AudioStore.file(dir, rec.id, s, a).length() <= 0 }
                val chunks = left.chunked((left.size / 4).coerceAtLeast(1))
                chunks.map { part ->
                    launch {
                        for ((s, a) in part) {
                            ensureActive()
                            if (AudioStore.fetchOne(dir, rec, s, a)) {
                                val c = counter.incrementAndGet()
                                withContext(Dispatchers.Main) { done = c; onProgress?.invoke(c) }
                            } else if (fails.incrementAndGet() > 40) error("too many failures")
                        }
                    }
                }.joinAll()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.w(TAG, "whole quran", e)
                withContext(Dispatchers.Main) { error = "Download stopped. Check the internet and press the button again; it goes on from where it stopped." }
            } finally {
                withContext(NonCancellable + Dispatchers.Main) { running = false; AudioStore.version++ }
            }
        }
        return job
    }
}

class QuranDownloadService : Service() {
    private val CH = "download"
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val r = intent?.getStringExtra("r") ?: Reciters[0].id
        runCatching { Quran.load(this) }
        val nm = getSystemService(NotificationManager::class.java)
        Lang.bn = Settings(this).lang == "bn"
        if (nm.getNotificationChannel(CH) == null)
            nm.createNotificationChannel(NotificationChannel(CH, tr("Quran download"), NotificationManager.IMPORTANCE_LOW))
        fun note(c: Int) = NotificationCompat.Builder(this, CH).setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(tr("Saving the whole Quran recitation"))
            .setContentText(num(c) + " / " + num(6236))
            .setProgress(6236, c, false).setOngoing(true).setOnlyAlertOnce(true).build()
        runCatching {
            ServiceCompat.startForeground(this, 41, note(WholeQuran.done),
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0)
        }.onFailure { Log.w(TAG, "foreground", it) }
        var last = 0L
        val job = WholeQuran.run(applicationContext, r) { c ->
            val now = System.currentTimeMillis()
            if (now - last > 1500) { last = now; runCatching { nm.notify(41, note(c)) } }
        }
        CoroutineScope(Dispatchers.Main).launch {
            job?.join()
            stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
        }
        return START_NOT_STICKY
    }
}

@Composable
fun WholeQuranCard() {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val s = app.settings
    val dir = ctx.filesDir
    val v = AudioStore.version
    val r = Reciters.firstOrNull { it.id == s.reciter } ?: Reciters[0]
    val have = remember(v, r.id, WholeQuran.running) { WholeQuran.count(dir, r.id) }
    val mb = remember(v, r.id, WholeQuran.running) { WholeQuran.sizeMb(dir, r.id) }
    val running = WholeQuran.running && WholeQuran.reciter == r.id
    val got = if (running) WholeQuran.done else have
    GlassCard(Modifier.padding(bottom = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Bubble(Icons.Filled.LibraryMusic, size = 38.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(tr("Whole Quran recitation"), style = MaterialTheme.typography.titleMedium)
                SmallNote(r.name + " · " + num(got) + " / " + num(6236) + " " + tr("ayahs") + if (mb > 0) " · " + num(mb.toInt()) + " MB" else "")
            }
        }
        Spacer(Modifier.height(10.dp))
        if (running || got in 1 until 6236) androidx.compose.material3.LinearProgressIndicator(progress = { got / 6236f },
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp), color = MaterialTheme.colorScheme.primary)
        when {
            running -> GhostButton("Pause", { WholeQuran.stop() }, icon = Icons.Filled.Pause)
            got >= 6236 -> SmallNote("The whole Quran plays without internet with this reciter.")
            else -> {
                SmallNote("All 114 surahs, about 1 to 1.5 GB. Wi-Fi is best. It goes on in the background and starts again from where it stopped.")
                Spacer(Modifier.height(10.dp))
                PrimaryButton(if (got > 0) "Continue download" else "Download the whole Quran", { WholeQuran.start(ctx, r.id) }, icon = Icons.Filled.Download)
            }
        }
        if (WholeQuran.error.isNotBlank() && !running) SmallNote(WholeQuran.error, Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.error)
    }
}

// ======================= Phone silent at prayer times

/**
 * Puts the phone on vibrate or silent at each prayer you choose, from a few minutes after it starts, for as long as you
 * choose, then puts the sound back. The times are worked out again every day, so they move with the season.
 */
object AutoSilent {
    const val QUIET = 9
    fun name(p: Int): String = if (p == QUIET) tr("Quiet time") else tr(FivePrayers[p])
    private const val P = "silent"
    private fun sp(ctx: Context) = ctx.getSharedPreferences(P, Context.MODE_PRIVATE)
    fun on(ctx: Context): Boolean = sp(ctx).getBoolean("on", false)
    fun prayerOn(ctx: Context, p: Int): Boolean = sp(ctx).getBoolean("p$p", true)
    fun after(ctx: Context): Int = sp(ctx).getInt("after", 10)
    fun length(ctx: Context): Int = sp(ctx).getInt("len", 25)
    fun jumuah(ctx: Context): Int = sp(ctx).getInt("jumuah", 60)
    fun vibrate(ctx: Context): Boolean = sp(ctx).getBoolean("vibrate", true)
    fun active(ctx: Context): Boolean = sp(ctx).getBoolean("active", false)

    fun setOn(ctx: Context, v: Boolean) { sp(ctx).edit().putBoolean("on", v).apply(); if (!v) endNow(ctx); schedule(ctx) }
    fun setPrayer(ctx: Context, p: Int, v: Boolean) { sp(ctx).edit().putBoolean("p$p", v).apply(); schedule(ctx) }
    fun setAfter(ctx: Context, m: Int) { sp(ctx).edit().putInt("after", m).apply(); schedule(ctx) }
    fun setLength(ctx: Context, m: Int) { sp(ctx).edit().putInt("len", m).apply(); schedule(ctx) }
    fun setJumuah(ctx: Context, m: Int) { sp(ctx).edit().putInt("jumuah", m).apply(); schedule(ctx) }
    fun setVibrate(ctx: Context, v: Boolean) { sp(ctx).edit().putBoolean("vibrate", v).apply() }

    /**
     * A prayer's own window, instead of the common "starts after / how long". p: 0..4, or 5 for Jumu'ah.
     * "f:760:830" = fixed, from and to in minutes of the day. "r:-5:55" = from 5 minutes before the prayer time, for 55 minutes.
     */
    fun own(ctx: Context, p: Int): String = sp(ctx).getString("w$p", "") ?: ""
    fun setOwn(ctx: Context, p: Int, v: String) { sp(ctx).edit().putString("w$p", v).apply(); schedule(ctx) }

    /** Own quiet times of every day, as (from, to) in minutes of the day; to smaller than from = past midnight. */
    fun quiet(ctx: Context): List<Pair<Int, Int>> = (sp(ctx).getString("quiet", "") ?: "").split(";").mapNotNull { r ->
        val a = r.substringBefore("-").toIntOrNull(); val b = r.substringAfter("-", "").toIntOrNull()
        if (a == null || b == null) null else a to b
    }
    fun setQuiet(ctx: Context, l: List<Pair<Int, Int>>) {
        sp(ctx).edit().putString("quiet", l.distinct().joinToString(";") { "${it.first}-${it.second}" }).apply(); schedule(ctx)
    }

    /** Silent needs "Do not disturb" access on Android; vibrate usually does not. */
    fun hasAccess(ctx: Context): Boolean = ctx.getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted == true
    fun askAccess(ctx: Context) {
        runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Today's and the coming windows, as (start ms, end ms, prayer index 0..4, or QUIET for an own quiet time). */
    fun windows(ctx: Context, days: Int = 3): List<Triple<Long, Long, Int>> {
        val s = Settings(ctx)
        val zone = if (s.place != null || s.inBangladesh()) ZoneId.of("Asia/Dhaka") else ZoneId.systemDefault()
        val today = LocalDateTime.now(zone).toLocalDate()
        val out = mutableListOf<Triple<Long, Long, Int>>()
        for (dd in -1 until days) {
            val date = today.plusDays(dd.toLong())
            val t = PrayerCalc.forPlace(date, s)
            for (p in 0..4) {
                if (!prayerOn(ctx, p)) continue
                val friday = p == 1 && date.dayOfWeek == DayOfWeek.FRIDAY
                val prayer = t.minutes[listOf(0, 2, 3, 4, 5)[p]]
                val w = own(ctx, if (friday) 5 else p).split(":").let { l -> if (l.size == 3) Triple(l[0], l[1].toIntOrNull() ?: 0, l[2].toIntOrNull() ?: 0) else null }
                val startMin = when (w?.first) { "f" -> w.second; "r" -> prayer + w.second; else -> prayer + after(ctx) }
                val len = when (w?.first) { "f" -> (w.third - w.second + 1440) % 1440; "r" -> w.third; else -> if (friday) jumuah(ctx) else length(ctx) }
                val st = date.atStartOfDay(zone).plusMinutes(startMin.toLong()).toInstant().toEpochMilli()
                out += Triple(st, st + len * 60_000L, p)
            }
            for ((a, b) in quiet(ctx)) {
                val st = date.atStartOfDay(zone).plusMinutes(a.toLong()).toInstant().toEpochMilli()
                out += Triple(st, st + ((b - a + 1440) % 1440) * 60_000L, QUIET)
            }
        }
        // Times that touch or overlap become one, so the sound does not come back in the middle.
        val joined = mutableListOf<Triple<Long, Long, Int>>()
        for (w in out.sortedBy { it.first }) {
            val l = joined.lastOrNull()
            if (l != null && w.first <= l.second) joined[joined.lastIndex] = Triple(l.first, maxOf(l.second, w.second), l.third) else joined += w
        }
        return joined
    }

    fun schedule(ctx0: Context) { runCatching { schedule0(ctx0) }.onFailure { Log.w(TAG, "silent", it) } }

    private fun schedule0(ctx0: Context) {
        val ctx = ctx0.applicationContext
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(ctx, 8, Intent(ctx, SilentReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        am.cancel(pi)
        if (!on(ctx)) { if (active(ctx)) endNow(ctx); return }
        val now = System.currentTimeMillis()
        val w = windows(ctx)
        val inside = w.firstOrNull { now >= it.first && now < it.second }
        val next: Long = if (inside != null) {
            if (!active(ctx)) begin(ctx)
            inside.second
        } else {
            if (active(ctx)) endNow(ctx)
            w.firstOrNull { it.first > now }?.first ?: return
        }
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        try {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next + 500, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next + 500, pi)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next + 500, pi)
        }
    }

    private fun begin(ctx: Context) {
        val au = ctx.getSystemService(AudioManager::class.java) ?: return
        val before = au.ringerMode
        if (before != AudioManager.RINGER_MODE_NORMAL) return // already quiet: leave it as the user set it
        val target = if (vibrate(ctx) || !hasAccess(ctx)) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_SILENT
        val ok = runCatching { au.ringerMode = target; true }.getOrDefault(false)
        if (ok) sp(ctx).edit().putBoolean("active", true).putInt("before", before).putInt("target", target).apply()
    }

    private fun endNow(ctx: Context) {
        val e = sp(ctx)
        if (!e.getBoolean("active", false)) return
        val au = ctx.getSystemService(AudioManager::class.java)
        // Put the sound back only if nobody changed it during the prayer.
        if (au != null && au.ringerMode == e.getInt("target", -1)) runCatching { au.ringerMode = e.getInt("before", AudioManager.RINGER_MODE_NORMAL) }
        e.edit().putBoolean("active", false).apply()
    }
}

class SilentReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) { AutoSilent.schedule(ctx) }
}

/** The switch near the top of Today, with what it will do next. */
@Composable
fun AutoSilentCard() {
    val app = LocalApp.current
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val on = remember(tick, SilentHandover.note) { AutoSilent.on(ctx) }
    val next = remember(tick, app.resumes) {
        if (!on) null else AutoSilent.windows(ctx).firstOrNull { it.second > System.currentTimeMillis() }
    }
    GlassCard(Modifier.padding(top = 12.dp), padding = 14.dp, onClick = { app.nav.go(Route.Silent) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Bubble(if (on) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp, size = 36.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(tr("Silent at prayer times"), style = MaterialTheme.typography.titleSmall)
                val sub = when {
                    !on -> tr("Off")
                    next == null -> tr("On")
                    next.first <= System.currentTimeMillis() -> tr("Silent now until") + " " + fmtClock(next.second)
                    else -> AutoSilent.name(next.third) + " · " + fmtClock(next.first) + " " + tr("to") + " " + fmtClock(next.second)
                }
                SmallNote(if (SilentHandover.old) tr("SYED Silent needs an update first. Open this page.") else sub)
            }
            Switch(on, { AutoSilent.setOn(ctx, it); tick++ })
        }
    }
}

private fun ownText(w: String): String {
    val l = w.split(":")
    if (l.size != 3) return tr("Moves with the prayer time")
    val a = l[1].toInt(); val b = l[2].toInt()
    if (l[0] == "f") return fmtTime(a) + " – " + fmtTime(b)
    return tr("Moves with the prayer time") + " · " + num(b) + " " + tr("min")
}

/** Asks for a start and an end with the phone's own clock. */
private fun pickSpan(ctx: Context, now: String, done: (Int, Int) -> Unit) {
    val l = now.split(":"); val fixed = l.size == 3 && l[0] == "f"
    val a0 = if (fixed) l[1].toInt() else 13 * 60; val b0 = if (fixed) l[2].toInt() else 13 * 60 + 30
    val h24 = Settings(ctx).use24h
    android.app.TimePickerDialog(ctx, { _, h, m ->
        val a = h * 60 + m
        android.app.TimePickerDialog(ctx, { _, h2, m2 -> val b = h2 * 60 + m2; if (b != a) done(a, b) },
            (if (fixed) b0 else (a + 30) % 1440) / 60, (if (fixed) b0 else (a + 30) % 1440) % 60, h24).apply { setTitle(tr("Ends at")) }.show()
    }, a0 / 60, a0 % 60, h24).apply { setTitle(tr("Starts at")) }.show()
}

private fun fmtClock(ms: Long): String {
    val t = java.time.Instant.ofEpochMilli(ms).atZone(ZoneId.of("Asia/Dhaka")).toLocalTime()
    return fmtTime(t.hour * 60 + t.minute)
}

@Composable
fun SilentScreen() {
    val app = LocalApp.current
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(app.resumes, SilentHandover.note) { tick++ }
    val on = remember(tick) { AutoSilent.on(ctx) }
    Page {
        item { PageHeader("Silent at prayer times", "The phone goes quiet for salah and the sound comes back by itself", app.nav::back) }
        item {
            SwitchRow("Silent at prayer times", "Times move every day with the prayer times", on, true, true) { AutoSilent.setOn(ctx, it); tick++ }
        }
        if (SilentHandover.note.isNotEmpty()) item {
            GlassCard(Modifier.padding(top = 12.dp), padding = 14.dp) {
                SmallNote(if (SilentHandover.old) OldApp.state.ifEmpty { SilentHandover.note } else SilentHandover.note)
                if (SilentHandover.old) {
                    Spacer(Modifier.height(10.dp))
                    GhostButton("Update SYED Silent", { OldApp.get(ctx, "bd.shad.silent", "silent-build-") { SilentHandover.run(it); AutoSilent.schedule(it) } })
                }
            }
        }
        item { SectionLabel("Prayers") }
        items(5) { p ->
            val pOn = remember(tick) { AutoSilent.prayerOn(ctx, p) }
            SwitchRow(FivePrayers[p], if (p == 1) tr("Jumu'ah on Friday") else "", pOn, p == 0, p == 4) { AutoSilent.setPrayer(ctx, p, it); tick++ }
        }
        item {
            SectionLabel("Starts after the azan")
            val a = remember(tick) { AutoSilent.after(ctx) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 5, 10, 15, 20).forEach { m ->
                    GlassChip(if (m == 0) tr("At azan") else num(m) + " " + tr("min"), a == m, { AutoSilent.setAfter(ctx, m); tick++ }, Modifier.weight(1f), compact = true)
                }
            }
            SectionLabel("How long")
            val l = remember(tick) { AutoSilent.length(ctx) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 20, 25, 30, 45).forEach { m ->
                    GlassChip(num(m) + " " + tr("min"), l == m, { AutoSilent.setLength(ctx, m); tick++ }, Modifier.weight(1f), compact = true)
                }
            }
            SectionLabel("Jumu'ah")
            val j = remember(tick) { AutoSilent.jumuah(ctx) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(45, 60, 75, 90).forEach { m ->
                    GlassChip(num(m) + " " + tr("min"), j == m, { AutoSilent.setJumuah(ctx, m); tick++ }, Modifier.weight(1f), compact = true)
                }
            }
            SectionLabel("Own time for a prayer")
            val names = listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha", "Jumu'ah")
            names.forEachIndexed { p, n ->
                val w = remember(tick) { AutoSilent.own(ctx, p) }
                GroupRow(first = p == 0, last = p == names.lastIndex, onClick = {
                    pickSpan(ctx, w) { a, b -> AutoSilent.setOwn(ctx, p, "f:$a:$b"); tick++ }
                }) {
                    Column(Modifier.weight(1f)) {
                        Text(tr(n), style = MaterialTheme.typography.titleMedium)
                        SmallNote(ownText(w))
                    }
                    if (w.isNotEmpty()) SmallIcon(Icons.Filled.Close, "Remove") { AutoSilent.setOwn(ctx, p, ""); tick++ }
                }
            }
            SmallNote("Tap a prayer to set the exact time it is silent, for example your mosque's jamaat. Without one it moves with the prayer time.",
                Modifier.padding(start = 6.dp, top = 8.dp))
            SectionLabel("My quiet times")
            val quiet = remember(tick) { AutoSilent.quiet(ctx) }
            quiet.forEachIndexed { i, (a, b) ->
                GroupRow(first = i == 0, last = i == quiet.lastIndex) {
                    Text(fmtTime(a) + " – " + fmtTime(b), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    SmallIcon(Icons.Filled.Close, "Remove") { AutoSilent.setQuiet(ctx, quiet - (a to b)); tick++ }
                }
            }
            if (quiet.isNotEmpty()) Spacer(Modifier.height(10.dp))
            GhostButton("Add a quiet time", { pickSpan(ctx, "f:1320:360") { a, b -> AutoSilent.setQuiet(ctx, quiet + (a to b)); tick++ } }, icon = Icons.Filled.Add)
            SmallNote("Every day, also outside prayer times, for example for sleep. Works while the switch at the top is on.", Modifier.padding(start = 6.dp, top = 8.dp))
            SectionLabel("Mode")
            val vib = remember(tick) { AutoSilent.vibrate(ctx) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassChip(tr("Vibrate"), vib, { AutoSilent.setVibrate(ctx, true); tick++ }, Modifier.weight(1f))
                GlassChip(tr("Silent"), !vib, {
                    AutoSilent.setVibrate(ctx, false); tick++
                    if (!AutoSilent.hasAccess(ctx)) AutoSilent.askAccess(ctx)
                }, Modifier.weight(1f))
            }
            if (!vib && !AutoSilent.hasAccess(ctx)) {
                Spacer(Modifier.height(10.dp))
                GlassCard {
                    SmallNote("Full silent needs Do Not Disturb access for Islam. Until then the phone only vibrates.")
                    Spacer(Modifier.height(10.dp))
                    PrimaryButton("Allow access", { AutoSilent.askAccess(ctx) }, icon = Icons.Filled.DoNotDisturbOn)
                }
            }
        }
        item {
            SectionLabel("Coming up")
            val w = remember(tick) { AutoSilent.windows(ctx, 2).filter { it.second > System.currentTimeMillis() }.take(5) }
            if (!on) SmallNote("Turn it on to see the times.")
            else w.forEachIndexed { i, (a, b, p) ->
                GroupRow(first = i == 0, last = i == w.lastIndex) {
                    Text(AutoSilent.name(p), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text(fmtClock(a) + " – " + fmtClock(b), style = MaterialTheme.typography.bodyMedium)
                }
            }
            SmallNote("If you change the sound yourself during salah, Islam leaves it as you set it. If the phone was already quiet, nothing changes.",
                Modifier.padding(start = 6.dp, top = 10.dp))
            PageSpace()
        }
    }
}
