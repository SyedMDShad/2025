package com.shad.photosearch

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.shad.syed.core.*
import com.shad.syed.core.Ui

class AlbumsTab(private val a: MainActivity) : Screen {
    override val title = "Albums"; private val list = LowList(a, Ui.dp(a, 104)); override val view: View = list; private val top = vbox(a); private var l: List<Album> = emptyList(); private val cols = 3; private var seen = -1; private var style = -1
    private val ear: () -> Unit = { draw() }
    private class H(val v: LinearLayout, val pic: android.widget.ImageView?, val name: TextView?, val num: TextView?, val lock: View?) : RecyclerView.ViewHolder(v)
    private val ad = object : RecyclerView.Adapter<H>() { override fun getItemCount() = l.size + 1; override fun getItemViewType(i: Int) = if (i == 0) 1 else 0
        override fun onCreateViewHolder(p: ViewGroup, t: Int): H { if (t == 1) return H(top.apply { layoutParams = RecyclerView.LayoutParams(-1, -2) }, null, null, null, null)
            val pic = android.widget.ImageView(a); rounded(pic, minOf(22, AppTheme.look?.radius ?: 20)); val lock = iconTile(a, "lock", Ui.accent, 44); val f = object : FrameLayout(a) { override fun onMeasure(w: Int, h: Int) = super.onMeasure(w, w) }.apply { addView(pic, FrameLayout.LayoutParams(-1, -1)); addView(lock, FrameLayout.LayoutParams(Ui.dp(a, 44), Ui.dp(a, 44), Gravity.CENTER)) }
            val nm = Ui.label(a, "", 13.5f, Ui.text, true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(Ui.dp(a, 3), Ui.dp(a, 8), 0, 0) }; val nu = Ui.label(a, "", 12f, Ui.muted).apply { setPadding(Ui.dp(a, 3), Ui.dp(a, 3), 0, 0) }
            val v = vbox(a).apply { layoutParams = RecyclerView.LayoutParams(-1, -2); val q = Ui.dp(a, 5); setPadding(q, q, q, Ui.dp(a, 10)); addView(f, LinearLayout.LayoutParams(-1, -2)); addView(nm); addView(nu); isFocusable = true; Ui.pressable(this) }; return H(v, pic, nm, nu, lock) }
        override fun onBindViewHolder(h: H, i: Int) { if (i == 0) return; val x = l[i - 1]; val k = x.locked; if (k) { h.pic!!.show(null); h.pic.background = Ui.roundBg(a, Ui.track, 0, 0) } else { h.pic!!.background = null; h.pic.show(x.items[0]) }; h.lock!!.visibility = if (k) View.VISIBLE else View.GONE; h.name!!.text = x.name; h.num!!.text = if (k) "Locked" else "%,d".format(java.util.Locale.ENGLISH, x.items.size) + if (Opt.albumSort == 2) "  ·  " + Lib.size(x.items) else ""; h.v.setOnClickListener { AlbumPage.open(a, x) }; h.v.setOnLongClickListener { if (x.locked) Lock.guard(a, !Opt.byFinger(x.key)) { AlbumPage.menu(a, x) } else AlbumPage.menu(a, x); true } } }
    init { list.layoutManager = GridLayoutManager(a, cols).apply { spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() { override fun getSpanSize(i: Int) = if (i == 0) cols else 1 } }; list.adapter = ad; list.itemAnimator = null; list.clipToPadding = false; val q = Ui.dp(a, 11); list.setPadding(q, 0, q, 0); list.overScrollMode = View.OVER_SCROLL_NEVER }
    private fun draw() { l = Lib.albums; top.removeAllViews(); top.addView(boxGrid(a, "albums")); groupRow(a)?.let { top.addView(it) }; top.addView(hbox(a).apply { setPadding(Ui.dp(a, 6), Ui.dp(a, 16), 0, Ui.dp(a, 8)); addView(Ui.label(a, "On this phone", 18f, Ui.text, true).apply { typeface = Ui.head }, LinearLayout.LayoutParams(0, -2, 1f)); addView(Ui.chip(a, listOf("Newest", "Name", "Biggest")[Opt.albumSort.coerceIn(0, 2)] + "  ⌄", false) { sortSheet(a, listOf("Newest", "Name", "Biggest"), Opt.albumSort) { Opt.albumSort = it; Lib.sort() } }) }); ad.notifyDataSetChanged(); a.headline(title, if (l.isEmpty()) "" else n(l.size, "album")) }
    override fun head(box: LinearLayout) { box.addView(NamedBtn(a, "search", "Search") { a.open("Search", SearchPage(a)) }); box.addView(NamedBtn(a, "gear", "Settings") { a.open("Settings", SettingsPage(a)) }) }
    override fun start() { Lib.listen(ear); draw(); Groups.look(a); People.fresh(a) }
    override fun stop() = Lib.unlisten(ear)
}
