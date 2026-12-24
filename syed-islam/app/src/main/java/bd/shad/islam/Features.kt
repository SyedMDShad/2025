package bd.shad.islam

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

// ======================= Prayer log (which prayers you prayed, and qaza to make up)

class PrayerLog(ctx: Context) {
    private val sp = ctx.getSharedPreferences("prayerlog", Context.MODE_PRIVATE)
    var version by mutableIntStateOf(0)
        private set

    /** 0 Fajr, 1 Dhuhr, 2 Asr, 3 Maghrib, 4 Isha. */
    fun prayed(d: LocalDate, p: Int): Boolean = (sp.getInt("d$d", 0) shr p) and 1 == 1
    fun count(d: LocalDate): Int = Integer.bitCount(sp.getInt("d$d", 0) and 31)
    fun toggle(d: LocalDate, p: Int) {
        val v = sp.getInt("d$d", 0) xor (1 shl p)
        sp.edit().putInt("d$d", v).apply(); version++
    }
    fun qaza(p: Int): Int = sp.getInt("q$p", 0)
    fun setQaza(p: Int, n: Int) { sp.edit().putInt("q$p", n.coerceAtLeast(0)).apply(); version++ }
    /** Days in a row, up to today, with all five prayers marked. */
    fun streak(today: LocalDate): Int {
        var n = 0; var d = today
        if (count(d) < 5) d = d.minusDays(1)
        while (count(d) == 5 && n < 3650) { n++; d = d.minusDays(1) }
        return n
    }
}

/** Prayer rows on Today use this: index in [PrayerNames] (with Sunrise) to the log's index. */
fun logIndex(i: Int): Int = when (i) { 0 -> 0; 2 -> 1; 3 -> 2; 4 -> 3; 5 -> 4; else -> -1 }

