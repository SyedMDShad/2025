package bd.shad.voice

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** App settings. Kept in the app's own storage, so they stay after every update. */
class Prefs(ctx: Context) {
    private val sp = ctx.partPrefs("voice", Context.MODE_PRIVATE)

    /** The active account's voice (the same Adam voice id is kept for each account). */
    var voiceId: String
        get() = active()?.voiceId ?: ""
        set(v) { active()?.let { update(it.copy(voiceId = v)) } }
    var voiceName: String
        get() = active()?.voiceName ?: ""
        set(v) { active()?.let { update(it.copy(voiceName = v)) } }
    var model: String
        get() = sp.getString("model", Eleven.MODEL_V4)!!
        set(v) = sp.edit().putString("model", v).apply()
    /** the free voice of the phone, or ElevenLabs; who has a key there starts there */
    var free: Boolean
        get() = sp.getBoolean("free", accounts().isEmpty())
        set(v) = sp.edit().putBoolean("free", v).apply()
    /** who makes the voice: 0 the phone, 1 ElevenLabs, 2 Gemini; before 2.7 only the first two were there */
    var way: Int
        get() = sp.getInt("way", if (free) 0 else 1)
        set(v) { sp.edit().putInt("way", v).apply(); if (v != 2) free = v == 0 }

    // ── Gemini ──
    var gemKey: String
        get() = sp.getString("gem_key", "")!!.let { if (it.isEmpty()) "" else runCatching { Secret.open(it) }.getOrDefault("") }
        set(v) = sp.edit().putString("gem_key", if (v.isEmpty()) "" else Secret.lock(v)).apply()
    var gemTold: Boolean
        get() = sp.getBoolean("gem_told", false)
        set(v) = sp.edit().putBoolean("gem_told", v).apply()
    fun gemSay(): Say { val o = runCatching { JSONObject(sp.getString("gem_say", "{}")!!) }.getOrDefault(JSONObject()); val m = o.optString("m"); return Say(if (Gemini.MODELS.any { it.second == m }) m else Gemini.MODELS[0].second, o.optString("v", "Kore").ifEmpty { "Kore" }, o.optInt("f").coerceIn(0, Gemini.MOODS.size - 1), o.optInt("p", 2).coerceIn(0, Gemini.PACES.size - 1), o.optInt("l", 1).coerceIn(0, Gemini.FORCES.size - 1), o.optString("x"), o.optBoolean("t"), o.optString("a", "Rahim"), o.optString("b", "Karim"), o.optString("w", "Puck").ifEmpty { "Puck" }) }
    fun gemSay(s: Say) = sp.edit().putString("gem_say", JSONObject().put("m", s.model).put("v", s.voice).put("f", s.mood).put("p", s.pace).put("l", s.force).put("x", s.extra).put("t", s.two).put("a", s.nameA).put("b", s.nameB).put("w", s.voiceB).toString()).apply()
    /** the names of voices from the large list; their numbers say nothing to a person */
    fun gemName(id: String): String = runCatching { JSONObject(sp.getString("gem_names", "{}")!!).optString(id) }.getOrDefault("").ifEmpty { id }
    fun gemName(id: String, n: String) = sp.edit().putString("gem_names", runCatching { JSONObject(sp.getString("gem_names", "{}")!!) }.getOrDefault(JSONObject()).put(id, n).toString()).apply()
    /** how often Google was asked today, by Google's own day */
    val gemToday: Int get() = if (sp.getString("gem_day", "") == Gemini.day()) sp.getInt("gem_n", 0) else 0
    @Synchronized fun gemCount() { val n = gemToday + 1; sp.edit().putString("gem_day", Gemini.day()).putInt("gem_n", n).apply() }

    var lang: String
        get() = sp.getString("lang", "bn")!!
        set(v) = sp.edit().putString("lang", v).apply()
    var woman: Boolean
        get() = sp.getBoolean("woman", true)
        set(v) = sp.edit().putBoolean("woman", v).apply()
    var speed: Float
        get() = sp.getFloat("speed", 1.0f)
        set(v) = sp.edit().putFloat("speed", v).apply()
    var theme: String
        get() = sp.getString("theme", "system")!!
        set(v) = sp.edit().putString("theme", v).apply()
    var draft: String
        get() = sp.getString("draft", "")!!
        set(v) = sp.edit().putString("draft", v).apply()

    /** The active account's ElevenLabs key. */
    val apiKey: String get() = active()?.let { keyOf(it) } ?: ""

    /** Several ElevenLabs accounts. Each key is locked with a key that lives only inside this phone's secure chip. */
    fun accounts(): List<Acct> {
        migrate()
        val arr = runCatching { JSONArray(sp.getString("accounts", "[]")) }.getOrDefault(JSONArray())
        return (0 until arr.length()).map { Acct.from(arr.getJSONObject(it)) }
    }
    var activeId: String
        get() = sp.getString("active", "")!!
        set(v) = sp.edit().putString("active", v).apply()
    fun active(): Acct? = accounts().let { l -> l.firstOrNull { it.id == activeId } ?: l.firstOrNull() }
    fun keyOf(a: Acct) = runCatching { Secret.open(a.locked) }.getOrDefault("")

