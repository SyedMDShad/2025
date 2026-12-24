package bd.shad.islam

import kotlinx.coroutines.launch

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.text.Normalizer

data class Surah(
    val n: Int, val ar: String, val en: String, val meaning: String, val type: String, val count: Int, val sajda: List<Int>, val bn: String = "", val bnMeaning: String = ""
)

/** The whole Quran, offline: Tanzil Uthmani Arabic, Bangla by Muhiuddin Khan, English by Saheeh International. */
object Quran {
    var surahs: List<Surah> = emptyList(); private set
    var juzStarts: List<Pair<Int, Int>> = emptyList(); private set
    private var ar: Array<String> = emptyArray()
    private var bn: Array<String> = emptyArray()
    private var en: Array<String> = emptyArray()
    private var bnp: Array<String> = emptyArray()
    private var arPlain: Array<String> = emptyArray()
    private var start = IntArray(0)
    var ready by mutableStateOf(false); private set

    @Synchronized
    fun load(ctx: Context) {
        if (ready) return
        val meta = JSONObject(ctx.assets.open("quran/meta.json").bufferedReader().use { it.readText() })
        val sa = meta.getJSONArray("surahs")
        surahs = (0 until sa.length()).map { i ->
            val o = sa.getJSONObject(i)
            val sj = o.getJSONArray("sajda")
            Surah(o.getInt("n"), o.getString("ar"), o.getString("en"), o.getString("tr"), o.getString("type"), o.getInt("count"),
                (0 until sj.length()).map { sj.getInt(it) }, o.optString("bn"), o.optString("bnm"))
        }
        val ja = meta.getJSONArray("juz")
        juzStarts = (0 until ja.length()).map { ja.getJSONArray(it).let { p -> p.getInt(0) to p.getInt(1) } }
        start = IntArray(114)
        var c = 0
        surahs.forEachIndexed { i, s -> start[i] = c; c += s.count }
        fun read(name: String) = ctx.assets.open("quran/$name.txt").bufferedReader(Charsets.UTF_8).use { r -> r.readLines().filter { it.isNotEmpty() }.toTypedArray() }
        ar = read("ar"); bn = read("bn"); en = read("en")
        bnp = runCatching { read("bnp") }.getOrDefault(emptyArray())
        check(ar.size == 6236 && bn.size == 6236 && en.size == 6236) { "Quran text incomplete" }
        arPlain = Array(ar.size) { plainArabic(ar[it]) }
        ready = true
        Log.i(TAG, "quran loaded ${ar.size} ayahs")
    }

    fun index(s: Int, a: Int) = start[s - 1] + a - 1
    /** Surah and ayah of a 0-based index into the whole Quran. */
    fun ofIndex(i: Int): Pair<Int, Int> {
        var su = 1
        while (su < 114 && start[su] <= i) su++
        return su to (i - start[su - 1] + 1)
    }
    fun arabic(s: Int, a: Int) = ar[index(s, a)]
    fun bangla(s: Int, a: Int) = bn[index(s, a)]
    fun english(s: Int, a: Int) = en[index(s, a)]
    /** Bangla pronunciation, made from the Arabic letters, so only approximate. */
    fun pron(s: Int, a: Int) = bnp.getOrNull(index(s, a)) ?: ""
    fun surah(s: Int) = surahs[s - 1]

    fun juzOf(s: Int, a: Int): Int {
        var j = 1
        juzStarts.forEachIndexed { i, (js, ja) -> if (s > js || (s == js && a >= ja)) j = i + 1 }
        return j
    }

    /** The ayah of the day: the same all day, a new one each day. */
    fun ofTheDay(epochDay: Long): Pair<Int, Int> {
        val i = ((epochDay * 2654435761L) % 6236).toInt().let { if (it < 0) it + 6236 else it }
        var s = 1
        while (s < 114 && start[s] <= i) s++
        return s to (i - start[s - 1] + 1)
    }

    data class Hit(val surah: Int, val ayah: Int, val lang: String)

    /** Finds ayahs by "2:255", by a word in Bangla or English, or by Arabic (marks ignored). */
    fun search(q0: String, limit: Int = 300): List<Hit> {
        val q = q0.trim()
        if (q.length < 2 && !q.all { it.isDigit() }) return emptyList()
        Regex("""^(\d{1,3})\s*[:.\s]\s*(\d{1,3})$""").find(q)?.let { m ->
            val s = m.groupValues[1].toInt(); val a = m.groupValues[2].toInt()
            if (s in 1..114 && a in 1..surah(s).count) return listOf(Hit(s, a, "ref"))
        }
        val out = ArrayList<Hit>()
        val isArabic = q.any { it in '؀'..'ۿ' }
        val qa = if (isArabic) plainArabic(q) else ""
        val ql = q.lowercase()
        for (s in surahs) for (a in 1..s.count) {
            val i = index(s.n, a)
            val lang = when {
                isArabic -> if (arPlain[i].contains(qa)) "ar" else null
                bn[i].contains(q) -> "bn"
                en[i].lowercase().contains(ql) -> "en"
                else -> null
            }
            if (lang != null) { out.add(Hit(s.n, a, lang)); if (out.size >= limit) return out }
        }
        return out
    }
}

