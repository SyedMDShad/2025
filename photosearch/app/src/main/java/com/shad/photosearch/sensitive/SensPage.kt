package com.shad.photosearch

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.media.MediaMetadataRetriever
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.bitmap_recycle.BitmapPool
import com.bumptech.glide.load.resource.bitmap.BitmapTransformation
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File
import java.util.Locale

/** Only colours are left of a picture: it goes down to a few dots and up again softly. */
class Fog : BitmapTransformation() {
    override fun transform(p: BitmapPool, b: Bitmap, w: Int, h: Int) = of(b, w, h)
    override fun equals(other: Any?) = other is Fog
    override fun hashCode() = 7741
    override fun updateDiskCacheKey(d: java.security.MessageDigest) = d.update("fog1".toByteArray())
    companion object {
        /** fills [w] by [h], cut at the edges like every small picture */
        fun of(b: Bitmap, w: Int, h: Int): Bitmap { val k = maxOf(1, maxOf(w, h)); val dx = maxOf(3, 9 * w / k); val dy = maxOf(3, 9 * h / k); val z = maxOf(dx * 8f / b.width, dy * 8f / b.height); val p = Paint(Paint.FILTER_BITMAP_FLAG)
            val mid = Bitmap.createBitmap(dx * 8, dy * 8, Bitmap.Config.ARGB_8888); Canvas(mid).apply { translate((dx * 8 - b.width * z) / 2, (dy * 8 - b.height * z) / 2); scale(z, z); drawBitmap(b, 0f, 0f, p) }
            var s = mid; while (s.width > dx) s = Bitmap.createScaledBitmap(s, s.width / 2, s.height / 2, true); for (i in 0..1) s = Bitmap.createScaledBitmap(s, s.width * 3, s.height * 3, true); return Bitmap.createScaledBitmap(s, maxOf(1, w), maxOf(1, h), true) }
    }
}
fun ImageView.showFog(m: Media) { scaleType = ImageView.ScaleType.CENTER_CROP; Glide.with(this).load(m.thumb()).signature(m.key() as com.bumptech.glide.signature.ObjectKey).override(160, 160).transform(Fog()).placeholder(android.graphics.drawable.ColorDrawable(Ui.track)).into(this) }

private fun num(n: Int) = "%,d".format(Locale.ENGLISH, n)

/** The first page: the scan, the groups, and what was found last. */
class SensPage(private val a: MainActivity) : Screen, Hidden {
    override val title = Sens.NAME; private val box = vbox(a); override val view: View = scroll(a, box); private val scan = Ui.card(a); private val rest = vbox(a).apply { clipChildren = false }; private var turn = -1; private var how = ""; private var seen = -1; private var on = false; private var hid = 0
    init { box.clipChildren = false; box.addView(scan); box.addView(rest) }
    private val ear: () -> Unit = { if (seen != Lib.version0) { seen = Lib.version0; Sens.load(a) { if (on) draw() } } }
    private val beat = object : Runnable { override fun run() { draw(); if (on) PageClock.next(this, 700) } }
    override fun start() { if (Sens.shut(a)) return; on = true; SensRun.seen = true; Lib.listen(ear); seen = Lib.version0; Sens.load(a) { if (on) draw() }; bg { val n = if (Safe.allowed()) Safe.privateAlbums()[Sens.NAME]?.size ?: 0 else 0; ui { if (n != hid) { hid = n; turn = -1; if (on) draw() } } }; PageClock.stop(beat); beat.run() }
    override fun stop() { on = false; SensRun.seen = false; Lib.unlisten(ear); PageClock.stop(beat) }
    override fun head(box: LinearLayout) { box.addView(NamedBtn(a, "gear", "Settings") { a.open("Sensitive settings", SensOpt(a)) }) }

