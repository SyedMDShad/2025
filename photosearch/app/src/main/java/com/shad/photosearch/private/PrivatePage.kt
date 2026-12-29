package com.shad.photosearch

import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File

class PrivatePage(private val a: MainActivity) : Screen, Hidden {
    private val box = vbox(a); override val view: View = scroll(a, box); override val title = "Private"
    override fun head(box: LinearLayout) { box.addView(NamedBtn(a, "info", "About") { about(a) }); box.addView(NamedBtn(a, "gear", "Lock") { a.open("Settings", SettingsPage(a)) }); box.addView(NamedBtn(a, "plus", "New") { Act.askName(a, "New private folder", "", "Name", "Make") { t -> if (Safe.allowed() && Safe.newPrivateAlbum(t)) { draw(); null } else "This folder could not be made" } }) }
    private fun draw() { bg { val l = Safe.privateAlbums(); val b = Safe.privateBin(); val d = Safe.privateDocs(); val db = Safe.privateDocsBin(); val notes = if (Safe.allowed()) Notes.secret.live.size else 0; ui { box.removeAllViews()
        if (!Safe.allowed()) { box.addView(Ui.card(a).apply { addView(Ui.label(a, "All files access is off, so the private files cannot be shown. They are safe.", 14f, Ui.text).apply { setPadding(0, 0, 0, Ui.dp(a, 12)) }); addView(Ui.button(a, "Allow") { Act.ready(a) { } }) }); return@ui }
        val shown = l.filter { it.key.isNotEmpty() || it.value.isNotEmpty() }; if (l.values.all { it.isEmpty() } && d.isEmpty() && notes == 0) box.addView(Ui.card(a).apply { addView(Ui.title(a, "Nothing is hidden yet")); addView(Ui.label(a, "Select pictures, then More, then Hide. A whole folder: hold it in Albums. PDFs and texts: in Files and PDF.", 13.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f) }) })
        var row: LinearLayout? = null; val g = Ui.dp(a, 5); shown.entries.forEachIndexed { i, (k, v) -> if (i % 3 == 0) { row = LinearLayout(a); box.addView(row, LinearLayout.LayoutParams(-1, -2)) }; row!!.addView(folder(k, v), LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(g, g, g, g) }) }
        row?.let { while (it.childCount < 3) it.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f).apply { setMargins(g, g, g, g) }) }
        fun door(icon: String, name: String, sub: String, act: () -> Unit) = Boxy.into(box, Boxy.box(a, icon, name, sub, act = act))
        door("doc", "Private notes", if (notes == 0) "None yet" else n(notes, "note")) { a.open("Private notes", NotesPage(a, true)) }; door("print", "Files", if (d.isEmpty()) "PDFs, texts and other files" else n(d.size, "file")) { a.open("Private files", PrivateFiles(a)) }; door("trash", "Private bin", if (b.isEmpty() && db.isEmpty()) "Empty" else n(b.size + db.size)) { if (b.isEmpty() && db.isNotEmpty()) a.open("Private files", PrivateFiles(a)) else a.open("Private bin", PrivateBin(a)) } } } }
    private fun folder(k: String, v: List<Media>): View = vbox(a).apply { val pic = android.widget.ImageView(a); rounded(pic, 20); if (v.isEmpty()) pic.background = Ui.roundBg(a, Ui.track, 20, 0) else pic.show(v[0]); addView(object : FrameLayout(a) { override fun onMeasure(w: Int, h: Int) = super.onMeasure(w, w) }.apply { addView(pic, FrameLayout.LayoutParams(-1, -1)) }, LinearLayout.LayoutParams(-1, -2)); addView(Ui.label(a, k.ifEmpty { "Other" }, 13.5f, Ui.text, true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(Ui.dp(a, 3), Ui.dp(a, 8), 0, 0) }); addView(Ui.label(a, "${v.size}", 12f, Ui.muted).apply { setPadding(Ui.dp(a, 3), Ui.dp(a, 3), 0, Ui.dp(a, 4)) })
        isFocusable = true; Ui.pressable(this); setOnClickListener { a.open(k.ifEmpty { "Other" }, PrivateAlbum(a, k)) }; setOnLongClickListener { Sheet(a, k.ifEmpty { "Other" }, if (v.isEmpty()) "Empty" else "${n(v.size)}, ${Lib.size(v)}").apply { if (k.isNotEmpty()) row("edit", "Rename") { Act.askName(a, "Rename", k, "Name", "Rename") { t -> if (t == k) null else if (Safe.renamePrivateAlbum(k, t)) { draw(); null } else "This name is taken" } }
            if (v.isNotEmpty()) { row("play", "Slideshow") { Viewing.show = true; a.view(v, 0, Viewing.PRIVATE) }; row("restore", "Unhide all", "Everything goes back to its own folder") { Act.unhide(a, v) { draw() } } }; if (v.isEmpty() && k.isNotEmpty()) row("trash", "Remove the empty folder", "", Ui.bad) { askDelete(a, "Remove the folder $k?", "It is empty.", "Remove") { if (!Safe.dropPrivateAlbum(k)) a.toast("There are still files in it"); draw() } } }.show(); true } }
    override fun start() { if (!Lock.openPrivate) { mainHandler.post { if (a.page === this) a.pop() }; return }; draw() }
}