/** Arabic without vowel marks, with the different alef shapes made one, so a search typed on a phone finds the ayah. */
fun plainArabic(t: String): String {
    val sb = StringBuilder(t.length)
    for (ch in Normalizer.normalize(t, Normalizer.Form.NFC)) {
        val c = ch.code
        if (c in 0x064B..0x065F || c == 0x0670 || c in 0x06D6..0x06ED || c == 0x0640) continue
        sb.append(when (ch) { 'ٱ', 'أ', 'إ', 'آ' -> 'ا'; 'ى' -> 'ي'; 'ة' -> 'ه'; 'ؤ' -> 'و'; 'ئ' -> 'ي'; else -> ch })
    }
    return sb.toString().replace(Regex("\\s+"), " ")
}

data class Reciter(val id: String, val name: String, val everyAyah: String, val islamicNetwork: String)

val Reciters = listOf(
    Reciter("alafasy", "Mishary Rashid Alafasy", "Alafasy_128kbps", "ar.alafasy"),
    Reciter("husary", "Mahmoud Khalil Al-Husary", "Husary_128kbps", "ar.husary"),
    Reciter("sudais", "Abdur-Rahman As-Sudais", "Abdurrahmaan_As-Sudais_192kbps", "ar.abdurrahmaansudais"),
    Reciter("basit", "Abdul Basit (Murattal)", "Abdul_Basit_Murattal_192kbps", "ar.abdulbasitmurattal"),
    Reciter("minshawi", "Muhammad Siddiq Al-Minshawi", "Minshawy_Murattal_128kbps", "ar.minshawi"),
)

/** Plays recitation over the internet, one ayah after another until the surah ends or it is stopped. */
object QuranPlayer {
    var surah by mutableIntStateOf(0); private set
    var ayah by mutableIntStateOf(0); private set
    var loading by mutableStateOf(false); private set
    var error by mutableStateOf(""); private set
    private var mp: MediaPlayer? = null
    private var reciter: Reciter = Reciters[0]
    private var triedBackup = false
    /** Times each ayah is played, for memorising. */
    var repeat = 1
    private var played = 0
    /** Set by the app so downloaded recitation plays without internet. */
    var filesDir: java.io.File? = null
    var appCtx: Context? = null
    /** Read the meaning aloud after each ayah (Settings, on unless turned off). */
    var speakMeaning = true
    /** The translation text the reader shows, given by the open surah page. */
    var meaning: ((Int, Int) -> String)? = null
    var speaking by mutableStateOf(false); private set
    private var gen = 0

    val playing get() = surah > 0

    fun isOn(s: Int, a: Int) = surah == s && ayah == a

    fun play(s: Int, a: Int, reciterId: String, times: Int = repeat) {
        reciter = Reciters.firstOrNull { it.id == reciterId } ?: Reciters[0]
        triedBackup = false
        repeat = times.coerceAtLeast(1); played = 0
        gen++; Speaker.stop(); speaking = false
        start(s, a)
    }

    private fun url(s: Int, a: Int, backup: Boolean): String =
        if (!backup) "https://everyayah.com/data/${reciter.everyAyah}/%03d%03d.mp3".format(s, a)
        else "https://cdn.islamic.network/quran/audio/128/${reciter.islamicNetwork}/${Quran.index(s, a) + 1}.mp3"

    private fun start(s: Int, a: Int) {
        release()
        surah = s; ayah = a; loading = true; error = ""
        val p = MediaPlayer()
        mp = p
        try {
            p.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            val local = filesDir?.let { AudioStore.file(it, reciter.id, s, a) }
            if (local != null && local.length() > 0) p.setDataSource(local.path) else p.setDataSource(url(s, a, triedBackup))
            p.setOnPreparedListener { if (mp === it) { loading = false; it.start() } }
            p.setOnCompletionListener {
                if (mp !== it) return@setOnCompletionListener
                triedBackup = false
                played++
                if (played < repeat) start(s, a)
                else { played = 0; afterAyah(s, a) }
            }
            p.setOnErrorListener { mp2, what, extra ->
                Log.w(TAG, "audio error $what/$extra for $s:$a backup=$triedBackup")
                if (mp === mp2) {
                    if (!triedBackup) { triedBackup = true; start(s, a) }
                    else { stop(); error = "Could not play the recitation. Check the internet and try again." }
                }
                true
            }
            p.prepareAsync()
        } catch (e: Exception) {
            Log.w(TAG, "audio start failed", e)
            stop(); error = "Could not play the recitation."
        }
    }

