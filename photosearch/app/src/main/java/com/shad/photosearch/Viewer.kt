package com.shad.photosearch

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.ExifInterface
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.OptIn
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.bumptech.glide.Glide
import com.bumptech.glide.signature.ObjectKey
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What the full screen page shows, handed over from the page before it. */
object Viewing { const val NORMAL = 0; const val BIN = 1; const val PRIVATE = 2; const val PRIVATE_BIN = 3; const val OUTSIDE = 4
    var list: List<Media> = emptyList(); var kind = NORMAL; /** the picture that was open last, so the grid can go there */ var last: Media? = null; /** start as a slideshow */ var show = false; /** from a locked place: closes as soon as that place locks again */ var secret = false; /** the list it came from, so that it can be made again */ var spot: String? = null; var big = false
    fun keep(m: Media) { val s = spot; if (s == null || kind != NORMAL || secret) forget() else Api.sp.edit().putString("view_was", "$s\n$big\n${m.id}").apply() }
    fun forget() = Api.sp.edit().remove("view_was").apply()
    fun kept() = Api.sp.getString("view_was", null)?.split("\n")?.takeIf { it.size == 3 }
    /** the list and the place in it; only once the pictures are loaded */
    fun bring(): Int { val (s, b, id) = kept() ?: return -1; if (Lib.album(s)?.locked == true) return -1; val l = Lib.ordered(s, b == "true"); val i = l.indexOfFirst { it.id.toString() == id }; if (i < 0) return -1; list = l; kind = NORMAL; secret = false; spot = s; big = b == "true"; return i } }

