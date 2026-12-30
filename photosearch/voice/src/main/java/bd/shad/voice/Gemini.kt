package bd.shad.voice

import android.content.Context
import android.util.Base64
import android.util.JsonReader
import android.util.JsonToken
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What the owner chose for one voice made by Gemini. */
data class Say(val model: String, val voice: String, val mood: Int, val pace: Int, val force: Int, val extra: String, val two: Boolean, val nameA: String, val nameB: String, val voiceB: String) {
    /** one short sentence, as Google asks for: how it is said stands beside the text and is never read out */
    val style: String get() = listOf(Gemini.MOODS[mood].second, Gemini.PACES[pace].second, Gemini.FORCES[force].second, extra.trim()).filter { it.isNotEmpty() }.joinToString(", ")
}

/**
 * Google's speech with the owner's own key: the same models as on the page of AI Studio. The key lies locked on this phone, goes only to Google and never into an address or a log.
 * The API has no number for speed or feeling, so both are told in words in "style".
 */
object Gemini {
    private const val BASE = "https://generativelanguage.googleapis.com/v1beta/"
    val MODELS = listOf("3.8 Flash" to "gemini-3.8-flash-tts", "3.8 Flash Lite" to "gemini-3.8-flash-lite-tts")
    val MOODS = listOf("Natural" to "", "Warm" to "warm and friendly", "Happy" to "cheerful and bright", "Calm" to "calm and soothing", "Serious" to "serious and firm", "Storyteller" to "like a storyteller, full of feeling", "News" to "clear and neutral like a news reader", "Respectful" to "humble, respectful and heartfelt", "Sad" to "sad and moved", "Excited" to "excited and full of energy", "Afraid" to "afraid and tense", "Angry" to "angry", "Whisper" to "whispering")
    val PACES = listOf("Very slow" to "speaking very slowly", "Slow" to "speaking slowly", "Normal" to "", "Fast" to "speaking fast", "Very fast" to "speaking very fast")
    val FORCES = listOf("Soft" to "in a soft, quiet voice", "Normal" to "", "Strong" to "in a strong, loud voice")
    /** sounds and pauses inside the text; Google wants them in English in every language */
    val SIGNS = listOf("Short pause" to "<short pause>", "Long pause" to "<long pause>", "Breath" to "<breath>", "Sigh" to "<sigh>", "Laugh" to "<laugh>", "Chuckle" to "<chuckle>", "Gasp" to "<gasp>", "Whispers" to "<whispers>", "Cough" to "<cough>")
    class Named(val id: String, val about: String, val woman: Boolean)
    val VOICES = listOf("Kore|Firm|w", "Puck|Upbeat|m", "Charon|Informative|m", "Zephyr|Bright|w", "Aoede|Breezy|w", "Fenrir|Excitable|m", "Leda|Youthful|w", "Orus|Firm|m", "Sulafat|Warm|w", "Gacrux|Mature|w", "Achernar|Soft|w", "Vindemiatrix|Gentle|w", "Despina|Smooth|w", "Callirrhoe|Easygoing|w", "Autonoe|Bright|w", "Erinome|Clear|w", "Laomedeia|Upbeat|w", "Pulcherrima|Forward|w", "Achird|Friendly|m", "Algieba|Smooth|m", "Algenib|Gravelly|m", "Alnilam|Firm|m", "Enceladus|Breathy|m", "Iapetus|Clear|m", "Rasalgethi|Informative|m", "Sadachbia|Lively|m", "Sadaltager|Knowledgeable|m", "Schedar|Even|m", "Umbriel|Easygoing|m", "Zubenelgenubi|Casual|m").map { val x = it.split("|"); Named(x[0], x[1], x[2] == "w") }

