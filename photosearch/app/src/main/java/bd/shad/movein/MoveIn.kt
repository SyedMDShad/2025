package bd.shad.movein

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/**
 * One old app that is now a part of this app.
 * [file] and [pref] say where its files (path inside its files folder) and settings go here; null = not needed.
 * [link] is for the apps that already share their data over the SyedPlus link: it fetches it and says if all of it is here.
 */
class Old(val id: String, val pkg: String, val tag: String, val name: String,
    val file: (String) -> String? = { "m/$id/$it" }, val pref: (String) -> String? = { "${id}_$it" },
    val out: (String) -> String? = { "m/$id/$it" },
    val link: ((Context) -> Boolean)? = null, val extra: (Context, Map<String, String>) -> Unit = { _, _ -> }, val after: (Context) -> Unit = {})

/** Brings the data of the old apps over before they are removed. Nothing in an old app is ever changed or deleted here. */
object MoveIn {
    var list: List<Old> = emptyList()
    private const val INDEX = "https://raw.githubusercontent.com/SyedMDShad/2025/store-index/index.json"
    private fun sp(ctx: Context) = ctx.getSharedPreferences("movein", 0)
    fun installed(ctx: Context, o: Old) = try { ctx.packageManager.getPackageInfo(o.pkg, 0); true } catch (_: Exception) { false }
    fun done(ctx: Context, o: Old) = sp(ctx).getString("mark_${o.id}", null) != null
    fun here(ctx: Context) = list.filter { installed(ctx, it) }
    /** old apps on this phone whose data is not here yet */
    fun waiting(ctx: Context) = here(ctx).filter { !done(ctx, it) }
    fun open(ctx: Context) { ctx.startActivity(Intent(ctx, MoveActivity::class.java)) }
    /** opens the page by itself while data waits, at most once in ten minutes */
    fun atStart(a: Activity) { if (waiting(a).isEmpty()) return
        val t = System.currentTimeMillis(); if (t - sp(a).getLong("asked", 0) < 600_000) return; sp(a).edit().putLong("asked", t).apply(); open(a) }

    /** null = the version of the old app on the phone can't hand its data over yet */
    fun mark(ctx: Context, o: Old): String? = try { ctx.contentResolver.call(Uri.parse("content://${o.pkg}.handover"), "mark", null, null)?.getString("mark") } catch (_: Exception) { null }

    /** the old app was used again after its data came over */
    fun newer(ctx: Context, o: Old): Boolean { if (o.link != null) return !o.link.invoke(ctx); val m = mark(ctx, o) ?: return false; return m != sp(ctx).getString("mark_${o.id}", null) }

    /** true when everything is here. Works in a side folder first, so a stop half way changes nothing. */
    @Synchronized fun bring(ctx: Context, o: Old): Boolean {
        if (o.link != null) { val ok = o.link.invoke(ctx); if (ok) { o.after(ctx); finish(ctx, o, "link") }; return ok }
        val m = mark(ctx, o) ?: return false
        val tmp = File(ctx.noBackupFilesDir, "movein/${o.id}"); tmp.deleteRecursively(); tmp.mkdirs()
        try {
            val prefs = HashMap<String, JSONObject>(); val extra = HashMap<String, String>(); val files = ArrayList<Pair<String, File>>(); var n = 0; var end = -1
            val s = ctx.contentResolver.openInputStream(Uri.parse("content://${o.pkg}.handover/all")) ?: return false
            ZipInputStream(s.buffered(1 shl 16)).use { z -> while (true) { val e = z.nextEntry ?: break; val name = e.name
                if (name == "end") { end = String(z.readBytes()).trim().toInt(); break }
                n++
                when { name.startsWith("p/") -> prefs[name.drop(2)] = JSONObject(String(z.readBytes()))
                    name.startsWith("k/") -> extra[name.drop(2)] = String(z.readBytes())
                    name.startsWith("f/") || name.startsWith("x/") -> { val f = File(tmp, "$n"); f.outputStream().use { z.copyTo(it, 1 shl 16) }; files += name to f } } } }
            if (end != n) return false
            for ((name, f) in files) {
                val to = (if (name.startsWith("f/")) o.file(name.drop(2))?.let { File(ctx.filesDir, it) } else o.out(name.drop(2))?.let { File(ctx.getExternalFilesDir(null) ?: return false, it) }) ?: continue
                to.parentFile?.mkdirs(); val side = File(to.path + ".movein"); f.copyTo(side, true); if (side.length() != f.length() || !side.renameTo(to)) return false
            }
            for ((name, j) in prefs) { val e = ctx.getSharedPreferences(o.pref(name) ?: continue, 0).edit()
                for (k in j.keys()) { val x = j.getJSONObject(k)
                    when (x.getString("t")) { "b" -> e.putBoolean(k, x.getBoolean("v")); "i" -> e.putInt(k, x.getInt("v")); "l" -> e.putLong(k, x.getString("v").toLong()); "f" -> e.putFloat(k, x.getDouble("v").toFloat())
                        "set" -> { val a = x.getJSONArray("v"); e.putStringSet(k, (0 until a.length()).map { a.getString(it) }.toHashSet()) }; else -> e.putString(k, x.getString("v")) } }
                if (!e.commit()) return false }
            o.extra(ctx, extra); o.after(ctx); finish(ctx, o, m)
            return true
        } catch (_: Exception) { return false } finally { tmp.deleteRecursively() }
    }
    private fun finish(ctx: Context, o: Old, m: String) { sp(ctx).edit().putString("mark_${o.id}", m).commit() }

