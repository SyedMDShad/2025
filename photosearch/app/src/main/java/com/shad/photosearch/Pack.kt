package com.shad.photosearch

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/** The camera's looks, makeup and stickers. A part comes with the app; the rest is one file from our own place on GitHub, named by its exact commit. It is fetched once and stays through updates. */
object Pack {
    const val SIZE = 1145399L; private const val SUM = "bec3cb9d2388baa7d39698719981d15ba8e3cdda66f5478d82a890c0bfd6a629"; private const val FROM = "https://raw.githubusercontent.com/SyedMDShad/2025/282f8ca688abba3998efcf30d4ec31acef486ce6/photosearch/pack/camera-pack-1.zip"
    const val NONE = 0; const val COMING = 1; const val PAUSED = 2; const val READY = 3
    @Volatile var state = -1; private set; @Volatile var got = 0L; private set; /** what went wrong, in words for the owner */ @Volatile var bad = ""; private set
    val ears = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()
    private fun dir(c: Context) = File(c.filesDir, "m/camera/1"); private fun part(c: Context) = File(c.filesDir, "m/camera/pack.part")
    fun ready(c: Context): Boolean { if (state < 0) { state = if (File(dir(c), "stickers.json").isFile) READY else if (part(c).length() > 0) PAUSED else NONE; got = part(c).length() }; return state == READY }
    private fun tell() = ui { for (e in ears) e() }
    fun words(b: Long) = if (b >= 10_000_000) "${Math.round(b / 1e6)} MB" else "%.1f MB".format(java.util.Locale.ENGLISH, b / 1e6)

    /** the owner touched Download; it goes on when the page is left */
    @Synchronized fun start(c: Context) { val app = c.applicationContext; if (ready(app) || state == COMING) return
        if (Opt.bool("pack_wifi", false)) { val m = app.getSystemService(ConnectivityManager::class.java); if (m.getNetworkCapabilities(m.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) != true) { bad = "Waiting for Wi-Fi. Connect to it and touch Download again."; tell(); return } }
        bad = ""; state = COMING; tell(); Thread { val r = try { fetch(app); install(app); null } catch (e: Exception) { android.util.Log.w("SyedGallery", "pack", e); if (e is java.io.IOException) "The internet stopped. Touch Go on, it continues from there." else e.message }
            synchronized(this) { if (r == null) { state = READY; got = SIZE; clear() } else if (state == COMING) { state = if (part(app).length() > 0) PAUSED else NONE; got = part(app).length(); bad = r } }; tell() }.start() }
    @Synchronized fun pause() { if (state == COMING) { state = PAUSED; tell() } }
    @Synchronized fun cancel(c: Context) { if (state == READY) return; state = NONE; got = 0; bad = ""; part(c).delete(); tell() }
    @Synchronized fun remove(c: Context) { File(c.filesDir, "m/camera").deleteRecursively(); state = NONE; got = 0; bad = ""; clear(); tell() }
    private fun fetch(c: Context) { val f = part(c); f.parentFile!!.mkdirs(); if (f.length() > SIZE) f.delete(); if (f.parentFile!!.usableSpace < SIZE * 3 + (50L shl 20)) error("The phone is almost full")
        if (f.length() < SIZE) { val had = f.length(); val h = URL(FROM).openConnection() as HttpURLConnection; h.connectTimeout = 20_000; h.readTimeout = 30_000; if (had > 0) h.setRequestProperty("Range", "bytes=$had-")
            try { val code = h.responseCode; if (code != 200 && code != 206) error("The file could not be reached ($code). Try again later."); RandomAccessFile(f, "rw").use { o -> var n = if (code == 206) had else 0L; o.setLength(n); o.seek(n); val b = ByteArray(1 shl 15); var last = 0L
                h.inputStream.use { i -> while (true) { if (state != COMING) error("Paused"); val k = i.read(b); if (k < 0) break; o.write(b, 0, k); n += k; if (n > SIZE) { o.setLength(0); error("The file came in wrong. Try again.") }; got = n; val t = System.currentTimeMillis(); if (t - last > 150) { last = t; tell() } } } } } finally { h.disconnect() } }
        if (f.length() != SIZE) throw java.io.IOException("short"); if (sum(f) != SUM) { f.delete(); error("The file came in wrong. Try again.") } }
    private fun sum(f: File): String { val d = MessageDigest.getInstance("SHA-256"); f.inputStream().use { i -> val b = ByteArray(1 shl 16); while (true) { val k = i.read(b); if (k < 0) break; d.update(b, 0, k) } }; return d.digest().joinToString("") { "%02x".format(it) } }
    private fun install(c: Context) { val f = part(c); f.inputStream().use { unpack(it, dir(c)) }; f.delete() }
    /** everything first goes beside its place, then it is moved there in one step */
    internal fun unpack(i: InputStream, to: File) { val t = File(to.path + ".new"); t.deleteRecursively(); t.mkdirs(); ZipInputStream(i.buffered()).use { z -> while (true) { val e = z.nextEntry ?: break; if (!e.name.matches(Regex("(s/)?[a-z0-9-]+\\.(json|webp)"))) error("The file came in wrong. Try again."); val o = File(t, e.name); o.parentFile!!.mkdirs(); o.outputStream().use { z.copyTo(it) } } }; to.deleteRecursively(); if (!t.renameTo(to)) error("The pack could not be kept") }

