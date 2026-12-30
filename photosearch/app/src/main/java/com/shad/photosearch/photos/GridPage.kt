package com.shad.photosearch

import android.content.Intent
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui

interface Chooser { val choosing: Boolean }

/** a page with something behind the lock on it */
interface Hidden { val secret: Boolean get() = true }

class Todo(val icon: String, val name: String, val act: (List<Media>) -> Unit)

/** A page of pictures with a bar of things to do for the chosen ones. */
abstract class GridPage(protected val a: MainActivity, override val title: String, heads: Boolean, top: View? = null, private val kind: Int = Viewing.NORMAL, fixed: View? = null, low: View? = null) : Screen, Chooser {
    private val box = FrameLayout(a); override val view: View = if (fixed == null) box else vbox(a).apply { addView(fixed); addView(box, LinearLayout.LayoutParams(-1, 0, 1f)) }
    val grid: Grid = Grid(a, heads, top, low) { l, i, v -> opened(); show(l, i, v) }
    /** what a touch on a picture opens */
    open fun show(l: List<Media>, i: Int, v: View?) = a.view(l, i, kind, v, spot)
    /** the name under which this list can be found again after Android closed the app; null = not */
    open val spot: String? get() = null
    private val days = heads
    /** the biggest files first, with the size on each */
    var bySize = false; set(v) { if (field == v) return; field = v; if (!on) return; draw(); grid.list.scrollToPosition(0); a.headline(); if (choosing) chosen() }
    open fun opened() {}
    private val bar = hbox(a).apply { val q = Ui.dp(a, 6); setPadding(q, q, q, q); background = if (Soft.on) Soft.raised(Ui.dp(a, 28).toFloat(), 6f) else Ui.roundBg(a, AppTheme.look?.let { Look.over(it.track, it.solid) } ?: Ui.bg1, 28); elevation = Ui.dp(a, 10).toFloat(); visibility = View.GONE; isClickable = true }
    override val choosing get() = grid.choosing
    private val ear: () -> Unit = { draw() }; protected var on = false; private var shown: List<Media>? = null; private var how = ""
    init { box.addView(grid, FrameLayout.LayoutParams(-1, -1)); box.addView(bar, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)); grid.onChoose = { chosen() } }
    abstract fun list(): List<Media>
    open val nothing = "Nothing here yet"
    open fun sub(l: List<Media>): String { val v = l.count { it.video }; val p = l.size - v; return listOfNotNull(if (p > 0) n(p, "photo") else null, if (v > 0) n(v, "video") else null).joinToString(", ") }
    open fun todos(): List<Todo> = normal(a) { grid.choose(false) }
    open fun more(box: LinearLayout) {}
    open val ordered = true
    /** can be put in order by size */
    open val sizes = true
    private var words: ((Media) -> String)? = null; private var wordsKept = false
    private var titleNow = ""
    open fun name() = title
    fun draw() { if (!on) return; val l = list(); val h = "${Opt.newest}${Opt.group}${Opt.columns}${Lib.ready}$bySize"
        if (l !== shown || h != how) { val turned = how.isNotEmpty() && how.endsWith("true") != bySize; shown = l; how = h; grid.columnsNow(); if (!wordsKept) { wordsKept = true; words = grid.label }; grid.heads = days && !bySize; grid.label = if (bySize) { m -> Lib.size(listOf(m)) } else words
            grid.set(if (bySize) sized(l) else if (!ordered) l else if (!Opt.newest) l.reversed() else l, if (Lib.ready || kind != Viewing.NORMAL) nothing else if (Lib.allowed(a)) "Looking for your pictures…" else "", turned); placed() }; if (!choosing) a.headline(name(), sub(l)) }
    open fun placed() {}
    open fun sized(l: List<Media>) = l.sortedByDescending { it.size }
    private fun chosen() { val c = grid.chosen.size; if (choosing) a.headline(if (c == 0) "Choose" else "$c chosen", if (c == 0) "Touch, or pull a finger across" else Lib.size(grid.chosen.toList())) else a.headline(name(), sub(grid.media))
        if (choosing && bar.visibility != View.VISIBLE) { bar.removeAllViews(); for (t in todos()) bar.addView(vbox(a).apply { gravity = Gravity.CENTER; minimumHeight = Ui.dp(a, 54); isFocusable = true; Ui.pressable(this); addView(IconView(a, t.icon, if (t.icon == "trash") Ui.bad else Ui.text, 21)); addView(Ui.label(a, t.name, 11f, if (t.icon == "trash") Ui.bad else Ui.text).apply { gravity = Gravity.CENTER; maxLines = 1; setPadding(0, Ui.dp(a, 5), 0, 0) }); setOnClickListener { val l = grid.chosen.toList(); if (l.isEmpty()) a.toast("Choose pictures first") else t.act(l) } }, LinearLayout.LayoutParams(0, -2, 1f))
            (bar.layoutParams as FrameLayout.LayoutParams).apply { val m = Ui.dp(a, 14); setMargins(m, 0, m, a.bottomInset + Ui.dp(a, 12)) }; bar.visibility = View.VISIBLE; bar.translationY = Ui.dp(a, 90).toFloat(); bar.animate().translationY(0f).setDuration(200).start() }
        else if (!choosing) bar.visibility = View.GONE
        a.changed() }
    /** year, then month, then day; each step can already be the place to go to */
    protected fun dates() { val l = grid.media; if (l.isEmpty()) return; val s = Sheet(a, "Go to a date"); val years = flow(a); val months = flow(a); val days = flow(a); val go = vbox(a); val c = java.util.Calendar.getInstance()
        class At(val y: Int, val m: Int, val d: Int); val all = l.map { c.timeInMillis = it.taken; At(c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH), c.get(java.util.Calendar.DAY_OF_MONTH)) }; var y = -1; var m = -1; val names = java.text.DateFormatSymbols(java.util.Locale.ENGLISH).months
        fun jump(yy: Int, mm: Int, dd: Int) { c.clear(); c.set(yy, maxOf(0, mm), maxOf(1, dd)); val from = c.timeInMillis; c.add(if (dd > 0) java.util.Calendar.DAY_OF_MONTH else if (mm >= 0) java.util.Calendar.MONTH else java.util.Calendar.YEAR, 1); val to = c.timeInMillis; s.close(); bySize = false; grid.jump(from, to) }
        fun head(t: String) = Ui.label(a, t, 13f, Ui.muted, true).apply { setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 4)) }
        fun draw() { years.removeAllViews(); months.removeAllViews(); days.removeAllViews(); go.removeAllViews()
            for ((k, v) in all.groupingBy { it.y }.eachCount().toSortedMap(reverseOrder())) years.addView(Ui.chip(a, "$k  ·  $v", k == y) { y = k; m = -1; draw() })
            if (y > 0) for ((k, v) in all.filter { it.y == y }.groupingBy { it.m }.eachCount().toSortedMap()) months.addView(Ui.chip(a, "${names[k].take(3)}  ·  $v", k == m) { m = k; draw() })
            if (y > 0 && m >= 0) for ((k, v) in all.filter { it.y == y && it.m == m }.groupingBy { it.d }.eachCount().toSortedMap()) days.addView(Ui.chip(a, "$k", false) { jump(y, m, k) }.apply { contentDescription = "$k ${names[m]}, $v" })
            if (y > 0) go.addView(Ui.button(a, "Go to " + (if (m >= 0) names[m] + " " else "") + y) { jump(y, m, 0) }.apply { layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(a, 14) } }) }
        s.box.addView(head("Year")); s.box.addView(years); s.box.addView(months); s.box.addView(days); s.box.addView(go); draw(); s.show() }
    /** the colour of the title and of the buttons beside it */
    protected val headInk get() = if (headPaint != 0) Ui.onFill else Ui.text
    protected open fun orders() = orderSheet(a, this) { row("calendar", "Go to a date") { dates() } }
    override fun head(box: LinearLayout) { if (!choosing && !ordered && sizes && grid.media.size > 1) box.addView(NamedBtn(a, "sort", "Biggest", if (bySize && headPaint == 0) Ui.accent else headInk, "Biggest first") { bySize = !bySize }); if (choosing) { if (sizes) box.addView(NamedBtn(a, "sort", "Biggest", if (bySize && headPaint == 0) Ui.accent else headInk, "Biggest first") { bySize = !bySize }); box.addView(NamedBtn(a, "select", "All", headInk, about = "Choose all") { grid.chooseAll() }); box.addView(NamedBtn(a, "close", "Cancel", headInk) { grid.choose(false) }) } else more(box) }
    override fun onBack(): Boolean { if (choosing) { grid.choose(false); return true }; return false }
    private var watched = Watch.turn
    override fun start() { on = true; Lib.listen(ear); draw(); if (watched != Watch.turn) { watched = Watch.turn; grid.marks() }; Viewing.last?.let { grid.showItem(it); Viewing.last = null } }
    override fun stop() { on = false; Lib.unlisten(ear) }
    companion object {
        fun normal(a: MainActivity, key: String = "", end: () -> Unit) = listOf(Todo("send", "Share") { Act.share(a, it) }, Todo("heart", "Favorite") { l -> Act.favorite(a, l) { end() } }, Todo("folder", "Move") { l -> Act.put(a, l, true) { end() } }, Todo("trash", "Delete") { l -> Act.trash(a, l) { end() } },
            Todo("dots", "More") { l -> Sheet(a, n(l.size), Lib.size(l)).apply { row("clone", "Copy to an album") { Act.put(a, l, false) { end() } }; row("lock", "Hide") { Act.hide(a, l) { end() } }
                val g = Groups.of(key); if (g != null) row("close", "Take out of this group", "It stays where it is on the phone") { Groups.move(l, key, false); end() }
                if (key.startsWith("p:")) row("close", "Not this person", "The picture stays, the face goes to somebody else") { People.out(a, key.substring(2).toLong(), l); end() }
                row("apps", "Put in a group") { Sheet(a, "Put in").apply { for (x in Groups.ALL) if (x.key != key) row(x.icon, x.name) { Groups.move(l, x.key, true); if (g != null && g.words && x.words) Groups.move(l, key, false); a.toast("${n(l.size)} in ${x.name}"); end() } }.show() }
                row("people", "Who is this?", "Put them with a person by hand") { whoIs(a, l, end) }
                val p = l.filter { !it.video }; if (p.size in 2..9 && p.size == l.size) row("apps", "Make a collage") { CollageActivity.open(a, p.map { it.uri }); end() }
                if (l.all { it.video }) row("cut", "Edit as one video") { StudioActivity.open(a, l.map { it.uri }); end() }
                if (p.isNotEmpty() && p.size == l.size) row("print", "Make a PDF") { makePdf(a, p.map { it.uri }) { end() } }; row("cloud", "Send to Google Photos") { Act.toGoogle(a, l) }; row("upload", "Upload to Drive", "Into a folder you choose") { Drive.media(a, l) }; row("secure", "Send to ${SendOut.SECURE}", SendOut.SAMSUNG) { Act.secure(a, l) } }.show() })
    }
}

/** asks for what is still missing, at the top of the first page */
class NeedCard(private val a: MainActivity) : LinearLayout(a) {
    init { orientation = VERTICAL }
    fun draw() { removeAllViews(); val pics = Lib.allowed(a); if (pics && Safe.allowed()) return
        addView(Ui.card(a).apply { addView(Ui.title(a, if (pics) "Allow all files access" else "Let the app see your pictures")); addView(Ui.label(a, if (pics) "Needed to delete, move and hide right here." else "They stay on this phone.", 13.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, 0, 0, Ui.dp(a, 12)) }); addView(Ui.button(a, "Allow") { if (pics) Act.ready(a) {} else if (a.shouldShowRequestPermissionRationale(android.Manifest.permission.READ_MEDIA_IMAGES) || !Opt.bool("asked", false)) { Opt.set("asked", true); a.askPictures() } else a.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.packageName))) }) }) }
}
