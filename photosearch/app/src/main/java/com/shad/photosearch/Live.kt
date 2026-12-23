package com.shad.photosearch

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.util.concurrent.Executors

/**
 * The short film inside or beside a picture: Samsung and Google motion photos, and Live Photos that came from an iPhone as two files.
 * Only reads; the picture itself is never changed.
 */
object Live {
    /** [file] null = the film lies inside the picture, from [at], [size] bytes long */
    class Film(val uri: Uri, val file: File?, val at: Long, val size: Long)

    fun find(c: Context, m: Media): Film? { if (m.video) return null
        try { c.contentResolver.openFileDescriptor(m.uri, "r")?.use { fd -> FileInputStream(fd.fileDescriptor).channel.let { ch -> inside(ch)?.let { return Film(m.uri, null, it.first, it.second) } } } } catch (_: Exception) { }
        return beside(m) }

    /** IMG_1234.HEIC and IMG_1234.MOV in one folder */
    private fun beside(m: Media): Film? { if (m.path.isEmpty()) return null; val p = File(m.path); val base = p.nameWithoutExtension; val dir = p.parentFile ?: return null
        for (e in listOf("MOV", "mov", "Mov")) { val f = File(dir, "$base.$e"); if (!f.isFile || f.length() < 1000) continue
            val ms = try { val r = MediaMetadataRetriever(); try { r.setDataSource(f.path); r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0 } finally { r.release() } } catch (_: Exception) { 0L }
            if (ms in 1..6500) return Film(Uri.fromFile(f), f, 0, f.length()) }
        return null }

    fun inside(ch: FileChannel): Pair<Long, Long>? { val n = ch.size(); if (n < 64) return null; val head = read(ch, 0, 16) ?: return null
        val heif = String(head.array(), 4, 4, Charsets.ISO_8859_1) == "ftyp"
        (if (heif) box(ch, n) else null)?.let { return it }; samsung(ch, n)?.let { return it }; if (!heif) google(ch, n)?.let { return it }; return null }
    private fun read(ch: FileChannel, at: Long, n: Int): ByteBuffer? { if (at < 0 || at + n > ch.size()) return null; val b = ByteBuffer.allocate(n); var p = at; while (b.hasRemaining()) { val k = ch.read(b, p); if (k < 0) return null; p += k }; b.flip(); return b }
    /** a film begins with its own "ftyp" */
    private fun film(ch: FileChannel, at: Long, size: Long): Pair<Long, Long>? { if (at <= 0 || size < 1000 || at + size > ch.size()) return null; val b = read(ch, at, 8) ?: return null; return if (String(b.array(), 4, 4, Charsets.ISO_8859_1) == "ftyp") at to size else null }
    /** HEIC: one of the outer boxes is called mpvd */
    private fun box(ch: FileChannel, n: Long): Pair<Long, Long>? { var p = 0L; var k = 0; while (p + 16 <= n && k++ < 64) { val b = read(ch, p, 16) ?: return null; var len = b.getInt(0).toLong() and 0xFFFFFFFFL; val name = String(b.array(), 4, 4, Charsets.ISO_8859_1); var h = 8; if (len == 1L) { len = b.getLong(8); h = 16 } else if (len == 0L) len = n - p
            if (len < h || p + len > n) return null; if (name == "mpvd") return film(ch, p + h, len - h); p += len }
        return null }
    /** Samsung writes a list of its own parts at the end of the file */
    private fun samsung(ch: FileChannel, n: Long): Pair<Long, Long>? { val t = read(ch, n - 8, 8) ?: return null; if (String(t.array(), 4, 4, Charsets.ISO_8859_1) != "SEFT") return null; val len = t.order(ByteOrder.LITTLE_ENDIAN).getInt(0); if (len !in 12..200_000) return null
        val from = n - 8 - len; val b = read(ch, from, len)?.order(ByteOrder.LITTLE_ENDIAN) ?: return null; if (String(b.array(), 0, 4, Charsets.ISO_8859_1) != "SEFH") return null; val count = b.getInt(8); if (count !in 0..(len - 12) / 12) return null
        for (i in 0 until count) { val q = 12 + i * 12; val off = b.getInt(q + 4).toLong() and 0xFFFFFFFFL; val size = b.getInt(q + 8).toLong() and 0xFFFFFFFFL; val s = from - off; val h = read(ch, s, 8)?.order(ByteOrder.LITTLE_ENDIAN) ?: continue; val nl = h.getInt(4); if (nl !in 1..64) continue
            val name = String((read(ch, s + 8, nl) ?: continue).array(), Charsets.ISO_8859_1); if (name == "MotionPhoto_Data") film(ch, s + 8 + nl, size - 8 - nl)?.let { return it } }
        return null }
    /** Google: the notes in the first part of the file say how long the film at the end is */
    private fun google(ch: FileChannel, n: Long): Pair<Long, Long>? { val t = String((read(ch, 0, minOf(n, 400_000L).toInt()) ?: return null).array(), Charsets.ISO_8859_1); if (!t.contains("MotionPhoto") && !t.contains("MicroVideo")) return null
        Regex("MicroVideoOffset(?:=\"|>)(\\d+)").find(t)?.let { val k = it.groupValues[1].toLong(); film(ch, n - k, k)?.let { f -> return f } }
        val i = t.indexOf("\"MotionPhoto\""); if (i > 0) { val a = t.lastIndexOf('<', i); val z = t.indexOf('>', i); if (a >= 0 && z > a) Regex("Length=\"(\\d+)\"").find(t.substring(a, z))?.let { val k = it.groupValues[1].toLong(); film(ch, n - k, k)?.let { f -> return f } } }
        return null }