    // ── what there is ──
    private var looks: List<Look3>? = null; private var makes: List<Make>? = null; private var stickers: List<Sticker>? = null; private var more: JSONObject? = null; private val small = android.util.LruCache<String, Bitmap>(160)
    @Synchronized private fun clear() { looks = null; makes = null; stickers = null }
    private fun own(c: Context, n: String) = c.assets.open("camera/$n").use { it.readBytes().toString(Charsets.UTF_8) }
    private fun <T> both(c: Context, n: String, read: (String, Boolean) -> List<T>): List<T> = read(own(c, n), true) + if (!ready(c)) emptyList() else try { read(File(dir(c), n).readText(), false) } catch (e: Exception) { android.util.Log.w("SyedGallery", "pack $n", e); emptyList() }
    @Synchronized fun looks(c: Context) = looks ?: both(c, "looks.json") { t, _ -> Look3.read(t) }.also { looks = it }
    @Synchronized fun makes(c: Context) = makes ?: both(c, "makeup.json") { t, o -> Make.read(t, o) }.also { makes = it }
    @Synchronized fun stickers(c: Context) = stickers ?: both(c, "stickers.json") { t, o -> Sticker.read(t, o) }.also { stickers = it }
    fun look(c: Context, n: String) = if (n.isEmpty()) null else looks(c).firstOrNull { it.name == n }
    fun sticker(c: Context, n: String) = if (n.isEmpty()) null else stickers(c).firstOrNull { it.name == n }
    @Synchronized private fun rest(c: Context) = more ?: JSONObject(own(c, "more.json")).also { more = it }
    /** names, and groups where there are any, of what is still to get */
    fun others(c: Context, kind: String): List<Pair<String, String>> { if (ready(c)) return emptyList(); val a = rest(c).getJSONArray(kind); return (0 until a.length()).map { i -> a.optJSONArray(i)?.let { it.getString(0) to it.getString(1) } ?: (a.getString(i) to "") } }
    fun count(c: Context, kind: String) = rest(c).getJSONArray(kind).length()
    fun slug(n: String) = n.lowercase().replace(' ', '-')
    /** a small drawn picture of a look (f), a makeup (m) or a sticker (s) */
    fun face(c: Context, kind: String, n: String): Bitmap? { val k = "$kind-${slug(n)}"; return small.get(k) ?: try { c.assets.open("camera/t/$k.webp").use { BitmapFactory.decodeStream(it) }?.also { small.put(k, it) } } catch (_: Exception) { null } }
    /** the drawing itself, not wider than [wide] times two */
    fun art(c: Context, s: Sticker, wide: Int): Bitmap? = try { val b = if (s.own) c.assets.open("camera/s/${s.file}").use { it.readBytes() } else File(dir(c), "s/${s.file}").readBytes(); val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeByteArray(b, 0, b.size, o); var k = 1; while (o.outWidth / (k * 2) >= wide) k *= 2; BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = k }) } catch (e: Exception) { android.util.Log.w("SyedGallery", "sticker", e); null }
}