    /** the last version of the old app, the one that can hand its data over */
    fun lastVersion(ctx: Context, o: Old, step: (Int) -> Unit): File? {
        val c0 = URL(INDEX).openConnection() as HttpURLConnection; c0.connectTimeout = 15000; c0.readTimeout = 30000
        val arr = JSONArray(c0.inputStream.bufferedReader().use { it.readText() })
        var best = -1L; var url = ""; var size = 0L
        for (i in 0 until arr.length()) { val r = arr.getJSONObject(i); val t = r.optString("tag_name"); if (!t.startsWith(o.tag)) continue; val v = t.removePrefix(o.tag).toLongOrNull() ?: continue
            val a = r.optJSONArray("assets") ?: continue; for (j in 0 until a.length()) { val x = a.getJSONObject(j); if (v > best && x.optString("name").endsWith(".apk")) { best = v; url = x.getString("browser_download_url"); size = x.optLong("size") } } }
        if (best < 0 || !url.startsWith("https://github.com/SyedMDShad/2025/")) return null
        val out = File(File(ctx.cacheDir, "apk").apply { mkdirs() }, "${o.id}-last.apk")
        val c = URL(url).openConnection() as HttpURLConnection; c.connectTimeout = 15000; c.readTimeout = 60000
        c.inputStream.use { s -> out.outputStream().use { w -> val b = ByteArray(1 shl 16); var got = 0L; var shown = -1; while (true) { val k = s.read(b); if (k < 0) break; w.write(b, 0, k); got += k
            val p = if (size > 0) (got * 100 / size).toInt() else 0; if (p != shown) { shown = p; step(p) } } } }
        val p = ctx.packageManager.getPackageArchiveInfo(out.path, 0)
        if ((size > 0 && out.length() != size) || p?.packageName != o.pkg) { out.delete(); return null }
        return out
    }
}