    private lateinit var part: android.widget.TextView; private lateinit var word: android.widget.TextView; private lateinit var bar: ProgressBarView2
    private fun draw() { val b = SensRun.busy && SensRun.byHand; val now = "$b ${SensRun.paused} ${Sens.last} ${Lib.all.size} ${Sens.heat}"
        if (now != how) { how = now; scan.removeAllViews(); if (b) running() else idle() }
        if (b) { val t = maxOf(1, SensRun.total); part.text = if (SensRun.total == 0) "" else "${SensRun.done * 100L / t}%"; bar.part = SensRun.done / t.toFloat(); word.text = SensRun.word.ifEmpty { "${num(SensRun.done)} of ${num(SensRun.total)} photos and videos" } }
        if (turn != Sens.turn) { turn = Sens.turn; found() } }
    private fun idle() { scan.addView(Ui.label(a, "${num(Lib.all.size)} photos and videos", 17f, Ui.text, true).apply { typeface = Ui.head })
        scan.addView(Ui.label(a, if (Sens.last == 0L) "Not scanned yet. The first scan takes a while; it can stop and go on at any time." else if (Sens.old) "It now looks for bare parts of the body only. Touch Scan now once: what was found before is checked first, then all the rest." else "Last scan ${`when`(Sens.last)}", 13f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, Ui.dp(a, 7), 0, Ui.dp(a, 16)) }); scan.addView(Ui.button(a, "Scan now") { begin() }, LinearLayout.LayoutParams(-1, -2)); limit() }
    /** how warm the phone may get, one touch away from the scan itself */
    private fun limit() { scan.addView(optRow(a, "Rest when the phone is warm", if (Sens.heat == Sens.ANY) "Goes on however warm it gets" else "Now ${SensRun.warmth(a).toInt()} °C", Ui.chip(a, Sens.heatName(Sens.heat), false) { SensOpt.heats(a) { draw() } }), LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(a, 8) }) }
    private fun `when`(t: Long): String { val f = java.text.SimpleDateFormat("h:mm a", Locale.ENGLISH).format(t); val d = java.time.Instant.ofEpochMilli(t).atZone(java.time.ZoneId.systemDefault()).toLocalDate(); val today = java.time.LocalDate.now(); return if (d == today) "today, $f" else if (d == today.minusDays(1)) "yesterday, $f" else java.text.SimpleDateFormat("d MMMM", Locale.ENGLISH).format(t) }
    private fun running() { part = Ui.label(a, "", 18f, Ui.accent, true); word = Ui.label(a, "", 13f, Ui.muted).apply { setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 14)) }; bar = ProgressBarView2(a)
        scan.addView(hbox(a).apply { addView(Ui.label(a, if (SensRun.paused) "Paused" else "Looking…", 18f, Ui.text, true).apply { typeface = Ui.head }, LinearLayout.LayoutParams(0, -2, 1f)); addView(part) }); scan.addView(bar, LinearLayout.LayoutParams(-1, Ui.dp(a, 14)).apply { topMargin = Ui.dp(a, 12) }); scan.addView(word)
        scan.addView(LinearLayout(a).apply { addView(Ui.button(a, if (SensRun.paused) "Go on" else "Pause") { SensRun.paused = !SensRun.paused; draw() }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = Ui.dp(a, 10) }); addView(Ui.button(a, "Stop", false) { SensRun.stop = true }, LinearLayout.LayoutParams(0, -2, 1f)) }); limit() }
    private fun begin() { if (!Lib.allowed(a)) { a.askPictures(); return }; a.askPerms(android.Manifest.permission.POST_NOTIFICATIONS) { try { SensService.start(a) } catch (_: Exception) { a.toast("The scan could not start") }; mainHandler.postDelayed({ if (on) draw() }, 300) } }

    private fun found() { rest.removeAllViews(); val l = Sens.list
        rest.addView(LinearLayout(a).apply { clipChildren = false; for ((i, k) in (Sens.KINDS + Sens.PERHAPS).withIndex()) addView(group(k), LinearLayout.LayoutParams(0, -1, 1f).apply { if (i > 0) marginStart = Ui.dp(a, 10) }) }, LinearLayout.LayoutParams(-1, -2))
        rest.addView(View(a), LinearLayout.LayoutParams(1, Ui.dp(a, 22)))
        if (l.isNotEmpty()) { rest.addView(hbox(a).apply { setPadding(Ui.dp(a, 4), 0, Ui.dp(a, 4), Ui.dp(a, 10)); addView(Ui.label(a, "Found last", 17f, Ui.text, true).apply { typeface = Ui.head }, LinearLayout.LayoutParams(0, -2, 1f)); addView(Ui.chip(a, "Mark", false) { a.open("All found", SensGroup(a, Sens.ALL).marking()) }.apply { contentDescription = "Mark several of all found" }); addView(Ui.chip(a, "See all", false) { a.open("All found", SensGroup(a, Sens.ALL)) }) })
            for (r in l.take(6).chunked(3)) rest.addView(LinearLayout(a).apply { weightSum = 3f; val g = Ui.dp(a, 4); for (f in r) addView(tile(f), LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(g, g, g, g) }) }) }
        else if (Sens.last > 0 && !Sens.old) rest.addView(small(a, "Nothing was found"))
        if (hid > 0) rest.addView(Ui.card(a).apply { val p = Ui.dp(a, 16); setPadding(p, Ui.dp(a, 4), p, Ui.dp(a, 4)); (layoutParams as LinearLayout.LayoutParams).topMargin = Ui.dp(a, 14); addView(linkRow(a, "lock", "Hidden", "${n(hid, "file")} in Private. Unhide them there") { Lock.guard(a) { a.open(Sens.NAME, PrivateAlbum(a, Sens.NAME)) } }) })
        if (l.isNotEmpty()) rest.addView(small(a, (if (Sens.fog) "All blurred. " else "") + "Hold one to mark it"))
        rest.addView(small(a, "All work stays inside this phone. Nothing is sent.").apply { setPadding(0, Ui.dp(a, 16), 0, Ui.dp(a, 6)) }) }
    private fun group(k: SensKind) = vbox(a).apply { gravity = Gravity.CENTER_HORIZONTAL; background = Ui.glass(a, 24); setPadding(Ui.dp(a, 4), Ui.dp(a, 18), Ui.dp(a, 4), Ui.dp(a, 16)); val c = Sens.count(k.id); addView(IconView(a, k.icon, k.ink(), 32)); addView(Ui.label(a, num(c), 21f, Ui.text, true).apply { gravity = Gravity.CENTER; typeface = Ui.head; setPadding(0, Ui.dp(a, 12), 0, 0) }); addView(Ui.label(a, k.name, 12.5f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 6), 0, 0) }); if (c > 0) addView(Ui.label(a, Lib.size(Sens.list.filter { it.kind == k.id }.map { it.m }), 12f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 3), 0, 0) })
        contentDescription = "${k.name}, $c"; isFocusable = true; Ui.pressable(this); setOnClickListener { a.open(k.name, SensGroup(a, k.id)) } }
    private fun tile(f: Sens.Found): View = object : FrameLayout(a) { override fun onMeasure(w: Int, h: Int) = super.onMeasure(w, w) }.apply { rounded(this, 18); addView(ImageView(a).apply { scaleType = ImageView.ScaleType.CENTER_CROP; if (Sens.fog) showFog(f.m) else show(f.m) }, FrameLayout.LayoutParams(-1, -1)); val g = Ui.dp(a, 6); addView(mark((f.at.firstOrNull()?.let { "at ${Media.clock(it)} · " } ?: "") + Tools.size(f.m.size)), FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.START).apply { setMargins(g, g, g, g) })
        contentDescription = (if (f.m.video) "Video" else "Photo") + " in " + Sens.kind(f.kind).name; isFocusable = true; setOnClickListener { a.open(f.m.name, SensOne(a, f)) }; setOnLongClickListener { performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); a.open("All found", SensGroup(a, Sens.ALL).marking(f.m)); true } }
    private fun mark(t: String) = Ui.label(a, t, 11f, 0xFFFFFFFF.toInt(), true).apply { background = android.graphics.drawable.GradientDrawable().apply { setColor(0x99000000.toInt()); cornerRadius = 99f }; val x = Ui.dp(a, 8); setPadding(x, Ui.dp(a, 5), x, Ui.dp(a, 5)) }
}

