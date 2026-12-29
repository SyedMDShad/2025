package com.shad.photosearch

import android.graphics.*
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.view.*
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import kotlin.math.min

object Studio {
    /** the films that were saved here, by their number in the phone's list */
    fun done(id: Long) { Api.sp.edit().putString("studio_done", (listOf(id.toString()) + Api.sp.getString("studio_done", "")!!.split(",").filter { it.isNotEmpty() }).distinct().take(500).joinToString(",")).apply() }
    /** films of the versions before 2.4 are known by their name and folder */
    fun finished(all: List<Media>): List<Media> { val s = Api.sp.getString("studio_done", "")!!.split(",").toSet(); return all.filter { it.video && (it.id.toString() in s || it.name.startsWith("Video_") && it.path.contains("/Movies/${Tools.FOLDER}/")) }.sortedByDescending { it.taken } }
    fun day(t: Long): String { val c = java.util.Calendar.getInstance(); val y = c.get(java.util.Calendar.YEAR); fun same(): Boolean { val k = java.util.Calendar.getInstance().apply { timeInMillis = t }; return k.get(java.util.Calendar.YEAR) == c.get(java.util.Calendar.YEAR) && k.get(java.util.Calendar.DAY_OF_YEAR) == c.get(java.util.Calendar.DAY_OF_YEAR) }
        if (same()) { val m = (System.currentTimeMillis() - t) / 60_000; return if (m < 1) "Today, just now" else if (m < 60) "Today, $m min ago" else "Today, " + java.text.SimpleDateFormat("h:mm a", java.util.Locale.ENGLISH).format(java.util.Date(t)) }
        c.add(java.util.Calendar.DAY_OF_YEAR, -1); if (same()) return "Yesterday"; val k = java.util.Calendar.getInstance().apply { timeInMillis = t }; return java.text.SimpleDateFormat(if (k.get(java.util.Calendar.YEAR) == y) "MMM d" else "MMM d, yyyy", java.util.Locale.ENGLISH).format(java.util.Date(t)) }
}