    /** how clear a small picture is; a shaken one has few hard edges */
    fun sharp(b: Bitmap): Double { val w = b.width; val h = b.height; if (w < 3 || h < 3) return 0.0; val p = IntArray(w * h); b.getPixels(p, 0, w, 0, 0, w, h); for (i in p.indices) { val c = p[i]; p[i] = (((c shr 16) and 255) * 3 + ((c shr 8) and 255) * 6 + (c and 255)) / 10 }
        var s = 0.0; var q = 0.0; for (y in 1 until h - 1) for (x in 1 until w - 1) { val i = y * w + x; val l = (4 * p[i] - p[i - 1] - p[i + 1] - p[i - w] - p[i + w]).toDouble(); s += l; q += l * l }; val k = ((w - 2) * (h - 2)).toDouble(); return q / k - (s / k) * (s / k) }
}

/** Every moment of a Live Photo or a video; the chosen one is saved as a new picture. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class LiveActivity : Host() {
    private lateinit var src: Uri; private var film: Live.Film? = null; private var isVideo = false; private var still: Bitmap? = null; private var name = "Picture"
    private lateinit var big: ImageView; private lateinit var stageBox: FrameLayout; private lateinit var strip: RecyclerView; private lateinit var foot: LinearLayout; private lateinit var say: android.widget.TextView; private var player: ExoPlayer? = null; private var playView: PlayerView? = null
    private val line = Executors.newSingleThreadExecutor(); private var ret: MediaMetadataRetriever? = null; private var fd: ParcelFileDescriptor? = null; private var length = 0L; private var times = LongArray(0); private var thumbs = arrayOfNulls<Bitmap>(0); private var best = -1
    /** -1 = the photo as it was taken; else the time in the film, in millionths of a second */
    private var at = -1L; private var turn = 0; private var ready = false; private var saving = false
    override fun home(): Screen = object : Screen { override val title = "Best picture"; override val view = vbox(this@LiveActivity).apply { stageBox = FrameLayout(context); big = ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_CENTER }; val m = Ui.dp(context, 12); stageBox.addView(big, FrameLayout.LayoutParams(-1, -1).apply { setMargins(m, 0, m, 0) }); addView(stageBox, LinearLayout.LayoutParams(-1, 0, 1f)); foot = vbox(context); addView(foot, LinearLayout.LayoutParams(-1, -2)) }
        override fun head(box: LinearLayout) { if (ready) { box.addView(NamedBtn(this@LiveActivity, "play", "Play") { play() }); if (!isVideo) box.addView(NamedBtn(this@LiveActivity, "video", "Save video") { keepFilm() }); box.addView(NamedBtn(this@LiveActivity, "check", "Save", Ui.accent) { save() }) } } }
    override fun insets() { foot.setPadding(0, 0, 0, bottomInset + Ui.dp(this, 10)) }
    override fun onCreate(b: Bundle?) { Api.init(this); restyle(this); super.onCreate(b); src = intent.data ?: run { finish(); return }; isVideo = intent.getBooleanExtra("video", false); name = intent.getStringExtra("name") ?: "Picture"
        big.scaleType = ImageView.ScaleType.FIT_CENTER; say = Ui.label(this, "Opening…", 14f, Ui.muted).apply { gravity = Gravity.CENTER }; stageBox.addView(say, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER)); val m = Media().apply { uri = src; path = intent.getStringExtra("path") ?: ""; video = false }
        line.execute { val ok = try { val f = if (isVideo) Live.Film(src, null, 0, 0) else Live.find(this, m); film = f
                if (f == null) false else { val r = MediaMetadataRetriever(); ret = r; if (f.file != null) r.setDataSource(f.file.path) else if (isVideo) r.setDataSource(this, src) else { val d = contentResolver.openFileDescriptor(f.uri, "r")!!; fd = d; r.setDataSource(d.fileDescriptor, f.at, f.size) }
                    length = (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0) * 1000; if (!isVideo) still = Tools.load(this, src, 2200); length > 0 } } catch (x: Throwable) { android.util.Log.w("Gallery", "live", x); false }
            ui { if (isDestroyed) return@ui; if (!ok) { toast("No moving part could be opened here"); finish() } else begin() } } }
    private fun begin() { say.visibility = View.GONE; ready = true; headline(); val n = if (isVideo) (length / 1_000_000).toInt().coerceIn(12, 48) else (length / 100_000).toInt().coerceIn(6, 30); times = LongArray(n) { (length - 40_000).coerceAtLeast(1) * it / (n - 1) }; thumbs = arrayOfNulls(n)
        strip = RecyclerView(this).apply { layoutManager = LinearLayoutManager(context, RecyclerView.HORIZONTAL, false); adapter = ad; itemAnimator = null; val q = Ui.dp(context, 12); setPadding(q, q, q, 0); clipToPadding = false }
        foot.addView(strip, LinearLayout.LayoutParams(-1, Ui.dp(this, 112))); foot.addView(hbox(this).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(context, 6), 0, 0); addView(Ui.chip(context, "‹  A little back", false) { step(-33_000) }); addView(Ui.chip(context, "A little on  ›", false) { step(33_000) }.apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = 0 }) })
        if (isVideo) pick(times[n / 3]) else { big.setImageBitmap(still) }
        val z = Ui.dp(this, 76)
        line.execute { var top = 0.0; var bi = -1; for (i in times.indices) { if (isDestroyed) return@execute; val b = frame(times[i], 400) ?: continue; val s = Live.sharp(b); if (s > top * 1.02) { top = s; bi = i }; val k = minOf(b.width, b.height); thumbs[i] = Bitmap.createScaledBitmap(Bitmap.createBitmap(b, (b.width - k) / 2, (b.height - k) / 2, k, k), z, z, true); ui { ad.notifyItemChanged(i + shift) } }
            ui { if (bi >= 0 && !isDestroyed) { best = bi; ad.notifyItemChanged(bi + shift); if (at < 0 && !isVideo) toast("The clearest moment has a mark") } } } }
    private val shift get() = if (isVideo) 0 else 1
    private fun frame(t: Long, max: Int): Bitmap? = try { ret?.let { r -> if (max > 0) r.getScaledFrameAtTime(t, MediaMetadataRetriever.OPTION_CLOSEST, max, max) else r.getFrameAtTime(t, MediaMetadataRetriever.OPTION_CLOSEST) } } catch (_: Throwable) { null }
    private fun step(d: Long) = pick(((if (at < 0) times.getOrElse(best.coerceAtLeast(0)) { 0 } else at) + d).coerceIn(0, length))
    private fun pick(t: Long) { stopPlay(); at = t; val k = ++turn; if (::strip.isInitialized) ad.notifyDataSetChanged(); if (t < 0) { big.setImageBitmap(still); return }
        // the newest wish goes before the small pictures that are still being made
        fast.execute { if (k != turn) return@execute; val b = big(t); ui { if (k == turn && b != null && !isDestroyed) big.setImageBitmap(b) } } }
    private val fast = Executors.newSingleThreadExecutor(); private var ret2: MediaMetadataRetriever? = null; private var fd2: ParcelFileDescriptor? = null
    private fun big(t: Long): Bitmap? = try { val r = ret2 ?: MediaMetadataRetriever().also { r -> val f = film!!; if (f.file != null) r.setDataSource(f.file.path) else if (isVideo) r.setDataSource(this, src) else { val d = contentResolver.openFileDescriptor(f.uri, "r")!!; fd2 = d; r.setDataSource(d.fileDescriptor, f.at, f.size) }; ret2 = r }; r.getFrameAtTime(t, MediaMetadataRetriever.OPTION_CLOSEST) } catch (_: Throwable) { null }
    private fun save() { if (saving) return; if (at < 0) { toast("This is the photo you have already. Choose another moment."); return }; saving = true; val t = at; toast("Saving…"); fast.execute { val u = try { big(t)?.let { Tools.saveImage(this, it, "Moment", false) } } catch (_: Throwable) { null }; ui { saving = false; if (u == null) toast("It could not be saved") else { Lib.load(this, true); toast("Saved as a new photo"); startActivity(Intent(this, ViewerActivity::class.java).setData(u)); finish() } } } }
    private fun copy(to: File) { val f = film!!; (if (f.file != null) FileInputStream(f.file) else FileInputStream(contentResolver.openFileDescriptor(f.uri, "r")!!.fileDescriptor)).use { i -> i.channel.position(f.at); FileOutputStream(to).use { o -> val b = ByteArray(1 shl 16); var left = f.size; while (left > 0) { val n = i.read(b, 0, minOf(left, b.size.toLong()).toInt()); if (n < 0) break; o.write(b, 0, n); left -= n }; if (left > 0) error("cut short") } } }
    private fun keepFilm() { if (saving) return; saving = true; toast("Saving…"); fast.execute { val u = try { val f = File(cacheDir, Safe.cleanName(name.substringBeforeLast('.')).ifEmpty { "Live" } + "_live.mp4"); copy(f); Tools.saveMedia(this, f, false) } catch (_: Throwable) { null }; ui { saving = false; if (u != null) Lib.load(this, true); toast(if (u == null) "It could not be saved" else "The video is saved") } } }
    private fun play() { if (playView != null) { stopPlay(); return }; val f = film ?: return; fun go(u: Uri) { if (isDestroyed) return; val p = ExoPlayer.Builder(this).build(); player = p; val v = PlayerView(this).apply { player = p; useController = isVideo; setBackgroundColor(Color.BLACK) }; playView = v; stageBox.addView(v, FrameLayout.LayoutParams(-1, -1)); p.setMediaItem(MediaItem.fromUri(u)); p.prepare(); p.play(); p.addListener(object : Player.Listener { override fun onPlaybackStateChanged(s: Int) { if (s == Player.STATE_ENDED) stopPlay() } }) }
        if (isVideo) go(src) else if (f.file != null) go(f.uri) else fast.execute { val o = File(cacheDir, "live_play.mp4"); try { copy(o); ui { go(Uri.fromFile(o)) } } catch (_: Throwable) { ui { toast("It cannot be played") } } } }
    private fun stopPlay() { playView?.let { it.player = null; stageBox.removeView(it) }; playView = null; player?.release(); player = null }
    override fun onPause() { super.onPause(); stopPlay() }
    override fun onDestroy() { super.onDestroy(); line.execute { try { ret?.release(); fd?.close() } catch (_: Exception) { } }; fast.execute { try { ret2?.release(); fd2?.close(); File(cacheDir, "live_play.mp4").delete() } catch (_: Exception) { } }; line.shutdown(); fast.shutdown() }
    private class H(val box: LinearLayout, val pic: ImageView, val t: android.widget.TextView) : RecyclerView.ViewHolder(box)
    private val ad = object : RecyclerView.Adapter<H>() { override fun getItemCount() = times.size + shift
        override fun onCreateViewHolder(p: ViewGroup, k: Int): H { val a = this@LiveActivity; val i = ImageView(a).apply { scaleType = ImageView.ScaleType.CENTER_CROP; rounded(this, 14); setBackgroundColor(Ui.track) }; val t = Ui.label(a, "", 11f, Ui.muted).apply { gravity = Gravity.CENTER; maxLines = 1; setPadding(0, Ui.dp(a, 5), 0, 0) }
            return H(vbox(a).apply { layoutParams = RecyclerView.LayoutParams(-2, -2).apply { marginEnd = Ui.dp(a, 6) }; val z = Ui.dp(a, 72); addView(i, LinearLayout.LayoutParams(z, z)); addView(t, LinearLayout.LayoutParams(z, -2)); isFocusable = true }, i, t) }
        override fun onBindViewHolder(h: H, i: Int) { val k = i - shift; val on = if (k < 0) at < 0 else at == times[k]; h.pic.setImageBitmap(if (k < 0) still else thumbs[k]); h.t.text = if (k < 0) "The photo" else if (k == best) "★ Clearest" else "%.1f s".format(java.util.Locale.ENGLISH, times[k] / 1e6); h.t.setTextColor(if (on || k == best) Ui.accent else Ui.muted)
            h.pic.foreground = if (on) android.graphics.drawable.GradientDrawable().apply { cornerRadius = Ui.dp(this@LiveActivity, 14).toFloat(); setStroke(Ui.dp(this@LiveActivity, 3), Ui.accent) } else null; h.box.contentDescription = h.t.text; h.box.setOnClickListener { pick(if (k < 0) -1 else times[k]) } } }
    companion object { fun open(c: Context, m: Media, video: Boolean) = c.startActivity(Intent(c, LiveActivity::class.java).setData(m.uri).putExtra("video", video).putExtra("name", m.name).putExtra("path", m.path)) }
}
