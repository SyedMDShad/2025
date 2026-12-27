package com.shad.photosearch

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import androidx.core.content.FileProvider
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File

/** A sheet from below, in the style of the app. */
class Sheet(val c: Activity, title: String, sub: String = "") {
    val d = Dialog(c); val box = vbox(c)
    init { d.requestWindowFeature(Window.FEATURE_NO_TITLE); val r = Ui.dp(c, 30).toFloat(); val p = Ui.dp(c, 20)
        val all = vbox(c).apply { background = GradientDrawable().apply { setColor(AppTheme.look?.let { Look.over(it.card1, it.bg1) } ?: Ui.bg1); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f) }; setPadding(p, Ui.dp(c, 12), p, 0) }
        all.addView(View(c).apply { background = Ui.roundBg(c, Ui.track, 99, 0); layoutParams = LinearLayout.LayoutParams(Ui.dp(c, 40), Ui.dp(c, 4)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = Ui.dp(c, 16) } })
        if (title.isNotEmpty()) all.addView(Ui.label(c, title, 19f, Ui.text, true).apply { typeface = Ui.head; setPadding(0, 0, 0, Ui.dp(c, if (sub.isEmpty()) 12 else 6)) })
        if (sub.isNotEmpty()) all.addView(Ui.label(c, sub, 13.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, 0, 0, Ui.dp(c, 14)) })
        val s = object : android.widget.ScrollView(c) { override fun onMeasure(w: Int, h: Int) = super.onMeasure(w, MeasureSpec.makeMeasureSpec((resources.displayMetrics.heightPixels * 0.68f).toInt(), MeasureSpec.AT_MOST)) }; s.overScrollMode = View.OVER_SCROLL_NEVER; s.addView(box); all.addView(s)
        if (Soft.on) { all.clipToPadding = false; s.clipToPadding = false; s.setPadding(p, 0, p, 0); s.layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(-p, 0, -p, 0) } }   // as wide as the sheet, so the shadows have room
        d.setContentView(all); d.window!!.apply { setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT)); setLayout(-1, -2); setGravity(Gravity.BOTTOM); setWindowAnimations(android.R.style.Animation_InputMethod); setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE); setDimAmount(0.45f)
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(this, false) }
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(all) { v, i -> val t = androidx.core.view.WindowInsetsCompat.Type.systemBars() or androidx.core.view.WindowInsetsCompat.Type.ime(); v.setPadding(p, Ui.dp(c, 12), p, i.getInsets(t).bottom + Ui.dp(c, 16)); i } }
    fun row(icon: String, text: String, sub: String = "", col: Int = Ui.text, act: () -> Unit) { if (Boxy.on) { Boxy.into(box, Boxy.box(c, icon, text, sub, if (col == Ui.text) Boxy.ink(icon) else col) { close(); act() }); return }; box.addView(hbox(c).apply { minimumHeight = Ui.dp(c, 54); setPadding(0, Ui.dp(c, 5), 0, Ui.dp(c, 5)); addView(iconTile(c, icon, if (col == Ui.text) Ui.accent else col, 38)); addView(vbox(c).apply { addView(Ui.label(c, text, 15.5f, col)); if (sub.isNotEmpty()) addView(Ui.label(c, sub, 12f, Ui.muted).apply { setPadding(0, Ui.dp(c, 3), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f)); isFocusable = true; Ui.pressable(this); setOnClickListener { close(); act() } }) }
    /** [bad]: something goes away, so the owner is always asked a second time; there the two buttons have changed places */
    fun buttons(yes: String, bad: Boolean = false, no: String = "Cancel", act: () -> Boolean) { if (!bad) { pair(yes, false, no, false, act); return }; pair(yes, true, no, false) { Sheet(c, "Are you sure?", what).apply { pair(yes, true, no, true, act) }.show(); true } }
    private val what = title
    private fun pair(yes: String, bad: Boolean, no: String, turned: Boolean, act: () -> Boolean) { box.addView(LinearLayout(c).apply { setPadding(0, Ui.dp(c, 8), 0, 0); addView(Ui.button(c, no, false) { close() }.apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = Ui.dp(c, 10) } })
        addView(Ui.button(c, yes) { if (act()) close() }.apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f); if (bad) { background = Ui.badBg(c); setTextColor(Color.WHITE) } }); if (turned) { val x = getChildAt(0); removeView(x); addView(x); (getChildAt(0).layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(c, 10); (x.layoutParams as LinearLayout.LayoutParams).marginEnd = 0 } }) }
    fun show(): Sheet { if (!c.isFinishing && !c.isDestroyed) d.show(); return this }
    fun close() { try { d.dismiss() } catch (_: Exception) { } }
}