    /** After the recitation of an ayah: its meaning, if turned on, then the next ayah. */
    private fun afterAyah(s: Int, a: Int) {
        val next = { if (a < Quran.surah(s).count) start(s, a + 1) else stop() }
        val text = meaning?.let { f -> runCatching { f(s, a) }.getOrNull() }
        val ctx = appCtx
        if (!speakMeaning || text.isNullOrBlank() || ctx == null) { next(); return }
        release()
        val g = gen
        speaking = true
        Speaker.say(ctx, text, Lang.bn) { if (g == gen && surah == s && ayah == a) { speaking = false; next() } }
    }

    private fun release() {
        mp?.let { runCatching { it.reset(); it.release() } }
        mp = null
    }

    fun clearError() { error = "" }

    fun stop() {
        gen++; Speaker.stop(); speaking = false
        release()
        surah = 0; ayah = 0; loading = false
    }
}

fun surahName(s: Surah): String = if (Lang.bn && s.bn.isNotBlank()) s.bn else s.en

fun surahMeaning(s: Surah): String = if (Lang.bn && s.bnMeaning.isNotBlank()) s.bnMeaning else s.meaning


/** Recitation saved on the phone, one file per ayah, so a surah plays without internet. */
object AudioStore {
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
    val progress = androidx.compose.runtime.mutableStateMapOf<String, Float>()
    var version by mutableIntStateOf(0)

    fun file(dir: java.io.File, reciter: String, s: Int, a: Int) = java.io.File(dir, "audio/$reciter/%03d%03d.mp3".format(s, a))
    fun key(reciter: String, s: Int) = "$reciter/$s"
    fun saved(dir: java.io.File, reciter: String, s: Int): Boolean {
        val n = Quran.surah(s).count
        return (1..n).all { file(dir, reciter, s, it).length() > 0 }
    }
    fun remove(dir: java.io.File, reciter: String, s: Int) {
        (1..Quran.surah(s).count).forEach { file(dir, reciter, s, it).delete() }
        version++
    }

    /** Saves one ayah's recitation; true when the file is there. */
    fun fetchOne(dir: java.io.File, r: Reciter, s: Int, a: Int): Boolean {
        val f = file(dir, r.id, s, a)
        if (f.length() > 0) return true
        f.parentFile?.mkdirs()
        val tmp = java.io.File(f.path + ".part")
        val ok = listOf("https://everyayah.com/data/${r.everyAyah}/%03d%03d.mp3".format(s, a),
            "https://cdn.islamic.network/quran/audio/128/${r.islamicNetwork}/${Quran.index(s, a) + 1}.mp3").any { u ->
            runCatching {
                val c = java.net.URL(u).openConnection() as java.net.HttpURLConnection
                c.connectTimeout = 15000; c.readTimeout = 30000
                try {
                    if (c.responseCode != 200) error("HTTP ${c.responseCode}")
                    c.inputStream.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
                } finally { c.disconnect() }
                tmp.length() > 1000 && tmp.renameTo(f)
            }.getOrDefault(false)
        }
        if (!ok) tmp.delete()
        return ok
    }

    fun download(dir: java.io.File, reciterId: String, s: Int) {
        val k = key(reciterId, s)
        if (progress.containsKey(k)) return
        val r = Reciters.firstOrNull { it.id == reciterId } ?: Reciters[0]
        progress[k] = 0f
        scope.launch {
            try {
                val n = Quran.surah(s).count
                for (a in 1..n) {
                    val f = file(dir, r.id, s, a)
                    if (f.length() > 0) { progress[k] = a.toFloat() / n; continue }
                    f.parentFile?.mkdirs()
                    val tmp = java.io.File(f.path + ".part")
                    val ok = listOf("https://everyayah.com/data/${r.everyAyah}/%03d%03d.mp3".format(s, a),
                        "https://cdn.islamic.network/quran/audio/128/${r.islamicNetwork}/${Quran.index(s, a) + 1}.mp3").any { u ->
                        runCatching {
                            val c = java.net.URL(u).openConnection() as java.net.HttpURLConnection
                            c.connectTimeout = 15000; c.readTimeout = 30000
                            try {
                                if (c.responseCode != 200) error("HTTP ${c.responseCode}")
                                c.inputStream.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
                            } finally { c.disconnect() }
                            tmp.length() > 1000 && tmp.renameTo(f)
                        }.getOrDefault(false)
                    }
                    if (!ok) { tmp.delete(); error("download failed at $s:$a") }
                    progress[k] = a.toFloat() / n
                }
            } catch (e: Throwable) {
                Log.w(TAG, "audio download", e)
            } finally {
                progress.remove(k); version++
            }
        }
    }
}
