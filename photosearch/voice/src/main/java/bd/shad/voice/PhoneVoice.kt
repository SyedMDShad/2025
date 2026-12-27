package bd.shad.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.io.File
import java.io.RandomAccessFile
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** The voice that the phone itself has: no key, no limit, no cost. Everything here waits, so it is called away from the screen. */
object PhoneVoice {
    private const val GOOGLE = "com.google.android.tts"
    /** what the phone can speak in one language; [any] is there when it can speak it at all */
    class Has(val woman: Voice?, val man: Voice?, val any: Voice?) { val both get() = woman != null && man != null; fun of(w: Boolean) = (if (w) woman else man) ?: any }

    private fun engine(ctx: Context): String? = ctx.packageManager.queryIntentServices(Intent("android.intent.action.TTS_SERVICE"), 0).map { it.serviceInfo.packageName }.firstOrNull { it == GOOGLE }
    private fun <T> with(ctx: Context, work: (TextToSpeech) -> T): T {
        val ready = CountDownLatch(1); var ok = false
        val t = TextToSpeech(ctx.applicationContext, { s -> ok = s == TextToSpeech.SUCCESS; ready.countDown() }, engine(ctx))
        try { ready.await(15, TimeUnit.SECONDS); if (!ok) throw VoiceError("The voice of the phone did not start. Try again."); return work(t) } finally { t.shutdown() }
    }
    fun look(ctx: Context): Map<String, Has> = with(ctx) { t -> val all = runCatching { t.voices }.getOrNull()?.toList() ?: emptyList(); mapOf("bn" to has(all, "bn"), "en" to has(all, "en")) }
    private fun has(all: List<Voice>, lang: String): Has {
        val l = all.filter { short(it.locale) == lang && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features }.sortedWith(compareBy<Voice> { it.isNetworkConnectionRequired }.thenBy { near(it.locale, lang) }.thenByDescending { it.quality }.thenBy { it.name })
        return Has(l.firstOrNull { woman(it.name) == true }, l.firstOrNull { woman(it.name) == false }, l.firstOrNull())
    }
    private fun short(l: Locale) = when (l.language) { "ben" -> "bn"; "eng" -> "en"; else -> l.language }
    private fun near(l: Locale, lang: String): Int { val c = l.country.uppercase(); return if (lang == "bn") (if (c == "BD" || c == "BGD") 0 else 1) else listOf("US", "USA", "GB", "GBR", "IN", "IND", "AU", "AUS").indexOf(c).let { if (it < 0) 9 else it / 2 } }

    /** Android does not say who speaks, only the names of the voices do. Null: not known. */
    fun woman(name: String): Boolean? {
        val n = name.lowercase()
        if ("female" in n) return true
        if (Regex("(^|[^a-z])male").containsMatchIn(n)) return false
        Regex("[-_]x[-_]([a-z]{3})").find(n)?.let { val k = n.substringBefore("-x-").take(5) + ":" + it.groupValues[1]; return if (k in WOMEN) true else if (k in MEN) false else null }
        return Regex("(?:[-_#]|smt)([fm])\\d{1,2}(\\b|_|$)").find(n)?.let { it.groupValues[1] == "f" }
    }
    private fun set(vararg s: String) = s.flatMap { x -> x.substringAfter(' ').split(",").map { x.substringBefore(' ') + ":" + it } }.toSet()
    private val WOMEN = set("bn-in bnf,bnx", "en-us tpc,iob,iog,tpf,sfg", "en-gb gba,gbc,gbg", "en-au aua,auc", "en-in ena,enc")
    private val MEN = set("bn-in bin,bnm", "bn-bd ban", "en-us iom,iol,tpd", "en-gb rjs,gbb,gbd", "en-au aub,aud", "en-in end,ene")

    /** the page of the phone where a missing voice is loaded */
    fun getIt(ctx: Context) {
        for (i in listOf(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).setPackage(engine(ctx)), Intent("com.android.settings.TTS_SETTINGS"))) try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (_: Exception) { }
    }

    /** the whole text as one WAV file */
    fun speak(ctx: Context, lang: String, woman: Boolean, text: String, progress: (Int, Int) -> Unit): File = with(ctx) { t ->
        val v = has(runCatching { t.voices }.getOrNull()?.toList() ?: emptyList(), lang).of(woman)
        if (v != null) t.voice = v else if (t.setLanguage(Locale(lang)) < TextToSpeech.LANG_AVAILABLE) throw VoiceError("The ${if (lang == "bn") "Bangla" else "English"} voice is not on this phone yet.")
        val parts = splitText(text, minOf(3000, TextToSpeech.getMaxSpeechInputLength() - 50)); val made = ArrayList<File>(); val out = File(ctx.cacheDir, "say-${System.nanoTime()}.wav")
        try {
            parts.forEachIndexed { i, p ->
                progress(i + 1, parts.size); val f = File(ctx.cacheDir, "say-${System.nanoTime()}-$i.wav"); made += f; val done = CountDownLatch(1); var bad = false
                t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) { done.countDown() }
                    @Deprecated("x") override fun onError(id: String?) { bad = true; done.countDown() }
                    override fun onError(id: String?, code: Int) { bad = true; done.countDown() }
                })
                if (t.synthesizeToFile(p, Bundle(), f, "p$i") != TextToSpeech.SUCCESS) throw VoiceError("The voice of the phone did not take this text.")
                if (!done.await(240, TimeUnit.SECONDS) || bad || f.length() < 100) throw VoiceError("The voice of the phone stopped. Open its page once and load the voice, then try again.")
            }
            join(made, out); out
        } catch (e: Throwable) { out.delete(); throw e } finally { made.forEach { it.delete() } }
    }

    private class Wav(val form: ByteArray, val at: Long, val size: Long)
    private fun open(f: File): Wav = RandomAccessFile(f, "r").use { r ->
        fun word(): ByteArray { return ByteArray(4).also { r.readFully(it) } }
        fun num(): Long { return Integer.toUnsignedLong(Integer.reverseBytes(r.readInt())) }
        word(); num(); word(); var form = ByteArray(0)
        while (r.filePointer + 8 <= r.length()) { val k = String(word(), Charsets.US_ASCII); val n = num(); val at = r.filePointer
            if (k == "fmt ") { form = ByteArray(16); r.readFully(form) }
            if (k == "data") return@use Wav(form, at, if (n <= 0 || at + n > r.length()) r.length() - at else n)
            r.seek(at + n + (n and 1)) }
        throw VoiceError("The voice of the phone gave no sound.")
    }
    /** puts the sound of all parts behind one head */
    fun join(l: List<File>, to: File) {
        val w = l.map { open(it) }; if (w.isEmpty() || w.any { !it.form.contentEquals(w[0].form) }) throw VoiceError("The parts of the voice do not fit together."); val sum = w.sumOf { it.size }
        to.outputStream().buffered().use { o ->
            fun num(n: Long) { for (s in listOf(0, 8, 16, 24)) o.write((n shr s).toInt() and 255) }
            o.write("RIFF".toByteArray()); num(sum + 36); o.write("WAVEfmt ".toByteArray()); num(16); o.write(w[0].form); o.write("data".toByteArray()); num(sum)
            l.forEachIndexed { i, f -> f.inputStream().use { s -> var skip = w[i].at; while (skip > 0) skip -= s.skip(skip); var left = w[i].size; val b = ByteArray(1 shl 16); while (left > 0) { val k = s.read(b, 0, minOf(left, b.size.toLong()).toInt()); if (k < 0) break; o.write(b, 0, k); left -= k } } }
        }
    }
}
