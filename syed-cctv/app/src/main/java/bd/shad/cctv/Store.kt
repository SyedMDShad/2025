package bd.shad.cctv

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import org.json.JSONArray
import org.json.JSONObject

data class Cam(val ch: Int, val name: String, val w: Int = 0, val h: Int = 0, val noVideo: Boolean = false) {
    fun json() = JSONObject().put("ch", ch).put("name", name).put("w", w).put("h", h).put("nv", noVideo)
    companion object {
        fun of(o: JSONObject) = Cam(o.getInt("ch"), o.optString("name"), o.optInt("w"), o.optInt("h"), o.optBoolean("nv"))
    }
}

/** One recorder (DVR). Its password is stored encrypted. */
data class Site(
    val serial: String,
    val fullSerial: String,
    val model: String,
    val name: String,
    val ip: String,
    val http: Int = 80,
    val rtsp: Int = 554,
    val user: String = "admin",
    val passEnc: String = "",
    val cams: List<Cam> = emptyList(),
    val hidden: Set<Int> = emptySet(),
    val names: Map<Int, String> = emptyMap(),
) {
    val pass: String get() = Vault.dec(passEnc) ?: ""
    fun camName(ch: Int): String = names[ch] ?: cams.firstOrNull { it.ch == ch }?.name ?: "Camera $ch"
    fun shownCams(): List<Cam> = cams.filter { it.ch !in hidden }
    fun cam(ch: Int): Cam? = cams.firstOrNull { it.ch == ch }

    fun json(): JSONObject = JSONObject().put("serial", serial).put("full", fullSerial).put("model", model).put("name", name)
        .put("ip", ip).put("http", http).put("rtsp", rtsp).put("user", user).put("pass", passEnc)
        .put("cams", JSONArray().apply { cams.forEach { put(it.json()) } })
        .put("hidden", JSONArray().apply { hidden.forEach { put(it) } })
        .put("names", JSONObject().apply { names.forEach { (k, v) -> put(k.toString(), v) } })

    companion object {
        fun of(o: JSONObject): Site {
            val cams = o.optJSONArray("cams")?.let { a -> (0 until a.length()).map { Cam.of(a.getJSONObject(it)) } } ?: emptyList()
            val hidden = o.optJSONArray("hidden")?.let { a -> (0 until a.length()).map { a.getInt(it) }.toSet() } ?: emptySet()
            val names = o.optJSONObject("names")?.let { n -> n.keys().asSequence().associate { it.toInt() to n.getString(it) } } ?: emptyMap()
            return Site(o.getString("serial"), o.optString("full"), o.optString("model"), o.optString("name"), o.optString("ip"),
                o.optInt("http", 80), o.optInt("rtsp", 554), o.optString("user", "admin"), o.optString("pass"), cams, hidden, names)
        }
    }
}

/** A paired sharing phone (the phone kept on a recorder's Wi-Fi). Its code is stored encrypted. */
data class Link(val id: String, val name: String, val codeEnc: String, val serials: List<String> = emptyList()) {
    val code: String get() = Vault.dec(codeEnc) ?: ""
    fun json(): JSONObject = JSONObject().put("id", id).put("name", name).put("code", codeEnc)
        .put("serials", JSONArray().apply { serials.forEach { put(it) } })
    companion object {
        fun of(o: JSONObject) = Link(o.getString("id"), o.optString("name"), o.optString("code"),
            o.optJSONArray("serials")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList())
    }
}

/**
 * Everything the app keeps. It lives in the app's own storage, which Android keeps across updates,
 * so recorders, names, passwords and settings stay for life.
 */
object Store {
    private lateinit var p: SharedPreferences
    private val main = Handler(Looper.getMainLooper())

    val sites = mutableStateListOf<Site>()
    val links = mutableStateListOf<Link>()
    val savedPasswords = mutableStateListOf<String>() // encrypted
    val shareOn = mutableStateOf(false)

    fun init(ctx: Context) {
        if (::p.isInitialized) return
        p = ctx.applicationContext.getSharedPreferences("cctv", Context.MODE_PRIVATE)
        runCatching { JSONArray(p.getString("sites", "[]")).let { a -> for (i in 0 until a.length()) sites += Site.of(a.getJSONObject(i)) } }
        runCatching { JSONArray(p.getString("links", "[]")).let { a -> for (i in 0 until a.length()) links += Link.of(a.getJSONObject(i)) } }
        runCatching { JSONArray(p.getString("pw", "[]")).let { a -> for (i in 0 until a.length()) savedPasswords += a.getString(i) } }
        shareOn.value = p.getBoolean("share_on", false)
        autoUpdate.value = p.getBoolean("auto_update", true)
        keepAlive.value = p.getBoolean("keep_alive", shareOn.value)
    }