/** a bar that can move */
class ProgressBarView2(c: android.content.Context) : View(c) { private val p = Paint(Paint.ANTI_ALIAS_FLAG); var part = 0f; set(v) { if (v != field) { field = v; invalidate() } }; init { background = Ui.roundBg(c, Ui.track, 99) }
    override fun onDraw(cv: Canvas) { if (part <= 0f) return; val h = height.toFloat(); p.color = Ui.fill1; cv.drawRoundRect(0f, 0f, maxOf(h, width * part.coerceIn(0f, 1f)), h, h / 2, h / 2, p) } }

/** What can be done with chosen files of this place. All of it is what the app does elsewhere too. */
object SensAct {
    fun toPc(a: MainActivity, l: List<Media>) = Act.ready(a) { Near.open(a, l.map { File(it.path) }, Mac.on) }
    fun hide(a: MainActivity, l: List<Media>, end: () -> Unit) = Act.ready(a) { Lock.guard(a) { fun go() { Act.job(a, "Hiding", l.size, "hidden", { Safe.hide(a, l, Sens.NAME, it) }) { end() } }; if (Opt.bool("told_hide", false)) go() else about(a) { go() } } }
    /** what the scan had taken out of its folder goes back there */
    fun notSensitive(a: MainActivity, l: List<Media>, end: () -> Unit) { val back = Sens.away(l); Sens.say(a, l, Sens.NOT) { if (back.isEmpty()) { a.toast("${n(l.size)} will not be picked again"); end() } else Act.ready(a) { Act.job(a, "Putting back", back.values.sumOf { it.size }, "back in the old folder", { step -> var k = 0; var bad = emptyList<Media>(); var why = ""; for ((d, x) in back) { val r = Safe.move(a, x, d) { step(k + it) }; k += x.size; bad = bad + r.failed; why = why.ifEmpty { r.why } }; Safe.Result(k - bad.size, bad, why) }) { Sens.load(a) { end() } } } } }
    fun group(a: MainActivity, l: List<Media>, now: Int, end: () -> Unit) = Sheet(a, "Put ${n(l.size)} in").apply { for (k in Sens.KINDS) if (k.id != now) row(k.icon, k.name) { Sens.say(a, l, k.id) { a.toast("${n(l.size)} in ${k.name}"); end() } } }.show().let { }
    fun drive(a: MainActivity, l: List<Media>) = Act.ready(a) { UsbPage.give = l; a.open("Pen drive", UsbPage(a)) }
    fun more(a: MainActivity, l: List<Media>, kind: Int, end: () -> Unit) = Sheet(a, n(l.size), Lib.size(l)).apply {
        part("Sort", Boxes.ink("Photo"), *listOfNotNull(Triple("select", "Not sensitive") { notSensitive(a, l, end) }, if (Sens.KINDS.all { it.id == kind }) null else Triple("apps", "Change group") { group(a, l, kind, end) }, Triple("lock", "Hide") { hide(a, l, end) }).toTypedArray())
        part("Folder", Boxes.ink("Audio"), listOf(Sheet.Do("moveto", "Move to folder", "Or a new one") { Act.put(a, l, true) { end() } }, Sheet.Do("clone", "Copy to folder", "Or a new one") { Act.put(a, l, false) { end() } }))
        part("Send", Ui.accent, listOf(Sheet.Do("mac", "PC") { toPc(a, l) }, Sheet.Do("usb", "Pen drive") { drive(a, l) }, Sheet.Do("secure", SendOut.SECURE, SendOut.SAMSUNG) { Act.secure(a, l) }, Sheet.Do("share", "Share") { Act.share(a, l) }))
        part("Remove", Ui.bad, Triple("trash", "Delete") { Act.trash(a, l) { end() } }) }
}

