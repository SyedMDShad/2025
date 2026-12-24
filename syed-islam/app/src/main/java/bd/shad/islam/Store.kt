package bd.shad.islam

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

const val TAG = "SyedIslam"

/** Small settings, kept in the app's own SharedPreferences. They stay through every app update. */
class Settings(ctx: Context) {
    private val sp: SharedPreferences = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private inner class Str(val key: String, def: String) : ReadWriteProperty<Any?, String> {
        private var v by mutableStateOf(sp.getString(key, def) ?: def)
        override fun getValue(thisRef: Any?, property: KProperty<*>) = v
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: String) { v = value; sp.edit().putString(key, value).apply() }
    }
    private inner class IntP(val key: String, def: Int) : ReadWriteProperty<Any?, Int> {
        private var v by mutableStateOf(sp.getInt(key, def))
        override fun getValue(thisRef: Any?, property: KProperty<*>) = v
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Int) { v = value; sp.edit().putInt(key, value).apply() }
    }
    private inner class BoolP(val key: String, def: Boolean) : ReadWriteProperty<Any?, Boolean> {
        private var v by mutableStateOf(sp.getBoolean(key, def))
        override fun getValue(thisRef: Any?, property: KProperty<*>) = v
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Boolean) { v = value; sp.edit().putBoolean(key, value).apply() }
    }
    private inner class DblP(val key: String, def: Double) : ReadWriteProperty<Any?, Double> {
        private var v by mutableStateOf(sp.getString(key, null)?.toDoubleOrNull() ?: def)
        override fun getValue(thisRef: Any?, property: KProperty<*>) = v
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Double) { v = value; sp.edit().putString(key, value.toString()).apply() }
    }

    var placeId by Str("place", "dhaka")
    /** Follow the phone's location by itself. Picking a place by hand turns this off. */
    var autoLoc by BoolP("autoLoc", true)
    var locAsked by BoolP("locAsked", false)
    var myName by Str("myName", "")
    var lang by Str("lang", "en")
    var showPron by BoolP("showPron", true)
    var myLat by DblP("myLat", Double.NaN)
    var myLon by DblP("myLon", Double.NaN)
    var hijriAdjust by IntP("hijriAdjust", -1)
    var arabicSize by IntP("arabicSize", 28)
    var textSize by IntP("textSize", 16)
    var showBangla by BoolP("showBangla", true)
    var showEnglish by BoolP("showEnglish", true)
    var reciter by Str("reciter", "alafasy")
    var use24h by BoolP("use24h", false)
    var lastSurah by IntP("lastSurah", 0)
    var lastAyah by IntP("lastAyah", 0)
    var hadithArabic by BoolP("hadithArabic", true)
    var hadithBangla by BoolP("hadithBangla", true)
    var hadithEnglish by BoolP("hadithEnglish", true)
    /** Quran translations: "" is the one built into the app; other ids come from the library. */
    var bnEdition by Str("bnEdition", "")
    var enEdition by Str("enEdition", "")
    var tafsir by Str("tafsir", "")
    /** false: Hanafi Asr (shadow twice its length). true: Shafi, Maliki and Hanbali (once its length). */
    var asrShafi by BoolP("asrShafi", false)
    /** Minutes added to Fajr, Sunrise, Dhuhr, Asr, Maghrib and Isha, as "0,0,0,0,0,0". */
    var adjust by Str("adjust", "")
    fun offsets(): IntArray = IntArray(6) { i -> adjust.split(",").getOrNull(i)?.trim()?.toIntOrNull() ?: 0 }
    fun setOffset(i: Int, v: Int) { val o = offsets(); o[i] = v.coerceIn(-30, 30); adjust = o.joinToString(",") }
    var theme by Str("theme", "rose")
    var themeMode by Str("themeMode", "system")
    var silentOn by BoolP("silentOn", false)
    var silentMin by IntP("silentMin", 20)
    var silentMode by Str("silentMode", "vibrate")
    var speakMeaning by BoolP("speakMeaning", true)
    /** Times each ayah plays in the Quran player. */
    var repeat by IntP("repeat", 1)
    /** Khatm plan: finish the Quran in this many days from the start date; 0 is off. */
    var khatmDays by IntP("khatmDays", 0)
    var khatmStart by Str("khatmStart", "")

    // Zakat calculator: last numbers typed, kept so next year is quick.
    var zGoldPrice by Str("zGoldPrice", "")
    var zSilverPrice by Str("zSilverPrice", "")
    var zGold by Str("zGold", "")
    var zSilver by Str("zSilver", "")
    var zCash by Str("zCash", "")
    var zBank by Str("zBank", "")
    var zBusiness by Str("zBusiness", "")
    var zLent by Str("zLent", "")
    var zOther by Str("zOther", "")
    var zDebts by Str("zDebts", "")
    var zUnit by Str("zUnit", "vori")
    var zNisab by Str("zNisab", "auto")

    val place: Place? get() = if (autoLoc && !myLat.isNaN()) null else Places.firstOrNull { it.id == placeId }
    fun placeName(): String = place?.let { tr(it.name) } ?: myName.ifBlank { tr("My location") }
    fun placeArea(): String = place?.area ?: if (myLat.isNaN()) "" else "%.3f, %.3f".format(myLat, myLon)
    fun coords(): Pair<Double, Double> {
        val p = place
        if (p != null) return p.lat to p.lon
        if (!myLat.isNaN()) return myLat to myLon
        return Places[0].lat to Places[0].lon
    }
    fun inBangladesh(): Boolean = place == null && !myLat.isNaN() && myLat in 20.5..26.7 && myLon in 88.0..92.7
    /** Bangladesh places always use Bangladesh time. A spot found by location uses the phone's own time zone. */
    fun tzHours(date: LocalDate): Double {
        if (place != null || inBangladesh()) return 6.0
        val off = java.time.ZoneId.systemDefault().rules.getOffset(date.atStartOfDay())
        return off.totalSeconds / 3600.0
    }
}

