package com.shad.photosearch

import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui

class AlbumPage private constructor(a: MainActivity, private val key: String, name: String, private val top: LinearLayout?) : GridPage(a, name, key != "favorites", top), Hidden {
    constructor(a: MainActivity, key: String, name: String) : this(a, key, name, if (key.startsWith("p:")) vbox(a) else null)
    /** a person: everything, only photos, only videos */
    private var only = 0; private var from: List<Media>? = null; private var part: List<Media> = emptyList(); private var said = ""
    override val secret get() = Lib.album(key)?.locked == true
    override val tag = "album:$key:$name"
    override fun list(): List<Media> { val l = Lib.album(key)?.items ?: emptyList(); if (only == 0) return l; if (from !== l) { from = l; part = l.filter { it.video == (only == 2) } }; return part }
    /** the face, how many photos and videos, and which of them to see */
    private fun person() { val t = top ?: return; val p = People.of(key.substring(2).toLongOrNull() ?: return) ?: return; val l = Lib.album(key)?.items ?: emptyList(); val v = l.count { it.video }; val now = "$only ${l.size} $v ${p.face.id}"; if (now == said) return; said = now; t.removeAllViews()
        t.addView(hbox(a).apply { val q = Ui.dp(a, 6); setPadding(q, q, q, Ui.dp(a, 12)); addView(People.round(a, p.face, 64)); addView(vbox(a).apply { setPadding(Ui.dp(a, 16), 0, 0, 0); addView(Ui.label(a, n(l.size - v, "photo"), 16f, Ui.text, true)); addView(Ui.label(a, n(v, "video"), 14f, Ui.muted).apply { setPadding(0, Ui.dp(a, 6), 0, 0) }) }) })
        t.addView(flow(a).apply { for ((i, s) in listOf("All", "Photos", "Videos").withIndex()) addView(Ui.chip(a, s, i == only) { if (i != only) { only = i; from = null; draw(); person(); grid.list.scrollToPosition(0) } }) })
        t.addView(Ui.label(a, "New videos are read only while charging", 12.5f, Ui.muted).apply { setPadding(Ui.dp(a, 4), Ui.dp(a, 6), 0, Ui.dp(a, 6)) }) }
    override fun start() { if (Lib.album(key)?.locked == true && !Lock.openPrivate) { mainHandler.post { if (a.page === this) a.pop() }; return }; super.start() }
    override val spot get() = key
    /** set when Android had closed the app: the picture to come back to */
    var back: Pair<Long, Int>? = null
    override fun placed() { person(); val b = back ?: return; if (grid.media.isEmpty()) return; back = null; grid.goTo(b.first, b.second) }
    override fun stop() { if (on && grid.media.isNotEmpty()) { val (id, t) = grid.place(); Api.sp.edit().putString("pg_key", key).putLong("pg_id", id).putInt("pg_top", t).apply() }; super.stop() }
    override fun more(box: LinearLayout) { box.addView(NamedBtn(a, "sort", "Order") { orders() }); box.addView(NamedBtn(a, "select", "Select") { grid.choose(true) }); if (Lib.album(key)?.dir != null) box.addView(NamedBtn(a, "dots", "More") { menu(a, Lib.album(key) ?: return@NamedBtn) }) else if (key.startsWith("g:")) { if (key == "g:nid") box.addView(NamedBtn(a, "idcard", "ID page", about = "Both sides on one page") { Pick.some(a, 2, album = key) { l -> PageActivity.open(a, "card", *l.map { it.uri }.toTypedArray()) } }); box.addView(NamedBtn(a, "dots", "More") { groupMenu(a, key) }) } else if (key.startsWith("p:")) { box.addView(NamedBtn(a, "plus", "Add", about = "Add pictures of this person") { addTo(a, key.substring(2).toLong()) }); box.addView(NamedBtn(a, "dots", "More") { personMenu(a, key.substring(2).toLong()) }) } }
    override fun todos() = normal(a, key) { grid.choose(false) }
    companion object {
        fun open(a: MainActivity, x: Album) { if (x.locked) Lock.guard(a, !Opt.byFinger(x.key)) { a.open(x.name, AlbumPage(a, x.key, x.name)) } else a.open(x.name, AlbumPage(a, x.key, x.name)) }
        fun menu(a: MainActivity, x: Album) = Sheet(a, x.name, "${n(x.items.size)}, ${Lib.size(x.items)}").apply {
            row("play", "Slideshow") { Viewing.show = true; a.view(x.items, 0) }
            if (x.locked) row("unlock", "Take the lock off") { Lock.guard(a, !Opt.byFinger(x.key)) { Opt.lockFlip(x.key); a.toast("${x.name} is open again") } } else row("lock", "Lock this album") { AlbumLock.ask(a, x) }
            row(if (Opt.quiet(x.key)) "check" else "moon", if (Opt.quiet(x.key)) "Show on the Photos page" else "Hide from the Photos page") { Opt.quietFlip(x.key) }
            row("wall", "Use for the wallpaper") { Walls.album(a, x.key, x.name); a.open("Wallpaper", WallPage(a)) }
            row("lock", "Hide this folder", "Its pictures, videos and other files go to Private") { Act.hideFolder(a, x) { if (a.depth > 1) a.pop() } }
            row("trash", "Delete the album", "To the bin", Ui.bad) { Act.trash(a, x.items) { if (a.depth > 1) a.pop() } } }.show()
    }
}
