package com.shad.photosearch

import android.content.Intent
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui

class PeoplePage(private val a: MainActivity) : Screen {
    override val title = "People"; override val tag = "people"; private val box = vbox(a); override val view: View = scroll(a, box); private val state = Ui.card(a); private val ask = Ui.card(a); private val grid = vbox(a); private var all = false; private var on = false; private var seen = -1; private var most = 300
    private val line = Ui.label(a, "", 14f, Ui.text).apply { setLineSpacing(0f, 1.15f) }; private val go = Ui.button(a, "Look now", false) { now() }
    init { state.addView(line); state.addView(go, LinearLayout.LayoutParams(-2, -2).apply { topMargin = Ui.dp(a, 12) }); box.addView(state); box.addView(ask); box.addView(grid); ask.visibility = View.GONE }
    private val ear: () -> Unit = { if (seen != Lib.version) draw() }
    private val beat = object : Runnable { override fun run() { say(); if (on) PageClock.next(this, 1500) } }
    override fun start() { on = true; Lib.listen(ear); People.fresh(a); bg { People.left(a.applicationContext) }; draw(); PageClock.stop(beat); beat.run() }
    override fun stop() { on = false; Lib.unlisten(ear); PageClock.stop(beat) }
    override fun head(box: LinearLayout) { box.addView(NamedBtn(a, "sort", "Order") { sortSheet(a, People.ORDERS, People.order) { People.order = it; draw() } }); box.addView(NamedBtn(a, "dots", "More") { menu() }) }
    private fun now() { a.askPerms(android.Manifest.permission.POST_NOTIFICATIONS) { Indexer.facesFirst = true; a.startForegroundService(Intent(a, ScanService::class.java)); a.toast("It looks while Gallery is open. After that it goes on when the phone charges") } }
    private fun say() { val w = People.waiting; val s = Indexer.status; val busy = Indexer.running && s.isNotEmpty(); state.visibility = if (People.on && w <= 0 && !busy && People.list.isNotEmpty()) View.GONE else View.VISIBLE
        line.text = if (!People.on) "People is off. No faces are looked for." else if (busy) "$s. You can leave this page." else if (w > 0) "${n(w, "picture")} still to look at. It is done by itself while the phone charges, and nothing leaves the phone." else if (People.list.isEmpty()) "No faces found yet. New pictures are looked at while the phone charges, and nothing leaves the phone." else ""
        go.text = if (People.on) "Look now" else "Turn on"; go.visibility = if (busy || People.on && w <= 0) View.GONE else View.VISIBLE; go.setOnClickListener { if (People.on) now() else { People.on = true; bg { People.left(a.applicationContext) }; say() } } }
    private fun draw() { seen = Lib.version; grid.removeAllViews(); val z = People.ordered(People.shown(all), People.order); val l = z.take(most); val g = Ui.dp(a, 5); var row: LinearLayout? = null
        l.forEachIndexed { i, (p, k) -> if (i % 3 == 0) { row = LinearLayout(a); grid.addView(row, LinearLayout.LayoutParams(-1, -2)) }; row!!.addView(vbox(a).apply { gravity = Gravity.CENTER_HORIZONTAL; setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 8)); addView(People.round(a, p.face, 92)); addView(Ui.label(a, People.word(p), 13.5f, if (p.name.isEmpty()) Ui.accent else Ui.text, true).apply { gravity = Gravity.CENTER; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(0, Ui.dp(a, 8), 0, 0); if (p.name.isEmpty()) setOnClickListener { rename(a, p.id) } }); addView(Ui.label(a, "%,d".format(java.util.Locale.ENGLISH, k), 12f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 3), 0, 0) })
            contentDescription = "${p.name.ifEmpty { "Person without a name" }}, ${n(k, "picture")}"; isFocusable = true; Ui.pressable(this); setOnClickListener { a.open(p.name.ifEmpty { "Person" }, AlbumPage(a, People.key(p), p.name.ifEmpty { "Person" })) }; setOnLongClickListener { personMenu(a, p.id); true } }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(g, 0, g, 0) }) }
        row?.let { while (it.childCount < 3) it.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f).apply { setMargins(g, 0, g, 0) }) }
        if (z.size > most) grid.addView(flow(a).apply { setPadding(0, Ui.dp(a, 10), 0, 0); addView(Ui.chip(a, "Show ${n(z.size - most, "more person", "more people")}", false) { most += 300; draw() }) })
        val more = People.shown(true).size - People.shown(false).size; if (more > 0) grid.addView(flow(a).apply { setPadding(0, Ui.dp(a, 10), 0, 0); addView(Ui.chip(a, if (all) "Only those in $FEW pictures or more" else "Show ${n(more, "person", "people")} with fewer pictures", false) { all = !all; draw() }) })
        a.headline(title, if (l.isEmpty()) "" else n(z.size, "person", "people") + if (People.on && People.films > 0) ", ${n(People.films, "video")} wait for the charger" else ""); People.maybe(a) { same(it) } }
    private val FEW get() = People.FEW
    /** two that look alike: one tap makes them one, or keeps them two for good */
    private fun same(p: Pair<Long, Long>?) { ask.removeAllViews(); val x = p?.let { People.of(it.first) }; val y = p?.let { People.of(it.second) }; if (x == null || y == null) { ask.visibility = View.GONE; return }; ask.visibility = View.VISIBLE; ask.addView(Ui.title(a, if (x.name.isNotEmpty() || y.name.isNotEmpty()) "Is this also ${x.name.ifEmpty { y.name }}?" else "Is this the same person?"))
        ask.addView(hbox(a).apply { for (q in listOf(x, y)) addView(People.round(a, q.face, 84).apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(a, 12); setOnClickListener { a.open(q.name.ifEmpty { "Person" }, AlbumPage(a, People.key(q), q.name.ifEmpty { "Person" })) } }) })
        ask.addView(flow(a).apply { setPadding(0, Ui.dp(a, 12), 0, 0); addView(Ui.button(a, "Yes, the same") { ask.visibility = View.GONE; People.answered(x.id, y.id); val (from, into) = if (x.name.isEmpty() && y.name.isNotEmpty()) x to y else y to x; People.join(a, from.id, into.id) }); addView(Ui.button(a, "No, two people", false) { ask.visibility = View.GONE; People.different(a, x.id, y.id) }) }) }
    private fun menu() = Sheet(a, "People", "Faces are found and compared on this phone only.").apply { val h = People.list.filter { it.hidden }
        if (h.isNotEmpty()) row("restore", "Show hidden people", n(h.size, "person", "people")) { val s = Sheet(a, "Hidden people"); for (p in h) s.box.addView(hbox(a).apply { setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 6)); addView(People.round(a, p.face, 54)); addView(Ui.label(a, p.name.ifEmpty { "No name" }, 15f, Ui.text).apply { setPadding(Ui.dp(a, 12), 0, 0, 0) }, LinearLayout.LayoutParams(0, -2, 1f)); addView(Ui.chip(a, "Show", false) { s.close(); People.hide(a, p.id, false) }) }); s.show() }
        if (People.on) row("moon", "Turn off", "No more faces are looked for. Names stay") { People.on = false; say() }
        row("trash", "Delete everything about faces", "Names and groups go. No picture is touched", Ui.bad) { Sheet(a, "Delete all names and groups of People?", "Your pictures stay as they are. People is turned off too.").apply { buttons("Delete", true) { People.on = false; People.wipe(a); true } }.show() } }.show()
}