    // ── what is sent ──
    /** Google allows about 10 minutes of sound for one asking. This is about half of it, so that nothing is cut off and the phone can hold the answer. */
    const val MOST = 4000
    class Line(val who: Int, val text: String)
    /** "Rahim: ..." begins the turn of Rahim; a line without a name belongs to the one before */
    fun turns(text: String, a: String, b: String): List<Line> { val o = ArrayList<Line>(); var who = 0; for (l in text.split("\n")) { val t = l.trim(); if (t.isEmpty()) continue; val head = t.substringBefore(':', "").trim()
            val w = if (head.isEmpty()) -1 else if (head.equals(a.trim(), true)) 0 else if (head.equals(b.trim(), true)) 1 else -1; val say = if (w >= 0) t.substringAfter(':').trim() else t; if (w >= 0) who = w; if (say.isEmpty()) continue
            if (w < 0 && o.isNotEmpty() && o.last().who == who) o[o.size - 1] = Line(who, o.last().text + "\n" + say) else o += Line(who, say) }; return o }
    /** the askings for a whole text, in order */
    fun asks(text: String, s: Say): List<JSONObject> { if (!s.two) return splitText(text, MOST).map { body(listOf(Line(0, it)), s) }
        val out = ArrayList<JSONObject>(); var now = ArrayList<Line>(); var n = 0; for (t in turns(text, s.nameA, s.nameB).flatMap { l -> splitText(l.text, MOST).map { Line(l.who, it) } }) { if (n + t.text.length > MOST && now.isNotEmpty()) { out += body(now, s); now = ArrayList(); n = 0 }; now += t; n += t.text.length }; if (now.isNotEmpty()) out += body(now, s); return out }
    private fun body(l: List<Line>, s: Say): JSONObject { val names = listOf("A", "B"); val parts = JSONArray(); for (x in l) parts.put(JSONObject().put("text", x.text).put("speech_metadata", JSONObject().apply { if (s.style.isNotEmpty()) put("style", s.style); if (s.two) put("speaker", names[x.who]) }).apply { if (getJSONObject("speech_metadata").length() == 0) remove("speech_metadata") })
        val speech = if (!s.two) JSONObject().put("voiceConfig", JSONObject().put("voice", s.voice)) else JSONObject().put("multiSpeakerVoiceConfig", JSONObject().put("speakerVoiceConfigs", JSONArray(listOf(s.voice, s.voiceB).mapIndexed { i, v -> JSONObject().put("speaker", names[i]).put("voiceConfig", JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", v))) })))
        return JSONObject().put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts))).put("generationConfig", JSONObject().put("responseModalities", JSONArray().put("AUDIO")).put("speechConfig", speech)) }

    // ── the talk with Google ──
    /** [day]: today's free amount is used up; [wait]: seconds until the next try makes sense */
    class Busy(msg: String, val day: Boolean, val wait: Int) : Exception(msg)
    private fun open(path: String, key: String): HttpURLConnection = (URL(BASE + path).openConnection() as HttpURLConnection).apply { connectTimeout = 20_000; readTimeout = 600_000; setRequestProperty("x-goog-api-key", key); setRequestProperty("Accept", "application/json") }
    private fun <T> talk(c: HttpURLConnection, body: JSONObject?, read: (java.io.InputStream) -> T): T { try { if (body != null) { c.requestMethod = "POST"; c.doOutput = true; c.setRequestProperty("Content-Type", "application/json; charset=utf-8"); c.outputStream.use { it.write(body.toString().toByteArray()) } }
            val code = c.responseCode; if (code !in 200..299) throw explain(code, runCatching { c.errorStream?.bufferedReader()?.readText() ?: "" }.getOrDefault("")); return c.inputStream.use(read)
        } catch (e: VoiceError) { throw e } catch (e: Busy) { throw e } catch (e: Exception) { throw VoiceError("Google could not be reached. Check the internet, then go on.") } finally { c.disconnect() } }
    internal fun explain(code: Int, body: String): Exception { val e = runCatching { JSONObject(body).getJSONObject("error") }.getOrNull(); val said = e?.optString("message") ?: ""; val all = body.lowercase()
        if (code == 429) { val day = "perday" in all || "per day" in all; val wait = Regex("\"retrydelay\"\\s*:\\s*\"(\\d+)").find(all)?.groupValues?.get(1)?.toIntOrNull() ?: 30; return Busy(if (day) "Today's free amount of Google is used up. It opens again at ${opens()}." else "Google wants a short break.", day, wait.coerceIn(3, 120)) }
        if (code == 500 || code == 503) return Busy("Google is busy right now.", false, 15)
        return VoiceError(when { "api key not valid" in all || "api_key_invalid" in all || code == 401 -> "Google did not accept this key. Check it in Settings."; "location is not supported" in all -> "Google does not offer this in the country your VPN shows. Choose another place in the VPN and go on."; code == 403 -> "This key may not use the voices of Gemini. Make a new key in AI Studio."; code == 404 -> "Google does not offer this model or voice any more. Choose another one."; said.isNotBlank() -> "Google: ${said.take(220)}"; else -> "Google answered with error $code." }) }
    private val PACIFIC = ZoneId.of("America/Los_Angeles")
    /** the free amount is new at midnight in California; told in the time of this phone */
    fun opens(): String = LocalDate.now(PACIFIC).plusDays(1).atStartOfDay(PACIFIC).withZoneSameInstant(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))
    fun day(): String = LocalDate.now(PACIFIC).toString()

    /** asks for nothing but the list of models, so it costs nothing */
    fun check(key: String) { talk(open("models?pageSize=1", key), null) { it.readBytes() } }
    /** one piece of the text as a WAV file */
    fun speak(key: String, model: String, ask: JSONObject, to: File) { val (data, mime) = talk(open("models/$model:generateContent", key), ask) { i -> i.bufferedReader().use { sound(JsonReader(it)) } }
        if (data == null) throw VoiceError("Google sent no sound for this text. Change a few words or another voice, then try again."); val b = Base64.decode(data, Base64.DEFAULT); val t = File(to.path + ".new"); t.outputStream().use { o -> if (b.size < 12 || String(b, 0, 4, Charsets.US_ASCII) != "RIFF") o.write(head(b.size, Regex("rate=(\\d+)").find(mime)?.groupValues?.get(1)?.toIntOrNull() ?: 24_000)); o.write(b) }; if (!t.renameTo(to)) throw VoiceError("There is not enough space on the phone.") }
    private fun head(n: Int, rate: Int): ByteArray = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply { put("RIFF".toByteArray()); putInt(n + 36); put("WAVEfmt ".toByteArray()); putInt(16); putShort(1); putShort(1); putInt(rate); putInt(rate * 2); putShort(2); putShort(16); put("data".toByteArray()); putInt(n) }.array()
    /** Only the sound is taken out of the answer; it is millions of letters long, so the answer is never held as a whole. */
    private fun sound(r: JsonReader): Pair<String?, String> { var data: String? = null; var mime = ""
        fun go() { when (r.peek()) { JsonToken.BEGIN_OBJECT -> { r.beginObject(); while (r.hasNext()) { val k = r.nextName(); if (k == "data" && r.peek() == JsonToken.STRING) { if (data == null) data = r.nextString() else r.skipValue() } else if ((k == "mimeType" || k == "mime_type") && r.peek() == JsonToken.STRING) mime = r.nextString() else go() }; r.endObject() }; JsonToken.BEGIN_ARRAY -> { r.beginArray(); while (r.hasNext()) go(); r.endArray() }; else -> r.skipValue() } }
        go(); return data to mime }

    /** a voice of Google's large list */
    class Found(val id: String, val name: String, val about: String)
    fun library(key: String, lang: String, woman: Boolean?, words: String): List<Found> { fun q(s: String) = URLEncoder.encode(s, "UTF-8")
        val p = StringBuilder("voices?type=prebuilt&page_size=200"); if (lang.isNotEmpty()) p.append("&language_code=${q(lang)}"); if (woman != null) p.append(if (woman) "&gender=female" else "&gender=male"); if (words.isNotBlank()) p.append("&search=${q(words.trim())}")
        val a = talk(open(p.toString(), key), null) { JSONObject(it.bufferedReader().readText()) }.optJSONArray("voices") ?: return emptyList()
        return (0 until a.length()).map { a.getJSONObject(it) }.map { o -> val id = o.optString("id"); Found(id, (o.optString("display_name").ifEmpty { o.optString("displayName") }).ifEmpty { id }, o.optString("description").replace('\n', ' ').take(120)) }.filter { it.id.isNotEmpty() } }

    // ── the work on a long text ──
    private fun kept(ctx: Context) = File(ctx.partFiles, "gemini").apply { mkdirs() }
    private fun name(model: String, ask: JSONObject) = MessageDigest.getInstance("SHA-256").digest((model + ask).toByteArray()).joinToString("") { "%02x".format(it) }.take(40)
    /** Makes every piece that is not there yet and joins them. What is made stays when it breaks off, so the next time goes on from there. */
    suspend fun whole(ctx: Context, prefs: Prefs, text: String, s: Say, step: (String) -> Unit): File { val key = prefs.gemKey; val dir = kept(ctx); dir.listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 14L * 86_400_000) it.delete() }
        val asks = asks(text, s); if (asks.isEmpty()) throw VoiceError("Type or paste some text first."); val files = asks.map { File(dir, name(s.model, it) + ".wav") }
        for ((i, a) in asks.withIndex()) { if (files[i].length() > 100) continue; var tries = 0
            while (true) { step(if (asks.size > 1) "Making voice, part ${i + 1} of ${asks.size}" else "Making voice"); try { prefs.gemCount(); speak(key, s.model, a, files[i]); break } catch (e: Busy) { val done = files.count { it.length() > 100 }; val rest = if (done > 0) " $done of ${asks.size} parts are ready and kept, Go on makes the others." else ""; if (e.day || ++tries > 5) throw VoiceError(e.message + rest); for (k in e.wait downTo 1) { step("${e.message} Going on in $k s"); delay(1000) } } } }
        step("Joining"); val out = File(ctx.cacheDir, "gem-${System.nanoTime()}.wav"); if (files.size == 1) files[0].copyTo(out, true) else PhoneVoice.join(files, out); return out }
    fun forget(ctx: Context, text: String, s: Say) { for (a in asks(text, s)) File(kept(ctx), name(s.model, a) + ".wav").delete() }

    /** A few words in one voice. Each voice is asked for once and then kept, because every asking counts. */
    fun sample(ctx: Context, prefs: Prefs, model: String, voice: String, bangla: Boolean): File { val f = File(File(ctx.partFiles, "samples").apply { mkdirs() }, "${voice.filter { it.isLetterOrDigit() || it == '-' || it == '_' }.take(80)}-${if (bangla) "bn" else "en"}.wav"); if (f.length() > 100) return f
        val s = Say(model, voice, 0, 2, 1, "", false, "", "", ""); prefs.gemCount(); try { speak(prefs.gemKey, model, asks(if (bangla) "আসসালামু আলাইকুম। আমার গলাটা আপনার লেখার সাথে মানাবে তো?" else "Hello. This is how I sound when I read your words.", s)[0], f) } catch (e: Busy) { throw VoiceError(e.message ?: "") }; return f }
}