/** One picture or video in full size. Also opens what other apps hand over. */
@OptIn(UnstableApi::class)
class ViewerActivity : Host() {
    private var l = ArrayList<Media>(); private var kind = Viewing.NORMAL; private lateinit var pager: ViewPager2; private lateinit var top: LinearLayout; private lateinit var foot: LinearLayout; private lateinit var day: TextView; private lateinit var time: TextView; private var chrome = true
    private var player: ExoPlayer? = null; private var playing: Page? = null; private var slides = false; private var secret = false
    override fun home(): Screen = object : Screen { override val view = View(this@ViewerActivity) }
    override fun onCreate(b: Bundle?) { Api.init(this); restyle(this); super.onCreate(b)
        val out = intent.data
        if (out == null && Viewing.list.isEmpty() && Viewing.kept() != null) { setContentView(View(this).apply { background = back }); Lib.load(this) { if (!isDestroyed) { val i = Viewing.bring(); if (i < 0) { Viewing.forget(); finish() } else { intent.putExtra("index", i); recreate() } } }; return }
        if (out != null) { l = arrayListOf(outside(out)); kind = l[0].let { if (it.path.isNotEmpty() && it.id > 0) Viewing.NORMAL else Viewing.OUTSIDE } } else { l = ArrayList(Viewing.list); kind = Viewing.kind; secret = kind == Viewing.PRIVATE || kind == Viewing.PRIVATE_BIN || Viewing.secret }
        if (l.isEmpty()) { finish(); return }
        // a video from another app goes straight into the player
        if (out != null && l[0].video) { VideoActivity.open(this, l[0]); finish(); return }
        if (secret) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (android.os.Build.VERSION.SDK_INT >= 34) window.colorMode = android.content.pm.ActivityInfo.COLOR_MODE_HDR
        val box = FrameLayout(this).apply { background = back }; pager = ViewPager2(this).apply { adapter = Pages(); offscreenPageLimit = 1; setPageTransformer(androidx.viewpager2.widget.MarginPageTransformer(Ui.dp(this@ViewerActivity, 14))) }; box.addView(pager, FrameLayout.LayoutParams(-1, -1))
        fun shade(up: Boolean) = GradientDrawable(if (up) GradientDrawable.Orientation.TOP_BOTTOM else GradientDrawable.Orientation.BOTTOM_TOP, intArrayOf(0xB3000000.toInt(), 0x00000000))
        top = hbox(this).apply { background = shade(true) }; day = Ui.label(this, "", 16f, Color.WHITE, true); time = Ui.label(this, "", 12.5f, 0xFFDDDDDD.toInt()).apply { setPadding(0, Ui.dp(context, 3), 0, 0) }
        top.addView(btn("back", "Back") { finish() }); top.addView(vbox(this).apply { addView(day); addView(time) }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = Ui.dp(this@ViewerActivity, 10) }); scanBtn = btn("code", "Scan text and codes") { slides = false; scanPicture(this, now.uri) }; top.addView(scanBtn, LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46)).apply { marginEnd = Ui.dp(this@ViewerActivity, 8) }); if (kind == Viewing.NORMAL) top.addView(btn("info", "Details") { details() })
        livePill = hbox(this).apply { background = Ui.roundBg(context, 0x99000000.toInt(), 99, 0x44FFFFFF); val h = Ui.dp(context, 13); val q = Ui.dp(context, 9); setPadding(h, q, h, q); addView(IconView(context, "play", Color.WHITE, 15), LinearLayout.LayoutParams(Ui.dp(context, 15), Ui.dp(context, 15))); addView(Ui.label(context, "Live · best picture", 13f, Color.WHITE, true).apply { setPadding(Ui.dp(context, 8), 0, 0, 0) }); isFocusable = true; Ui.pressable(this); visibility = View.GONE; setOnClickListener { slides = false; LiveActivity.open(this@ViewerActivity, now, false) } }; liveBox = FrameLayout(this).apply { addView(livePill, FrameLayout.LayoutParams(-2, -2)) }; box.addView(liveBox, FrameLayout.LayoutParams(-2, -2, Gravity.TOP))
        foot = hbox(this).apply { background = shade(false) }; box.addView(top, FrameLayout.LayoutParams(-1, -2, Gravity.TOP)); box.addView(foot, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)); setContentView(box)
        WindowCompat.getInsetsController(window, box).apply { isAppearanceLightStatusBars = false; isAppearanceLightNavigationBars = false; systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE }
        ViewCompat.setOnApplyWindowInsetsListener(box) { _, w -> val s = w.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()); val q = Ui.dp(this, 10); top.setPadding(s.left + q, s.top + q, s.right + q, Ui.dp(this, 30)); foot.setPadding(s.left + q, Ui.dp(this, 34), s.right + q, s.bottom + q); footH = s.bottom + Ui.dp(this, 70); (liveBox.layoutParams as FrameLayout.LayoutParams).setMargins(s.left + q + Ui.dp(this, 4), s.top + Ui.dp(this, 74), 0, 0); liveBox.requestLayout(); w }
        val at = ((b?.getInt("index", -1) ?: -1).takeIf { it >= 0 } ?: intent.getIntExtra("index", 0)).coerceIn(0, l.size - 1); pager.setCurrentItem(at, false)
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() { override fun onPageSelected(i: Int) { stopVideo(); pager.post { if (!isDestroyed) { rested(i); update(); if (slides) next() } } } }); update()
        if (b == null && intent.getBooleanExtra("scan", false) && !now.video) pager.post { scanPicture(this, now.uri) }
        if (Viewing.show) { Viewing.show = false; slideshow() } }
    private val back = android.graphics.drawable.ColorDrawable(Color.BLACK)
    private var footH = 0; private lateinit var scanBtn: View; private lateinit var livePill: View; private lateinit var liveBox: FrameLayout
    private val liveKnown = HashMap<Long, Boolean>(); private val liveLine = java.util.concurrent.Executors.newSingleThreadExecutor(); private var liveTurn = 0
    /** looks quietly whether a picture has a moving part, once it has been open for a moment */
    private fun seekLive(m: Media) { val t = ++liveTurn; livePill.visibility = if (liveKnown[m.id] == true) View.VISIBLE else View.GONE; if (m.video || kind != Viewing.NORMAL || m.id in liveKnown || m.mime == "image/png" || m.mime == "image/gif") return
        livePill.postDelayed({ if (t == liveTurn && !isDestroyed) liveLine.execute { val y = Live.find(this, m) != null; ui { liveKnown[m.id] = y; if (y && t == liveTurn) livePill.visibility = View.VISIBLE } } }, 180) }
    /** a picture that was left while it was zoomed is whole again */
    private fun rested(i: Int) { val r = pager.getChildAt(0) as? RecyclerView ?: return; for (k in listOf(i - 1, i + 1)) (r.findViewHolderForAdapterPosition(k) as? Page)?.pic?.reset() }
    override fun onResume() { super.onResume(); if (secret && !Lock.openPrivate) { finish(); return }
        // its date or name may have been changed on a page above this one
        if (kind == Viewing.NORMAL && ::pager.isInitialized && l.isNotEmpty()) { val m = now; val x = Lib.byId(m.id); if (x != null && x !== m && (x.taken != m.taken || x.modified != m.modified)) { l[l.indexOf(m)] = x; pager.adapter!!.notifyItemChanged(pager.currentItem); update() } } }
    override fun leave() = finish()
    override fun onSaveInstanceState(o: Bundle) { super.onSaveInstanceState(o); if (::pager.isInitialized) o.putInt("index", pager.currentItem) }
    private fun btn(icon: String, about: String, act: () -> Unit) = FrameLayout(this).apply { val s = Ui.dp(context, 46); layoutParams = LinearLayout.LayoutParams(s, s); background = Ui.roundBg(context, 0x33FFFFFF, 99, 0x22FFFFFF); addView(IconView(context, icon, Color.WHITE, 22), FrameLayout.LayoutParams(Ui.dp(context, 22), Ui.dp(context, 22), Gravity.CENTER)); contentDescription = about; isFocusable = true; Ui.pressable(this); setOnClickListener { act() } }
    private fun act(icon: String, name: String, f: () -> Unit) = foot.addView(vbox(this).apply { gravity = Gravity.CENTER; minimumHeight = Ui.dp(context, 54); addView(IconView(context, icon, Color.WHITE, 23)); addView(Ui.label(context, name, 11f, Color.WHITE).apply { gravity = Gravity.CENTER; maxLines = 1; setPadding(0, Ui.dp(context, 5), 0, 0) }); isFocusable = true; Ui.pressable(this); setOnClickListener { slides = false; f() } }, LinearLayout.LayoutParams(0, -2, 1f))
    private val now get() = l[if (::pager.isInitialized) pager.currentItem.coerceIn(0, l.size - 1) else 0]
    private fun update() { if (l.isEmpty()) return; val m = now; Viewing.last = if (kind == Viewing.OUTSIDE) null else m; if (kind == Viewing.NORMAL && intent.data == null) Viewing.keep(m); day.text = if (m.taken > 0) SimpleDateFormat("d MMMM yyyy", Locale.ENGLISH).format(Date(m.taken)) else m.name; time.text = (if (m.taken > 0) SimpleDateFormat("EEEE, h:mm a", Locale.ENGLISH).format(Date(m.taken)) else "") + if (l.size > 1) "  ·  ${pager.currentItem + 1} of ${l.size}" else ""; foot.removeAllViews(); scanBtn.visibility = if (m.video) View.GONE else View.VISIBLE; seekLive(m)
        when (kind) {
            Viewing.BIN -> { act("restore", "Bring back") { Act.restore(this, listOf(m)) { gone(it, m) } }; act("trash", "Delete for good") { Act.ready(this) { Act.erase(this, listOf(m), false) { gone(it, m) } } } }
            Viewing.PRIVATE -> { act("send", "Share") { Act.share(this, listOf(m)) }; act("restore", "Unhide") { Act.unhide(this, listOf(m)) { gone(it, m) } }; act("trash", "Delete") { Sheet(this, "Move to the private bin?").apply { buttons("Move to bin", true) { Act.job(this@ViewerActivity, "Moving", 1, "in the private bin", { Safe.privateTrash(listOf(m), it) }) { gone(it, m) }; true } }.show() } }
            Viewing.PRIVATE_BIN -> act("trash", "Delete for good") { Act.erase(this, listOf(m), true) { gone(it, m) } }
            Viewing.OUTSIDE -> { act("send", "Send") { Arrive.send(this, m.uri, mime = m.mime) }; if (!m.video) act("edit", "Edit") { edit(m) } }
            else -> { act("send", "Share") { Act.share(this, listOf(m)) }; act(if (m.favorite) "hearton" else "heart", "Favorite") { Act.favorite(this, listOf(m)) { r -> if (r.done == 1) update() } }; act("edit", "Edit") { edit(m) }; act("trash", "Delete") { Act.trash(this, listOf(m)) { gone(it, m) } }; act("dots", "More") { more(m) } } } }
    private fun gone(r: Safe.Result, m: Media) { if (r.done == 0) return; val i = l.indexOf(m); if (i < 0) return; stopVideo(); l.removeAt(i); Viewing.last = null; if (l.isEmpty()) { finish(); return }; pager.adapter!!.notifyItemRemoved(i); pager.post { update() } }
    private fun edit(m: Media) = if (m.video) Sheet(this, "Edit this video").apply { row("cut", "Open in the video studio", "Cut, words, music, speed, colour") { StudioActivity.open(this@ViewerActivity, listOf(m.uri)) }; row("squeeze", "Make it smaller") { tool(m, Tools.COMPRESS) }; row("audio", "Take the sound out as a song") { tool(m, Tools.AUDIO) }; row("image", "Take a picture out of it") { LiveActivity.open(this@ViewerActivity, m, true) } }.show().let { }
        else PhotoEditor.open(this, m.uri)
    private fun tool(m: Media, t: Int) = startActivity(Intent(this, ToolActivity::class.java).putExtra("tool", t).putParcelableArrayListExtra("uris", arrayListOf<Uri>(m.uri)))
    /** everything for this picture, in three groups; a video has its own first group */
    private fun more(m: Media) = Sheet(this, m.name, Tools.size(m.size)).apply { val a = this@ViewerActivity; fun page(what: String): () -> Unit { return { PageActivity.open(a, what, m.uri) } }; val photo = Boxes.ink("Photo")
        if (m.video) part("Video", photo, Triple("cut", "Studio") { StudioActivity.open(a, listOf(m.uri)) }, Triple("smaller", "Make smaller") { tool(m, Tools.COMPRESS) }, Triple("audio", "Take the sound") { tool(m, Tools.AUDIO) }, Triple("image", "Take a picture") { LiveActivity.open(a, m, true) })
        else part("Picture", photo, Triple("edit", "Edit") { edit(m) }, Triple("erase", "Erase", page("erase")), Triple("level", "Straighten", page("straight")),
            Triple("twotimes", "Before, after") { Pick.one(a) { u -> PageActivity.open(a, "times", m.uri, u) } }, Triple("idcard", "ID page", page("card")), Triple("image", "Set as") { setAs(m) }, Triple("print", "Print") { Paperwork.picture(a, m.uri) })
        part("File", Boxes.ink("Audio"), Triple("moveto", "Move or copy") { Sheet(a, "Move or copy").apply { row("moveto", "Move to an album") { Act.put(a, listOf(m), true) { gone(it, m) } }; row("clone", "Copy to an album") { Act.put(a, listOf(m), false) { } } }.show() },
            Triple("rename", "Rename") { Act.rename(a, m) { (Lib.byId(m.id) ?: Lib.byPath(File(File(m.path).parentFile, it).path))?.let { x -> val i = l.indexOf(m); if (i >= 0) { l[i] = x; update() } } } }, Triple("lock", "Hide") { Act.hide(a, listOf(m)) { gone(it, m) } }, Triple("calendar", "Fix date") { Act.ready(a) { PageActivity.open(a, "dates", m.uri) } })
        part("Send", Ui.accent, listOf(Sheet.Do("playring", "Slideshow") { slideshow() }, Sheet.Do("cloud", "Google Photos") { Act.toGoogle(a, listOf(m)) }, Sheet.Do("upload", "Drive") { Drive.media(a, listOf(m)) },
            Sheet.Do("share", "Other apps") { try { startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW).setDataAndType(m.uri, m.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null).putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(android.content.ComponentName(a, ViewerActivity::class.java)))) } catch (_: Exception) { toast("No app can open it") } },
            Sheet.Do("secure", SendOut.SECURE, SendOut.SAMSUNG) { Act.secure(a, listOf(m)) })) }.show().let { }
    private fun setAs(m: Media) = Sheet(this, "Set as").apply { val a = this@ViewerActivity; for ((i, s) in listOf("Home screen", "Lock screen", "Both").withIndex()) row(listOf("home", "lock", "phone")[i], s) { bg { val ok = Walls.put(a, m.uri, i); ui { a.toast(if (ok) "The wallpaper is set" else "That did not work") } } }; row("image", "Profile picture") { Act.setAs(a, m) } }.show().let { }
    private fun details() { val m = now; bg { val x = ArrayList<Pair<String, String>>(); x += "Name" to m.name; x += "Album" to (m.folder.ifEmpty { m.album }); x += "Size" to Tools.size(m.size) + if (m.width > 0) "  ·  ${m.width} × ${m.height}" else ""; if (m.video) x += "Length" to Media.clock(m.duration)
            if (!m.video) try { contentResolver.openInputStream(m.uri)?.use { val e = ExifInterface(it); fun g(k: String, n: String, f: (String) -> String = { s -> s }) = e.getAttribute(k)?.takeIf { s -> s.isNotBlank() }?.let { s -> x += n to f(s) }
                g(ExifInterface.TAG_MODEL, "Camera"); g(ExifInterface.TAG_F_NUMBER, "Aperture") { s -> "f/$s" }; g(ExifInterface.TAG_EXPOSURE_TIME, "Shutter") { s -> s.toDoubleOrNull()?.let { t -> if (t > 0 && t < 1) "1/${Math.round(1 / t)} s" else "$t s" } ?: s }; g(ExifInterface.TAG_ISO_SPEED_RATINGS, "ISO"); g(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, "Focal length") { s -> "$s mm" } } } catch (_: Exception) { }
            val words = try { Db.get(this).textOf(m.uri.toString()) } catch (_: Exception) { "" }
            ui { if (isFinishing) return@ui; val s = Sheet(this, "Details"); for ((k, v) in x) s.box.addView(Ui.row(this, k, v)); if (words.isNotEmpty()) { s.box.addView(hbox(this).apply { setPadding(0, Ui.dp(context, 16), 0, Ui.dp(context, 8)); addView(Ui.label(context, "Text in this photo", 16f, Ui.text, true), LinearLayout.LayoutParams(0, -2, 1f)); addView(Ui.chip(context, "Copy", false) { getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("text", words)); toast("Copied") }) }); s.box.addView(Ui.label(this, words, 14f, Ui.muted).apply { setTextIsSelectable(true); setLineSpacing(0f, 1.2f) }) }; s.show() } } }

    private fun outside(u: Uri): Media { val t = intent.type ?: contentResolver.getType(u) ?: ""; var m = Media().apply { uri = u; mime = t.ifEmpty { "image/*" }; video = t.startsWith("video"); name = "Picture"; id = -1 }
        // one of the phone's own pictures: then everything can be done with it
        if (u.authority == "media") try { val id = android.content.ContentUris.parseId(u); Lib.byId(id)?.let { return it }; contentResolver.query(u, arrayOf("_data", "_display_name", "_size", "datetaken", "date_modified", "relative_path", "is_favorite", "width", "height", "duration", "mime_type"), null, null, null)?.use { c -> if (c.moveToFirst()) { m.id = id; m.path = c.getString(0) ?: ""; m.name = c.getString(1) ?: ""; m.size = c.getLong(2); m.modified = c.getLong(4); m.taken = c.getLong(3).takeIf { it > 0 } ?: m.modified * 1000; m.folder = c.getString(5) ?: ""; m.favorite = c.getInt(6) == 1; m.width = c.getInt(7); m.height = c.getInt(8); m.duration = c.getLong(9); m.mime = c.getString(10) ?: m.mime; m.video = m.mime.startsWith("video")
            m.uri = android.content.ContentUris.withAppendedId(if (m.video) android.provider.MediaStore.Video.Media.getContentUri("external") else android.provider.MediaStore.Images.Media.getContentUri("external"), id) } } } catch (_: Exception) { }
        else try { contentResolver.query(u, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) m.name = it.getString(0) ?: m.name } } catch (_: Exception) { }
        return m }

    // ── slideshow ──
    private val turn = Runnable { if (slides && l.isNotEmpty()) { val i = pager.currentItem; pager.setCurrentItem(if (i + 1 < l.size) i + 1 else 0, i + 1 < l.size); if (l.size == 1) slides = false } }
    private fun next() { mainHandler.removeCallbacks(turn); if (now.video) pager.post { (holder())?.start() } else mainHandler.postDelayed(turn, Api.sp.getInt("slide", 4) * 1000L) }
    private fun slideshow() { slides = true; bars(false); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); next() }
    private fun bars(on: Boolean) { chrome = on; for (v in listOf(top, foot, liveBox)) { v.animate().alpha(if (on) 1f else 0f).setDuration(150).withEndAction { v.visibility = if (chrome) View.VISIBLE else View.GONE }.start(); if (on) v.visibility = View.VISIBLE }; WindowCompat.getInsetsController(window, window.decorView).apply { if (on) show(WindowInsetsCompat.Type.systemBars()) else hide(WindowInsetsCompat.Type.systemBars()) }; if (on) { slides = false; if (playing == null) window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) } }

    // ── pages ──
    private fun holder() = ((pager.getChildAt(0) as? RecyclerView)?.findViewHolderForAdapterPosition(pager.currentItem) as? Page)
    private fun stopVideo() { playing?.leave(); playing = null; player?.release(); player = null; if (!slides) window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    /** closed by the owner: nothing to come back to, but the page behind stands at this picture */
    override fun finish() { if (l.isNotEmpty() && intent.data == null && kind == Viewing.NORMAL) { Viewing.forget(); if (!secret && Viewing.spot == Api.sp.getString("at_filter", "")) Api.sp.edit().putLong("at_id", now.id).putInt("at_top", 0).apply() }; super.finish() }
    override fun onPause() { super.onPause(); player?.pause(); slides = false }
    override fun onDestroy() { super.onDestroy(); mainHandler.removeCallbacks(turn); liveLine.shutdown(); player?.release(); player = null }

    private inner class Page(val box: FrameLayout) : RecyclerView.ViewHolder(box) {
        val pic = ZoomView(this@ViewerActivity); private val play = btn("play", "Play") { start() }; private var video: PlayerView? = null; private var m: Media? = null
        init { box.addView(pic, FrameLayout.LayoutParams(-1, -1)); val s = Ui.dp(box.context, 74); play.background = Ui.roundBg(box.context, 0x80000000.toInt(), 99, 0x66FFFFFF); box.addView(play, FrameLayout.LayoutParams(s, s, Gravity.CENTER)); pic.setActions({ bars(!chrome) }, { finish() }); pic.drag = java.util.function.Consumer { t -> back.alpha = (255 * (1 - t)).toInt(); val k = if (chrome) 1 - minOf(1f, t * 3) else 0f; top.alpha = k; foot.alpha = k; liveBox.alpha = k } }
        fun bind(x: Media) { leave(); m = x; pic.contentDescription = x.name; play.visibility = if (x.video) View.VISIBLE else View.GONE
            Glide.with(pic).load(x.full()).signature(x.key() as ObjectKey).override(3600, 3600).fitCenter().thumbnail(Glide.with(pic).load(x.thumb()).signature(x.key() as ObjectKey).override(512, 512).fitCenter()).into(pic) }
        @SuppressLint("ClickableViewAccessibility")
        fun start() { val x = m ?: return; if (!x.video) return; stopVideo(); if (!slides) { VideoActivity.open(this@ViewerActivity, x, secret); return }; val p = ExoPlayer.Builder(this@ViewerActivity).setHandleAudioBecomingNoisy(true).setAudioAttributes(androidx.media3.common.AudioAttributes.Builder().setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MOVIE).setUsage(androidx.media3.common.C.USAGE_MEDIA).build(), true).setSeekBackIncrementMs(10_000).setSeekForwardIncrementMs(10_000).build(); player = p; playing = this
            val v = PlayerView(this@ViewerActivity).apply { this.player = p; setShowNextButton(false); setShowPreviousButton(false); controllerShowTimeoutMs = 2500; setBackgroundColor(Color.BLACK); setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { s -> if (!slides && playing === this@Page) { val on = s == View.VISIBLE; if (on != chrome) bars(on) } }) }; video = v
            v.findViewById<View>(androidx.media3.ui.R.id.exo_bottom_bar)?.let { (it.parent as? View)?.setPadding(0, 0, 0, footH) }
            box.addView(v, FrameLayout.LayoutParams(-1, -1)); play.visibility = View.GONE; p.setMediaItem(MediaItem.fromUri(x.uri)); p.repeatMode = if (Opt.bool("loop", false) && !slides) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF; p.prepare(); p.play(); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); if (!slides) bars(false)
            p.addListener(object : Player.Listener { override fun onPlaybackStateChanged(s: Int) { if (s == Player.STATE_ENDED) { if (slides) turn.run() else { p.pause(); p.seekTo(0); bars(true) } } }
                override fun onPlayerError(e: androidx.media3.common.PlaybackException) { toast("This video cannot be played here"); if (slides) turn.run() } }) }
        fun leave() { video?.let { it.player = null; box.removeView(it) }; video = null; play.visibility = if (m?.video == true) View.VISIBLE else View.GONE }
    }
    private inner class Pages : RecyclerView.Adapter<Page>() { override fun getItemCount() = l.size; override fun onCreateViewHolder(p: ViewGroup, t: Int) = Page(FrameLayout(this@ViewerActivity).apply { layoutParams = RecyclerView.LayoutParams(-1, -1) }); override fun onBindViewHolder(h: Page, i: Int) = h.bind(l[i])
        override fun onViewRecycled(h: Page) { h.leave(); if (!isDestroyed) Glide.with(h.pic).clear(h.pic) } }
}