/** The first page of the studio: a new film, the drafts, and the films that are done. */
class StudioPage(private val a: MainActivity) : Screen {
    override val title = "Studio"; override val tag = "studio"; private val box = vbox(a); override val view: View = scroll(a, box); private var drafts: List<Film>? = null; private val ear: () -> Unit = { draw() }
    override fun start() { Lib.listen(ear); look() }
    override fun stop() = Lib.unlisten(ear)
    private fun look() { val app = a.applicationContext; bg { val l = Film.drafts(app); ui { if (!a.isDestroyed) { drafts = l; draw() } } } }
    internal fun draw() { val l = drafts ?: return; box.removeAllViews(); box.clipChildren = false; box.clipToPadding = false; val m = Ui.dp(a, 16)
        box.addView(hbox(a).apply { background = Ui.fillBg(a, 28); setPadding(Ui.dp(a, 24), Ui.dp(a, 24), m, Ui.dp(a, 24)); contentDescription = "Start new"; isFocusable = true; Ui.pressable(this); setOnClickListener { StudioActivity.open(a) }; val on = AppTheme.look?.onFill ?: Color.WHITE
            addView(FrameLayout(a).apply { background = Ui.roundBg(a, 0x33FFFFFF, 99, 0); addView(IconView(a, "plus", on, 24), FrameLayout.LayoutParams(Ui.dp(a, 24), Ui.dp(a, 24), Gravity.CENTER)) }, LinearLayout.LayoutParams(Ui.dp(a, 52), Ui.dp(a, 52)).apply { marginEnd = m })
            addView(vbox(a).apply { addView(Ui.label(a, "Start new", 19f, on).apply { typeface = Ui.head }); addView(Ui.label(a, "Choose videos and photos", 13.5f, on)) }, LinearLayout.LayoutParams(0, -2, 1f)) }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, Ui.dp(a, 6), 0, Ui.dp(a, 18)) })
        val end = Studio.finished(Lib.all); if (l.isEmpty() && end.isEmpty()) { box.addView(vbox(a).apply { gravity = Gravity.CENTER_HORIZONTAL; clipChildren = false; clipToPadding = false; setPadding(0, Ui.dp(a, 70), 0, Ui.dp(a, 60)); addView(FrameLayout(a).apply { background = Ui.glass(a, 24); addView(IconView(a, "cut", Ui.accent, 32), FrameLayout.LayoutParams(Ui.dp(a, 32), Ui.dp(a, 32), Gravity.CENTER)) }, LinearLayout.LayoutParams(Ui.dp(a, 78), Ui.dp(a, 78)).apply { bottomMargin = Ui.dp(a, 18) })
            addView(Ui.label(a, "No videos yet", 17f, Ui.text, true).apply { typeface = Ui.head; gravity = Gravity.CENTER }); addView(small(a, "Drafts and finished videos will stand here")) }); return }
        if (l.isNotEmpty()) { head("Drafts", l.size); box.addView(android.widget.HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; addView(LinearLayout(a).apply { for (f in l) addView(draft(f)) }) }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(a, 18) }) }
        if (end.isNotEmpty()) { head("Finished videos", end.size); for (x in end.take(200)) box.addView(row(x, end)) } }
    private fun head(t: String, k: Int) = box.addView(hbox(a).apply { val q = Ui.dp(a, 4); setPadding(q, 0, q, Ui.dp(a, 10)); addView(Ui.label(a, t, 17f, Ui.text, true).apply { typeface = Ui.head }, LinearLayout.LayoutParams(0, -2, 1f)); addView(Ui.label(a, "$k", 13.5f, Ui.muted)) })
    private fun long(t: String) = Ui.label(a, t, 11.5f, Color.WHITE, true).apply { background = Ui.roundBg(a, 0x99000000.toInt(), 99, 0); val q = Ui.dp(a, 8); setPadding(q, Ui.dp(a, 2), q, Ui.dp(a, 2)); layoutParams = FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, Ui.dp(a, 7), Ui.dp(a, 7)) } }
    /** the first piece as a small picture */
    private fun face(f: Film) = FrameLayout(a).apply { rounded(this, 20); setBackgroundColor(Ui.track); val v = android.widget.ImageView(a).apply { scaleType = android.widget.ImageView.ScaleType.CENTER_CROP }; addView(v, FrameLayout.LayoutParams(-1, -1)); addView(long(Media.clock(f.len))); val c = f.cuts[0]; val key = "${c.uri}#${c.start}"; val app = a.applicationContext; val had = small.get(key)
        if (had != null) v.setImageBitmap(had) else bg { val b = try { if (c.photo) Tools.load(app, Uri.parse(c.uri), 480) else { val r = MediaMetadataRetriever(); try { r.setDataSource(app, Uri.parse(c.uri)); r.getScaledFrameAtTime(c.start * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 480, 480) } finally { r.release() } } } catch (_: Throwable) { null }; if (b != null) ui { small.put(key, b); v.setImageBitmap(b) } } }
    private fun draft(f: Film) = vbox(a).apply { layoutParams = LinearLayout.LayoutParams(Ui.dp(a, 128), -2).apply { marginEnd = Ui.dp(a, 12) }; addView(face(f), LinearLayout.LayoutParams(-1, Ui.dp(a, 96))); val q = Ui.dp(a, 4)
        addView(Ui.label(a, f.title, 13.5f, Ui.text, true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(q, Ui.dp(a, 7), 0, 0) }); addView(Ui.label(a, Studio.day(f.at), 12f, Ui.muted).apply { maxLines = 1; setPadding(q, Ui.dp(a, 1), 0, 0) })
        contentDescription = "Draft ${f.title}, ${Media.clock(f.len)}"; isFocusable = true; Ui.pressable(this); setOnClickListener { StudioActivity.go(a, f.id) }; setOnLongClickListener { menu(f); true } }
    internal fun menu(f: Film) = Sheet(a, f.title, "Draft, ${Studio.day(f.at).replaceFirstChar { it.lowercase() }}, ${n(f.cuts.size, "piece")}").apply { row("play", "Go on") { StudioActivity.go(a, f.id) }
        row("rename", "Rename") { Act.askName(a, "Rename the draft", f.name, "Name", "Save") { t -> Film.rename(a, f.id, t); look(); null } }
        row("trash", "Delete", "", Ui.bad) { Sheet(a, "Delete this draft?", "The videos and photos in it stay on the phone.").apply { buttons("Delete", true) { Film.drop(a, f.id); look(); true } }.show() }; box.addView(small(a, "Every video keeps its own draft by itself")) }.show()
    private fun row(m: Media, all: List<Media>) = hbox(a).apply { background = Ui.glass(a, 22); val q = Ui.dp(a, 9); setPadding(q, q, Ui.dp(a, 6), q); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(a, 12) }
        addView(FrameLayout(a).apply { rounded(this, 15); setBackgroundColor(Ui.track); addView(android.widget.ImageView(a).apply { scaleType = android.widget.ImageView.ScaleType.CENTER_CROP; show(m) }, FrameLayout.LayoutParams(-1, -1)); if (m.duration > 0) addView(long(Media.clock(m.duration))) }, LinearLayout.LayoutParams(Ui.dp(a, 90), Ui.dp(a, 58)).apply { marginEnd = Ui.dp(a, 14) })
        addView(vbox(a).apply { addView(Ui.label(a, m.name.substringBeforeLast('.').replace('_', ' '), 14.5f, Ui.text, true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }); addView(Ui.label(a, "${Studio.day(m.taken)}, ${Tools.size(m.size)}", 12.5f, Ui.muted)) }, LinearLayout.LayoutParams(0, -2, 1f))
        addView(FrameLayout(a).apply { contentDescription = "More about ${m.name}"; isFocusable = true; Ui.pressable(this); addView(IconView(a, "dots", Ui.muted, 20), FrameLayout.LayoutParams(Ui.dp(a, 20), Ui.dp(a, 20), Gravity.CENTER)); setOnClickListener { more(m) } }, LinearLayout.LayoutParams(Ui.dp(a, 44), Ui.dp(a, 48)))
        contentDescription = m.name; isFocusable = true; setOnClickListener { a.view(all, all.indexOf(m)) } }
    private fun more(m: Media) = Sheet(a, m.name.substringBeforeLast('.'), "${Media.clock(m.duration)}, ${Tools.size(m.size)}").apply { row("send", "Share") { Act.share(a, listOf(m)) }; row("cut", "Edit again", "As a new video") { StudioActivity.open(a, listOf(m.uri)) }; row("rename", "Rename") { Act.rename(a, m) { Lib.load(a, true) } }; row("trash", "Delete", "To the bin", Ui.bad) { Act.trash(a, listOf(m)) { Lib.load(a, true) } } }.show()
    private companion object { val small = android.util.LruCache<String, Bitmap>(40) }
}
