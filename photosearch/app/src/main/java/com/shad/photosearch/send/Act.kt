package com.shad.photosearch

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.LinearLayout
import android.widget.ProgressBar
import androidx.core.content.FileProvider
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File

/** What can be done with chosen pictures. All of it stays inside this app. */
object Act {
    /** The one permission that lets the app do everything itself, without a question of the phone each time. */
    fun ready(a: Activity, then: () -> Unit) { if (Safe.allowed()) { then(); return }
        Sheet(a, "Allow all files access once", "Turn on Gallery on the next page, then come back. It is needed to delete, move and hide pictures here.").apply { buttons("Open settings") { try { a.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + a.packageName))) } catch (_: Exception) { a.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }; true } }.show() }

    /** Runs a file job with its progress on the screen, and tells how it ended. */
    fun job(a: Activity, name: String, count: Int, done: String, work: ((Int) -> Unit) -> Safe.Result, after: (Safe.Result) -> Unit) = job(a, name, count, done, true, work, after)
    /** [tell] = false: the caller itself says how it ended */
    fun job(a: Activity, name: String, count: Int, done: String, tell: Boolean, work: ((Int) -> Unit) -> Safe.Result, after: (Safe.Result) -> Unit) {
        val s = Sheet(a, name, "Keep the app open until this is done."); val bar = ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal).apply { max = count; progressTintList = android.content.res.ColorStateList.valueOf(Ui.accent) }; val t = Ui.label(a, "0 of $count", 13f, Ui.muted).apply { setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 10)) }
        s.box.addView(bar, LinearLayout.LayoutParams(-1, Ui.dp(a, 10))); s.box.addView(t); s.d.setCancelable(false); var over = false; mainHandler.postDelayed({ if (!over) s.show() }, 350); val app = a.applicationContext
        Safe.worker.execute { val r = try { work { i -> ui { bar.progress = i; t.text = "$i of $count" } } } catch (e: Exception) { Safe.Result(0, emptyList(), e.message ?: "It did not work") }
            Lib.load(app, true) { over = true; s.close()
                if (!tell) { } else if (r.failed.isEmpty() && r.why.isEmpty()) android.widget.Toast.makeText(app, "${n(r.done)} $done", android.widget.Toast.LENGTH_SHORT).show()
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
    fun share(a: Activity, l: List<Media>) { if (l.isNotEmpty()) Near.choose(a, l.map { File(it.path) }) { shareOther(a, l) } }
    private fun kind(l: List<Media>) = SendOut.kind(l.map { it.mime.ifEmpty { if (it.video) "video/*" else "image/*" } })
    private fun shareOther(a: Activity, l: List<Media>) = SendOut.go(a, l.map { shareUri(a, it) }, kind(l))
    /** Samsung's Secure Folder stands in the phone's share list. A copy goes there; the original stays here. */
    fun secure(a: Activity, l: List<Media>) = shareOther(a, l)
    const val PHOTOS = "com.google.android.apps.photos"
    fun toGoogle(a: Activity, l: List<Media>) = SendOut.go(a, l.map { shareUri(a, it) }, kind(l), PHOTOS, "Google Photos is not on this phone")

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