    private fun onMain(f: () -> Unit) { if (Looper.myLooper() == Looper.getMainLooper()) f() else main.post(f) }

    private fun saveSites() = p.edit().putString("sites", JSONArray().apply { sites.forEach { put(it.json()) } }.toString()).apply()
    private fun saveLinks() = p.edit().putString("links", JSONArray().apply { links.forEach { put(it.json()) } }.toString()).apply()
    private fun savePw() = p.edit().putString("pw", JSONArray().apply { savedPasswords.forEach { put(it) } }.toString()).apply()

    fun site(serial: String): Site? = sites.firstOrNull { it.serial == serial }

    fun putSite(s: Site) = onMain {
        val i = sites.indexOfFirst { it.serial == s.serial }
        if (i >= 0) sites[i] = s else sites += s
        saveSites()
    }

    fun updateSite(serial: String, f: (Site) -> Site) = onMain {
        val i = sites.indexOfFirst { it.serial == serial }
        if (i >= 0) { sites[i] = f(sites[i]); saveSites() }
    }

    fun removeSite(serial: String) = onMain { sites.removeAll { it.serial == serial }; saveSites() }

    fun putLink(l: Link) = onMain {
        val i = links.indexOfFirst { it.id == l.id }
        if (i >= 0) links[i] = l else links += l
        saveLinks()
    }

    fun removeLink(id: String) = onMain { links.removeAll { it.id == id }; saveLinks() }

    fun addPassword(plain: String) = onMain {
        if (plain.isEmpty() || savedPasswords.any { Vault.dec(it) == plain }) return@onMain
        savedPasswords += Vault.enc(plain); savePw()
    }

    fun removePassword(index: Int) = onMain { if (index in savedPasswords.indices) { savedPasswords.removeAt(index); savePw() } }

    fun passwords(): List<String> = savedPasswords.mapNotNull { Vault.dec(it) }

    fun setShare(on: Boolean) { shareOn.value = on; p.edit().putBoolean("share_on", on).apply() }

    /** Install new builds by themselves (on by default). */
    val autoUpdate = mutableStateOf(true)
    fun setAutoUpdate(on: Boolean) { autoUpdate.value = on; p.edit().putBoolean("auto_update", on).apply() }

    /** "Run 24 hours": keep the app alive in the background and wake it on a schedule. */
    val keepAlive = mutableStateOf(false)
    /** How a recorder gives downloads, learned once: "clip", "rtsp" or "" (not known yet). */
    fun dlMode(serial: String): String = p.getString("dlmode_$serial", "") ?: ""
    fun setDlMode(serial: String, m: String) { p.edit().putString("dlmode_$serial", m).apply() }

    fun wakeMinutes(): Int = p.getInt("wake_min", 15)
    fun setWakeMinutes(m: Int) { p.edit().putInt("wake_min", m).apply() }
    fun setKeepAlive(on: Boolean) { keepAlive.value = on; p.edit().putBoolean("keep_alive", on).apply() }

    /** This phone's sharing code (only when this phone shares its Wi-Fi recorder). */
    fun shareCode(): String {
        val e = p.getString("share_code", null)
        val c = e?.let { Vault.dec(it) }
        if (!c.isNullOrEmpty()) return c
        val n = Crypto.newCode()
        p.edit().putString("share_code", Vault.enc(n)).apply()
        return n
    }

    fun newShareCode(): String {
        val n = Crypto.newCode()
        p.edit().putString("share_code", Vault.enc(n)).apply()
        return n
    }

    // ---- Wrong-password guard: Hikvision recorders lock logins after a few wrong tries. ----
    private const val WINDOW_MS = 30 * 60_000L
    const val MAX_WRONG = 3

    fun wrongTries(key: String): List<Long> {
        val now = System.currentTimeMillis()
        return (p.getString("wrong_$key", "") ?: "").split(',').mapNotNull { it.toLongOrNull() }.filter { now - it < WINDOW_MS }
    }

    fun addWrong(key: String) {
        val l = wrongTries(key) + System.currentTimeMillis()
        p.edit().putString("wrong_$key", l.joinToString(",")).apply()
    }

    fun clearWrong(key: String) = p.edit().remove("wrong_$key").apply()

    fun minutesUntilTryAllowed(key: String): Int {
        val l = wrongTries(key)
        if (l.size < MAX_WRONG) return 0
        val oldest = l.minOrNull() ?: return 0
        return (((oldest + WINDOW_MS) - System.currentTimeMillis()) / 60_000L).toInt() + 1
    }

    // Small settings
    fun getString(k: String, d: String = ""): String = p.getString(k, d) ?: d
    fun putString(k: String, v: String) = p.edit().putString(k, v).apply()
    fun getLong(k: String, d: Long = 0): Long = p.getLong(k, d)
    fun putLong(k: String, v: Long) = p.edit().putLong(k, v).apply()
}
