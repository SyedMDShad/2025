package com.shad.photosearch

import android.view.View
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui

/** Choosing one or several sounds for another app. [limit]: 1 = one, 0 = as many as wanted. */
class PickSound(private val a: Host, private val limit: Int, private val give: (List<android.net.Uri>) -> Unit) : Screen {
    override val title = if (limit == 1) "Choose a sound" else "Choose sounds"; private val box = vbox(a); private val list = vbox(a); private val field = edit(a, "Search"); private var all: List<Song>? = null; private val on = LinkedHashSet<Song>()
    override val view: View = scroll(a, box)
    init { box.addView(field); box.addView(list); field.addTextChangedListener(object : android.text.TextWatcher { override fun afterTextChanged(t: android.text.Editable) = draw(); override fun beforeTextChanged(t: CharSequence?, x: Int, y: Int, z: Int) {}; override fun onTextChanged(t: CharSequence?, x: Int, y: Int, z: Int) {} }) }
    private fun draw() { list.removeAllViews(); val q = field.text.toString().trim(); val l = (all ?: return).filter { q.isEmpty() || it.name.contains(q, true) || it.by.contains(q, true) || it.folder.contains(q, true) }; if (l.isEmpty()) { list.addView(small(a, if (q.isEmpty()) "No sounds on this phone" else "Nothing found")); return }
        for (s in l.take(200)) list.addView(optRow(a, s.name, listOf(Media.clock(s.dur), Tools.size(s.size), s.folder).joinToString("  ·  "), IconView(a, "check", if (s in on) Ui.accent else 0, 22)).apply { isFocusable = true; Ui.pressable(this); contentDescription = s.name + if (s in on) ", chosen" else ""; setOnClickListener { if (limit == 1) give(listOf(s.uri)) else { if (!on.remove(s) && (limit == 0 || on.size < limit)) on += s; draw(); a.headline(title, if (on.isEmpty()) "" else "${on.size} chosen") } } })
        if (l.size > 200) list.addView(small(a, "Write a part of the name to find the others")) }
    override fun head(box: LinearLayout) { if (limit != 1) box.addView(IconBtn(a, "check", "Done", Ui.accent) { if (on.isEmpty()) a.toast("Choose a sound first") else give(on.map { it.uri }) }) }
    override fun start() { if (all == null) { val app = a.applicationContext; bg { val l = Song.all(app); ui { all = l; draw() } } } }
}
