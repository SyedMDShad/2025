package com.shad.photosearch

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import com.shad.syed.core.*
import com.shad.syed.core.Ui

/** Filters, beauty, makeup and stickers of the camera: the buttons, the sheet below the picture and the big one with everything. */
@SuppressLint("ViewConstructor", "SetTextI18n")
class Booth(private val a: Host, val style: Style, /** a picture of what the camera sees now */ private val frame: () -> Bitmap?, private val say: (String) -> Unit, private val opened: (Boolean) -> Unit, private val changed: () -> Unit) {
    private companion object { const val LOOKS = 0; const val BEAUTY = 1; const val MAKEUP = 2; const val STICKERS = 3; val TABS = listOf("Filters", "Beauty", "Makeup", "Stickers"); val PARTS = listOf("Looks", "Lips", "Cheeks", "Eye color", "Liner"); const val BG = 0xFF0E0F11.toInt(); const val GREY = 0xFF9DA1AA.toInt(); const val PALE = 0xFFD0D2D8.toInt(); const val HOT = 0xFFFFB347.toInt() }
    private fun d(v: Int) = Ui.dp(a, v)
    var open = false; private set; private var tab = LOOKS; private var group = ""; private var part = 0; private var kind = "Hot"; private var tool = Style.SMOOTH; var split = false; private set
    val buttons: LinearLayout = hbox(a).apply { gravity = Gravity.CENTER; setPadding(d(10), d(6), d(10), d(10)) }
    val sheet = Push2(a, { full(true) }, { show(-1) }).apply { background = GradientDrawable().apply { setColor(BG); val r = d(24).toFloat(); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f) }; visibility = View.GONE }
    val bar: LinearLayout = hbox(a).apply { visibility = View.GONE }
    /** everything of one kind, over the lower part of the page */
    val big = Push2(a, { }, { full(false) }).apply { background = GradientDrawable().apply { setColor(BG); val r = d(26).toFloat(); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f) }; visibility = View.GONE; elevation = d(12).toFloat() }
    private val tabs = LinearLayout(a); private val chips = FrameLayout(a); private val body = FrameLayout(a)
    init { for ((k, n) in listOf(LOOKS to "Filters", BEAUTY to "Beauty", STICKERS to "Stickers")) buttons.addView(hbox(a).apply { gravity = Gravity.CENTER; background = Ui.roundBg(a, Dark.BOX, 99, 0); contentDescription = n; isFocusable = true; Ui.pressable(this); addView(if (k == LOOKS) IconView(a, "wand", Dark.ACC, 19) else Sign(a, if (k == BEAUTY) "lash" else "star", Color.WHITE, 20)); addView(Ui.label(a, n, 14f, Color.WHITE, true).apply { setPadding(d(8), 0, 0, 0); maxLines = 1 }); setOnClickListener { show(k) } }, LinearLayout.LayoutParams(0, d(44), 1f).apply { setMargins(d(5), 0, d(5), 0) })
        sheet.addView(tabs, LinearLayout.LayoutParams(-1, d(46))); sheet.addView(chips, LinearLayout.LayoutParams(-1, -2)); sheet.addView(body, LinearLayout.LayoutParams(-1, -2)) }

    // ── favourites ──
    private fun favs() = Api.sp.getString("cam_fav", "")!!.split("|").filter { it.isNotEmpty() }
    private fun fav(k: String) { val l = favs(); Api.sp.edit().putString("cam_fav", (if (k in l) l - k else l + k).joinToString("|")).apply() }

    /** [t] below 0 closes it */
    fun show(t: Int) { val was = open; open = t >= 0; if (open) { tab = t; if (group.isEmpty()) group = Pack.look(a, style.look)?.group ?: "Korean" } else split = false; sheet.visibility = if (open) View.VISIBLE else View.GONE; buttons.visibility = if (open) View.GONE else View.VISIBLE; if (was != open) opened(open); draw(); changed() }
    /** true when something was closed */
    fun back(): Boolean { if (big.visibility == View.VISIBLE) { full(false); return true }; if (open) { show(-1); return true }; return false }
    /** the pack came or went */
    fun fresh() { if (Pack.look(a, style.look) == null) style.look = ""; if (Pack.sticker(a, style.sticker) == null) style.sticker = ""; draw(); if (big.visibility == View.VISIBLE) full(true); changed() }
    /** the button beside the shutter: only what is on this page goes back */
    fun clear() { when (tab) { LOOKS -> { style.look = ""; style.strength = 0.8f }; BEAUTY -> style.beauty.fill(0f); MAKEUP -> style.make = Make(); else -> style.sticker = "" }; draw(); if (big.visibility == View.VISIBLE) full(true); changed() }
    fun next(by: Int) { val l = listOf("") + Pack.looks(a).map { it.name }; val i = (l.indexOf(style.look).coerceAtLeast(0) + by + l.size) % l.size; look(l[i]); say(l[i].ifEmpty { "No filter" }) }
    private fun look(n: String) { style.look = n; Pack.look(a, n)?.let { if (group != "Favorites") group = it.group }; draw(); changed() }
    private fun fetch() = PageActivity.open(a, "pack")

    fun draw() { if (!open) { bar.visibility = View.GONE; return }; tabs.removeAllViews()
        for ((i, n) in TABS.withIndex()) tabs.addView(FrameLayout(a).apply { val on = i == tab; addView(Ui.label(a, n, 14.5f, if (on) Dark.ACC else PALE, on).apply { gravity = Gravity.CENTER; maxLines = 1 }, FrameLayout.LayoutParams(-1, -1)); if (on) addView(View(a).apply { background = Ui.roundBg(a, Dark.ACC, 99, 0) }, FrameLayout.LayoutParams(d(26), d(3), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = d(4) }); isFocusable = true; isSelected = on; contentDescription = n; setOnClickListener { if (tab != i) { tab = i; if (i != BEAUTY) split = false; draw(); changed() } } }, LinearLayout.LayoutParams(0, -1, 1f))
        chips.removeAllViews(); chips.addView(chipRow { draw() }); val y = (body.getChildAt(0) as? HorizontalScrollView)?.scrollX ?: 0; val same = body.tag == "$tab$group$tool"; body.removeAllViews(); body.tag = "$tab$group$tool"
        when (tab) { LOOKS -> { val l = looksOf(group); val at = l.indexOfFirst { it.first == style.look }; body.addView(row(at, if (same) y else -1) { r -> r.addView(none(style.look.isEmpty()) { look("") }, LinearLayout.LayoutParams(d(70), -2)); for ((n, there) in l) r.addView(lookCell(n, there), LinearLayout.LayoutParams(d(70), -2)) }) }
            BEAUTY -> body.addView(row(-1, 0) { r -> for (i in Style.TOOLS.indices) if (Style.TOOLS[i].group == Style.TOOLS[tool].group) r.addView(toolCell(i) { draw() }, LinearLayout.LayoutParams(d(76), -2)) })
            else -> body.addView(Roll(a).apply { isVerticalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; addView(grid(cells())) }, FrameLayout.LayoutParams(-1, d(if (tab == MAKEUP && part > 0) 200 else 236))) }
        slider() }
    private fun row(at: Int, x: Int, fill: (LinearLayout) -> Unit) = HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; val r = LinearLayout(a).apply { setPadding(d(12), d(4), d(12), d(6)) }; fill(r); addView(r); minimumHeight = d(104); if (x >= 0) post { scrollTo(x, 0) } else if (at >= 0) post { r.getChildAt(at + 1)?.let { scrollTo(it.left - width / 2 + it.width / 2, 0) } } }
    private fun chipRow(again: () -> Unit): View { val l = when (tab) { LOOKS -> listOf("Favorites") + groups(); BEAUTY -> Style.TOOLS.map { it.group }.distinct(); MAKEUP -> PARTS; else -> kinds() }; val now = when (tab) { LOOKS -> group; BEAUTY -> Style.TOOLS[tool].group; MAKEUP -> PARTS[part]; else -> kind }
        return HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; val r = hbox(a).apply { setPadding(d(14), d(2), d(6), d(8)) }; for (n in l) r.addView(Dark.chip(a, n, n == now) { when (tab) { LOOKS -> group = n; BEAUTY -> tool = Style.TOOLS.indexOfFirst { it.group == n }; MAKEUP -> part = PARTS.indexOf(n); else -> kind = n }; again() }); addView(r); post { r.getChildAt(l.indexOf(now))?.let { scrollTo(it.left - width / 2 + it.width / 2, 0) } } } }
    private fun groups() = (Pack.looks(a).map { it.group } + Pack.others(a, "looks").map { it.second }).distinct()
    private fun kinds() = (Pack.stickers(a).map { it.group } + Pack.others(a, "stickers").map { it.second }).distinct()
    /** name, and whether it is on the phone */
    private fun looksOf(g: String): List<Pair<String, Boolean>> { val here = Pack.looks(a); if (g == "Favorites") { val f = favs(); return here.filter { it.name in f }.map { it.name to true } }; return here.filter { it.group == g }.map { it.name to true } + Pack.others(a, "looks").filter { it.second == g }.map { it.first to false } }

    // ── cells ──
    private fun cell(name: String, on: Boolean, there: Boolean, star: Boolean, pic: View, f: () -> Unit) = vbox(a).apply { gravity = Gravity.CENTER_HORIZONTAL; val q = d(3); setPadding(q, q, q, d(4)); addView(FrameLayout(a).apply { rounded(this, 14); addView(pic, FrameLayout.LayoutParams(-1, -1)); if (!there) addView(FrameLayout(a).apply { background = Ui.roundBg(a, 0xB3000000.toInt(), 99, 0); addView(Sign(a, "down", Color.WHITE, 12), FrameLayout.LayoutParams(d(12), d(12), Gravity.CENTER)) }, FrameLayout.LayoutParams(d(20), d(20), Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, d(4), d(4)) })
            if (star) addView(Sign(a, "star", Dark.ACC, 13, true), FrameLayout.LayoutParams(d(13), d(13), Gravity.TOP or Gravity.END).apply { setMargins(0, d(5), d(5), 0) }); if (on) foreground = GradientDrawable().apply { cornerRadius = d(14).toFloat(); setStroke(d(3), Dark.ACC) } }, LinearLayout.LayoutParams(-1, d(68)))
        addView(Ui.label(a, name, 11f, if (on) Dark.ACC else PALE, on).apply { gravity = Gravity.CENTER; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(0, d(5), 0, 0) }, LinearLayout.LayoutParams(-1, -2)); isFocusable = true; isSelected = on; contentDescription = name + (if (there) "" else ", in the camera pack"); setOnClickListener { f() } }
    private fun none(on: Boolean, f: () -> Unit) = cell("None", on, true, false, FrameLayout(a).apply { setBackgroundColor(Dark.BOX); addView(Sign(a, "none", Color.WHITE, 22), FrameLayout.LayoutParams(d(22), d(22), Gravity.CENTER)) }, f)
    private fun image(b: Bitmap?) = ImageView(a).apply { scaleType = ImageView.ScaleType.CENTER_CROP; setBackgroundColor(Dark.BOX); setImageBitmap(b) }
    private fun lookCell(n: String, there: Boolean) = cell(n, there && n == style.look, there, n in favs(), image((if (there) shots[n] else null) ?: Pack.face(a, "f", n))) { if (there) { look(n); if (big.visibility == View.VISIBLE) full(true) } else fetch() }
    private fun toolCell(i: Int, again: () -> Unit) = vbox(a).apply { val t = Style.TOOLS[i]; val v = style.beauty[i] != 0f; val on = i == tool; gravity = Gravity.CENTER_HORIZONTAL; setPadding(0, d(6), 0, d(6))
        addView(FrameLayout(a).apply { addView(FrameLayout(a).apply { background = Ui.roundBg(a, Dark.BOX, 16, 0).apply { if (on) setStroke(d(2), Dark.ACC) }; addView(Sign(a, t.icon, if (on || v) Dark.ACC else Color.WHITE, 26), FrameLayout.LayoutParams(d(26), d(26), Gravity.CENTER)) }, FrameLayout.LayoutParams(d(50), d(50), Gravity.CENTER)); if (t.shape) addView(View(a).apply { background = Ui.roundBg(a, HOT, 99, 0) }, FrameLayout.LayoutParams(d(9), d(9), Gravity.TOP or Gravity.END)) }, LinearLayout.LayoutParams(d(54), d(54)))
        addView(Ui.label(a, t.name, 11f, if (on) Dark.ACC else PALE, on).apply { gravity = Gravity.CENTER; setPadding(0, d(5), 0, 0); maxLines = 1 }); isFocusable = true; isSelected = on; contentDescription = t.name; setOnClickListener { tool = i; if (style.beauty[i] == 0f && !t.both) { style.beauty[i] = 0.5f; changed() }; again() } }
    private fun swatch(name: String, col: Int, on: Boolean, f: () -> Unit) = cell(name, on, true, false, FrameLayout(a).apply { setBackgroundColor(Dark.BOX); addView(View(a).apply { background = Ui.roundBg(a, col, 99, 0) }, FrameLayout.LayoutParams(d(38), d(38), Gravity.CENTER)) }, f)
    /** the cells of Makeup and Stickers */
    private fun cells(): List<View> { val m = style.make; fun put(x: Make) { style.make = x.copy(force = if (x.force <= 0f) 0.75f else x.force); draw(); if (big.visibility == View.VISIBLE) full(true); changed() }
        fun colours(l: List<Pair<String, Int>>, now: Int, f: (Int) -> Make) = listOf(none(now == 0) { put(f(0)) }) + l.map { (n, c) -> swatch(n, c, c == now) { put(f(c)) } }
        if (tab == STICKERS) return listOf(none(style.sticker.isEmpty()) { style.sticker = ""; draw(); changed() }) + Pack.stickers(a).filter { it.group == kind }.map { s -> cell(s.name, s.name == style.sticker, true, false, image(Pack.face(a, "s", s.name))) { style.sticker = s.name; draw(); if (big.visibility == View.VISIBLE) full(true); changed() } } + Pack.others(a, "stickers").filter { it.second == kind }.map { (n, _) -> cell(n, false, false, false, image(Pack.face(a, "s", n))) { fetch() } }
        return when (part) { 0 -> listOf(none(m.none) { put(Make()) }) + Pack.makes(a).map { x -> cell(x.name, x.name == m.name, true, "m:" + x.name in favs(), image(Pack.face(a, "m", x.name))) { put(x.copy(force = m.force)) } } + Pack.others(a, "makeup").map { (n, _) -> cell(n, false, false, false, image(Pack.face(a, "m", n))) { fetch() } }
            1 -> colours(Make.LIPS, m.lip) { m.copy(lip = it, name = "") }; 2 -> colours(Make.CHEEKS, m.blush) { m.copy(blush = it, name = "") }; 3 -> colours(Make.EYES, m.shadow) { m.copy(shadow = it, name = "") }
            else -> Make.LINERS.mapIndexed { i, n -> if (i == 0) none(m.liner == 0) { put(m.copy(liner = 0, name = "")) } else cell(n, i == m.liner, true, false, FrameLayout(a).apply { setBackgroundColor(Dark.BOX); addView(View(a).apply { background = Ui.roundBg(a, Color.WHITE, 99, 0); if (i == 3) rotation = -14f }, FrameLayout.LayoutParams(d(34), d(1 + i), Gravity.CENTER)) }) { put(m.copy(liner = i, name = "")) } } } }
    private fun grid(l: List<View>): View = vbox(a).apply { setPadding(d(12), 0, d(12), d(8)); for (r in l.chunked(4)) addView(LinearLayout(a).apply { weightSum = 4f; for (v in r) addView(v, LinearLayout.LayoutParams(0, -2, 1f)) }) }

    // ── the slider over the picture ──
    private fun slider() { bar.removeAllViews(); val on = when (tab) { LOOKS -> style.look.isNotEmpty(); BEAUTY -> true; MAKEUP -> !style.make.none || style.make.name.isNotEmpty(); else -> false }; bar.visibility = if (on) View.VISIBLE else View.GONE; if (!on) return; val both = tab == BEAUTY && Style.TOOLS[tool].both
        val v = when (tab) { LOOKS -> style.strength; BEAUTY -> style.beauty[tool]; else -> style.make.force }; val word = Ui.label(a, "${Math.round(v * 100)}", 13.5f, Color.WHITE, true).apply { gravity = Gravity.CENTER }
        val name = when (tab) { LOOKS -> "Strength"; BEAUTY -> Style.TOOLS[tool].name; else -> "Strength" }
        bar.addView(hbox(a).apply { background = Ui.roundBg(a, 0x80000000.toInt(), 99, 0); setPadding(d(6), 0, d(6), 0)
            addView(SeekBar(a).apply { max = if (both) 200 else 100; progress = Math.round(if (both) 100 + v * 100 else v * 100); progressTintList = android.content.res.ColorStateList.valueOf(Dark.ACC); thumbTintList = android.content.res.ColorStateList.valueOf(Color.WHITE); contentDescription = name
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener { override fun onStartTrackingTouch(s: SeekBar) {}; override fun onStopTrackingTouch(s: SeekBar) { draw() }; override fun onProgressChanged(s: SeekBar, k: Int, u: Boolean) { if (!u) return; val x = if (both) (k - 100) / 100f else k / 100f; word.text = "${Math.round(x * 100)}"; when (tab) { LOOKS -> style.strength = x; BEAUTY -> style.beauty[tool] = x; else -> style.make = style.make.copy(force = x) }; changed() } }) }, LinearLayout.LayoutParams(0, d(44), 1f)); addView(word, LinearLayout.LayoutParams(d(38), -2))
            val key = if (tab == LOOKS) style.look else if (tab == MAKEUP && style.make.name.isNotEmpty()) "m:" + style.make.name else ""; if (key.isNotEmpty()) { val f = key in favs(); addView(FrameLayout(a).apply { contentDescription = if (f) "Take out of favorites" else "Add to favorites"; isFocusable = true; Ui.pressable(this); addView(Sign(a, "star", if (f) Dark.ACC else Color.WHITE, 21, f), FrameLayout.LayoutParams(d(21), d(21), Gravity.CENTER)); setOnClickListener { fav(key); draw() } }, LinearLayout.LayoutParams(d(44), d(44))) } }, LinearLayout.LayoutParams(0, d(44), 1f))
        if (tab == BEAUTY) bar.addView(FrameLayout(a).apply { background = Ui.roundBg(a, 0x80000000.toInt(), 99, 0); contentDescription = "Before and after"; isFocusable = true; isSelected = split; Ui.pressable(this); addView(Sign(a, "split", if (split) Dark.ACC else Color.WHITE, 21), FrameLayout.LayoutParams(d(21), d(21), Gravity.CENTER)); setOnClickListener { split = !split; draw(); changed() } }, LinearLayout.LayoutParams(d(44), d(44)).apply { marginStart = d(8) }) }

    // ── everything at once ──
    fun full(on: Boolean) { val y = (big.findViewWithTag<View>("roll"))?.scrollY ?: 0; val was = big.visibility == View.VISIBLE; big.removeAllViews(); if (!on) { big.visibility = View.GONE; draw(); return }; if (!open) return
        big.visibility = View.VISIBLE; if (!was) { big.translationY = d(300).toFloat(); big.animate().translationY(0f).setDuration(220).start() }
        big.addView(FrameLayout(a).apply { contentDescription = "Close"; isFocusable = true; addView(View(a).apply { background = Ui.roundBg(a, 0xFF5B5E66.toInt(), 99, 0) }, FrameLayout.LayoutParams(d(40), d(4), Gravity.CENTER)); setOnClickListener { full(false) } }, LinearLayout.LayoutParams(-1, d(26)))
        val kindOf = listOf("looks", "", "makeup", "stickers")[tab]; val left = if (tab == BEAUTY) 0 else Pack.others(a, kindOf).size; val here = when (tab) { LOOKS -> Pack.looks(a).size; MAKEUP -> Pack.makes(a).size; else -> Pack.stickers(a).size }
        big.addView(hbox(a).apply { setPadding(d(20), d(2), d(20), d(10)); addView(Ui.label(a, if (tab == BEAUTY) "Beauty" else "All ${TABS[tab].lowercase()}", 21f, Color.WHITE).apply { typeface = Ui.head }, LinearLayout.LayoutParams(0, -2, 1f)); addView(if (tab == BEAUTY) Ui.label(a, "Reset all", 14f, Dark.ACC, true).apply { isFocusable = true; setPadding(d(10), d(8), 0, d(8)); setOnClickListener { clear() } } else Ui.label(a, if (left > 0) "$here here, $left to get" else "$here here", 13f, GREY).apply { if (left == 0) { text = "$here, Camera pack"; isFocusable = true; setOnClickListener { fetch() } } }) })
        val roll = Roll(a).apply { tag = "roll"; isVerticalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER }
        if (tab == BEAUTY) { roll.addView(vbox(a).apply { setPadding(d(12), 0, d(12), d(10)); for ((g, l) in Style.TOOLS.indices.groupBy { Style.TOOLS[it].group }) { addView(Ui.label(a, g, 13f, GREY, true).apply { setPadding(d(8), d(6), 0, 0) }); for (r in l.chunked(5)) addView(LinearLayout(a).apply { weightSum = 5f; for (i in r) addView(toolCell(i) { full(true); draw() }, LinearLayout.LayoutParams(0, -2, 1f)) }) }
                addView(hbox(a).apply { gravity = Gravity.TOP; setPadding(d(10), d(10), d(10), 0); addView(View(a).apply { background = Ui.roundBg(a, HOT, 99, 0) }, LinearLayout.LayoutParams(d(9), d(9)).apply { setMargins(0, d(4), d(10), 0) }); addView(Ui.label(a, "Changes the shape. It is made for the finished photo; in the live picture it shows only while the phone keeps up.", 12.5f, PALE).apply { setLineSpacing(0f, 1.15f) }) }) }); big.addView(roll, LinearLayout.LayoutParams(-1, 0, 1f)); big.addView(wide("Done", "") { full(false) }) }
        else { big.addView(chipRow { draw(); full(true) }); roll.addView(grid(if (tab == LOOKS) listOf(none(style.look.isEmpty()) { look(""); full(true) }) + looksOf(group).map { (n, t) -> lookCell(n, t) } else cells())); big.addView(roll, LinearLayout.LayoutParams(-1, 0, 1f)); if (left > 0) big.addView(wide("Get the other $left at once", "down") { fetch() }) }
        roll.post { roll.scrollTo(0, y) } }
    private fun wide(t: String, icon: String, f: () -> Unit) = hbox(a).apply { gravity = Gravity.CENTER; background = Ui.roundBg(a, Dark.ACC, 99, 0); if (icon.isNotEmpty()) addView(Sign(a, icon, Dark.INK, 18)); addView(Ui.label(a, t, 15f, Dark.INK, true).apply { setPadding(d(8), 0, 0, 0) }); isFocusable = true; Ui.pressable(this); setOnClickListener { f() }; layoutParams = LinearLayout.LayoutParams(-1, d(46)).apply { setMargins(d(18), d(8), d(18), d(14)) } }

    // ── small pictures of every filter, on what the camera sees ──
    private val shots = HashMap<String, Bitmap>(); private var tries = 0; private var busy = false
    fun samples() { if (Build.VERSION.SDK_INT < 33 || busy || !open || tab != LOOKS) return; val l = Pack.looks(a).filter { it.name !in shots }; if (l.isEmpty()) return; val b = try { frame() } catch (_: Throwable) { null } ?: return
        // the first moments of a camera are black: then it looks again a little later
        val dot = Bitmap.createScaledBitmap(b, 8, 8, true); if ((0 until 64).all { val c = dot.getPixel(it % 8, it / 8); maxOf(Color.red(c), Color.green(c), Color.blue(c)) < 14 }) { if (tries++ < 10) sheet.postDelayed({ samples() }, 800); return }
        busy = true; val z = d(68); bg { val s = minOf(b.width, b.height); val q = Bitmap.createScaledBitmap(Bitmap.createBitmap(b, (b.width - s) / 2, (b.height - s) / 2, s, s), z, z, true).copy(Bitmap.Config.ARGB_8888, false); val o = HashMap<String, Bitmap>(); try { for (x in l) o[x.name] = Darkness.lens(q, Style(x.name, 1f), x, null) } catch (x: Throwable) { android.util.Log.e("SyedGallery", "samples", x) }
            ui { busy = false; if (!a.isDestroyed && o.isNotEmpty()) { shots.putAll(o); draw() } } } }
}