@Composable
fun PrayedMark(day: LocalDate, rowIndex: Int) {
    val app = LocalApp.current
    val p = logIndex(rowIndex)
    if (p < 0) { Spacer(Modifier.size(34.dp)); return }
    val v = app.log.version
    val on = remember(v, day) { app.log.prayed(day, p) }
    Box(
        Modifier.size(34.dp).clip(CircleShape)
            .background(if (on) MaterialTheme.colorScheme.primary else Color.Transparent)
            .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = if (on) 1f else 0.45f), CircleShape)
            .clickable { app.log.toggle(day, p) },
        contentAlignment = Alignment.Center
    ) {
        if (on) Icon(Icons.Filled.Check, tr("Prayed"), tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

val FivePrayers = listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha")

@Composable
fun TrackerScreen() {
    val app = LocalApp.current
    val s = app.settings
    val today = placeNow(s).toLocalDate()
    val v = app.log.version
    Page {
        item { PageHeader("Prayer tracker", "Mark each prayer and keep count of qaza", app.nav::back) }
        item {
            val streak = remember(v) { app.log.streak(today) }
            val week = remember(v) { (0..6).sumOf { app.log.count(today.minusDays(it.toLong())) } }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MiniStat("Days in a row", num(streak), Icons.Filled.LocalFireDepartment, Modifier.weight(1f))
                MiniStat("Last 7 days", num(week) + " / " + num(35), Icons.Filled.DateRange, Modifier.weight(1f))
            }
            Spacer(Modifier.height(14.dp))
            SectionLabel("Last 7 days")
        }
        item {
            GlassCard {
                Row {
                    Spacer(Modifier.width(78.dp))
                    FivePrayers.forEach { Text(tr(it), Modifier.weight(1f), fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 1,
                        color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                Spacer(Modifier.height(6.dp))
                (0..6).forEach { back ->
                    val d = today.minusDays(back.toLong())
                    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (back == 0) tr("Today") else fmtDate(d, "EEE d"), Modifier.width(78.dp), style = MaterialTheme.typography.bodyMedium)
                        (0..4).forEach { p ->
                            val on = remember(v, d) { app.log.prayed(d, p) }
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                Box(Modifier.size(28.dp).clip(CircleShape)
                                    .background(if (on) MaterialTheme.colorScheme.primary else Glass.fill())
                                    .border(1.dp, Glass.edge(), CircleShape).clickable { app.log.toggle(d, p) },
                                    contentAlignment = Alignment.Center) {
                                    if (on) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            SectionLabel("Qaza to make up")
            SmallNote("Count the prayers you missed and lower the number as you make each one up. Witr qaza is counted with Isha.", Modifier.padding(start = 6.dp, bottom = 8.dp))
        }
        items(6) { p ->
            val q = remember(v) { app.log.qaza(p) }
            GroupRow(first = p == 0, last = p == 5) {
                Text(tr(if (p < 5) FivePrayers[p] else "Fasts (roza)"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                GlassCircleButton(Icons.Filled.Remove, tr("One made up"), { app.log.setQaza(p, q - 1) }, size = 38.dp)
                Text(num(q), style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(56.dp), textAlign = TextAlign.Center)
                GlassCircleButton(Icons.Filled.Add, tr("Add one"), { app.log.setQaza(p, q + 1) }, size = 38.dp)
            }
        }
        item { PageSpace() }
    }
}

// ======================= Tasbih

/** The dhikr from authentic hadith that people count most, with the hadith that teaches it. */
data class Dhikr(val id: String, val ar: String, val bnp: String, val en: String, val target: Int, val ref: String)

val DhikrList = listOf(
    Dhikr("subhan", "سُبْحَانَ اللَّهِ", "সুবহানাল্লাহ", "SubhanAllah", 33, "Sahih al-Bukhari 6318"),
    Dhikr("hamd", "الْحَمْدُ لِلَّهِ", "আলহামদুলিল্লাহ", "Alhamdulillah", 33, "Sahih al-Bukhari 6318"),
    Dhikr("akbar", "اللَّهُ أَكْبَرُ", "আল্লাহু আকবার", "Allahu Akbar", 34, "Sahih al-Bukhari 6318"),
    Dhikr("tahlil", "لَا إِلَهَ إِلَّا اللَّهُ", "লা ইলাহা ইল্লাল্লাহ", "La ilaha illallah", 100, "Jami at-Tirmidhi 3383"),
    Dhikr("istighfar", "أَسْتَغْفِرُ اللَّهَ", "আস্তাগফিরুল্লাহ", "Astaghfirullah", 100, "Sahih Muslim 2702"),
    Dhikr("subhanbihamdihi", "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ", "সুবহানাল্লাহি ওয়া বিহামদিহী", "SubhanAllahi wa bihamdihi", 100, "Sahih al-Bukhari 6405"),
    Dhikr("hawqala", "لَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللَّهِ", "লা হাওলা ওয়ালা কুওয়াতা ইল্লা বিল্লাহ", "La hawla wa la quwwata illa billah", 100, "Sahih al-Bukhari 6384"),
    Dhikr("salat", "اللَّهُمَّ صَلِّ عَلَى مُحَمَّدٍ", "আল্লাহুম্মা সাল্লি আলা মুহাম্মাদ", "Allahumma salli ala Muhammad", 100, "Sahih Muslim 408"),
)

class TasbihStore(ctx: Context) {
    private val sp = ctx.getSharedPreferences("tasbih", Context.MODE_PRIVATE)
    var current by mutableStateOf(sp.getString("cur", "subhan") ?: "subhan"); private set
    var count by mutableIntStateOf(sp.getInt("c_$current", 0)); private set
    var total by mutableIntStateOf(sp.getInt("t${LocalDate.now()}", 0)); private set
    fun pick(id: String) { current = id; count = sp.getInt("c_$id", 0); sp.edit().putString("cur", id).apply() }
    fun add() {
        count++; total++
        sp.edit().putInt("c_$current", count).putInt("t${LocalDate.now()}", total).putLong("all", sp.getLong("all", 0) + 1).apply()
    }
    fun reset() { count = 0; sp.edit().putInt("c_$current", 0).apply() }
    fun allTime(): Long = sp.getLong("all", 0)
}

@Composable
fun TasbihScreen() {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val t = app.tasbih
    val d = DhikrList.firstOrNull { it.id == t.current } ?: DhikrList[0]
    val vib = remember { ctx.getSystemService(Vibrator::class.java) }
    Page {
        item { PageHeader("Tasbih", "Tap anywhere on the circle to count", app.nav::back) }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DhikrList.forEach { x -> GlassChip(x.bnp.takeIf { Lang.bn } ?: x.en, x.id == d.id, { t.pick(x.id) }, compact = true) }
            }
        }
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(d.ar, fontFamily = ArabicFont, fontSize = 34.sp, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
                Text(d.bnp, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                Spacer(Modifier.height(18.dp))
                val done = t.count > 0 && t.count % d.target == 0
                Box(
                    Modifier.size(250.dp).clip(CircleShape).background(AccentBrush)
                        .clickable {
                            t.add()
                            val hit = t.count % d.target == 0
                            runCatching {
                                vib?.vibrate(VibrationEffect.createOneShot(if (hit) 280 else 18, if (hit) 255 else 90))
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(num(t.count), color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.Bold)
                        Text(if (done) tr("Done, keep going if you like") else num(t.count % d.target) + " / " + num(d.target), color = Champagne,
                            style = MaterialTheme.typography.titleMedium)
                    }
                }
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton("Reset", { t.reset() }, icon = Icons.Filled.RestartAlt)
                }
                Spacer(Modifier.height(14.dp))
                SmallNote(tr("Today") + ": " + num(t.total) + " · " + tr("All time") + ": " + num(t.allTime().toString()))
                Spacer(Modifier.height(6.dp))
                Pill(refText(d.ref))
            }
        }
        item {
            Spacer(Modifier.height(16.dp))
            SmallNote("After every fard prayer the Prophet ﷺ taught SubhanAllah 33 times, Alhamdulillah 33 times and Allahu Akbar 34 times (Sahih al-Bukhari 6318).",
                Modifier.padding(horizontal = 6.dp))
            PageSpace()
        }
    }
}

// ======================= Qibla

private const val KAABA_LAT = 21.4225
private const val KAABA_LON = 39.8262

fun qiblaBearing(lat: Double, lon: Double): Double {
    val p1 = Math.toRadians(lat); val p2 = Math.toRadians(KAABA_LAT); val dl = Math.toRadians(KAABA_LON - lon)
    val b = Math.toDegrees(atan2(sin(dl), cos(p1) * Math.tan(p2) - sin(p1) * cos(dl)))
    return (b + 360) % 360
}

fun kmToKaaba(lat: Double, lon: Double): Int {
    val r = 6371.0
    val dLat = Math.toRadians(KAABA_LAT - lat); val dLon = Math.toRadians(KAABA_LON - lon)
    val a = sin(dLat / 2) * sin(dLat / 2) + cos(Math.toRadians(lat)) * cos(Math.toRadians(KAABA_LAT)) * sin(dLon / 2) * sin(dLon / 2)
    return (r * 2 * atan2(Math.sqrt(a), Math.sqrt(1 - a))).toInt()
}

@Composable
fun QiblaScreen() {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val s = app.settings
    val (lat, lon) = s.coords()
    val qibla = remember(lat, lon) { qiblaBearing(lat, lon) }
    var heading by remember { mutableFloatStateOf(Float.NaN) }
    var accuracyLow by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val sm = ctx.getSystemService(SensorManager::class.java)
        val rot = sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val decl = GeomagneticField(lat.toFloat(), lon.toFloat(), 0f, System.currentTimeMillis()).declination
        val mat = FloatArray(9); val ori = FloatArray(3)
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(mat, e.values)
                SensorManager.getOrientation(mat, ori)
                val h = ((Math.toDegrees(ori[0].toDouble()) + decl + 360) % 360).toFloat()
                heading = if (heading.isNaN()) h else smooth(heading, h)
            }
            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) { accuracyLow = accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW }
        }
        if (rot != null) sm.registerListener(l, rot, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm?.unregisterListener(l) }
    }
    val diff = if (heading.isNaN()) 0f else (((qibla - heading) % 360 + 540) % 360 - 180).toFloat()
    val facing = !heading.isNaN() && kotlin.math.abs(diff) < 4f
    Page {
        item { PageHeader("Qibla", s.placeName(), app.nav::back) }
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(10.dp))
                val primary = MaterialTheme.colorScheme.primary
                val ring = MaterialTheme.colorScheme.onSurfaceVariant
                Box(Modifier.size(290.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize().rotate(if (heading.isNaN()) 0f else -heading)) {
                        val c = Offset(size.width / 2, size.height / 2); val r = size.minDimension / 2 - 8f
                        drawCircle(ring.copy(alpha = 0.35f), r, c, style = Stroke(3f))
                        for (k in 0 until 72) {
                            val a = Math.toRadians(k * 5.0)
                            val inner = if (k % 18 == 0) r - 26f else if (k % 2 == 0) r - 14f else r - 8f
                            drawLine(ring.copy(alpha = 0.6f), Offset(c.x + (inner * sin(a)).toFloat(), c.y - (inner * cos(a)).toFloat()),
                                Offset(c.x + (r * sin(a)).toFloat(), c.y - (r * cos(a)).toFloat()), if (k % 18 == 0) 4f else 2f)
                        }
                        // Qibla pointer
                        val q = Math.toRadians(qibla)
                        val tip = Offset(c.x + ((r - 34f) * sin(q)).toFloat(), c.y - ((r - 34f) * cos(q)).toFloat())
                        drawLine(primary, c, tip, 10f)
                        drawCircle(primary, 18f, tip)
                        drawCircle(primary, 10f, c)
                        // North mark
                        val n = Path().apply { moveTo(c.x, c.y - r + 30f); lineTo(c.x - 12f, c.y - r + 56f); lineTo(c.x + 12f, c.y - r + 56f); close() }
                        drawPath(n, Color(0xFFD94A4A))
                    }
                    Icon(Icons.Filled.Mosque, null, tint = if (facing) primary else ring, modifier = Modifier.size(34.dp))
                }
                Spacer(Modifier.height(14.dp))
                Text(if (heading.isNaN()) tr("No compass on this phone") else if (facing) tr("You are facing the Qibla")
                    else (if (diff > 0) tr("Turn right") else tr("Turn left")) + " " + num(kotlin.math.abs(diff).toInt()) + "°",
                    style = MaterialTheme.typography.titleLarge, color = if (facing) primary else MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(6.dp))
                SmallNote(tr("Qibla") + ": " + num(qibla.toInt()) + "° " + tr("from north") + " · " + tr("Makkah") + " " + num(kmToKaaba(lat, lon)) + " km")
                if (accuracyLow) SmallNote("Move the phone in a figure 8 a few times to settle the compass.", Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(10.dp))
                SmallNote("Hold the phone flat, away from metal and magnets. Check with the mosque direction when you can.", Modifier.padding(horizontal = 12.dp))
                Spacer(Modifier.height(14.dp))
                GhostButton("Mosques near me", { openMosques(ctx, lat, lon) }, icon = Icons.Filled.Place)
            }
        }
        item { PageSpace() }
    }
}