    private fun write(list: List<Acct>) {
        val arr = JSONArray(); list.forEach { arr.put(it.toJson()) }
        sp.edit().putString("accounts", arr.toString()).apply()
    }
    private fun update(a: Acct) = write(accounts().map { if (it.id == a.id) a else it })

    fun addAccount(name: String, key: String, voiceId: String, voiceName: String): Acct {
        val a = Acct("a" + System.currentTimeMillis(), name.trim(), Secret.lock(key.trim()), voiceId, voiceName)
        write(accounts() + a); activeId = a.id
        return a
    }
    fun removeAccount(id: String) {
        val rest = accounts().filter { it.id != id }
        write(rest)
        if (activeId == id) activeId = rest.firstOrNull()?.id ?: ""
    }

    /** Older versions kept one key: it becomes an account named "Main". */
    private fun migrate() {
        val old = sp.getString("api_key", null) ?: return
        val a = Acct("a0", "Main", old, sp.getString("voice_id", "")!!, sp.getString("voice_name", "")!!)
        val arr = runCatching { JSONArray(sp.getString("accounts", "[]")) }.getOrDefault(JSONArray()).put(a.toJson())
        sp.edit().putString("accounts", arr.toString()).putString("active", a.id)
            .remove("api_key").remove("voice_id").remove("voice_name").apply()
    }
}

/** the voice keys of the old Voice app, which only that app could open, locked again for this one */
fun bringKeys(ctx: Context, json: String?) {
    val keys = JSONObject(json ?: return); val sp = ctx.partPrefs("voice"); val arr = JSONArray(sp.getString("accounts", "[]"))
    for (i in 0 until arr.length()) arr.getJSONObject(i).let { a -> keys.optString(a.getString("id")).takeIf { it.isNotEmpty() }?.let { a.put("key", Secret.lock(it)) } }
    sp.edit().putString("accounts", arr.toString()).commit()
}

data class Acct(val id: String, val name: String, val locked: String, val voiceId: String, val voiceName: String) {
    fun toJson() = JSONObject().put("id", id).put("name", name).put("key", locked).put("vid", voiceId).put("vname", voiceName)
    companion object {
        fun from(o: JSONObject) = Acct(o.getString("id"), o.optString("name"), o.optString("key"), o.optString("vid"), o.optString("vname"))
    }
}

object Secret {
    private const val ALIAS = "syed_voice_secret"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return g.generateKey()
    }

    fun lock(s: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val out = c.doFinal(s.toByteArray())
        return Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(out, Base64.NO_WRAP)
    }

    fun open(s: String): String {
        val (iv, data) = s.split(":").let { Base64.decode(it[0], Base64.NO_WRAP) to Base64.decode(it[1], Base64.NO_WRAP) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        return String(c.doFinal(data))
    }
}

data class Clip(
    val id: String, val text: String, val engine: String, val voice: String,
    val made: Long, val durationMs: Int, val chars: Int, val ext: String = "mp3"
) {
    val mime get() = if (ext == "wav") "audio/x-wav" else "audio/mpeg"
    fun file(ctx: Context) = File(Clips.dir(ctx), "$id.$ext")
    fun toJson() = JSONObject().put("id", id).put("text", text).put("engine", engine).put("voice", voice)
        .put("made", made).put("dur", durationMs).put("chars", chars).put("ext", ext)

    companion object {
        fun from(o: JSONObject) = Clip(o.getString("id"), o.optString("text"), o.optString("engine"), o.optString("voice"),
            o.optLong("made"), o.optInt("dur"), o.optInt("chars"), o.optString("ext", "mp3"))
    }
}

/** Every clip you make is kept here (app storage), with a small list file. Nothing is deleted unless you delete it. */
object Clips {
    val list = mutableStateListOf<Clip>()
    private var loaded = false

