package bd.shad.map

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * Is a newer app out? The small file app.json of the server, kept in files/news.json. Steps and the map run in two processes and both
 * read and write this file: it is always written whole and renamed. A look costs 1 KB and happens at most every 6 hours, only while a page is open.
 */
object Newer {
    private const val EVERY = 6 * 3600_000L
    private fun file(c: Context) = File(c.filesDir, "news.json")
    fun parse(o: JSONObject): AppRelease? = AppRelease(o.getInt("build"), o.getString("url"), o.getLong("size"), o.getString("sha256"), o.optString("notes").trim(), o.optString("name").ifEmpty { "1.0.${o.getInt("build")}" }).takeIf { it.build > BuildConfig.VERSION_CODE }
    fun keep(c: Context, text: String) { runCatching { val t = File(c.filesDir, "news.${android.os.Process.myPid()}.tmp"); t.writeText(text); t.renameTo(file(c)) } }
    /** the newer app, or null */
    fun read(c: Context): AppRelease? = runCatching { parse(JSONObject(file(c).readText())) }.getOrNull()
    /** asks the server when the last look is old, or at once with [now]; [done] gets false when it could not be reached */
    fun look(c: Context, now: Boolean, done: (Boolean) -> Unit) { val old = System.currentTimeMillis() - file(c).lastModified() !in 0 until EVERY; if (!now && !old) return; val app = c.applicationContext
        com.shad.syed.core.bg { val ok = runCatching { val s = Net.text(BuildConfig.UPDATES + "app.json"); parse(JSONObject(s)); keep(app, s) }.isSuccess; com.shad.syed.core.ui { done(ok) } } }
}