private fun smooth(old: Float, new: Float): Float {
    var d = new - old
    if (d > 180) d -= 360
    if (d < -180) d += 360
    return (old + d * 0.18f + 360) % 360
}

// ======================= Prayer alerts

object PrayerAlerts {
    private const val CH = "prayer"
    fun on(ctx: Context, p: Int): Boolean = ctx.getSharedPreferences("alerts", Context.MODE_PRIVATE).getBoolean("on$p", false)
    fun before(ctx: Context): Int = ctx.getSharedPreferences("alerts", Context.MODE_PRIVATE).getInt("before", 0)
    fun set(ctx: Context, p: Int, v: Boolean) { ctx.getSharedPreferences("alerts", Context.MODE_PRIVATE).edit().putBoolean("on$p", v).apply(); schedule(ctx) }
    fun setBefore(ctx: Context, m: Int) { ctx.getSharedPreferences("alerts", Context.MODE_PRIVATE).edit().putInt("before", m).apply(); schedule(ctx) }
    fun anyOn(ctx: Context) = (0..6).any { on(ctx, it) }
    /** Minutes before Fajr for the sehri reminder. */
    fun sehriBefore(ctx: Context): Int = ctx.getSharedPreferences("alerts", Context.MODE_PRIVATE).getInt("sehriBefore", 30)
    fun setSehriBefore(ctx: Context, m: Int) { ctx.getSharedPreferences("alerts", Context.MODE_PRIVATE).edit().putInt("sehriBefore", m).apply(); schedule(ctx) }
    fun canNotify(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Sets one alarm for the next prayer you turned on. Each alarm sets the next one, so nothing runs in between. */
    fun schedule(ctx0: Context) { runCatching { schedule0(ctx0) }.onFailure { android.util.Log.w(TAG, "alerts", it) } }

    private fun schedule0(ctx0: Context) {
        val ctx = ctx0.applicationContext
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(ctx, 7, Intent(ctx, PrayerAlarmReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        am.cancel(pi)
        if (!anyOn(ctx)) return
        val s = Settings(ctx)
        val zone = if (s.place != null || s.inBangladesh()) ZoneId.of("Asia/Dhaka") else ZoneId.systemDefault()
        val now = LocalDateTime.now(zone)
        val before = before(ctx)
        var best: Pair<Long, Int>? = null
        for (dd in 0..2) {
            val date = now.toLocalDate().plusDays(dd.toLong())
            val t = PrayerCalc.forPlace(date, s)
            for (p in 0..6) {
                if (!on(ctx, p)) continue
                val min = when (p) {
                    5 -> t.fajr - sehriBefore(ctx)
                    6 -> t.maghrib
                    else -> t.minutes[listOf(0, 2, 3, 4, 5)[p]] - before
                }
                val at = date.atStartOfDay(zone).plusMinutes(min.toLong())
                if (at.isAfter(now.atZone(zone).plusSeconds(20))) {
                    val ms = at.toInstant().toEpochMilli()
                    if (best == null || ms < best.first) best = ms to p
                }
            }
            if (best != null) break
        }
        val b = best ?: return
        ctx.getSharedPreferences("alerts", Context.MODE_PRIVATE).edit().putInt("nextP", b.second).apply()
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        try {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, b.first, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, b.first, pi)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, b.first, pi)
        }
    }

    fun notify(ctx: Context, p: Int) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        val s = Settings(ctx)
        Lang.bn = s.lang == "bn"
        if (nm.getNotificationChannel(CH) == null) {
            nm.createNotificationChannel(NotificationChannel(CH, tr("Prayer time"), NotificationManager.IMPORTANCE_HIGH).apply {
                description = tr("A reminder when a prayer time starts")
            })
        }
        if (!canNotify(ctx)) return
        val before = before(ctx)
        val name = when (p) { 5 -> tr("Sehri"); 6 -> tr("Iftar"); else -> tr(FivePrayers[p]) }
        val text = when {
            p == 5 -> if (Lang.bn) num("${sehriBefore(ctx)} মিনিট পর সেহরির সময় শেষ") else "Sehri ends in ${sehriBefore(ctx)} minutes"
            p == 6 -> if (Lang.bn) "ইফতারের সময় হয়েছে" else "It is time for iftar"
            before > 0 -> if (Lang.bn) num("$before মিনিট পর $name-এর সময়") else "$name starts in $before minutes"
            else -> if (Lang.bn) "$name-এর সময় হয়েছে" else "It is time for $name"
        }
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, CH)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(name)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        runCatching { nm.notify(100 + p, n) }
    }
}

class PrayerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val p = ctx.getSharedPreferences("alerts", Context.MODE_PRIVATE).getInt("nextP", -1)
        if (p in 0..6 && PrayerAlerts.on(ctx, p)) runCatching { PrayerAlerts.notify(ctx, p) }
        PrayerAlerts.schedule(ctx)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        PrayerAlerts.schedule(ctx)
        AutoSilent.schedule(ctx)
        runCatching { PrayerWidget.refresh(ctx) }
    }
}

@Composable
fun AlertsScreen() {
    val app = LocalApp.current
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val ask = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { tick++ }
    Page {
        item { PageHeader("Prayer alerts", "A notification when each prayer time starts", app.nav::back) }
        if (!PrayerAlerts.canNotify(ctx)) item {
            GlassCard(Modifier.padding(bottom = 12.dp)) {
                SmallNote("Allow notifications so the alerts can show.")
                Spacer(Modifier.height(10.dp))
                PrimaryButton("Allow notifications", { if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) }, icon = Icons.Filled.Notifications)
            }
        }
        items(5) { p ->
            val on = remember(tick) { PrayerAlerts.on(ctx, p) }
            SwitchRow(FivePrayers[p], "", on, p == 0, p == 4) {
                PrayerAlerts.set(ctx, p, it); tick++
                if (it && !PrayerAlerts.canNotify(ctx) && Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        item {
            SectionLabel("Fasting")
            val sOn = remember(tick) { PrayerAlerts.on(ctx, 5) }
            val iOn = remember(tick) { PrayerAlerts.on(ctx, 6) }
            SwitchRow("Sehri reminder", tr("Before sehri ends") + ": " + num(PrayerAlerts.sehriBefore(ctx)) + " " + tr("min"), sOn, true, false) { PrayerAlerts.set(ctx, 5, it); tick++ }
            SwitchRow("Iftar", "At sunset", iOn, false, true) { PrayerAlerts.set(ctx, 6, it); tick++ }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 30, 45, 60).forEach { m ->
                    GlassChip(num(m) + " " + tr("min"), PrayerAlerts.sehriBefore(ctx) == m, { PrayerAlerts.setSehriBefore(ctx, m); tick++ }, Modifier.weight(1f), compact = true)
                }
            }
        }
        item {
            SectionLabel("When")
            val b = remember(tick) { PrayerAlerts.before(ctx) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 5, 10, 15).forEach { m ->
                    GlassChip(if (m == 0) tr("On time") else num(m) + " " + tr("min before"), b == m, { PrayerAlerts.setBefore(ctx, m); tick++ }, Modifier.weight(1f), compact = true)
                }
            }
            SmallNote("Uses the phone's normal notification sound. Times follow your place and the Asr choice in Settings.", Modifier.padding(start = 6.dp, top = 10.dp))
            PageSpace()
        }
    }
}

