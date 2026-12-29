package com.shad.photosearch

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.*
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import kotlin.math.max
import kotlin.math.min

/** The video studio: pieces, photos, words and music in one film. What you see is worked out with the same sums as the saved file. */
@androidx.annotation.OptIn(UnstableApi::class) @SuppressLint("NewApi")
class StudioActivity : Host() {
    var f = Film(); var at = 0L; var playing = false; private set; var cut = -1; var word = -1
    private lateinit var room: FrameLayout; private lateinit var screen: FrameLayout; private lateinit var pane: FrameLayout; private lateinit var tex: TextureView; private lateinit var still: android.widget.ImageView; private lateinit var shade: View; private lateinit var letters: Letters; private lateinit var strip: Strip; private lateinit var foot: LinearLayout; private lateinit var time: TextView; private lateinit var playBtn: FrameLayout; private lateinit var undoBtn: View; private lateinit var redoBtn: View
    private val back = ArrayList<Film>(); private val fore = ArrayList<Film>(); private var before: Film? = null; private var exo: ExoPlayer? = null; private var song: ExoPlayer? = null; private var songOf = ""; private var spots = IntArray(0); private var maker: Maker? = null; private var open = ""; private val photos = android.util.LruCache<String, Bitmap>(4); private var stillOf = ""; private var lookOf: Edit? = null; private var lookCut = -2; private var last = 0L; private var listOf = ""
    override fun home(): Screen = object : Screen { override val view = View(this@StudioActivity) }
    private fun round(icon: String, about: String, f: () -> Unit) = FrameLayout(this).apply { val s = Ui.dp(context, 44); layoutParams = LinearLayout.LayoutParams(s, s).apply { marginEnd = Ui.dp(context, 8) }; background = Ui.roundBg(context, Dark.BOX, 99, 0); addView(IconView(context, icon, Color.WHITE, 21), FrameLayout.LayoutParams(Ui.dp(context, 21), Ui.dp(context, 21), Gravity.CENTER)); contentDescription = about; Ui.pressable(this); setOnClickListener { f() } }
    override fun onCreate(b: Bundle?) { Api.init(this); restyle(this); super.onCreate(b); val box = vbox(this).apply { setBackgroundColor(0xFF0E0F11.toInt()) }; val top = hbox(this).apply { val q = Ui.dp(context, 12); setPadding(q, Ui.dp(context, 6), q, Ui.dp(context, 6)) }
        top.addView(round("close", "Close") { quit() }); top.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f)); undoBtn = round("back", "Undo") { step(back, fore) }; redoBtn = round("back", "Redo") { step(fore, back) }.apply { rotation = 180f }; top.addView(undoBtn); top.addView(redoBtn); top.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f)); top.addView(Dark.chip(this, "Save", true) { export() }); box.addView(top)
        room = FrameLayout(this); screen = FrameLayout(this).apply { setBackgroundColor(Color.BLACK); clipChildren = true; clipToPadding = true; clipToOutline = true; outlineProvider = ViewOutlineProvider.BOUNDS }; pane = FrameLayout(this).apply { clipChildren = false }; tex = TextureView(this); still = android.widget.ImageView(this).apply { scaleType = android.widget.ImageView.ScaleType.FIT_XY }; pane.addView(tex, FrameLayout.LayoutParams(1, 1, Gravity.CENTER)); pane.addView(still, FrameLayout.LayoutParams(1, 1, Gravity.CENTER)); shade = View(this).apply { alpha = 0f }; letters = Letters(this)
        screen.addView(pane, FrameLayout.LayoutParams(-1, -1)); screen.addView(shade, FrameLayout.LayoutParams(-1, -1)); screen.addView(letters, FrameLayout.LayoutParams(-1, -1)); room.addView(screen, FrameLayout.LayoutParams(1, 1, Gravity.CENTER)); room.addOnLayoutChangeListener { _, l, t, r, q, ol, ot, or, oq -> if (r - l != or - ol || q - t != oq - ot) room.post { fit() } }; box.addView(room, LinearLayout.LayoutParams(-1, 0, 1f))
        playBtn = round("play", "Play") { toggle() }; time = Ui.label(this, "", 13f, Color.WHITE); box.addView(hbox(this).apply { val q = Ui.dp(context, 14); setPadding(q, Ui.dp(context, 6), q, Ui.dp(context, 4)); addView(playBtn); addView(time, LinearLayout.LayoutParams(0, -2, 1f)); addView(Dark.chip(context, "+ Add", false) { add() }.apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = 0 }) })
        strip = Strip(this); box.addView(strip, LinearLayout.LayoutParams(-1, Ui.dp(this, 154))); foot = vbox(this).apply { gravity = Gravity.BOTTOM }; box.addView(foot, LinearLayout.LayoutParams(-1, -2)); setContentView(box)
        androidx.core.view.WindowCompat.getInsetsController(window, box).apply { isAppearanceLightStatusBars = false; isAppearanceLightNavigationBars = false }
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(box) { v, i -> val s = i.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars() or androidx.core.view.WindowInsetsCompat.Type.displayCutout()); v.setPadding(s.left, s.top, s.right, s.bottom); i }
        val p = ExoPlayer.Builder(this).setSeekParameters(SeekParameters.EXACT).build(); exo = p; p.setVideoTextureView(tex); p.addListener(ear); draw()
        @Suppress("DEPRECATION") val l = intent.getParcelableArrayListExtra<Uri>("uris"); val k = (b?.getString("draft") ?: intent.getStringExtra("draft"))?.let { Film.kept(this, it) }; if (k != null) { f = k; draft = true; reload() } else if (l != null) take(l, true) else add(true) }
    /** a film is worth a draft once something was done to it, or it has more than one piece */
    private var draft = false
    private fun store() { if (f.cuts.isEmpty() && !draft) return; if (draft || back.isNotEmpty() || f.cuts.size > 1) { draft = true; Film.keep(this, f) } }
    override fun onSaveInstanceState(o: Bundle) { super.onSaveInstanceState(o); store(); if (draft) o.putString("draft", f.id) }
    override fun leave() = quit()
    private fun quit() { if (maker != null) return; if (open.isNotEmpty()) { panel(""); return }; if (cut >= 0 || word >= 0) { choose(-1, -1); return }; pause(); store(); if (f.cuts.isNotEmpty() && back.isNotEmpty()) toast("Kept in Studio, Drafts"); finish() }

    // ── undo ──
    fun mark() { if (before == null) before = f.copy() }
    fun kept() { val o = before; before = null; if (o != null && o.json().toString() != f.json().toString()) { back += o; if (back.size > 60) back.removeAt(0); fore.clear() }; dim() }
    private fun step(x: ArrayList<Film>, y: ArrayList<Film>) { if (x.isEmpty()) return; pause(); y += f.copy(); f = x.removeAt(x.size - 1); cut = -1; word = -1; open = ""; reload() }
    private fun dim() { undoBtn.alpha = if (back.isEmpty()) 0.35f else 1f; redoBtn.alpha = if (fore.isEmpty()) 0.35f else 1f }
    private fun edit(x: () -> Unit) { mark(); x(); kept(); reload() }

    // ── pieces ──
    private fun add(first: Boolean = false) { pause(); ask(Intent(this, PickActivity::class.java).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true).putExtra("max", 60)) { r -> val l = ArrayList<Uri>(); r.data?.data?.let { l += it }; r.data?.clipData?.let { c -> for (i in 0 until c.itemCount) if (c.getItemAt(i).uri !in l) l += c.getItemAt(i).uri }; if (l.isEmpty()) { if (first && f.cuts.isEmpty()) finish() } else take(l, first) } }
    private fun take(l: List<Uri>, first: Boolean) { toast("Opening…"); bg { val x = l.mapNotNull { Cut.read(this, it) }; ui { if (isDestroyed) return@ui; if (x.isEmpty()) { toast("These cannot be opened"); if (first && f.cuts.isEmpty()) finish(); return@ui }; if (x.size < l.size) toast("${l.size - x.size} could not be opened"); mark(); val i = if (f.cuts.isEmpty()) 0 else if (cut >= 0) cut + 1 else f.cuts.size; f.cuts.addAll(i, x); if (first) before = null else kept(); cut = -1; at = f.from(i); reload() } } }
    /** something about the pieces changed: the player gets them again */
    fun changedCuts() = reload()
    private fun reload() { val p = exo ?: return; dim(); val vids = f.cuts.withIndex().filter { !it.value.photo }; spots = IntArray(f.cuts.size) { i -> vids.indexOfFirst { it.index == i } }; val key = vids.joinToString { "${it.value.uri}|${it.value.start}|${it.value.end}" }
        if (key != listOf) { listOf = key; p.setMediaItems(vids.map { (_, c) -> MediaItem.Builder().setUri(c.uri).setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionMs(c.start).setEndPositionMs(c.end).build()).build() }); p.prepare() }
        lookCut = -2; at = at.coerceIn(0, max(0, f.len - 1)); if (cut >= f.cuts.size) cut = -1; if (word >= f.words.size) word = -1; fit(); seek(at); draw(); store() }
    fun choose(c: Int, w: Int) { cut = c; word = w; open = ""; if (w >= 0) { val x = f.words[w]; if (at < x.from || at >= x.to) seek(x.from) }; draw() }

    // ── the clock ──
    private val ear = object : Player.Listener { override fun onMediaItemTransition(m: MediaItem?, why: Int) { if (why == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && playing) { val v = exo!!.currentMediaItemIndex; val i = spots.indexOf(v); if (i >= 0) { at = f.from(i); enter(i) } } }
        override fun onPlayerError(e: androidx.media3.common.PlaybackException) { pause(); listOf = ""; toast("A piece cannot be played here") } }
    private fun enter(i: Int) { val p = exo ?: return; val c = f.cuts[i]; if (!c.photo) { p.playbackParameters = PlaybackParameters(c.speed); p.volume = c.vol.coerceIn(0f, 1f); p.pauseAtEndOfMediaItems = f.cuts.getOrNull(i + 1)?.photo != false } }
    fun toggle() { if (playing) pause() else play() }
    private fun play() { if (f.cuts.isEmpty() || maker != null) return; if (at >= f.len - 60) at = 0; playing = true; word = -1; window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); sync(true); music(); last = android.os.SystemClock.uptimeMillis(); strip.removeCallbacks(tick); strip.post(tick); face() }
    fun pause() { if (!playing) return; playing = false; exo?.pause(); song?.pause(); window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); face() }
    private fun face() { playBtn.removeAllViews(); playBtn.addView(IconView(this, if (playing) "pause" else "play", Color.WHITE, 21), FrameLayout.LayoutParams(Ui.dp(this, 21), Ui.dp(this, 21), Gravity.CENTER)); playBtn.contentDescription = if (playing) "Pause" else "Play" }
    fun seek(t: Long) { at = t.coerceIn(0, max(0, f.len)); if (!playing) sync(false); redraw() }
    /** puts the player at the place of the clock */
    private fun sync(go: Boolean) { val p = exo ?: return; if (f.cuts.isEmpty()) return; val (i, t) = f.at(at); val c = f.cuts[i]; enter(i); if (c.photo) p.pause() else { p.seekTo(spots[i], (t * c.speed).toLong().coerceIn(0, max(0, c.end - c.start - 30))); p.playWhenReady = go } }
    private val tick: Runnable = object : Runnable { override fun run() { if (!playing || isDestroyed) return; val now = android.os.SystemClock.uptimeMillis(); val dt = now - last; last = now; val (i, _) = f.at(at.coerceAtMost(f.len - 1)); val c = f.cuts[i]; val s = f.from(i); val p = exo!!
            if (c.photo) { at += dt; if (at >= s + c.len) next(i) } else if (p.currentMediaItemIndex == spots[i]) { if (p.playbackState == Player.STATE_ENDED || !p.playWhenReady && p.playbackState == Player.STATE_READY) next(i) else at = max(s, min(s + c.len - 1, s + (p.currentPosition / c.speed).toLong())) }
            song?.let { if (f.len - at < 1500) it.volume = (f.tune?.vol ?: 0f).coerceAtMost(1f) * ((f.len - at) / 1500f).coerceIn(0f, 1f) }
            redraw(); if (playing) strip.postOnAnimation(this) } }
    private fun next(i: Int) { if (i + 1 >= f.cuts.size) { at = f.len; pause(); return }; at = f.from(i + 1); sync(true) }
    private fun music() { val m = f.tune; if (m == null) { song?.pause(); return }; val p = song ?: ExoPlayer.Builder(this).build().also { song = it; it.repeatMode = Player.REPEAT_MODE_ONE }; val key = "${m.uri}|${m.start}"; if (songOf != key) { songOf = key; p.setMediaItem(MediaItem.Builder().setUri(m.uri).setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionMs(m.start).build()).build()); p.prepare() }; p.volume = m.vol.coerceIn(0f, 1f); p.seekTo(at % max(1L, m.dur - m.start)); p.play() }

    // ── what the eye sees ──
    /** the frame in the room, and the piece in the frame */
    private fun fit() { if (room.width == 0) return; val a = f.aspect(); val m = Ui.dp(this, 10); val w = min((room.width - 2 * m).toFloat(), (room.height - m) * a); val h = w / a; screen.layoutParams = FrameLayout.LayoutParams(w.toInt(), h.toInt(), Gravity.CENTER); stillOf = ""; place = ""; redraw() }
    private var place = ""; private val pose = Pose()
    fun redraw() { if (!::strip.isInitialized) return; strip.invalidate(); letters.invalidate(); time.text = "${Media.clock(at)}  /  ${Media.clock(f.len)}"; if (f.cuts.isEmpty()) { tex.alpha = 0f; still.visibility = View.GONE; return }
        val (i, t) = f.at(at); val c = f.cuts[i]; val sw = screen.layoutParams.width; val sh = screen.layoutParams.height; val key = "$i|${c.uri}|${c.turn}|${c.flip}|${f.fill}|$sw|$sh"
        if (key != place) { place = key; val q = c.turn % 2 != 0; val vw = if (q) c.h else c.w; val vh = if (q) c.w else c.h; val k = if (f.fill) max(sw / vw.toFloat(), sh / vh.toFloat()) else min(sw / vw.toFloat(), sh / vh.toFloat()); for (v in listOf<View>(tex, still)) { v.layoutParams = FrameLayout.LayoutParams(max(1, (c.w * k).toInt()), max(1, (c.h * k).toInt()), Gravity.CENTER); v.rotation = c.turn * 90f; v.scaleX = if (c.flip) -1f else 1f } }
        tex.alpha = if (c.photo) 0f else 1f; still.visibility = if (c.photo) View.VISIBLE else View.GONE; if (c.photo && stillOf != c.uri) { stillOf = c.uri; val b = photos.get(c.uri); still.setImageBitmap(b); if (b == null) bg { val x = try { Tools.load(this, Uri.parse(c.uri), 1600) } catch (_: Throwable) { null }; ui { if (x != null) { photos.put(c.uri, x); if (stillOf == c.uri) still.setImageBitmap(x) } } } }
        f.pose(i, t, pose); pane.scaleX = pose.scale; pane.scaleY = pose.scale; pane.rotation = pose.turn; pane.translationX = pose.tx * sw; pane.translationY = pose.ty * sh; shade.setBackgroundColor(if (pose.white > pose.black) Color.WHITE else Color.BLACK); shade.alpha = max(pose.black, pose.white).coerceIn(0f, 1f)
        if (lookCut != i || lookOf?.same(c.look) != true) { lookCut = i; lookOf = c.look.copy(); if (Build.VERSION.SDK_INT >= 33) pane.setRenderEffect(if (Grade.plain(c.look)) null else RenderEffect.createRuntimeShaderEffect(RuntimeShader(Grade.PREVIEW).apply { setInputShader("lut", BitmapShader(Grade.sheet(c.look), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR }) }, "content")) } }

    // ── the tools below ──
    fun panel(p: String) { open = p; draw() }
    private var tool = Edit.EXPOSURE; private var colourPart = 0
    private val colours by lazy { ColourPanel(this, { f.cuts[cut].look }, { mark() }, { kept() }, { draw() }) { redraw() } }
    private fun dial(both: Boolean, v: Float, set: (Float) -> Unit) = foot.addView(Dial(this, both, v, { mark() }, { kept(); if (open != "look") draw() }) { x -> set(x); redraw() })
    private fun row(at: Int = -1, x: (LinearLayout) -> Unit) = Dark.strip(foot, at, x)
    private fun <T> pick(l: List<T>, name: (T) -> String, on: (T) -> Boolean, f: (T) -> Unit) = row(l.indexOfFirst(on)) { r -> for (x in l) r.addView(Dark.chip(this, name(x), on(x)) { f(x) }) }
    private fun draw() { foot.removeAllViews(); foot.setPadding(0, Ui.dp(this, 8), 0, 0); val c = f.cuts.getOrNull(cut); val w = f.words.getOrNull(word); strip.invalidate(); letters.invalidate()
        if (open.isNotEmpty()) row { r -> r.addView(Dark.chip(this, "‹ Back", false) { panel("") }); if (open == "look") for ((k, n) in listOf("Filters", "Light", "Colour").withIndex()) r.addView(Dark.chip(this, n, k == colourPart) { colourPart = k; draw() }); if (open == "look" && c != null && f.cuts.size > 1) r.addView(Dark.chip(this, "Same for all", false) { edit { for (x in f.cuts) if (x !== c) x.look = c.look.copy() }; toast("Every piece has this look now") }) }
        when { open == "speed" && c != null -> pick(listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f, 4f), { "${it.toString().trimEnd('0').trimEnd('.')}x" }, { it == c.speed }) { x -> edit { c.speed = x } }
            open == "volume" && c != null -> { dial(false, c.vol / 2) { c.vol = it * 2; exo?.volume = c.vol.coerceAtMost(1f) }; row { r -> r.addView(Dark.chip(this, "Mute", c.vol == 0f) { edit { c.vol = if (c.vol == 0f) 1f else 0f } }); r.addView(Dark.chip(this, "Mute all pieces", false) { edit { f.cuts.forEach { it.vol = 0f } } }) } }
            open == "enter" && c != null -> pick(Cut.ENTERS.indices.toList(), { Cut.ENTERS[it] }, { it == c.enter }) { x -> edit { c.enter = x }; at = max(0, f.from(cut) - 700); play() }
            open == "move" && c != null -> pick(Cut.MOVES.indices.toList(), { Cut.MOVES[it] }, { it == c.move }) { x -> edit { c.move = x }; at = f.from(cut); play() }
            open == "look" && c != null -> { val e = c.look; when (colourPart) { 0 -> { if (e.filter > 0) dial(false, e.strength) { e.strength = it }; pick(FILTERS.indices.toList(), { FILTERS[it].name }, { it == e.filter }) { x -> mark(); e.filter = x; e.strength = 1f; kept(); redraw(); draw() } }
                    1 -> { dial(true, e.v[tool]) { e.v[tool] = it }; row { r -> for (i in Edit.EXPOSURE..Edit.TINT) r.addView(Dark.chip(this, if (e.v[i] != 0f) "${Edit.NAMES[i]} •" else Edit.NAMES[i], i == tool) { tool = i; draw() }) } }
                    else -> colours.fill(foot) } }
            open == "music" -> { val m = f.tune; if (m == null) { open = ""; draw(); return }; foot.addView(Ui.label(this, "♪ ${m.name}", 13.5f, Color.WHITE).apply { maxLines = 1; gravity = Gravity.CENTER; setPadding(Ui.dp(context, 16), 0, Ui.dp(context, 16), Ui.dp(context, 4)) }); dial(false, m.vol) { m.vol = it; song?.volume = it }; row { r -> r.addView(Dark.chip(this, "Other song", false) { song() }); r.addView(Dark.chip(this, "Begin 5 s later", false) { edit { m.start = (m.start + 5000).coerceAtMost(max(0, m.dur - 5000)) }; play() }); if (m.start > 0) r.addView(Dark.chip(this, "From the start", false) { edit { m.start = 0 }; play() }); r.addView(Dark.chip(this, "Take away", false) { edit { f.tune = null }; panel("") }) } }
            open == "shape" -> { pick(Film.SHAPES.indices.toList(), { Film.SHAPES[it].first }, { it == f.shape }) { x -> edit { f.shape = x } }; pick(listOf(false, true), { if (it) "Fill the frame" else "Show all of it" }, { it == f.fill }) { x -> edit { f.fill = x } } }
            open == "style" && w != null -> { pick(Words.STYLES.indices.toList(), { Words.STYLES[it] }, { it == w.style }) { x -> edit { w.style = x } }; pick(Words.FONTS.indices.toList(), { Words.FONTS[it] }, { it == w.font }) { x -> edit { w.font = x } } }
            w != null -> { row { r -> for (k in listOf(0xFFFFFFFF, 0xFF000000, 0xFFFFD60A, 0xFFFF453A, 0xFFFF9F0A, 0xFF32D74B, 0xFF40C8E0, 0xFF2F7BFF, 0xFFFF4FB0).map { it.toInt() }) r.addView(Dark.dot(this, k, k == w.col, "Colour") { edit { w.col = k } }) }; row { r -> r.addView(Dark.tool(this, "edit", "Write") { write(w) }); r.addView(Dark.tool(this, "wand", "Style") { panel("style") }); r.addView(Dark.tool(this, "clone", "Double") { edit { f.words += w.copy().also { it.y = (it.y - 0.12f).coerceAtLeast(0.05f) } }; choose(-1, f.words.size - 1) }); r.addView(Dark.tool(this, "clock", "Whole film") { edit { w.from = 0; w.to = f.len } }); r.addView(Dark.tool(this, "trash", "Delete") { edit { f.words.remove(w) }; choose(-1, -1) }) } }
            c != null -> row { r -> r.addView(Dark.tool(this, "cut", "Split") { split() }); if (!c.photo) { r.addView(Dark.tool(this, "speed", "Speed", c.speed != 1f) { panel("speed") }); r.addView(Dark.tool(this, "audio", "Sound", c.vol != 1f) { panel("volume") }) }; r.addView(Dark.tool(this, "dial", "Colour", !Grade.plain(c.look)) { panel("look") }); r.addView(Dark.tool(this, "expand", "Movement", c.move != 0) { panel("move") }); r.addView(Dark.tool(this, "next", if (cut == 0) "Beginning" else "Change", c.enter != 0) { panel("enter") }); r.addView(Dark.tool(this, "rotate", "Turn") { edit { c.turn = (c.turn + 1) % 4 } }); r.addView(Dark.tool(this, "squeeze", "Mirror") { edit { c.flip = !c.flip } })
                if (c.zoom != 1f || c.dx != 0f || c.dy != 0f) r.addView(Dark.tool(this, "restore", "Reset place") { edit { c.zoom = 1f; c.dx = 0f; c.dy = 0f } }); if (cut > 0) r.addView(Dark.tool(this, "prev", "To the left") { shift(-1) }); if (cut < f.cuts.size - 1) r.addView(Dark.tool(this, "next", "To the right") { shift(1) }); r.addView(Dark.tool(this, "clone", "Double") { edit { f.cuts.add(cut + 1, c.copy()) } }); r.addView(Dark.tool(this, "trash", "Delete") { edit { f.cuts.removeAt(cut); cut = -1 } }) }
            open.isEmpty() -> row { r -> r.addView(Dark.tool(this, "edit", "Words") { write(null) }); r.addView(Dark.tool(this, "audio", "Music", f.tune != null) { if (f.tune == null) song() else panel("music") }); r.addView(Dark.tool(this, "expand", "Shape", f.shape != 0) { panel("shape") }); r.addView(Dark.tool(this, "cut", "Split here") { split() }); r.addView(Dark.tool(this, "plus", "Add") { add() }) } } }
    private fun split() { if (f.cuts.isEmpty()) return; val (i, t) = f.at(at); val c = f.cuts[i]; if (t < 150 || c.len - t < 150) { toast("Move the line into a piece first"); return }; edit { val b = c.copy(); if (c.photo) { b.end = c.end - t; c.end = t } else { val m = c.start + (t * c.speed).toLong(); c.end = m; b.start = m }; b.enter = 0; f.cuts.add(i + 1, b) }; choose(i + 1, -1) }
    private fun shift(d: Int) { val i = cut; edit { java.util.Collections.swap(f.cuts, i, i + d) }; choose(i + d, -1); seek(f.from(i + d)) }
    private fun write(w: Words?) { pause(); if (f.cuts.isEmpty()) return; val s = Sheet(this, "Words on the film"); val e = edit(this, "Write here", w?.text ?: "").apply { isSingleLine = false; maxLines = 4 }; s.box.addView(e); s.buttons(if (w == null) "Add" else "Done") { val t = e.text.toString().trim(); if (t.isNotEmpty()) { if (w != null) edit { w.text = t } else { edit { val from = min(at, max(0, f.len - 1000)); f.words += Words(t, from, min(from + 3000, max(f.len, from + 500))) }; choose(-1, f.words.size - 1) } }; true }; s.show(); e.requestFocus(); e.postDelayed({ getSystemService(android.view.inputmethod.InputMethodManager::class.java).showSoftInput(e, 0) }, 200) }
    private fun song() { pause(); SongSheet.pick(this) { s -> edit { f.tune = Tune(s.uri.toString(), s.name, s.dur) }; panel("music"); play() } }

    private fun export() { if (f.cuts.isEmpty() || maker != null) return; pause(); Sheet(this, "Save the video", Media.clock(f.len) + ". It is saved as a copy, the original videos stay as they are.").apply { for ((i, q) in Film.QUALITY.withIndex()) row("video", q, if (i == 1) "Good for most uses" else if (i == 2) "Large file, takes longer" else "Small file") { mark(); f.quality = i; kept(); make() } }.show() }
    private fun make() { exo?.stop(); listOf = ""; val s = Sheet(this, "Saving your video", "Keep this page open."); val bar = android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100; isIndeterminate = true; progressTintList = android.content.res.ColorStateList.valueOf(Ui.accent) }; val t = Ui.label(this, "Getting ready", 13f, Ui.muted).apply { setPadding(0, Ui.dp(context, 8), 0, Ui.dp(context, 12)) }; s.box.addView(bar, LinearLayout.LayoutParams(-1, Ui.dp(this, 10))); s.box.addView(t); s.d.setCancelable(false); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        fun over() { maker = null; window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); s.close(); reload() }
        val m = Maker(this, f.copy()) { o, why -> if (o == null) { over(); Sheet(this, "The video could not be saved", if ("DECODER" in why || "DECODING" in why) "The phone cannot open one of the pieces." else "Try 1080p or 720p. $why").apply { buttons("OK", no = "Close") { true } }.show() } else bg { val u = try { Tools.saveMedia(this, o, false) } catch (_: Exception) { null }; ui { if (isDestroyed) return@ui; over(); if (u == null) toast("There was not enough space") else { Studio.done(android.content.ContentUris.parseId(u)); Lib.load(this, true); toast("Saved as a copy. The original videos are not changed."); startActivity(Intent(this, ViewerActivity::class.java).setData(u)) } } } }
        maker = m; s.box.addView(Ui.button(this, "Stop", false) { m.stop(); over() }); s.show(); m.start(); strip.post(object : Runnable { override fun run() { if (maker !== m || isDestroyed) return; val p = m.progress(); if (p >= 0) { bar.isIndeterminate = false; bar.progress = p; t.text = "$p%" }; strip.postDelayed(this, 400) } }) }
    override fun onPause() { super.onPause(); pause(); if (f.cuts.isNotEmpty()) store() }
    override fun onDestroy() { super.onDestroy(); maker?.stop(); maker = null; exo?.release(); exo = null; song?.release(); song = null; if (::strip.isInitialized) strip.close() }
    companion object { fun open(c: Context, l: List<Uri>? = null) = c.startActivity(Intent(c, StudioActivity::class.java).apply { if (l != null) putParcelableArrayListExtra("uris", ArrayList(l)) })
        fun go(c: Context, id: String) = c.startActivity(Intent(c, StudioActivity::class.java).putExtra("draft", id)) }
}