/** hidden files that are no pictures */
class PrivateFiles(private val a: MainActivity) : Screen, Hidden {
    override val title = "Private files"; private val box = vbox(a); override val view: View = scroll(a, box)
    private fun draw() { bg { val d = Safe.privateDocs(); val b = Safe.privateDocsBin(); ui { box.removeAllViews(); if (d.isEmpty()) box.addView(Ui.card(a).apply { addView(Ui.label(a, "No files here. In Tools, Files and PDF, touch the dots of a file, then Hide in Private.", 14f, Ui.muted).apply { setLineSpacing(0f, 1.15f) }) })
        fun part(l: List<File>, bin: Boolean) = box.addView(Ui.card(a).apply { val p = Ui.dp(a, 16); setPadding(p, Ui.dp(a, 6), p, Ui.dp(a, 6)); for (f in l) addView(linkRow(a, if (Docs.kind(f) == Docs.PDF) "print" else "doc", f.name, "${Tools.size(f.length())}  ·  ${if (bin) "In the bin" else f.parentFile?.name}") { if (bin) menu(f, true) else FileActivity.open(a, f) }.apply { setOnLongClickListener { menu(f, bin); true } }) })
        if (d.isNotEmpty()) { part(d, false); box.addView(Ui.label(a, "Hold a file for more.", 12.5f, Ui.muted).apply { setPadding(Ui.dp(a, 6), 0, 0, Ui.dp(a, 14)) }) }; if (b.isNotEmpty()) { box.addView(Ui.label(a, "Private bin", 13f, Ui.muted, true).apply { setPadding(Ui.dp(a, 6), 0, 0, Ui.dp(a, 8)) }); part(b, true) } } } }
    private fun menu(f: File, bin: Boolean) { val m = Safe.asMedia(listOf(f)); Sheet(a, f.name, Tools.size(f.length())).apply { if (bin) { row("restore", "Bring back") { Act.job(a, "Bringing back", 1, "back", { Safe.privateMove(m, "Private", it) }) { draw() } }; row("trash", "Delete for good", "", Ui.bad) { Act.erase(a, m, true) { draw() } } } else { row("restore", "Unhide") { Act.unhide(a, m) { draw() } }; row("send", "Share") { Docs.share(a, f) }; row("trash", "Move to the private bin", "", Ui.bad) { askDelete(a, "Move this file to the private bin?", f.name, "Move to bin") { Act.job(a, "Moving", 1, "in the private bin", { Safe.privateTrash(m, it) }) { draw() } } } } }.show() }
    override fun start() { if (!Lock.openPrivate) { mainHandler.post { a.popTo(1) }; return }; draw() }
}

/** said once, before the first picture is hidden, and later behind the info button */
fun about(a: android.app.Activity, then: (() -> Unit)? = null) { val s = Sheet(a, "How hiding works"); for ((i, t) in listOf("lock" to "Hidden pictures leave every gallery and show only here, behind your PIN.", "folder" to "If this app is removed they stay on the phone, and show again when it is installed again.", "info" to "They are hidden, not encrypted. A file manager that shows hidden files can find them.", "cloud" to "A copy that Google Photos already took stays there.")) s.box.addView(hbox(a).apply { setPadding(0, Ui.dp(a, 7), 0, Ui.dp(a, 7)); addView(iconTile(a, i, Ui.accent, 36)); addView(Ui.label(a, t, 14f, Ui.text).apply { setLineSpacing(0f, 1.15f) }, LinearLayout.LayoutParams(0, -2, 1f)) })
    if (then != null) s.buttons("Hide them") { Opt.set("told_hide", true); then(); true }; s.show() }

class PrivateAlbum(a: MainActivity, private val k: String) : GridPage(a, k.ifEmpty { "Other" }, false, null, Viewing.PRIVATE), Hidden {
    private var l: List<Media> = emptyList()
    override fun list() = l
    override fun todos() = listOf(Todo("restore", "Unhide") { x -> Act.unhide(a, x) { end() } }, Todo("send", "Share") { Act.share(a, it) }, Todo("folder", "Move") { x -> Act.privateAlbum(a, "Move to") { t -> Act.job(a, "Moving", x.size, "moved", { Safe.privateMove(x, t, it) }) { end() } } },
        Todo("trash", "Delete") { x -> Sheet(a, "Move ${n(x.size)} to the private bin?", "They stay there until you empty it.").apply { buttons("Move to bin", true) { Act.job(a, "Moving to the private bin", x.size, "in the private bin", { Safe.privateTrash(x, it) }) { end() }; true } }.show() })
    private fun end() { grid.choose(false); load() }
    private fun load() { bg { val x = Safe.privateAlbums()[k] ?: emptyList(); ui { l = x; draw() } } }
    override fun more(box: LinearLayout) { box.addView(NamedBtn(a, "select", "Select") { grid.choose(true) }) }
    override fun start() { if (!Lock.openPrivate) { mainHandler.post { a.popTo(1) }; return }; super.start(); load() }
}

class PrivateBin(a: MainActivity) : GridPage(a, "Private bin", false, null, Viewing.PRIVATE_BIN), Hidden {
    private var l: List<Media> = emptyList()
    override fun list() = l
    override val nothing = "The private bin is empty"
    override fun todos() = listOf(Todo("restore", "Bring back") { x -> Act.privateAlbum(a, "Bring back to") { t -> Act.job(a, "Bringing back", x.size, "back", { Safe.privateMove(x, t, it) }) { end() } } }, Todo("trash", "Delete for good") { x -> Act.erase(a, x, true) { end() } })
    private fun end() { grid.choose(false); load() }
    private fun load() { bg { val x = Safe.privateBin(); ui { l = x; draw() } } }
    override fun more(box: LinearLayout) { box.addView(NamedBtn(a, "select", "Select") { grid.choose(true) }) }
    override fun start() { if (!Lock.openPrivate) { mainHandler.post { a.popTo(1) }; return }; super.start(); load() }
}
