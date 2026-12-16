package bd.shad.health

import android.content.Context
import android.content.SharedPreferences
import android.text.format.DateFormat
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

const val TAG = "SyedHealth"

/**
 * Keeps everything in the app's own storage: one data file plus the photos. Android keeps these through every
 * app update; they go only when you delete something yourself or uninstall the app. A copy of the data file is
 * also kept for each of the last 30 days, in case anything goes wrong.
 */
class Store private constructor(val ctx: Context) {
    private val dir = File(ctx.filesDir, "data").apply { mkdirs() }
    val photoDir = File(ctx.filesDir, "photos").apply { mkdirs() }
    val backupDir = File(ctx.filesDir, "backups").apply { mkdirs() }
    private val file = File(dir, "health.json")
    val prefs: SharedPreferences = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _data = MutableStateFlow(load())
    val data: StateFlow<HealthData> = _data
    val d: HealthData get() = _data.value

    var setupDone: Boolean
        get() = prefs.getBoolean("setupDone", false)
        set(v) = prefs.edit().putBoolean("setupDone", v).apply()
    var textScale: Float
        get() = prefs.getFloat("textScale", 1.15f)
        set(v) = prefs.edit().putFloat("textScale", v).apply()
    var ringMinutes: Int
        get() = prefs.getInt("ringMinutes", 2)
        set(v) = prefs.edit().putInt("ringMinutes", v).apply()
    var snoozeMinutes: Int
        get() = prefs.getInt("snoozeMinutes", 10)
        set(v) = prefs.edit().putInt("snoozeMinutes", v).apply()
    var remindAgain: Boolean
        get() = prefs.getBoolean("remindAgain", true)
        set(v) = prefs.edit().putBoolean("remindAgain", v).apply()
    var fullVolume: Boolean
        get() = prefs.getBoolean("fullVolume", true)
        set(v) = prefs.edit().putBoolean("fullVolume", v).apply()
    var vibrate: Boolean
        get() = prefs.getBoolean("vibrate", true)
        set(v) = prefs.edit().putBoolean("vibrate", v).apply()
    var mainPerson: String
        get() = prefs.getString("mainPerson", "") ?: ""
        set(v) = prefs.edit().putString("mainPerson", v).apply()

    @Synchronized
    fun change(f: (HealthData) -> HealthData) {
        val before = _data.value
        val after = f(before)
        save(after)
        if (before.meds != after.meds) Alarms.reschedule(ctx)
    }

    // ---------- People
    fun savePerson(p: Person) = change { d -> d.copy(people = d.people.filter { it.id != p.id } + p) }
    fun deletePerson(id: String) {
        val d0 = d
        (d0.visits.filter { it.personId == id }.flatMap { it.photos } + d0.records.filter { it.personId == id }.flatMap { it.photos })
            .forEach { File(photoDir, it).delete() }
        val medIds = d0.meds.filter { it.personId == id }.map { it.id }.toSet()
        change { d ->
            d.copy(people = d.people.filter { it.id != id }, meds = d.meds.filter { it.personId != id },
                logs = d.logs.filter { it.medId !in medIds }, readings = d.readings.filter { it.personId != id },
                visits = d.visits.filter { it.personId != id }, records = d.records.filter { it.personId != id },
                eyes = d.eyes.filter { it.personId != id })
        }
    }

    // ---------- Medicines
    fun saveMed(m: Med) = change { d -> d.copy(meds = d.meds.filter { it.id != m.id } + m) }
    fun deleteMed(id: String) = change { d -> d.copy(meds = d.meds.filter { it.id != id }, logs = d.logs.filter { it.medId != id }) }

    /** Marks a dose taken or skipped (or clears it with status ""), and keeps the tablet count right. */
    fun markDose(medId: String, at: Long, status: String) {
        if (d.med(medId) == null) return // test alarm or a medicine that was deleted
        var refill: Med? = null
        change { d ->
            val old = d.logs.firstOrNull { it.medId == medId && it.at == at }
            val logs = d.logs.filter { !(it.medId == medId && it.at == at) } +
                (if (status.isBlank()) emptyList() else listOf(DoseLog(medId, at, status, System.currentTimeMillis())))
            val wasTaken = old?.status == "taken"
            val nowTaken = status == "taken"
            val meds = d.meds.map { m ->
                if (m.id != medId || m.stock < 0 || wasTaken == nowTaken) m
                else {
                    val s = if (nowTaken) (m.stock - m.amount).coerceAtLeast(0.0) else m.stock + m.amount
                    val n = m.copy(stock = round2(s))
                    if (nowTaken && n.stock <= n.refillAt && m.stock > m.refillAt) refill = n
                    if (nowTaken && n.stock <= 0.0 && m.stock > 0.0) refill = n
                    n
                }
            }
            d.copy(logs = logs.sortedBy { it.at }, meds = meds)
        }
        refill?.let { Notes.refill(ctx, it, d.person(it.personId)) }
    }

