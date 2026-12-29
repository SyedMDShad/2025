package com.shad.photosearch

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.shad.syed.core.*
import com.shad.syed.core.Ui

class ArrangePage(private val a: MainActivity, private var p: String) : Screen {
    private val box = vbox(a); override val view: View = box; private val list = RecyclerView(a); private var l = ArrayList(Boxes.places(p))
    private val touch: ItemTouchHelper = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0) {
        override fun onMove(r: RecyclerView, x: RecyclerView.ViewHolder, y: RecyclerView.ViewHolder): Boolean { val i = x.bindingAdapterPosition; val j = y.bindingAdapterPosition; if (i < 0 || j < 0 || l[i].box.group != l[j].box.group) return false; l.add(j, l.removeAt(i)); ad.notifyItemMoved(i, j); return true }
        override fun onSwiped(x: RecyclerView.ViewHolder, d: Int) {}; override fun isLongPressDragEnabled() = true
        override fun clearView(r: RecyclerView, x: RecyclerView.ViewHolder) { super.clearView(r, x); Boxes.save(p, l) } })
    private class H(val box: LinearLayout) : RecyclerView.ViewHolder(box)
    private val ad: RecyclerView.Adapter<H> = object : RecyclerView.Adapter<H>() { override fun getItemCount() = l.size; override fun onCreateViewHolder(v: ViewGroup, t: Int) = H(hbox(a).apply { layoutParams = RecyclerView.LayoutParams(-1, -2).apply { setMargins(0, 0, 0, Ui.dp(a, 8)) }; background = Ui.cardBg(a); val q = Ui.dp(a, 12); setPadding(q, q, q, q) })
        @android.annotation.SuppressLint("ClickableViewAccessibility")
        override fun onBindViewHolder(h: H, i: Int) { val x = l[i]; h.box.removeAllViews(); h.box.alpha = if (x.on) 1f else 0.55f
            h.box.addView(iconTile(a, x.box.icon, if (p == "tools") Boxes.ink(x.box.group) else Ui.accent, 36)); h.box.addView(vbox(a).apply { addView(Ui.label(a, x.box.name, 14.5f, Ui.text, true).apply { maxLines = 2 }); if (x.box.group.isNotEmpty()) addView(Ui.label(a, x.box.group, 12f, Ui.muted).apply { setPadding(0, Ui.dp(a, 3), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f))
            h.box.addView(SwitchView(a, x.on) { on -> x.on = on; Boxes.save(p, l); h.box.alpha = if (on) 1f else 0.55f }.apply { (layoutParams as LinearLayout.LayoutParams).marginStart = Ui.dp(a, 8) })
            h.box.addView(FrameLayout(a).apply { layoutParams = LinearLayout.LayoutParams(Ui.dp(a, 40), Ui.dp(a, 44)); contentDescription = "Hold and move"; addView(IconView(a, "list3", Ui.muted, 22), FrameLayout.LayoutParams(Ui.dp(a, 22), Ui.dp(a, 22), Gravity.CENTER)); setOnTouchListener { _, e -> if (e.actionMasked == android.view.MotionEvent.ACTION_DOWN) touch.startDrag(h); false } }) } }
    init { val q = Ui.dp(a, 14); box.setPadding(q, 0, q, 0); box.addView(SegControl(a, listOf("folder" to "Albums", "wand" to "Tools"), if (p == "albums") 0 else 1) { i -> p = if (i == 0) "albums" else "tools"; l = ArrayList(Boxes.places(p)); ad.notifyDataSetChanged() }); box.addView(Ui.label(a, "Pull the lines to move a box. A tool stays in its group.", 12.5f, Ui.muted).apply { setPadding(Ui.dp(a, 4), Ui.dp(a, 12), 0, Ui.dp(a, 12)) })
        list.layoutManager = LinearLayoutManager(a); list.adapter = ad; list.clipToPadding = false; list.setPadding(0, 0, 0, Ui.dp(a, 60)); touch.attachToRecyclerView(list); box.addView(list, LinearLayout.LayoutParams(-1, 0, 1f)) }
    override fun head(box: LinearLayout) { box.addView(NamedBtn(a, "restore", "Reset") { Boxes.reset(p); l = ArrayList(Boxes.places(p)); ad.notifyDataSetChanged() }) }
}