/** "Old apps": brings each old app's data over by itself, then offers to remove it. */
class MoveActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var box: LinearLayout
    private val say = HashMap<String, String>()
    private val stale = HashSet<String>()
    private var busy: String? = null
    private var dark = false
    private fun dp(x: Int) = (x * resources.displayMetrics.density).toInt()
    private fun label(s: String, size: Float, col: Int, bold: Boolean = false) = TextView(this).apply { text = s; textSize = size; setTextColor(col); if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.BOLD) }
    private val ink get() = if (dark) 0xFFF2F4FA.toInt() else 0xFF14181F.toInt()
    private val soft get() = if (dark) 0xFFA3ACC4.toInt() else 0xFF5B6474.toInt()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b); dark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(18), dp(18), dp(40)) }
        val sc = ScrollView(this).apply { setBackgroundColor(if (dark) 0xFF0D1118.toInt() else 0xFFF6F7F9.toInt()); addView(box); clipToPadding = false }
        sc.setOnApplyWindowInsetsListener { v, i -> @Suppress("DEPRECATION") v.setPadding(0, i.systemWindowInsetTop, 0, i.systemWindowInsetBottom); i }
        @Suppress("DEPRECATION") if (!dark) window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        window.statusBarColor = Color.TRANSPARENT; setContentView(sc)
    }
    override fun onResume() { super.onResume(); draw(); next() }

    /** brings over everything that can come without asking, one app after the other */
    private fun next() {
        if (busy != null) return
        val o = MoveIn.waiting(this).firstOrNull { it.id !in say }
        if (o == null) { check(); return }
        run(o, "Bringing the data over…") { val ok = MoveIn.bring(applicationContext, o); if (ok) null else if (o.link == null && MoveIn.mark(applicationContext, o) == null) "Needs its last version first, so it can hand its data over." else "The data did not come over yet. Try again." }
    }
    private fun check() { val a = applicationContext; Thread { val s = MoveIn.here(a).filter { MoveIn.done(a, it) && MoveIn.newer(a, it) }.map { it.id }; main.post { if (stale != s.toSet()) { stale.clear(); stale += s; draw() } } }.start() }
    private fun run(o: Old, text: String, work: () -> String?) {
        busy = o.id; say[o.id] = text; draw()
        Thread { val r = try { work() } catch (_: Throwable) { "Something went wrong. Try again." }; main.post { busy = null; if (r == null) say.remove(o.id) else say[o.id] = r; if (!isDestroyed) { draw(); next() } } }.start()
    }
    private fun update(o: Old) {
        if (!packageManager.canRequestPackageInstalls()) { startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))); return }
        busy = o.id; say[o.id] = "Downloading…"; draw()
        Thread { val f = try { MoveIn.lastVersion(applicationContext, o) { p -> main.post { say[o.id] = "Downloading… $p%"; draw() } } } catch (_: Exception) { null }
            main.post { busy = null
                if (f == null) say[o.id] = "Download failed. Check the internet and try again." else { say.remove(o.id)
                    startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(FileProvider.getUriForFile(this, "$packageName.files", f), "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
                draw() } }.start()
    }
    private fun button(s: String, main: Boolean, act: () -> Unit) = label(s, 14f, if (main) Color.WHITE else ink, true).apply {
        gravity = Gravity.CENTER; setPadding(dp(16), dp(11), dp(16), dp(11)); background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(if (main) 0xFF0F8F6B.toInt() else if (dark) 0xFF252C38.toInt() else 0xFFE6E9EE.toInt()) }
        setOnClickListener { act() }; layoutParams = LinearLayout.LayoutParams(-2, -2).apply { setMargins(0, dp(10), dp(8), 0) } }
    private fun draw() {
        box.removeAllViews()
        box.addView(label("Old apps", 26f, ink, true))
        val all = MoveIn.here(this)
        box.addView(label(if (all.isEmpty()) "Everything is in one app now. Nothing is left to do here." else "These apps are inside this app now. Your data comes over first. After that the old app can go.", 14f, soft).apply { setPadding(0, dp(6), 0, dp(14)) })
        for (o in all) {
            val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(14), dp(16), dp(14)); background = GradientDrawable().apply { cornerRadius = dp(20).toFloat(); setColor(if (dark) 0xFF171D27.toInt() else Color.WHITE) }
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 0, 0, dp(12)) } }
            val done = MoveIn.done(this, o); val old = o.id in stale
            card.addView(label(o.name, 17f, ink, true))
            card.addView(label(say[o.id] ?: if (old) "The old app was used again after its data came over." else if (done) "Your data is here." else "Waiting.", 13.5f, soft).apply { setPadding(0, dp(4), 0, 0) })
            val row = LinearLayout(this)
            if (busy != o.id) {
                if (done && old) row.addView(button("Bring it again", true) { run(o, "Bringing the data over…") { if (MoveIn.bring(applicationContext, o)) { main.post { stale.remove(o.id) }; null } else "The data did not come over yet. Try again." } })
                if (done) row.addView(button("Remove old app", !old) { @Suppress("DEPRECATION") startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${o.pkg}"))) })
                else if (say[o.id]?.startsWith("Needs") == true || say[o.id]?.startsWith("Download failed") == true) row.addView(button("Get the last version", true) { update(o) })
                else if (say[o.id] != null) row.addView(button("Try again", true) { say.remove(o.id); next() })
            }
            if (row.childCount > 0) card.addView(row); box.addView(card)
        }
        box.addView(button("Close", all.isEmpty()) { finish() })
    }
}