/** One group with everything in it. [kind] = [Sens.NOT]: what the owner took out. */
class SensGroup private constructor(a: MainActivity, private val kind: Int, private val top: LinearLayout) : GridPage(a, if (kind == Sens.NOT) "Not sensitive" else if (kind == Sens.ALL) "All found" else Sens.kind(kind).name, true, top), Hidden {
    constructor(a: MainActivity, kind: Int) : this(a, kind, vbox(a))
    private var only = 0; private var turn = -1; private var way = -1; private var l: List<Media> = emptyList(); private var by: Map<Long, Sens.Found> = emptyMap(); private var seen = -1; private var said = ""
    private var first: Media? = null; private var mark = false
    /** opens with choosing already on, and with [m] chosen */
    fun marking(m: Media? = null) = apply { mark = true; first = m }
    private val again: () -> Unit = { if (seen != Lib.version0) { seen = Lib.version0; Sens.load(a) { if (on) draw() } } else draw() }
    init { grid.fog = Sens.fog; grid.label = { m -> val t = by[m.id]?.at?.firstOrNull()?.let { "at ${Media.clock(it)}" } ?: if (m.video) Media.clock(m.duration) else ""; if (t.isEmpty()) Tools.size(m.size) else t + (if (Opt.columns <= 3) " · " else "\n") + Tools.size(m.size) } }
    private fun all() = if (kind == Sens.NOT) Sens.not else if (kind == Sens.ALL) Sens.list else Sens.list.filter { it.kind == kind }
    override fun list(): List<Media> { if (turn != Sens.turn || way != only) { turn = Sens.turn; way = only; val x = all(); by = x.associateBy { it.m.id }; l = x.map { it.m }.filter { only == 0 || it.video == (only == 2) }.sortedByDescending { it.taken } }; return l }
    override val nothing get() = if (kind == Sens.NOT) "What you mark as not sensitive stands here" else "Nothing in this group"
    override fun show(l: List<Media>, i: Int, v: View?) { val f = by[l[i].id] ?: return; a.open(f.m.name, SensOne(a, f)) }
    override fun placed() { val x = all(); val v = x.count { it.m.video }; val now = "$only ${x.size} $v"; if (now == said) return; said = now; top.removeAllViews(); if (x.isEmpty()) return
        top.addView(flow(a).apply { for ((i, s) in listOf("All ${num(x.size)}", "Photos ${num(x.size - v)}", "Videos ${num(v)}").withIndex()) addView(Ui.chip(a, s, i == only) { if (i != only) { only = i; draw(); grid.list.scrollToPosition(0) } }) })
        top.addView(Ui.label(a, "${Lib.size(x.map { it.m })} in all. Hold a picture to mark it" + if (Sens.fog) ", while marking hold one to see it clearly" else "", 12.5f, Ui.muted).apply { setPadding(Ui.dp(a, 4), Ui.dp(a, 6), 0, Ui.dp(a, 8)) }) }
    override fun more(box: LinearLayout) { box.addView(NamedBtn(a, "sort", "Biggest", if (bySize) Ui.accent else Ui.text, "Biggest first") { bySize = !bySize }); box.addView(NamedBtn(a, "select", "Select") { pick() }) }
    /** several ways to begin choosing */
    private fun pick() { val m = grid.media; if (m.isEmpty()) return; Sheet(a, "Select").apply { row("select", "One by one") { grid.choose(true) }; row("apps", "All", num(m.size)) { grid.preset(m) }; val v = m.filter { it.video }; if (v.isNotEmpty() && v.size < m.size) row("video", "Only videos", num(v.size)) { grid.preset(v) }
        row("calendar", "All of one day") { val f = java.text.SimpleDateFormat("d MMMM yyyy", Locale.ENGLISH); Sheet(a, "Which day?").apply { box.addView(flow(a).apply { for ((d, x) in m.sortedByDescending { it.taken }.groupBy { f.format(it.taken) }.entries.take(120)) addView(Ui.chip(a, "$d  ·  ${x.size}", false) { close(); grid.preset(x); grid.showItem(x[0]) }) }) }.show() }
        row("sort", "Biggest first") { bySize = true; grid.choose(true) } }.show() }
    private fun end() { grid.choose(false); Sens.load(a) { if (on) draw() } }
    override fun todos() = if (kind == Sens.NOT) listOf(Todo("restore", "Put back in the scan") { x -> Sens.say(a, x, 0) { end() } })
        else listOf(Todo("mac", "To PC") { SensAct.toPc(a, it) }, Todo("folder", "Move") { x -> Act.put(a, x, true) { end() } }, Todo("lock", "Hide") { x -> SensAct.hide(a, x) { end() } }, Todo("trash", "Delete") { x -> Act.trash(a, x) { end() } }, Todo("dots", "More") { x -> SensAct.more(a, x, kind) { end() } })
    override fun start() { if (Sens.shut(a)) return; seen = Lib.version0; super.start(); Lib.listen(again); if (mark) { mark = false; val m = first?.let { f -> grid.media.firstOrNull { it.id == f.id } }; first = null; if (m == null) grid.choose(true) else { grid.preset(listOf(m)); grid.showItem(m) } } }
    override fun stop() { Lib.unlisten(again); super.stop() }
}

