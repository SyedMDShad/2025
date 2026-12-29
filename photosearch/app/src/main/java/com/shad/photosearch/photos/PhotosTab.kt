package com.shad.photosearch

import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui

class PhotosTab private constructor(a: MainActivity, private val need: NeedCard, private val hold: FrameLayout) : GridPage(a, "Photos", true, vbox(a).apply { tag = "wide"; clipChildren = false; addView(hold); addView(need) }) {
    constructor(a: MainActivity) : this(a, NeedCard(a).apply { val q = Ui.dp(a, 10); setPadding(q, 0, q, 0) }, FrameLayout(a).apply { clipChildren = false })
    private var key = Api.sp.getString("at_filter", "home").takeIf { k -> a.keep && k in listOf("home", "recent", "photos", "videos", "screenshots", "favorites") } ?: "home"
    /** where the owner was when the app was closed; used once, when the pictures are there */
    private var back = if (a.keep) Api.sp.getLong("at_id", 0) to Api.sp.getInt("at_top", 0) else 0L to 0
    override val spot get() = key
    init { bySize = a.keep && Opt.bool("at_size", false); byDay() }
    /** Recent goes by the day on which a picture came in, all others by the day on which it was taken */
    private fun byDay() { grid.stamp = if (key == "recent") { m -> val (t, k) = Recent.of(m); t to Recent.word(k) } else null }
    override fun list() = Lib.album(key)?.items ?: emptyList()
    override val nothing = "Nothing here"
    override fun sub(l: List<Media>) = if (l.isEmpty() || Tops.now == Tops.TILES && key == "home") "" else "%,d".format(java.util.Locale.ENGLISH, l.size)
    override val bigHead get() = !choosing
    override val headPaint get() = if (Tops.now == Tops.HEAD) Tops.FIRE else 0
    private var seen = ""; private var top = Tops.now
    /** what to see, in the design the owner picked (Tops.kt); it goes away with the pictures */
    private fun filters() { val k = "${Lib.version}|$bySize|$key|${Tops.now}"; if (k == seen && hold.childCount > 0) return; seen = k; if (top != Tops.now) { top = Tops.now; grid.home() }; val x = hold.findViewWithTag<View>("slide")?.scrollX ?: 0; hold.removeAllViews()
        hold.addView(Tops.block(a, Tops.now, Tops.Say({ Lib.album(it)?.items?.size ?: 0 }, { if (it == "biggest") bySize else it == key }, { see(it) }, { act(it) })), FrameLayout.LayoutParams(-1, -2)); if (x > 0) hold.findViewWithTag<View>("slide")?.let { v -> v.post { v.scrollTo(x, 0) } } }
    /** every box is a switch: the first touch shows only that, the second shows everything again; All turns off whatever is on */
    private fun see(k: String) { if (k == "biggest") { bySize = !bySize; filters(); return }; if (k == "home" && key == "home" && !bySize) { grid.top(); return }
        key = if (k == key) "home" else k; if (k == "home") bySize = false; byDay(); back = 0L to 0; draw(); filters(); grid.list.scrollToPosition(0) }
    private fun act(n: String) { when (n) { "Search" -> a.open("Search", SearchPage(a)); "Scan" -> a.open("Scan", ScanPage(a)); "Order" -> orders(); "Select" -> grid.choose(true); "Settings" -> a.open("Settings", SettingsPage(a))
        "More" -> Sheet(a, "Photos").apply { row("code", "Scan") { act("Scan") }; row("sort", "Order") { act("Order") }; row("gear", "Settings") { act("Settings") } }.show() } }
    override fun placed() { filters(); if (back.first != 0L && grid.media.isNotEmpty()) { val b = back; back = 0L to 0; if (!grid.goTo(b.first, b.second)) Api.sp.getLong("at_taken", 0).let { if (it > 0 && !bySize) grid.jump(it, it + 1) } } }
    override fun start() { need.draw(); super.start(); filters() }
    override fun stop() { if (on && grid.media.isNotEmpty()) { val (id, top) = grid.place(); Api.sp.edit().putString("at_filter", key).putLong("at_id", id).putInt("at_top", top).putBoolean("at_size", bySize).putLong("at_taken", grid.media.firstOrNull { it.id == id }?.taken ?: 0).apply() }; super.stop() }
    override fun orders() = orderSheet(a, this) { row("calendar", "Go to a date") { dates() }; row("folder", "Choose folders", "Turn any folder on or off here") { a.open("Photos page", HomePage(a)) } }
    override fun more(box: LinearLayout) = Tops.acts(a, box, Tops.now, headInk) { act(it) }
}
