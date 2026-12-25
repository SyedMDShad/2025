package bd.shad.islam

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.util.zip.ZipInputStream

/**
 * Brings the times over from the old SYED Silent app (bd.shad.silent), once. It is signed with another key, so it hands its
 * settings out through a small provider that answers only to this app's signature (private repo syedplus, satellites/core HandOver.kt).
 * If "Silent at prayer times" is already on here, the prayer times set here stay and only the own quiet times are added.
 * The old app (from 1.2) turns its switch off when told "done", so two apps never change the sound at the same time.
 */
object SilentHandover {
    private const val OLD = "bd.shad.silent"
    var note by mutableStateOf(""); private set
    /** true = the old app on this phone is too old to hand its times over */
    var old by mutableStateOf(false); private set

    fun run(ctx: Context) {
        if (runCatching { ctx.packageManager.getPackageInfo(OLD, 0) }.isFailure) { note = ""; old = false; return }
        val p = ctx.getSharedPreferences("silent", Context.MODE_PRIVATE)
        if (p.getBoolean("moved_in", false)) { old = false; note = "Your times from SYED Silent are here. You can uninstall the old app."; return }
        val uri = Uri.parse("content://$OLD.handover")
        val raw = runCatching { read(ctx, uri) }.onFailure { Log.w(TAG, "silent handover", it) }.getOrNull()
        // Its data is kept here first; only then the old app goes quiet. Without that, nothing changes yet.
        val quietNow = raw != null && keep(p, raw) &&
            runCatching { ctx.contentResolver.call(uri, "done", null, null)?.getBoolean("ok") }.getOrNull() == true
        old = raw == null || !quietNow
        if (raw == null || !quietNow) { note = "To bring your times from SYED Silent here, SYED Silent needs its last version once."; return }
        val o = JSONObject(p.getString("old_silent", null) ?: raw)
        fun b(k: String, d: Boolean) = o.optJSONObject(k)?.optBoolean("v", d) ?: d
        fun n(k: String, d: Int) = o.optJSONObject(k)?.optInt("v", d) ?: d
        val e = p.edit()
        val quiet = AutoSilent.quiet(ctx).toMutableList()
        fun m(t: String) = t.substringBefore(':').toInt() * 60 + t.substringAfter(':').toInt()
        (o.optJSONObject("as_ranges")?.optString("v") ?: "").split(';').filter { it.contains('-') }.forEach { r ->
            runCatching { quiet += m(r.substringBefore('-')) to m(r.substringAfter('-')) }
        }
        e.putString("quiet", quiet.distinct().joinToString(";") { "${it.first}-${it.second}" })
        if (b("as_on", false) && !p.getBoolean("on", false)) {
            val before = n("as_before", 5); val after = n("as_after", 20)
            // the old app's own numbers: minutes from the prayer time to the azan, and from the azan to the jamaat
            val auto = mapOf("fajr" to (5 to 30), "dhuhr" to (0 to 30), "asr" to (5 to 15), "maghrib" to (2 to 5), "isha" to (30 to 30))
            fun window(id: String): String {
                var az = n("as_fx_az_$id", -2); var jm = n("as_fx_jm_$id", -2)
                if (az != -1 && !(az >= 0 && jm >= 0) && id == "dhuhr") { az = 13 * 60; jm = 13 * 60 + 30 }
                if (az >= 0 && jm >= 0) return "f:${Math.floorMod(az - before, 1440)}:${Math.floorMod(jm + after, 1440)}"
                val (delay, gap) = auto.getValue(id)
                return "r:${delay - before}:${before + gap + after}"
            }
            auto.keys.forEachIndexed { i, id ->
                e.putBoolean("p$i", b("as_namaz", true) && b("as_p_$id", true)); e.putString("w$i", window(id))
            }
            e.putString("w5", if (b("as_jumma", true)) "f:${n("as_jumma_s", 12 * 60 + 45)}:${n("as_jumma_e", 14 * 60)}" else window("dhuhr"))
            e.putBoolean("vibrate", b("as_vibrate", true)).putBoolean("on", true)
        }
        check(e.putBoolean("moved_in", true).commit())
        note = "Your times from SYED Silent are here. You can uninstall the old app."
    }

    /** Keeps the newest copy, but never puts one with the switch off over one with it on: "done" may have switched it off in a run that broke off. */
    private fun keep(p: android.content.SharedPreferences, raw: String): Boolean {
        fun on(t: String?) = runCatching { JSONObject(t!!).optJSONObject("as_on")?.optBoolean("v") == true }.getOrDefault(false)
        if (on(p.getString("old_silent", null)) && !on(raw)) return true
        return p.edit().putString("old_silent", raw).commit()
    }

    /** The old app answers with a zip; its settings are the entry "p/mp" (name to {t, v}), and "end" proves that it came whole. */
    private fun read(ctx: Context, uri: Uri): String? {
        var prefs: String? = null; var whole = false
        ZipInputStream(ctx.contentResolver.openInputStream(uri)!!.buffered()).use { z ->
            while (true) {
                val en = z.nextEntry ?: break
                if (en.name == "p/mp") prefs = z.readBytes().decodeToString() else if (en.name == "end") whole = true
            }
        }
        return prefs?.takeIf { whole }
    }
}
