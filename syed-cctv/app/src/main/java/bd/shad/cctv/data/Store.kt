package bd.shad.cctv

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import org.json.JSONArray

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
