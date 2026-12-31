package com.shad.photosearch

import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui

class BinPage private constructor(a: MainActivity, private val files: LinearLayout) : GridPage(a, "Bin", false, null, Viewing.BIN, files) {
    constructor(a: MainActivity) : this(a, vbox(a).apply { val m = Ui.dp(a, 16); setPadding(m, 0, m, 0) })
    override val tag = "bin"
    init { grid.label = { m -> val d = ((m.expires - System.currentTimeMillis() / 1000 + 86399) / 86400).toInt(); if (m.expires <= 0) "" else if (d <= 1) "Last day" else "$d days" } }
    override fun list() = Lib.bin
    override val nothing get() = if (FolderBin.count > 0) "No pictures in the bin" else "The bin is empty"
    /** folders and files that were deleted after sending stand above the pictures */
    private var kept: List<FolderBin.Kept> = emptyList()
    override fun start() { super.start(); bg { val l = FolderBin.all(a.applicationContext); ui { kept = l; files.removeAllViews(); if (l.isNotEmpty()) files.addView(linkRow(a, "folder", "Folders and files", if (l.size == 1) l[0].name else "${l.size} in the bin") { a.open("Folders and files", FilesBinPage(a)) }); draw() } } }
    override val ordered = false
    override fun sub(l: List<Media>) = if (l.isEmpty()) "" else "${n(l.size)}, ${Lib.size(l)}"
    override fun todos() = listOf(Todo("restore", "Bring back") { l -> Act.restore(a, l) { grid.choose(false) } }, Todo("trash", "Delete for good") { l -> Act.ready(a) { Act.erase(a, l, false) { grid.choose(false) } } })
    /** Empty takes all of it, the pictures and the folders and files; with no pictures, Select leads to the folders and files */
    override fun more(box: LinearLayout) { if (Lib.bin.isEmpty() && kept.isEmpty()) return; box.addView(NamedBtn(a, "select", "Select") { if (Lib.bin.isNotEmpty()) grid.choose(true) else a.open("Folders and files", FilesBinPage(a)) }); box.addView(NamedBtn(a, "trash", "Empty", Ui.bad) { FilesBinPage.erase(a, kept, Lib.bin) { if (a.page === this) start() } }) }
}
