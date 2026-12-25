package bd.shad.cam

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.StatFs
import android.util.Log
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Brings everything over from the old SYED Cam app (bd.shad.cam): settings with name, PIN and id (so phones that are paired
 * with it keep working), saved cameras, alerts and recordings. The two apps are signed with different keys, so the old app
 * (from its version 1.1) hands its data out through a small provider that answers only to this app's signature.
 * Files are copied, checked by size and never deleted in the old app; that copy goes when he uninstalls it himself.
 */
object Handover {
    private const val OLD = "bd.shad.cam"
    private val base = Uri.parse("content://$OLD.handover")
    /** What the note on the Phone cameras pages says; empty = no note. */
    var text by mutableStateOf(""); private set
    var done by mutableStateOf(false); private set
    /** true = the old app on this phone is too old to hand its data over */
    var old by mutableStateOf(false); private set
    @Volatile private var busy = false

    private fun installed(ctx: Context) = runCatching { ctx.packageManager.getPackageInfo(OLD, 0) }.isSuccess

    fun start(c: Context) {
        val ctx = c.applicationContext
        if (busy) return
        if (!installed(ctx)) { text = ""; return }
        busy = true
        Thread {
            try { run(ctx) } catch (e: Throwable) {
                Log.w("SyedCam", "handover", e)
                text = "Something stopped the move from SYED Cam. Nothing is lost there. Open this page again to go on."
            } finally { busy = false }
        }.start()
    }

    private fun run(ctx: Context) {
        val p = ctx.getSharedPreferences("handover", Context.MODE_PRIVATE)
        val raw = runCatching { ctx.contentResolver.call(base, "get", null, null)?.getString("data") }.getOrNull()
        if (raw == null) {
            text = "To bring your cameras and recordings here, SYED Cam needs its last version once."
            old = true
            return
        }
        old = false
        val o = JSONObject(raw)
        if (!p.getBoolean("settings", false)) {
            val e = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE).edit()
            val s = o.getJSONObject("prefs")
            for (k in s.keys()) {
                if (k == "lastBuildSeen") continue
                val v = s.getJSONArray(k)
                when (v.getString(0)) { "b" -> e.putBoolean(k, v.getBoolean(1)); "i" -> e.putInt(k, v.getInt(1)); "l" -> e.putLong(k, v.getLong(1)); "s" -> e.putString(k, v.getString(1)) }
            }
            check(e.commit())
            val cams = o.optJSONArray("cameras") ?: JSONArray()
            val have = Data.cams.map { it.id }.toSet()
            for (i in 0 until cams.length()) SavedCam.from(cams.getJSONObject(i)).let { if (it.id !in have) Data.saveCam(it) }
            check(p.edit().putBoolean("settings", true).commit())
            Prefs.reload(ctx)
            ViewerService.sync(ctx)
        }
        // Recordings and alert photos, one file at a time.
        val got = HashSet(p.getStringSet("files", emptySet()) ?: emptySet())
        val files = o.optJSONArray("files") ?: JSONArray()
        val todo = (0 until files.length()).map { files.getJSONObject(it) }.filter { it.getString("n") !in got }
        for ((i, f) in todo.withIndex()) {
            val n = f.getString("n"); val size = f.getLong("s")
            text = "Copying recordings from SYED Cam: ${i + 1} of ${todo.size}"
            val name = n.substringAfter('/')
            val dir = if (n.startsWith("clips/")) Clips.dir(ctx) else Data.eventsDir
            val to = File(dir, name)
            if (!(to.exists() && to.length() == size)) {
                if (StatFs(dir.path).availableBytes < size + (1500L shl 20)) {
                    text = "The phone is too full to copy ${todo.size - i} recordings from SYED Cam. They stay safe there. Free some space, then open this page again."
                    return
                }
                val tmp = File(dir, "$name.part")
                val ok = runCatching {
                    ctx.contentResolver.openInputStream(Uri.withAppendedPath(base, n))!!.use { a -> tmp.outputStream().use { a.copyTo(it, 256 * 1024) } }
                    tmp.length() == size && tmp.renameTo(to)
                }.getOrDefault(false)
                if (!ok) { tmp.delete(); text = "One recording could not be copied from SYED Cam. It stays safe there. Open this page again to go on."; return }
                to.setLastModified(f.optLong("t", System.currentTimeMillis()))
            }
            got += n
            p.edit().putStringSet("files", HashSet(got)).commit()
        }
        if (!p.getBoolean("events", false)) {
            Data.addOldEvents((o.optJSONArray("events") ?: JSONArray()).let { a -> (0 until a.length()).map { CamEvent.from(a.getJSONObject(it)) } })
            p.edit().putBoolean("events", true).commit()
        }
        done = true
        text = "Your cameras, settings and recordings from SYED Cam are here. You can uninstall the old app."
    }

    fun uninstall(act: Activity) { runCatching { act.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$OLD"))) } }
}

@Composable
fun HandoverNote() {
    if (Handover.text.isEmpty()) return
    val ctx = androidx.compose.ui.platform.LocalContext.current
    GlassCard(Modifier.padding(bottom = 12.dp)) {
        SmallNote(if (Handover.old) OldApp.state.ifEmpty { Handover.text } else Handover.text)
        if (Handover.old) { Spacer(Modifier.height(10.dp)); GhostButton("Update SYED Cam", { OldApp.get(ctx, "bd.shad.cam", "cam-build-") { Handover.start(it) } }) }
        if (Handover.done) { Spacer(Modifier.height(10.dp)); GhostButton("Uninstall SYED Cam", { (ctx as? Activity)?.let { Handover.uninstall(it) } }) }
    }
}
