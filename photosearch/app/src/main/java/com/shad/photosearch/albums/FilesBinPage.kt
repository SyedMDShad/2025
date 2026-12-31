package com.shad.photosearch

import android.view.View
import com.shad.syed.core.*
import com.shad.syed.core.Ui

/** Whole folders and other files in the bin: bring them back, or delete them for good. */
class FilesBinPage(private val a: MainActivity) : Screen {
    override val title = "Folders and files"; private val box = vbox(a); override val view: View = scroll(a, box)
    override fun start() { bg { val l = FolderBin.all(a.applicationContext); ui { box.removeAllViews(); box.addView(Ui.card(a).apply {
        if (l.isEmpty()) addView(Ui.label(a, "Nothing here", 14.5f, Ui.muted))
        for (k in l) addView(linkRow(a, if (k.folder) "folder" else "doc", k.name, "${n(k.files.size, "file")}  ·  ${fmtBytes(k.size.toDouble())}  ·  ${n(k.days, "day")} left") { touch(k) }) }) } } }
    private fun touch(k: FolderBin.Kept) = Sheet(a, k.name, "It was in ${k.from.removePrefix(Safe.storage.path).trim('/').ifEmpty { "Phone" }}.").apply {
        row("restore", "Bring back", "Every file goes to its old place") { back(a, listOf(k)) { start() } }
        row("trash", "Delete for good", "This cannot be undone", Ui.bad) { askDelete(a, "Delete ${k.name} for good?", "This cannot be undone.", "Delete for good") { bg { val ok = FolderBin.erase(a.applicationContext, k); ui { a.toast(if (ok) "Deleted" else "It could not be deleted"); start() } } } } }.show()
    companion object {
        fun back(a: android.app.Activity, l: List<FolderBin.Kept>, more: List<Media> = emptyList(), then: () -> Unit) = Act.ready(a) { val app = a.applicationContext; var bad = 0; Act.job(a, "Bringing back", l.sumOf { it.files.size } + more.size, "back in their place", { step -> var i = 0; var done = 0
            for (k in l) { val (x, y) = FolderBin.restore(app, k) { step(++i) }; done += x; bad += y }; val r = if (more.isEmpty()) null else Safe.restore(app, more) { step(++i) }; Safe.Result(done + (r?.done ?: 0), r?.failed ?: emptyList(), if (bad > 0) "${n(bad, "file")} could not go back and stay in the bin." else r?.why ?: "") }) { then() } } }
}