data class QuranMark(val surah: Int, val ayah: Int, val time: Long)
data class HadithMark(val book: String, val number: String, val time: Long)

/** Bookmarks, saved as one JSON file with a backup copy. Kept forever, also through updates. */
class Marks(ctx: Context) {
    private val dir = File(ctx.filesDir, "data").apply { mkdirs() }
    private val file = File(dir, "marks.json")
    private val backup = File(dir, "marks.backup.json")
    val quran = mutableStateListOf<QuranMark>()
    val hadith = mutableStateListOf<HadithMark>()

    init { load() }

    private fun load() {
        for (f in listOf(file, backup)) {
            if (!f.exists()) continue
            try {
                val o = JSONObject(f.readText())
                val q = o.optJSONArray("quran") ?: JSONArray()
                for (i in 0 until q.length()) q.getJSONObject(i).let { quran.add(QuranMark(it.getInt("s"), it.getInt("a"), it.optLong("t"))) }
                val h = o.optJSONArray("hadith") ?: JSONArray()
                for (i in 0 until h.length()) h.getJSONObject(i).let { hadith.add(HadithMark(it.getString("b"), it.getString("n"), it.optLong("t"))) }
                return
            } catch (e: Exception) {
                Log.e(TAG, "marks file could not be read: ${f.name}", e)
                quran.clear(); hadith.clear()
            }
        }
    }

    private fun save() {
        val o = JSONObject().put("version", 1)
        o.put("quran", JSONArray().apply { quran.forEach { put(JSONObject().put("s", it.surah).put("a", it.ayah).put("t", it.time)) } })
        o.put("hadith", JSONArray().apply { hadith.forEach { put(JSONObject().put("b", it.book).put("n", it.number).put("t", it.time)) } })
        val tmp = File(dir, "marks.tmp")
        tmp.writeText(o.toString())
        if (file.exists()) file.copyTo(backup, overwrite = true)
        if (!tmp.renameTo(file)) { file.writeText(o.toString()); tmp.delete() }
    }

    fun hasQuran(s: Int, a: Int) = quran.any { it.surah == s && it.ayah == a }
    fun toggleQuran(s: Int, a: Int) {
        val i = quran.indexOfFirst { it.surah == s && it.ayah == a }
        if (i >= 0) quran.removeAt(i) else quran.add(0, QuranMark(s, a, System.currentTimeMillis()))
        save()
    }
    fun hasHadith(b: String, n: String) = hadith.any { it.book == b && it.number == n }
    fun toggleHadith(b: String, n: String) {
        val i = hadith.indexOfFirst { it.book == b && it.number == n }
        if (i >= 0) hadith.removeAt(i) else hadith.add(0, HadithMark(b, n, System.currentTimeMillis()))
        save()
    }
}
