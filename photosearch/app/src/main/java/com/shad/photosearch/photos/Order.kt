package com.shad.photosearch

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui

/** A big button of a sheet: an icon over a word. */
fun tile(a: android.content.Context, icon: String, name: String, on: Boolean, sub: String = "", act: () -> Unit): View = Boxy.box(a, icon, name, sub, act = act)

/** the same where one of several is the chosen one */
fun choice(a: android.content.Context, icon: String, name: String, on: Boolean, act: () -> Unit): View = Boxy.box(a, icon, name, chosen = on, act = act)

/** buttons of the same width beside each other */
fun tiles(a: android.content.Context, vararg v: View): LinearLayout = LinearLayout(a).apply { layoutParams = LinearLayout.LayoutParams(-1, -2); clipChildren = false; setPadding(0, Ui.dp(a, 6), 0, 0); v.forEach { addView(it, LinearLayout.LayoutParams(0, -1, 1f)) } }

/** Order, groups and size of the pictures in one sheet that stays open, so the page behind shows at once what each choice does. */
fun orderSheet(a: MainActivity, p: GridPage, more: Sheet.() -> Unit = {}) { val s = Sheet(a, "Order"); s.d.window?.setDimAmount(0.12f); val b = vbox(a); s.box.addView(b)
    fun head(t: String, end: String = "") = hbox(a).apply { setPadding(Ui.dp(a, 2), Ui.dp(a, 12), Ui.dp(a, 2), Ui.dp(a, 9)); addView(Ui.label(a, t, 13f, Ui.muted, true), LinearLayout.LayoutParams(0, -2, 1f)); if (end.isNotEmpty()) addView(Ui.label(a, end, 13f, Ui.accent, true)) }
    fun draw() { b.removeAllViews(); fun by(size: Boolean, newest: Boolean) { if (!size && Opt.newest != newest) { Opt.newest = newest; p.bySize = false; Lib.sort() } else p.bySize = size; draw() }
        b.addView(tiles(a, choice(a, "clock", "Newest", !p.bySize && Opt.newest) { by(false, true) }, choice(a, "calendar", "Oldest", !p.bySize && !Opt.newest) { by(false, false) }, choice(a, "sort", "Biggest", p.bySize) { by(true, true) }))
        if (!p.bySize) { b.addView(head("Together by")); b.addView(SegControl(a, listOf("calendar" to "Day", "apps" to "Month"), Opt.group.coerceIn(0, 1)) { Opt.group = it; Lib.sort() }) }
        b.addView(head("Pictures in a row", "${Opt.columns}")); b.addView(LinearLayout(a).apply { for (k in 2..8) addView(Ui.label(a, "$k", 15f, if (k == Opt.columns) Ui.onFill else Ui.text, true).apply { gravity = Gravity.CENTER; background = if (k == Opt.columns) Ui.fillBg(a, 14) else Ui.choiceBg(a, 14); isFocusable = true; Ui.pressable(this); setOnClickListener { Opt.columns = k; p.grid.columnsNow(); draw() } }, LinearLayout.LayoutParams(0, Ui.dp(a, 44), 1f).apply { if (k > 2) marginStart = Ui.dp(a, 6) }) }); b.addView(View(a), LinearLayout.LayoutParams(1, Ui.dp(a, 8))) }
    draw(); s.more(); s.show() }

/** a small sheet with ways to put a list in order; the chosen one has a tick */
fun sortSheet(a: android.app.Activity, names: List<String>, now: Int, then: (Int) -> Unit) { val ic = mapOf("Newest" to "clock", "Oldest" to "calendar", "Biggest" to "sort", "Name" to "list", "Folder" to "folder", "A to Z" to "list", "Z to A" to "list", "Last update" to "clock", "Most pictures" to "image", "Fewest pictures" to "image"); val s = Sheet(a, "Order"); val t = names.mapIndexed { i, n -> choice(a, ic[n] ?: "sort", n, i == now) { s.close(); then(i) } }; for (r in t.chunked(3)) s.box.addView(tiles(a, *r.toTypedArray())); s.show() }