    /** For medicines taken only when needed: notes one dose taken right now. */
    fun takeNow(medId: String) = markDose(medId, System.currentTimeMillis(), "taken")

    fun logsByKey(): Map<String, DoseLog> = d.logs.associateBy { it.key }

    // ---------- Readings, visits, records, doctors, eye tests
    fun saveReading(r: Reading) = change { d -> d.copy(readings = (d.readings.filter { it.id != r.id } + r).sortedBy { it.at }) }
    fun deleteReading(id: String) = change { d -> d.copy(readings = d.readings.filter { it.id != id }) }
    fun saveVisit(v: Visit) {
        val old = d.visits.firstOrNull { it.id == v.id }
        old?.photos?.filter { it !in v.photos }?.forEach { File(photoDir, it).delete() }
        change { d -> d.copy(visits = (d.visits.filter { it.id != v.id } + v).sortedByDescending { it.at }) }
    }
    fun deleteVisit(id: String) {
        d.visits.firstOrNull { it.id == id }?.photos?.forEach { File(photoDir, it).delete() }
        change { d -> d.copy(visits = d.visits.filter { it.id != id }) }
    }
    fun saveRecord(r: Record) {
        val old = d.records.firstOrNull { it.id == r.id }
        old?.photos?.filter { it !in r.photos }?.forEach { File(photoDir, it).delete() }
        change { d -> d.copy(records = (d.records.filter { it.id != r.id } + r).sortedByDescending { it.at }) }
    }
    fun deleteRecord(id: String) {
        d.records.firstOrNull { it.id == id }?.photos?.forEach { File(photoDir, it).delete() }
        change { d -> d.copy(records = d.records.filter { it.id != id }) }
    }
    fun saveDoctor(x: Doctor) = change { d -> d.copy(doctors = d.doctors.filter { it.id != x.id } + x) }
    fun deleteDoctor(id: String) = change { d -> d.copy(doctors = d.doctors.filter { it.id != id }) }
    fun saveEye(e: EyeResult) = change { d -> d.copy(eyes = (d.eyes.filter { it.id != e.id } + e).sortedByDescending { it.at }) }
    fun deleteEye(id: String) = change { d -> d.copy(eyes = d.eyes.filter { it.id != id }) }

    fun photosBytes(): Long = photoDir.listFiles()?.sumOf { it.length() } ?: 0L

    /** Puts back data from a backup. The data from before is kept as a dated copy first. */
    fun replaceAll(nd: HealthData) {
        if (file.exists()) file.copyTo(File(backupDir, "before-restore-${System.currentTimeMillis()}.json"), overwrite = true)
        save(nd)
        Alarms.reschedule(ctx)
    }

    fun dataFile(): File = file