/** The work goes on while the owner looks at another page of the app. */
object GeminiRun {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main); private var job: Job? = null; private var run = 0
    var busy by mutableStateOf(false); private set
    var step by mutableStateOf(""); private set
    var error by mutableStateOf("")
    /** it broke off, and a part of it is ready */
    var broken by mutableStateOf(false); private set
    var last by mutableStateOf<Clip?>(null)
    fun start(ctx: Context, prefs: Prefs, text: String, s: Say, label: String) { if (busy) return; val app = ctx.applicationContext; error = ""; broken = false; busy = true; step = "Starting"; Player.stop(); val mine = ++run
        job = scope.launch { val r = runCatching { withContext(Dispatchers.IO) { val f = Gemini.whole(app, prefs, text, s) { t -> scope.launch { if (mine == run) step = t } }; Clips.take(app, f, text, "Gemini", label).also { Gemini.forget(app, text, s) } } }; if (mine != run) return@launch; busy = false; step = ""; r.onSuccess { last = it; Player.play(app, it) }.onFailure { if (it is kotlinx.coroutines.CancellationException) return@onFailure; broken = true; error = it.message ?: "Something went wrong. Try again." } } }
    /** the piece that is on its way is thrown away, the others stay */
    fun stop() { run++; job?.cancel(); busy = false; step = "" }
}