    fun dir(ctx: Context) = File(ctx.partFiles, "clips").apply { mkdirs() }
    private fun index(ctx: Context) = File(dir(ctx), "index.json")

    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        val f = index(ctx)
        if (!f.exists()) return
        runCatching {
            val arr = JSONArray(f.readText())
            val all = (0 until arr.length()).map { Clip.from(arr.getJSONObject(it)) }.filter { it.file(ctx).exists() }
            list.clear(); list.addAll(all.sortedByDescending { it.made })
        }
    }

    private fun save(ctx: Context) {
        val arr = JSONArray(); list.forEach { arr.put(it.toJson()) }
        val tmp = File(dir(ctx), "index.tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(index(ctx))
    }

    fun add(ctx: Context, mp3: ByteArray, text: String, engine: String, voice: String): Clip = keep(ctx, "mp3", text, engine, voice) { it.writeBytes(mp3) }
    /** a finished sound file goes into the list, and is gone from where it was */
    fun take(ctx: Context, from: File, text: String, engine: String, voice: String): Clip = keep(ctx, from.extension, text, engine, voice) { from.copyTo(it, true); from.delete() }
    private fun keep(ctx: Context, ext: String, text: String, engine: String, voice: String, put: (File) -> Unit): Clip {
        val id = "v" + System.currentTimeMillis()
        val f = File(dir(ctx), "$id.$ext")
        put(f)
        val dur = runCatching {
            MediaMetadataRetriever().run {
                setDataSource(f.absolutePath)
                val d = extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toIntOrNull() ?: 0
                release(); d
            }
        }.getOrDefault(0)
        val clip = Clip(id, text, engine, voice, System.currentTimeMillis(), dur, text.length, ext)
        list.add(0, clip)
        save(ctx)
        return clip
    }

    fun delete(ctx: Context, clip: Clip) {
        if (Player.current == clip.id) Player.stop()
        clip.file(ctx).delete()
        list.remove(clip)
        save(ctx)
    }

    /** Copies the clip to the phone's Music/SYED Voice folder, so any player and file app can see it. */
    fun saveToPhone(ctx: Context, clip: Clip): String {
        val name = "SYED Voice " + SimpleDateFormat("yyyy-MM-dd HH-mm-ss", Locale.US).format(Date(clip.made)) + "." + clip.ext
        val v = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, name)
            put(MediaStore.Audio.Media.MIME_TYPE, clip.mime)
            put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/SYED Voice")
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val r = ctx.contentResolver
        val uri = r.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, v) ?: error("Could not save")
        r.openOutputStream(uri)!!.use { o -> clip.file(ctx).inputStream().use { it.copyTo(o) } }
        v.clear(); v.put(MediaStore.Audio.Media.IS_PENDING, 0); r.update(uri, v, null, null)
        return "Music/SYED Voice/$name"
    }

    fun share(ctx: Context, clip: Clip) {
        val uri: Uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", clip.file(ctx))
        val send = Intent(Intent.ACTION_SEND).setType(clip.mime).putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, "Share voice clip").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** One player for the whole app. */
object Player {
    private var mp: MediaPlayer? = null
    var current by mutableStateOf<String?>(null)
    var playing by mutableStateOf(false)
    var pos by mutableIntStateOf(0)
    var dur by mutableIntStateOf(0)

    fun toggle(ctx: Context, clip: Clip) {
        if (current == clip.id && mp != null) {
            val p = mp!!
            if (p.isPlaying) { p.pause(); playing = false } else { p.start(); playing = true }
            return
        }
        play(ctx, clip)
    }

    fun play(ctx: Context, clip: Clip) {
        stop()
        runCatching {
            val p = MediaPlayer()
            p.setDataSource(clip.file(ctx).absolutePath)
            p.prepare()
            p.setOnCompletionListener { playing = false; pos = dur }
            p.start()
            mp = p; current = clip.id; playing = true; dur = p.duration; pos = 0
        }
    }

    /** a sound that is not in the list */
    fun file(f: File) { stop(); runCatching { val p = MediaPlayer(); p.setDataSource(f.absolutePath); p.prepare(); p.setOnCompletionListener { stop() }; p.start(); mp = p } }

    fun seek(ms: Int) { mp?.seekTo(ms); pos = ms }

    fun tick() { mp?.let { if (it.isPlaying) pos = it.currentPosition } }

    fun stop() {
        mp?.runCatching { stop(); release() }
        mp = null; current = null; playing = false; pos = 0; dur = 0
    }
}

fun timeText(ms: Int): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

fun hasBangla(s: String) = s.any { it in '\u0980'..'\u09FF' }

/** Splits long text at sentence ends (., !, ?, Bangla dari ।, new lines) into pieces no longer than [max]. */
fun splitText(text: String, max: Int): List<String> {
    val t = text.trim()
    if (t.length <= max) return if (t.isEmpty()) emptyList() else listOf(t)
    val out = mutableListOf<String>()
    var rest = t
    while (rest.length > max) {
        val window = rest.substring(0, max)
        var cut = maxOf(window.lastIndexOf('\n'), window.lastIndexOf(". "), window.lastIndexOf("! "),
            window.lastIndexOf("? "), window.lastIndexOf('।'))
        if (cut < max / 3) cut = window.lastIndexOf(' ')
        if (cut < max / 3) cut = max - 1
        out.add(rest.substring(0, cut + 1).trim())
        rest = rest.substring(cut + 1).trim()
    }
    if (rest.isNotEmpty()) out.add(rest)
    return out.filter { it.isNotBlank() }
}