// ======================= Other times of the day

data class ExtraTime(val name: String, val from: Int, val to: Int, val note: String)

/** Times around the five prayers, all approximate, from the day's sunrise, midday and sunset. */
fun extraTimes(t: DayTimes): List<ExtraTime> {
    val sunrise = t.minutes[1]; val dhuhr = t.minutes[2]; val asr = t.minutes[3]; val maghrib = t.minutes[4]; val fajrNext = t.fajr + 1440
    val night = fajrNext - maghrib
    return listOf(
        ExtraTime("Sunrise (no salah)", sunrise, sunrise + 15, "No salah while the sun rises."),
        ExtraTime("Ishraq and Duha", sunrise + 15, dhuhr - 10, "Nafl after the sun has risen, until before midday."),
        ExtraTime("Zawal (no salah)", dhuhr - 8, dhuhr, "No salah when the sun is at its highest."),
        ExtraTime("Sunset (no salah)", maghrib - 15, maghrib, "No salah while the sun sets, except that day's Asr if it was delayed."),
        ExtraTime("Awwabin", maghrib + 20, maghrib + 60, "Nafl after Maghrib."),
        ExtraTime("Tahajjud (last third of the night)", fajrNext - night / 3, fajrNext, "The best part of the night for Tahajjud."),
    ).filter { it.to > it.from && asr > 0 }
}