    private fun save(nd: HealthData) {
        _data.value = nd
        val text = Json.write(nd).toString()
        val tmp = File(dir, "health.json.tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(file)) { file.writeText(text); tmp.delete() }
        dailyCopy(text)
    }

    private fun dailyCopy(text: String) {
        runCatching {
            val today = LocalDate.now().toString()
            val f = File(backupDir, "health-$today.json")
            f.writeText(text)
            backupDir.listFiles { x -> x.name.startsWith("health-") }?.sortedByDescending { it.name }?.drop(30)?.forEach { it.delete() }
        }
    }

    private fun load(): HealthData {
        val f = if (file.exists()) file else File(dir, "health.json.tmp").takeIf { it.exists() } ?: return HealthData()
        return runCatching { Json.read(JSONObject(f.readText())) }.getOrElse {
            // Never lose a damaged file: keep a copy beside it and use the newest daily copy instead.
            Log.e(TAG, "data file could not be read", it)
            f.copyTo(File(dir, "health-damaged-${System.currentTimeMillis()}.json"), overwrite = true)
            backupDir.listFiles { x -> x.name.startsWith("health-") }?.sortedByDescending { it.name }?.firstNotNullOfOrNull { b ->
                runCatching { Json.read(JSONObject(b.readText())) }.getOrNull()
            } ?: HealthData()
        }
    }

    companion object {
        @Volatile private var inst: Store? = null
        fun get(ctx: Context): Store = inst ?: synchronized(this) { inst ?: Store(ctx.applicationContext).also { inst = it } }
    }
}

fun round2(v: Double) = (v * 100).roundToLong() / 100.0

/** 1.0 -> "1", 0.5 -> "0.5", 1.25 -> "1.25" */
fun num(v: Double): String = if (abs(v - v.roundToLong()) < 0.001) v.roundToLong().toString() else
    String.format(Locale.ENGLISH, "%.2f", v).trimEnd('0').trimEnd('.')

// ---------- Words and numbers for the screens

object Fmt {
    var use24 = false
    val zone: ZoneId get() = ZoneId.systemDefault()
    fun init(ctx: Context) { use24 = DateFormat.is24HourFormat(ctx) }

    private fun f(p: String, ms: Long) = DateTimeFormatter.ofPattern(p, Locale.ENGLISH).format(Instant.ofEpochMilli(ms).atZone(zone))
    fun time(ms: Long) = f(if (use24) "HH:mm" else "h:mm a", ms)
    fun minute(m: Int): String {
        val h = m / 60; val mm = m % 60
        return if (use24) String.format(Locale.ENGLISH, "%02d:%02d", h, mm)
        else String.format(Locale.ENGLISH, "%d:%02d %s", if (h % 12 == 0) 12 else h % 12, mm, if (h < 12) "AM" else "PM")
    }
    fun day(ms: Long) = f("EEEE, MMM d", ms)
    fun shortDay(ms: Long) = f("EEE, MMM d", ms)
    fun date(ms: Long) = f("MMM d, yyyy", ms)
    fun dayTime(ms: Long) = f("MMM d", ms) + ", " + time(ms)
    fun localDate(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    fun dateOf(epochDay: Long) = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH).format(LocalDate.ofEpochDay(epochDay))
    fun startOfDay(d: LocalDate): Long = d.atStartOfDay(zone).toInstant().toEpochMilli()

    fun relDay(ms: Long): String {
        val d = localDate(ms); val today = LocalDate.now(zone)
        return when (d) {
            today -> "Today"
            today.minusDays(1) -> "Yesterday"
            today.plusDays(1) -> "Tomorrow"
            else -> shortDay(ms)
        }
    }

    fun ago(ms: Long): String {
        val m = (System.currentTimeMillis() - ms) / 60_000
        return when {
            m < 1 -> "just now"
            m < 60 -> "$m min ago"
            m < 24 * 60 -> "${m / 60} h ago"
            else -> relDay(ms)
        }
    }

    fun age(birthYear: Int): String = if (birthYear <= 0) "" else "${LocalDate.now().year - birthYear} years"

    fun days(mask: Int): String {
        if (mask == 0 || mask == 127) return "Every day"
        val names = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
        return (0..6).filter { (mask shr it) and 1 == 1 }.joinToString(", ") { names[it] }
    }

    fun bytes(b: Long): String = when {
        b < 1024 * 1024 -> "${b / 1024} KB"
        else -> String.format(Locale.ENGLISH, "%.1f MB", b / 1048576.0)
    }
}

/** One colour for each family member, so you can tell them apart at a glance. */
val PersonColors = listOf(
    androidx.compose.ui.graphics.Color(0xFFE8336D), androidx.compose.ui.graphics.Color(0xFF0E8FA8),
    androidx.compose.ui.graphics.Color(0xFFD9822B), androidx.compose.ui.graphics.Color(0xFF7B5CD6),
    androidx.compose.ui.graphics.Color(0xFF1F9D6B), androidx.compose.ui.graphics.Color(0xFFB8457E),
    androidx.compose.ui.graphics.Color(0xFF3F6FD8), androidx.compose.ui.graphics.Color(0xFF9A6B2F)
)
fun personColor(p: Person?) = PersonColors[((p?.color ?: 0) % PersonColors.size + PersonColors.size) % PersonColors.size]