/** What the camera pack holds, and getting or removing it. */
@SuppressLint("SetTextI18n")
class PackPage(private val a: Host) : Screen {
    override val title = "Camera pack"; override val tag = "pack"; private val box = vbox(a); override val view: View = scroll(a, box); private val foot = vbox(a); private var shown = -9; private var bar: ProgressBar? = null; private var part: android.widget.TextView? = null; private var say: android.widget.TextView? = null; private val ear: () -> Unit = { draw() }
    init { box.clipChildren = false; box.clipToPadding = false; val m = Ui.dp(a, 8)
        box.addView(Ui.card(a).apply { for (l in listOf(listOf("f" to "Lilac Mist", "f" to "Miami Pop", "f" to "Sakura", "f" to "Apricot"), listOf("s" to "Fox", "s" to "Rose band", "s" to "Crescent band", "s" to "Heart glasses"))) addView(LinearLayout(a).apply { for ((k, n) in l) addView(object : ImageView(a) { override fun onMeasure(w: Int, h: Int) = super.onMeasure(w, w) }.apply { scaleType = ImageView.ScaleType.CENTER_CROP; setImageBitmap(Pack.face(a, k, n)); rounded(this, 16); contentDescription = n }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(m / 2, m / 2, m / 2, m / 2) }) })
            addView(LinearLayout(a).apply { setPadding(0, m, 0, 0); for ((k, n) in listOf("looks" to "filters", "stickers" to "stickers", "makeup" to "makeup looks")) addView(vbox(a).apply { addView(Ui.label(a, "${Pack.count(a, k)}", 25f, Ui.text).apply { typeface = Ui.head; gravity = Gravity.CENTER }); addView(Ui.label(a, n, 13f, Ui.muted).apply { gravity = Gravity.CENTER }) }, LinearLayout.LayoutParams(0, -2, 1f)) }); addView(small(a, "All in one file")) })
        foot.clipChildren = false; foot.clipToPadding = false; box.addView(foot) }
    override fun start() { Pack.ready(a); Pack.ears += ear; shown = -9; draw() }
    override fun stop() { Pack.ears -= ear }
    private fun line(t: String) = Ui.label(a, t, 14f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, 0, 0, Ui.dp(a, 14)) }
    private fun draw() { val s = Pack.state; if (s != shown) { shown = s; foot.removeAllViews(); bar = null; part = null; say = null
            when (s) { Pack.READY -> foot.addView(Ui.card(a).apply { addView(hbox(a).apply { setPadding(0, 0, 0, Ui.dp(a, 12)); addView(FrameLayout(a).apply { background = Ui.roundBg(a, AppTheme.look?.good ?: 0xFF1D7F62.toInt(), 99, 0); addView(IconView(a, "check", Color.WHITE, 18), FrameLayout.LayoutParams(Ui.dp(a, 18), Ui.dp(a, 18), Gravity.CENTER)) }, LinearLayout.LayoutParams(Ui.dp(a, 34), Ui.dp(a, 34)).apply { marginEnd = Ui.dp(a, 12) }); addView(vbox(a).apply { addView(Ui.label(a, "On this phone", 17f, Ui.text, true).apply { typeface = Ui.head }); addView(Ui.label(a, Pack.words(Pack.SIZE), 13f, Ui.muted)) }) })
                    addView(line("Everything is ready in the camera, also without internet.")); addView(Ui.button(a, "Remove", false) { Sheet(a, "Remove the camera pack?", "It can be downloaded again.").apply { buttons("Remove", true) { Pack.remove(a); true } }.show() }, LinearLayout.LayoutParams(-1, -2)); addView(small(a, "What came with the app, and your photos, stay")) })
                Pack.COMING, Pack.PAUSED -> foot.addView(Ui.card(a).apply { addView(hbox(a).apply { addView(Ui.label(a, if (s == Pack.COMING) "Downloading" else "Paused", 18f, Ui.text, true).apply { typeface = Ui.head }, LinearLayout.LayoutParams(0, -2, 1f)); part = Ui.label(a, "", 16f, Ui.accent, true); addView(part) })
                    bar = ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000; progressTintList = android.content.res.ColorStateList.valueOf(Ui.accent) }; addView(bar, LinearLayout.LayoutParams(-1, Ui.dp(a, 10)).apply { setMargins(0, Ui.dp(a, 12), 0, Ui.dp(a, 10)) }); say = Ui.label(a, "", 13.5f, Ui.muted); addView(say)
                    addView(pair(a, "Cancel", if (s == Pack.COMING) "Pause" else "Go on", first = { Pack.cancel(a) }, second = { if (s == Pack.COMING) Pack.pause() else Pack.start(a) })) }).also { foot.addView(small(a, "You can leave this page. It goes on where it stopped if the internet drops.")) }
                else -> { foot.addView(Ui.card(a).apply { addView(Ui.label(a, Pack.words(Pack.SIZE), 19f, Ui.text, true).apply { typeface = Ui.head; setPadding(0, 0, 0, Ui.dp(a, 6)) }); addView(line("One time. After that it works without internet and stays when Gallery is updated.")); say = Ui.label(a, "", 13.5f, Ui.warn).apply { setPadding(0, 0, 0, Ui.dp(a, 10)) }; addView(say); addView(Ui.button(a, "Download") { Pack.start(a) }, LinearLayout.LayoutParams(-1, -2)) }); foot.addView(switchCard(a, "Only on Wi-Fi", Opt.bool("pack_wifi", false)) { Opt.set("pack_wifi", it) }) } } }
        val k = Pack.got * 1000 / Pack.SIZE; bar?.progress = k.toInt(); part?.text = "${k / 10}%"; say?.let { it.text = if (Pack.bad.isNotEmpty()) Pack.bad else if (s == Pack.NONE) "" else "${Pack.words(Pack.got)} of ${Pack.words(Pack.SIZE)}"; it.visibility = if (it.text.isEmpty()) View.GONE else View.VISIBLE } }
}