/** One file: blurred until a finger lies on it. A video shows the places where something was seen. */
@SuppressLint("ClickableViewAccessibility")
class SensOne(private val a: MainActivity, private val f: Sens.Found) : Screen, Hidden {
    private val m = f.m; override val title = m.name; private val pic = ImageView(a); private val hint = Ui.label(a, "Hold to see clearly", 14f, 0xFFFFFFFF.toInt(), true); private val low = Ui.card(a); private var at = f.at.firstOrNull() ?: 0L; private var clear: Bitmap? = null; private var held = false
    private val stage = FrameLayout(a).apply { rounded(this, 24); setBackgroundColor(0xFF15171C.toInt()); addView(pic, FrameLayout.LayoutParams(-1, -1)); val x = Ui.dp(a, 18); hint.setPadding(x, Ui.dp(a, 12), x, Ui.dp(a, 12)); hint.background = android.graphics.drawable.GradientDrawable().apply { setColor(0x99000000.toInt()); cornerRadius = 999f }; addView(hint, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER)); isFocusable = true; contentDescription = "Hold to see clearly"
        setOnTouchListener { _, e -> if (Sens.fog) when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { held = true; draw() }; MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { held = false; draw() } }; true } }
    override val view: View = vbox(a).apply { val g = Ui.dp(a, 14); clipChildren = false; addView(stage, LinearLayout.LayoutParams(-1, 0, 1f).apply { setMargins(g, Ui.dp(a, 4), g, g) }); addView(low, LinearLayout.LayoutParams(-1, -2).apply { setMargins(g, 0, g, g) }) }
    override fun head(box: LinearLayout) { if (m.video) box.addView(NamedBtn(a, "play", "Play") { a.view(listOf(m), 0) }); box.addView(NamedBtn(a, "dots", "More") { SensAct.more(a, listOf(m), f.kind) { gone() } }) }
    private fun gone() { Sens.load(a) { if (a.page === this) a.pop() } }
    private fun draw() { val b = clear; val open = held || !Sens.fog; hint.visibility = if (open) View.GONE else View.VISIBLE; pic.scaleType = if (open) ImageView.ScaleType.FIT_CENTER else ImageView.ScaleType.CENTER_CROP; if (b == null) pic.setImageDrawable(null) else pic.setImageBitmap(if (open) b else soft) }
    private var soft: Bitmap? = null
    private fun read() { val t = at; val c = a.applicationContext; bg { val b = try { if (m.video) MediaMetadataRetriever().let { r -> try { r.setDataSource(c, m.uri); SensFinder.frame(r, t, 1280) } finally { r.release() } } else Tools.load(c, m.uri, 1800) } catch (_: Throwable) { null }; val s = b?.let { Fog.of(it, 240, 240 * it.height / maxOf(1, it.width)) }; ui { if (t == at) { clear = b; soft = s; draw(); if (b == null) hint.text = "This file cannot be shown" } } } }
    internal fun put(b: Bitmap) { clear = b; soft = Fog.of(b, 240, 240 * b.height / b.width); draw() }
    private fun card() { low.removeAllViews(); val p = Ui.dp(a, 16); setPad(p)
        if (m.video && f.at.isNotEmpty()) { low.addView(Ui.label(a, "Found at ${n(f.at.size, "place")}", 17f, Ui.text, true).apply { typeface = Ui.head }); low.addView(Places(a, f.at, m.duration, at), LinearLayout.LayoutParams(-1, Ui.dp(a, 22)).apply { topMargin = Ui.dp(a, 10) })
            low.addView(LinearLayout(a).apply { addView(Ui.label(a, "0:00", 11.5f, Ui.muted), LinearLayout.LayoutParams(0, -2, 1f)); addView(Ui.label(a, Media.clock(m.duration), 11.5f, Ui.muted)) }); low.addView(flow(a).apply { setPadding(0, Ui.dp(a, 6), 0, 0); for (t in f.at.take(8)) addView(Ui.chip(a, "Go to ${Media.clock(t)}", t == at) { if (t != at) { at = t; clear = null; card(); read() } }) }) }
        low.addView(Ui.label(a, listOf(Tools.size(m.size), if (m.width > 0) "${m.width} x ${m.height}" else "", if (m.video) Media.clock(m.duration) else "", m.album).filter { it.isNotEmpty() }.joinToString("  ·  "), 13f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 4), 0, Ui.dp(a, 4)) })
        val l = listOf(m); fun b(i: String, s: String, col: Int, act: () -> Unit) = Boxy.box(a, i, s, "", col) { act() }
        low.addView(Boxy.grid(a, listOf(b("mac", "Send to PC", Boxes.ink("Audio")) { SensAct.toPc(a, l) }, b("lock", "Hide", Boxes.ink("Doc")) { SensAct.hide(a, l) { gone() } }, b("trash", "Delete", Ui.bad) { Act.trash(a, l) { gone() } }, b("select", "Not sensitive", Boxes.ink("Photo")) { SensAct.notSensitive(a, l) { gone() } }), 4)) }
    private fun setPad(p: Int) { low.setPadding(p, p, p, Ui.dp(a, 4)); (low.layoutParams as LinearLayout.LayoutParams).bottomMargin = a.bottomInset + Ui.dp(a, 12) }
    override fun start() { if (Sens.shut(a)) return; card(); if (clear == null) read() }
    override fun stop() { held = false; if (clear != null) draw() }

    /** the length of the video with a dot for each place */
    private class Places(c: android.content.Context, val l: List<Long>, val ms: Long, val now: Long) : View(c) { private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(cv: Canvas) { val d = resources.displayMetrics.density; val y = height / 2f; val r = 7 * d; val w = width - 2 * r; p.color = Ui.track; cv.drawRoundRect(0f, y - 4 * d, width.toFloat(), y + 4 * d, 4 * d, 4 * d, p); for (t in l) { val x = r + w * (t.toFloat() / maxOf(1, ms)).coerceIn(0f, 1f); p.color = Ui.bg1; cv.drawCircle(x, y, r + 1.5f * d, p); p.color = Ui.fill1; cv.drawCircle(x, y, if (t == now) r else r * 0.7f, p) } } }
}