fun rename(a: MainActivity, id: Long, then: (String) -> Unit = {}) { val p = People.of(id) ?: return; Act.askName(a, if (p.name.isEmpty()) "Who is this?" else "Change the name", p.name, "Name", "Save") { t -> val o = People.list.firstOrNull { it.id != id && it.name.equals(t, true) }
        if (o == null) { People.name(a, id, t); then(t) } else Sheet(a, "$t is already there", "Is this the same $t? Then both become one.").apply { row("check", "Yes, the same person") { People.join(a, id, o.id); if (a.page is AlbumPage) a.pop() }; row("people", "No, somebody else with this name") { People.name(a, id, t); then(t) } }.show(); null } }

/** the owner chooses pictures of this person */
fun addTo(a: MainActivity, id: Long) { PickActivity.many = null; a.ask(Intent(a, PickActivity::class.java).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true).putExtra("inside", true)) { val p = PickActivity.many; PickActivity.many = null; if (!p.isNullOrEmpty()) { People.into(a, id, p); a.toast("${n(p.size, "picture")} added") } } }

/** who is in the chosen pictures: somebody known, or somebody new */
fun whoIs(a: MainActivity, l: List<Media>, end: () -> Unit) { if (!People.loaded) People.show(a); val s = Sheet(a, "Who is in ${if (l.size == 1) "this picture" else "these ${l.size} pictures"}?"); s.row("plus", "Somebody new") { Act.askName(a, "Who is this?", "", "Name", "Save") { t -> val o = People.list.firstOrNull { it.name.equals(t, true) }; if (o != null) People.into(a, o.id, l) else People.born(a, t, l); a.toast("Added to $t"); end(); null } }
    for ((q, k) in People.shown(true).take(200)) s.box.addView(hbox(a).apply { setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 6)); addView(People.round(a, q.face, 54)); addView(vbox(a).apply { setPadding(Ui.dp(a, 12), 0, 0, 0); addView(Ui.label(a, q.name.ifEmpty { "No name" }, 15f, Ui.text)); addView(Ui.label(a, n(k, "picture"), 12f, Ui.muted).apply { setPadding(0, Ui.dp(a, 3), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f)); isFocusable = true; Ui.pressable(this); setOnClickListener { s.close(); People.into(a, q.id, l); a.toast("Added" + if (q.name.isEmpty()) "" else " to ${q.name}"); end() } }); s.show() }

fun personMenu(a: MainActivity, id: Long) { val p = People.of(id) ?: return; val open = a.page is AlbumPage; fun again(t: String) { if (open) { a.pop(); mainHandler.postDelayed({ a.open(t, AlbumPage(a, "p:$id", t)) }, 250) } }
    Sheet(a, p.name.ifEmpty { "Person" }, n(p.ids.size, "picture")).apply { row("edit", if (p.name.isEmpty()) "Add a name" else "Change the name") { rename(a, id) { again(it) } }
        row("image", "Add pictures by hand", "Where the face was not found") { addTo(a, id) }
        row("clone", "Join with another", "When one person is here twice") { val s = Sheet(a, "Who is the same person?"); for ((q, k) in People.shown(true).filter { it.first.id != id }.take(120)) s.box.addView(hbox(a).apply { setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 6)); addView(People.round(a, q.face, 54)); addView(vbox(a).apply { setPadding(Ui.dp(a, 12), 0, 0, 0); addView(Ui.label(a, q.name.ifEmpty { "No name" }, 15f, Ui.text)); addView(Ui.label(a, n(k, "picture"), 12f, Ui.muted).apply { setPadding(0, Ui.dp(a, 3), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f)); isFocusable = true; Ui.pressable(this); setOnClickListener { s.close()
            Sheet(a, "Make them one person?", "This cannot be taken apart again in one step.").apply { buttons("Join") { val (from, into) = if (q.name.isEmpty() && p.name.isNotEmpty()) q.id to id else id to q.id; People.join(a, from, into); if (open && from == id) a.pop(); true } }.show() } }); s.show() }
        row("moon", "Hide this person", "The pictures stay everywhere else") { People.hide(a, id, true); if (open) a.pop() }
        row("info", "Somebody else in here?", "Select those pictures, More, Not this person") { } }.show() }
