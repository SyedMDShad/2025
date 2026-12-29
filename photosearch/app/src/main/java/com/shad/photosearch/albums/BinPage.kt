package com.shad.photosearch

import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui

class BinPage(a: MainActivity) : GridPage(a, "Bin", false, null, Viewing.BIN) {
    override val tag = "bin"
    init { grid.label = { m -> val d = ((m.expires - System.currentTimeMillis() / 1000 + 86399) / 86400).toInt(); if (m.expires <= 0) "" else if (d <= 1) "Last day" else "$d days" } }
    override fun list() = Lib.bin
    override val nothing = "The bin is empty"
    override val ordered = false
    override fun sub(l: List<Media>) = if (l.isEmpty()) "" else "${n(l.size)}, ${Lib.size(l)}"
    override fun todos() = listOf(Todo("restore", "Bring back") { l -> Act.restore(a, l) { grid.choose(false) } }, Todo("trash", "Delete for good") { l -> Act.ready(a) { Act.erase(a, l, false) { grid.choose(false) } } })
    override fun more(box: LinearLayout) { if (Lib.bin.isNotEmpty()) { box.addView(NamedBtn(a, "select", "Select") { grid.choose(true) }); box.addView(NamedBtn(a, "trash", "Empty", Ui.bad) { Act.ready(a) { Act.erase(a, Lib.bin, false) {} } }) } }
}
