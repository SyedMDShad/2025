package bd.shad.islam

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

/**
 * Brings the times over from the old SYED Silent app (bd.shad.silent), once. It is signed with another key, so it (from its
 * version 1.1) hands them out through a small provider that answers only to this app's signature.
 * If "Silent at prayer times" is already on here, the prayer times set here stay and only the own quiet times are added.
 * Then the old app's switch goes off, so two apps never change the sound at the same time. Its times stay saved there and here.
 */
object SilentHandover {
    private const val OLD = "bd.shad.silent"
    var note by mutableStateOf(""); private set

    fun run(ctx: Context) {
        if (runCatching { ctx.packageManager.getPackageInfo(OLD, 0) }.isFailure) { note = ""; return }
        val p = ctx.getSharedPreferences("silent", Context.MODE_PRIVATE)
        if (p.getBoolean("moved_in", false)) { note = "Your times from SYED Silent are here. You can uninstall the old app."; return }
        val uri = Uri.parse("content://$OLD.handover")
        val raw = runCatching { ctx.contentResolver.call(uri, "get", null, null)?.getString("data") }.onFailure { Log.w(TAG, "silent handover", it) }.getOrNull()
        if (raw == null) { note = "To bring your times from SYED Silent here, update SYED Silent in the Store once, then open this app again."; return }
        val o = JSONObject(raw)
        val e = p.edit().putString("old_silent", raw)
        val quiet = AutoSilent.quiet(ctx).toMutableList()
        val q = o.getJSONArray("quiet")
        for (i in 0 until q.length()) q.getJSONArray(i).let { quiet += it.getInt(0) to it.getInt(1) }
        e.putString("quiet", quiet.distinct().joinToString(";") { "${it.first}-${it.second}" })
        if (o.getBoolean("on") && !p.getBoolean("on", false)) {
            for (i in 0..4) e.putBoolean("p$i", o.getJSONArray("prayers").getBoolean(i))
            for (i in 0..5) e.putString("w$i", o.getJSONArray("windows").getString(i))
            e.putBoolean("vibrate", o.getBoolean("vibrate")).putBoolean("on", true)
        }
        check(e.putBoolean("moved_in", true).commit())
        runCatching { ctx.contentResolver.call(uri, "done", null, null) }
        note = "Your times from SYED Silent are here. You can uninstall the old app."
    }
}