// ======================= Islamic days of the year

data class IslamicDay(val month: Int, val day: Int, val en: String, val bn: String)

val IslamicDays = listOf(
    IslamicDay(1, 1, "Islamic New Year", "হিজরি নববর্ষ"),
    IslamicDay(1, 10, "Ashura", "আশুরা"),
    IslamicDay(3, 12, "Eid-e-Miladunnabi (Bangladesh holiday)", "ঈদে মিলাদুন্নবী (সরকারি ছুটি)"),
    IslamicDay(7, 27, "Shab-e-Miraj", "শবে মেরাজ"),
    IslamicDay(8, 15, "Shab-e-Barat (night before)", "শবে বরাত (আগের রাত)"),
    IslamicDay(9, 1, "Ramadan begins", "রমজান শুরু"),
    IslamicDay(9, 27, "Laylatul Qadr is sought (night before)", "লাইলাতুল কদর অন্বেষণ (আগের রাত)"),
    IslamicDay(10, 1, "Eid al-Fitr", "ঈদুল ফিতর"),
    IslamicDay(12, 9, "Day of Arafah", "আরাফার দিন"),
    IslamicDay(12, 10, "Eid al-Adha", "ঈদুল আযহা"),
)

@Composable
fun CalendarScreen() {
    val app = LocalApp.current
    val s = app.settings
    val today = placeNow(s).toLocalDate()
    val h = HijriCal.of(today, s.hijriAdjust)
    val rows = remember(today, s.hijriAdjust) {
        val out = ArrayList<Pair<LocalDate, IslamicDay>>()
        for (y in h.year..h.year + 1) for (d in IslamicDays) {
            val date = runCatching { HijriCal.start(y, d.month, s.hijriAdjust).plusDays((d.day - 1).toLong()) }.getOrNull() ?: continue
            if (!date.isBefore(today) && date.isBefore(today.plusDays(380))) out.add(date to d)
        }
        out.sortedBy { it.first }
    }
    Page {
        item { PageHeader("Islamic calendar", h.text, app.nav::back) }
        item { SmallNote("Dates are worked out ahead and can move a day with the moon sighting in Bangladesh.", Modifier.padding(start = 6.dp, bottom = 10.dp)) }
        items(rows.size) { i ->
            val (date, d) = rows[i]
            val left = java.time.temporal.ChronoUnit.DAYS.between(today, date)
            GroupRow(first = i == 0, last = i == rows.lastIndex) {
                Bubble(Icons.Filled.Event, size = 38.dp, filled = left == 0L)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (Lang.bn) d.bn else d.en, style = MaterialTheme.typography.titleMedium)
                    SmallNote(fmtDate(date, "EEE, d MMMM yyyy") + " · " + num(d.day) + " " + hijriMonth(d.month))
                }
                Text(if (left == 0L) tr("Today") else num(left.toInt()) + " " + tr("days"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
        item { PageSpace() }
    }
}


// ======================= Nearby mosques

/** Opens the phone's map app with mosques around you; nothing is sent from this app. */
fun openMosques(ctx: Context, lat: Double, lon: Double) {
    val uri = android.net.Uri.parse("geo:$lat,$lon?q=" + android.net.Uri.encode("mosque"))
    val i = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { ctx.startActivity(i) }.onFailure {
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com/maps/search/mosque/@$lat,$lon,15z")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
