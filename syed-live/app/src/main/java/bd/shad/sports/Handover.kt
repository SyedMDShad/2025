package bd.shad.sports

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.mutableIntStateOf
import org.json.JSONArray
import org.json.JSONObject

/**
 * Brings the favourite teams and alert settings over from the old SYED Sports app (bd.shad.sports), once.
 * The two apps are signed with different keys, so the old app (from its version 1.1) hands its data out through a
 * small provider that answers only to this app's signature. Nothing is removed from the old app; it only stops
 * its own alerts, so nobody is told twice.
 */
object Handover {
    const val NONE = 0; const val WAITING = 1; const val DONE = 2
    private const val OLD = "bd.shad.sports"
    val state = mutableIntStateOf(NONE)

    private fun installed(ctx: Context) = runCatching { ctx.packageManager.getPackageInfo(OLD, 0) }.isSuccess

    /** Call off the main thread, after Store.init. */
    fun run(ctx: Context) {
        val p = ctx.getSharedPreferences("sports", Context.MODE_PRIVATE)
        if (!installed(ctx)) { state.intValue = NONE; return }
        if (p.getBoolean("moved_in", false)) { state.intValue = DONE; return }
        val uri = Uri.parse("content://$OLD.handover")
        val text = runCatching { ctx.contentResolver.call(uri, "get", null, null)?.getString("data") }
            .onFailure { Log.w("SYEDLIVE", "handover", it) }.getOrNull()
        if (text == null) { state.intValue = WAITING; return }
        val ok = runCatching {
            val o = JSONObject(text)
            val e = p.edit()
            for (k in listOf("a_start", "a_goals", "a_wkts", "a_result", "a_bar", "women_youth")) if (o.has(k)) e.putBoolean(k, o.getBoolean(k))
            // the old app's teams first, then any added here meanwhile
            val old = JSONArray(o.optString("favourites", "[]"))
            val here = JSONArray(p.getString("favourites", "[]"))
            val fresh = here.length() == 1 && here.optJSONObject(0)?.optString("name") == "Bangladesh"
            val seen = HashSet<String>()
            val all = JSONArray()
            for (a in if (fresh) listOf(old) else listOf(old, here)) for (i in 0 until a.length()) a.optJSONObject(i)?.let {
                if (seen.add(it.optString("sport") + ":" + it.optString("id"))) all.put(it)
            }
            e.putString("favourites", all.toString()).putBoolean("onboarded", true).putBoolean("moved_in", true)
            check(e.commit())
        }.onFailure { Log.w("SYEDLIVE", "handover", it) }.isSuccess
        if (!ok) { state.intValue = WAITING; return }
        // Only now, with everything saved here, the old app may go quiet.
        runCatching { ctx.contentResolver.call(uri, "done", null, null) }
        state.intValue = DONE
        android.os.Handler(android.os.Looper.getMainLooper()).post { Store.reload(ctx); Planner.plan(ctx) }
    }

    fun uninstall(act: Activity) {
        runCatching { act.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$OLD"))) }
    }
}