/** Choosing pictures for the tools of this app, or for another app that asks for one. */
class PickActivity : Host(), Chooser {
    companion object { /** the choice for a page of this app: any number, more than Android can carry from page to page */ @Volatile var many: List<Media>? = null }
    private var limit = 1; private var mime = "*/*"; private lateinit var list: P; override val choosing get() = limit != 1
    override fun home(): Screen { limit = if (intent.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false)) intent.getIntExtra("max", 0) else 1; mime = intent.type ?: "*/*"; list = P(); return list }
    override fun onCreate(b: Bundle?) { Api.init(this); restyle(this); if (callingPackage != packageName) intent.removeExtra("album"); super.onCreate(b); if (!Lib.allowed(this)) askPerms(android.Manifest.permission.READ_MEDIA_IMAGES, android.Manifest.permission.READ_MEDIA_VIDEO) { Lib.load(this, true) } else Lib.load(this) }
    private fun give(l: List<Media>) { if (l.isEmpty()) { toast("Choose a picture first"); return }; if (intent.getBooleanExtra("inside", false) && callingPackage == packageName) { many = l; setResult(Activity.RESULT_OK); finish(); return }; val i = Intent().addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); i.data = l[0].uri; if (l.size > 1) i.clipData = ClipData.newRawUri("", l[0].uri).apply { for (m in l.drop(1)) addItem(ClipData.Item(m.uri)) }; setResult(Activity.RESULT_OK, i); finish() }
    private inner class P : Screen { val box = vbox(this@PickActivity); override val view: View = box; override val title = if (limit == 1) "Choose one" else "Choose"; private var album = intent.getStringExtra("album") ?: "all"; private var big = false; private val chip = hbox(this@PickActivity)
        val grid: Grid = Grid(this@PickActivity, false) { l, i, _ -> give(listOf(l[i])) }; private val ear: () -> Unit = { draw() }
        init { grid.limit = limit; grid.canChoose = limit != 1; if (limit != 1) { grid.choose(true); grid.onChoose = { headline(title, if (grid.chosen.isEmpty()) "Touch the ones you want" else "${grid.chosen.size} chosen") } }
            val m = Ui.dp(this@PickActivity, 14); box.addView(chip, LinearLayout.LayoutParams(-1, -2).apply { setMargins(m, 0, m, Ui.dp(this@PickActivity, 6)) }); box.addView(grid, LinearLayout.LayoutParams(-1, 0, 1f)) }
        fun draw() { val k = Lib.album(album) ?: Lib.album("all")!!; val pics = mime.startsWith("image"); val vids = mime.startsWith("video"); grid.set(k.items.filter { if (pics) !it.video else if (vids) it.video else true }.let { x -> if (big) x.sortedByDescending { it.size } else x }, if (Lib.ready) "Nothing here" else "Looking for your pictures…"); chip.removeAllViews()
            chip.addView(Ui.chip(this@PickActivity, k.name + "  ⌄", true) { Sheet(this@PickActivity, "Albums").apply { row("image", "All photos") { album = "all"; draw() }; row("heart", "Favorites") { album = "favorites"; draw() }; for (x in Lib.albums) if (!x.locked) row("folder", x.name, x.items.size.toString()) { album = x.key; draw() } }.show() }); chip.addView(Ui.chip(this@PickActivity, "Biggest", big) { big = !big; draw() }) }
        override fun head(box: LinearLayout) { box.addView(IconBtn(this@PickActivity, "close", "Cancel") { setResult(RESULT_CANCELED); finish() }); if (limit != 1) box.addView(IconBtn(this@PickActivity, "check", "Done", Ui.accent) { give(grid.chosen.toList()) }) }
        override fun start() { Lib.listen(ear); draw() }; override fun stop() = Lib.unlisten(ear) }
}