fun n(k: Int, one: String = "item", many: String = one + "s") = "$k " + if (k == 1) one else many

/** asked twice, like every delete */
fun askDelete(a: Activity, title: String, sub: String = "", yes: String = "Delete", act: () -> Unit) = Sheet(a, title, sub).apply { buttons(yes, true) { act(); true } }.show()

/** What can be done with chosen pictures. All of it stays inside this app. */
object Act {
    /** The one permission that lets the app do everything itself, without a question of the phone each time. */
    fun ready(a: Activity, then: () -> Unit) { if (Safe.allowed()) { then(); return }
        Sheet(a, "Allow all files access once", "Turn on Gallery on the next page, then come back. It is needed to delete, move and hide pictures here.").apply { buttons("Open settings") { try { a.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + a.packageName))) } catch (_: Exception) { a.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }; true } }.show() }

    /** Runs a file job with its progress on the screen, and tells how it ended. */
    fun job(a: Activity, name: String, count: Int, done: String, work: ((Int) -> Unit) -> Safe.Result, after: (Safe.Result) -> Unit) {
        val s = Sheet(a, name, "Keep the app open until this is done."); val bar = ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal).apply { max = count; progressTintList = android.content.res.ColorStateList.valueOf(Ui.accent) }; val t = Ui.label(a, "0 of $count", 13f, Ui.muted).apply { setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 10)) }
        s.box.addView(bar, LinearLayout.LayoutParams(-1, Ui.dp(a, 10))); s.box.addView(t); s.d.setCancelable(false); var over = false; mainHandler.postDelayed({ if (!over) s.show() }, 350); val app = a.applicationContext
        Safe.worker.execute { val r = try { work { i -> ui { bar.progress = i; t.text = "$i of $count" } } } catch (e: Exception) { Safe.Result(0, emptyList(), e.message ?: "It did not work") }
            Lib.load(app, true) { over = true; s.close()
                if (r.failed.isEmpty() && r.why.isEmpty()) android.widget.Toast.makeText(app, "${n(r.done)} $done", android.widget.Toast.LENGTH_SHORT).show()
                else Sheet(a, if (r.done == 0) "That did not work" else "${r.done} $done, ${r.failed.size} not", "The files that failed are still in their place. " + r.why).apply { buttons("OK", no = "Close") { true } }.show()
                after(r) } } }

    fun trash(a: Activity, l: List<Media>, after: (Safe.Result) -> Unit) = ready(a) { Sheet(a, "Move ${n(l.size)} to the bin?", "You can bring them back for 30 days.").apply { buttons("Move to bin", true) { job(a, "Moving to the bin", l.size, "in the bin", { Safe.trash(a, l, it) }, after); true } }.show() }
    fun erase(a: Activity, l: List<Media>, private: Boolean, after: (Safe.Result) -> Unit) = Sheet(a, "Delete ${n(l.size)} for good?", "This cannot be undone.").apply { buttons("Delete for good", true) { job(a, "Deleting", l.size, "deleted", { if (private) Safe.privateErase(l, it) else Safe.erase(a, l, it) }, after); true } }.show()
    fun restore(a: Activity, l: List<Media>, after: (Safe.Result) -> Unit) = ready(a) { job(a, "Bringing back", l.size, "back in the gallery", { step -> val r = Safe.restore(a, l, step); Recent.note(a, l.filter { it !in r.failed }.map { "id:${it.id}" }, Recent.BACK); r }, after) }
    fun favorite(a: Activity, l: List<Media>, after: (Safe.Result) -> Unit) = ready(a) { val on = l.any { !it.favorite }; job(a, "Favorites", l.size, if (on) "in Favorites" else "out of Favorites", { Safe.favorite(a, l, on, it) }, after) }
    fun hide(a: Host, l: List<Media>, after: (Safe.Result) -> Unit) = ready(a) { Lock.guard(a) { told(a) { privateAlbum(a, "Hide in") { album -> job(a, "Hiding", l.size, "hidden", { Safe.hide(a, l, album, it) }, after) } } } }
    /** pictures and videos first, then the other files that lie in the same folder; all into a private folder of the same name */
    fun hideFolder(a: Host, x: Album, after: (Safe.Result) -> Unit) = ready(a) { Lock.guard(a) { told(a) { val o = x.dir?.let { Safe.others(it) } ?: emptyList(); val nm = Safe.cleanName(x.name).ifEmpty { "Private" }
        Sheet(a, "Hide ${x.name}?", n(x.items.size) + (if (o.isEmpty()) "" else " and " + n(o.size, "other file")) + " leave every gallery and show only in Private.").apply { buttons("Hide") { job(a, "Hiding", x.items.size + o.size, "hidden", { step -> val r = Safe.hide(a, x.items, nm, step); if (o.isEmpty()) r else { val q = Safe.hideFiles(a, o, nm) { step(x.items.size + it) }; Safe.Result(r.done + q.done, r.failed + q.failed, r.why.ifEmpty { q.why }) } }, after); true } }.show() } } }
    private fun told(a: Activity, then: () -> Unit) = if (Opt.bool("told_hide", false)) then() else about(a, then)
    fun unhide(a: Activity, l: List<Media>, after: (Safe.Result) -> Unit) = ready(a) { job(a, "Bringing back", l.size, "back in the gallery", { Safe.unhide(a, l, it) }, after) }
    fun put(a: Activity, l: List<Media>, move: Boolean, after: (Safe.Result) -> Unit) = ready(a) { chooseAlbum(a, if (move) "Move ${n(l.size)} to" else "Copy ${n(l.size)} to") { dir -> job(a, if (move) "Moving" else "Copying", l.size, if (move) "moved" else "copied", { if (move) Safe.move(a, l, dir, it) else Safe.copy(a, l, dir, it) }, after) } }

    fun shareUri(c: Context, m: Media): Uri = if (m.uri.scheme == "file") FileProvider.getUriForFile(c, c.packageName + ".files", File(m.path)) else m.uri
    private fun send(c: Context, l: List<Media>): Intent { val u = ArrayList(l.map { shareUri(c, it) }); val t = if (l.all { it.video }) "video/*" else if (l.none { it.video }) "image/*" else "*/*"
        return (if (u.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, u[0]).setType(l[0].mime) else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, u).setType(t)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = android.content.ClipData.newRawUri("", u[0]).apply { for (x in u.drop(1)) addItem(android.content.ClipData.Item(x)) } } }
    fun share(a: Activity, l: List<Media>) { if (l.isNotEmpty()) Near.choose(a, l.map { File(it.path) }) { shareOther(a, l) } }
    private fun shareOther(a: Activity, l: List<Media>) { if (l.size > 500) { android.widget.Toast.makeText(a, "Share up to 500 at a time", android.widget.Toast.LENGTH_SHORT).show(); return }; try { a.startActivity(Intent.createChooser(send(a, l), null)) } catch (_: Exception) { android.widget.Toast.makeText(a, "No app can take these", android.widget.Toast.LENGTH_SHORT).show() } }
    const val PHOTOS = "com.google.android.apps.photos"
    fun toGoogle(a: Activity, l: List<Media>) { try { a.startActivity(send(a, l.take(500)).setPackage(PHOTOS)) } catch (_: Exception) { android.widget.Toast.makeText(a, "Google Photos is not on this phone", android.widget.Toast.LENGTH_LONG).show() } }

    /** contact photo, WhatsApp profile and whatever else the phone's apps offer for a picture */
    fun setAs(a: Activity, m: Media) { try { a.startActivity(Intent.createChooser(Intent(Intent.ACTION_ATTACH_DATA).addCategory(Intent.CATEGORY_DEFAULT).setDataAndType(shareUri(a, m), m.mime).putExtra("mimeType", m.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Use as")) } catch (_: Exception) { android.widget.Toast.makeText(a, "No app can take it", android.widget.Toast.LENGTH_SHORT).show() } }

    fun askName(a: Activity, title: String, start: String, hint: String, ok: String, then: (String) -> String?) { val s = Sheet(a, title); val e = edit(a, hint, start).apply { imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE; filters = arrayOf(android.text.InputFilter.LengthFilter(100)) }; val err = Ui.label(a, "", 12.5f, Ui.bad); s.box.addView(e); s.box.addView(err)
        s.buttons(ok) { val t = Safe.cleanName(e.text.toString()); val w = if (t.isEmpty()) "Write a name" else then(t); if (w != null) err.text = w; w == null }; s.show(); e.requestFocus(); e.selectAll(); e.postDelayed({ a.getSystemService(android.view.inputmethod.InputMethodManager::class.java).showSoftInput(e, 0) }, 200) }
    /** [after] gets the new file name */
    fun rename(a: Activity, m: Media, after: (String) -> Unit) = ready(a) { askName(a, "Rename", m.name.substringBeforeLast('.'), "Name", "Rename") { t -> val app = a.applicationContext
        Safe.worker.execute { val w = try { Safe.rename(app, m, t) } catch (e: Exception) { "The name could not be changed" }; if (w != null) ui { android.widget.Toast.makeText(app, w, android.widget.Toast.LENGTH_LONG).show() } else Lib.load(app, true) { after(t + if ('.' in m.name) "." + m.name.substringAfterLast('.') else "") } }; null } }
    fun privateAlbum(a: Activity, title: String, then: (String) -> Unit) { val s = Sheet(a, title); s.row("lock", "Private") { then("Private") }; for (x in Safe.privateAlbums().keys) if (x.isNotEmpty() && x != "Private") s.row("folder", x) { then(x) }
        s.row("plus", "New private folder") { askName(a, "New private folder", "", "Name", "Make") { t -> if (Safe.newPrivateAlbum(t)) { then(t); null } else "This album could not be made" } }; s.show() }

    /** a list of albums with their covers, and one row to make a new album */
    fun chooseAlbum(a: Activity, title: String, then: (File) -> Unit) { val s = Sheet(a, title)
        s.row("plus", "New album") { askName(a, "New album", "", "Name of the album", "Make") { t -> then(File(Safe.storage, "Pictures/$t")); null } }
        for (x in Lib.albums) if (x.dir != null && !x.locked) s.box.addView(hbox(a).apply { setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 6)); addView(cover(a, x.items.firstOrNull(), 54)); addView(vbox(a).apply { addView(Ui.label(a, x.name, 15.5f, Ui.text).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }); addView(Ui.label(a, "${x.items.size}", 12f, Ui.muted).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.MIDDLE; setPadding(0, Ui.dp(a, 3), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f)); isFocusable = true; Ui.pressable(this); setOnClickListener { s.close(); then(x.dir) } }); s.show() }
}

/** a rounded picture of a fixed size */
fun cover(c: Context, m: Media?, dp: Int, radius: Int = 14): ImageView = ImageView(c).apply { layoutParams = LinearLayout.LayoutParams(Ui.dp(c, dp), Ui.dp(c, dp)).apply { marginEnd = Ui.dp(c, 12) }; rounded(this, radius); show(m) }
fun rounded(v: View, radius: Int) { val r = Ui.dp(v.context, radius).toFloat(); v.clipToOutline = true; v.outlineProvider = object : android.view.ViewOutlineProvider() { override fun getOutline(x: View, o: android.graphics.Outline) = o.setRoundRect(0, 0, x.width, x.height, r) } }
fun optRow(a: Context, title: String, sub: String, end: View? = null): View = hbox(a).apply { minimumHeight = Ui.dp(a, 54); setPadding(0, Ui.dp(a, 7), 0, Ui.dp(a, 7)); addView(vbox(a).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = Ui.dp(a, 10) }; addView(Ui.label(a, title, 15f, Ui.text)); if (sub.isNotEmpty()) addView(Ui.label(a, sub, 12f, Ui.muted).apply { setLineSpacing(0f, 1.12f); setPadding(0, Ui.dp(a, 4), 0, 0) }) }); if (end != null) addView(end) }
fun linkRow(a: Context, icon: String, title: String, sub: String, act: () -> Unit): View = hbox(a).apply { minimumHeight = Ui.dp(a, 56); setPadding(0, Ui.dp(a, 7), 0, Ui.dp(a, 7)); isFocusable = true; Ui.pressable(this); setOnClickListener { act() }; addView(iconTile(a, icon, Ui.accent, 40)); addView(vbox(a).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f); addView(Ui.label(a, title, 15f, Ui.text, true)); if (sub.isNotEmpty()) addView(Ui.label(a, sub, 12f, Ui.muted).apply { setPadding(0, Ui.dp(a, 4), 0, 0) }) }); addView(Ui.label(a, "›", 22f, Ui.muted).apply { setPadding(Ui.dp(a, 8), 0, 0, 0) }) }
