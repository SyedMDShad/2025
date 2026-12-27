package com.shad.photosearch

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.util.Rational
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.OptIn
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File
import java.lang.ref.WeakReference
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** The line under a film: where it stands, and the part that is played again and again. */
class FilmBar(c: Context, private val begin: () -> Unit, private val move: (Float) -> Unit, private val end: (Float) -> Unit) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val d = resources.displayMetrics.density; private var held = false; var at = 0f; private set; var a = -1f; var b = -1f; var ink = 0xFFB7F34D.toInt()
    init { isFocusable = true; contentDescription = "Where the film stands" }
    fun put(t: Float) { if (held || abs(t - at) < 0.0002f) return; at = t.coerceIn(0f, 1f); invalidate() }
    fun marks(x: Float, y: Float) { a = x; b = y; invalidate() }
    private fun of(e: MotionEvent) = ((e.x - 12 * d) / (width - 24 * d)).coerceIn(0f, 1f)
    @SuppressLint("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent): Boolean { when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { held = true; parent.requestDisallowInterceptTouchEvent(true); begin(); at = of(e); move(at) }; MotionEvent.ACTION_MOVE -> if (held) { at = of(e); move(at) }; MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (held) { held = false; end(at) } }; invalidate(); return true }
    override fun onDraw(c: Canvas) { val y = height / 2f; val l = 12 * d; val w = width - 2 * l; val h = if (held) 3.4f * d else 2.2f * d; p.color = 0x4DFFFFFF; c.drawRoundRect(l, y - h, l + w, y + h, h, h, p); if (a >= 0) { p.color = 0x80FFFFFF.toInt(); c.drawRect(l + w * a, y - h, l + w * (if (b > a) b else at.coerceAtLeast(a)), y + h, p) }; p.color = ink; c.drawRoundRect(l, y - h, l + w * at, y + h, h, h, p); p.color = Color.WHITE; c.drawCircle(l + w * at, y, (if (held) 10 else 7) * d, p) }
}

/** The player for films and videos: everything by finger, a small window over other apps, words in every language, and it knows where the owner stopped. */
@OptIn(UnstableApi::class)
class VideoActivity : Host() {
    companion object {
        private var live: WeakReference<VideoActivity>? = null; private const val DO = "com.shad.photosearch.FILM"
        fun open(a: Context, m: Media, secret: Boolean = false, over: Boolean = false) { val i = Intent(a, VideoActivity::class.java).setDataAndType(m.uri, m.mime.ifEmpty { "video/*" }).putExtra("id", m.id).putExtra("name", m.name).putExtra("path", m.path).putExtra("size", m.size).putExtra("secret", secret).putExtra("over", over).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); a.startActivity(i) }
        val SIZES = listOf("Whole picture", "Full screen", "Stretched", "Real size", "16:9", "4:3", "21:9")
        /** how big a picture of [r] becomes in a window of [w] and [h]; [own] is its own width */
        fun fit(mode: Int, r: Float, w: Float, h: Float, own: Float): Pair<Float, Float> { fun whole(q: Float) = if (w / h > q) h * q to h else w to w / q
            return when (mode) { 1 -> if (w / h > r) w to w / r else h * r to h; 2 -> w to h; 3 -> own to own / r; 4 -> whole(16 / 9f); 5 -> whole(4 / 3f); 6 -> whole(21 / 9f); else -> whole(r) } }
        /** episodes in the order a person expects: 2 comes before 10 */
        fun order(n: String) = n.lowercase().replace(Regex("\\d+")) { it.value.trimStart('0').padStart(10, '0') }
    }
    override fun home(): Screen = object : Screen { override val view = View(this@VideoActivity) }

    private var uri: Uri = Uri.EMPTY; private var name = ""; private var path = ""; private var key = ""; private var secret = false; private var id = -1L; private var row: List<Media> = emptyList(); private var here = -1
    private lateinit var p: ExoPlayer; private lateinit var box: FrameLayout; private lateinit var stage: FrameLayout; private var pic: View? = null; private lateinit var words: SubtitleView
    private lateinit var top: LinearLayout; private lateinit var mid: LinearLayout; private lateinit var foot: LinearLayout; private lateinit var keys: LinearLayout; private lateinit var title: TextView; private lateinit var under: TextView; private lateinit var now: TextView; private lateinit var whole: TextView; private lateinit var bar: FilmBar; private lateinit var play: FrameLayout; private lateinit var playIcon: IconView; private lateinit var before: View; private lateinit var after: View
    private lateinit var bubble: LinearLayout; private lateinit var bubbleIcon: IconView; private lateinit var bubbleText: TextView; private lateinit var again: TextView; private lateinit var unlock: View; private lateinit var left: TextView; private lateinit var right: TextView
    private var ratio = 16 / 9f; private var own = 1280f; private var size = 0; private var turn = 0; private var mirror = false; private var zoom = 1f; private var panX = 0f; private var panY = 0f; private var chrome = true; private var locked = false; private var small = false; private var ins = Rect()
    private var lines: List<Subs.Line>? = null; private var said = ""; private var cues: List<Cue> = emptyList(); private var late = 0L
    private var loopA = -1L; private var loopB = -1L; private var sleepAt = 0L; private var sleepEnd = false; private var known = false; private var ear: Boolean = false; private var remain = false; private var speed = 1f
    private val sp get() = Api.sp
    private val step get() = sp.getInt("film_step", 10) * 1000L

    override fun onCreate(b: Bundle?) { Api.init(this); restyle(this); super.onCreate(b); live?.get()?.let { if (it !== this) it.quit() }; live = WeakReference(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); window.setBackgroundDrawableResource(android.R.color.black); read(intent); if (secret) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        Ear.boost = 1f; p = Players.make(this, true); p.setSeekParameters(SeekParameters.CLOSEST_SYNC); p.addListener(listen); remote(); build(); size = sp.getInt("film_size", 0).coerceIn(0, 1); surface()
        androidx.core.content.ContextCompat.registerReceiver(this, taps, IntentFilter(DO), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        load(b?.getLong("pos", -1) ?: -1, b?.getBoolean("play", true) ?: true); if (intent.getBooleanExtra("over", false)) box.post { pip() } }
    private fun read(i: Intent) { uri = i.data ?: Uri.EMPTY; id = i.getLongExtra("id", -1); name = i.getStringExtra("name") ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Video"; path = i.getStringExtra("path") ?: (if (uri.scheme == "file") uri.path ?: "" else ""); secret = i.getBooleanExtra("secret", false); online = i.getBooleanExtra("online", false); if (online) { Web.from = i.getStringExtra("page") ?: ""; path = "" }; key = if (online) Watch.key(uri.toString(), 0) else Watch.key(name, i.getLongExtra("size", 0)) }
    /** a film from a link; [uri] is its address */ private var online = false
    override fun onSaveInstanceState(o: Bundle) { super.onSaveInstanceState(o); if (::p.isInitialized) { o.putLong("pos", p.currentPosition); o.putBoolean("play", p.playWhenReady) } }

    /** begins with the film of this window, at the place where it was left */
    private fun load(at: Long = -1, go: Boolean = true) { val w = Watch.of(key); late = w?.late ?: 0; Players.late = 0; lines = null; cues = emptyList(); said = ""; known = false; ear = false; loopA = -1; loopB = -1; bar.marks(-1f, -1f); zoom = 1f; panX = 0f; panY = 0f; turn = 0; mirror = false; title.text = name.substringBeforeLast('.'); under.text = ""; again.visibility = View.GONE
        val from = if (at >= 0) at else if (w != null && w.pos > 10_000) w.pos else 0L
        p.setMediaItem(MediaItem.Builder().setUri(uri).apply { if (online) intent.type?.takeIf { it == Links.HLS || it == Links.DASH }?.let { setMimeType(it) } }.build(), max(0L, from - if (at >= 0) 0 else 2000)); p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().clearOverrides().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setPreferredTextLanguage(sp.getString("film_words", null)).setPreferredAudioLanguage(w?.audio?.ifEmpty { null } ?: sp.getString("film_voice", null)).build()
        p.repeatMode = if (Opt.bool("loop", false)) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF; speed = 1f; p.setPlaybackSpeed(1f); p.prepare(); p.playWhenReady = go
        if (from > 0 && at < 0) { again.text = "Goes on at ${Media.clock(from)}   ·   Start over"; again.visibility = View.VISIBLE; again.alpha = 1f; again.removeCallbacks(hideAgain); again.postDelayed(hideAgain, 7000) }
        side(w); siblings(); show(true) }
    private val hideAgain = Runnable { again.animate().alpha(0f).setDuration(300).withEndAction { again.visibility = View.GONE }.start() }
    /** words from the file that was chosen before, or from one that lies beside the film */
    private fun side(w: Watch.At?) { val k = key; bg { val l = try { if (w != null && (w.subs == "off" || w.subs == "in")) null else if (w != null && File(w.subs).isFile) Subs.open(File(w.subs)) else if (path.isNotEmpty()) File(path).let { f -> Subs.beside(f).firstOrNull { Subs.fits(f, it) }?.let { Subs.open(it) } } else null } catch (_: Exception) { null }; ui { if (k == key && !isDestroyed) { if (w?.subs == "off") textOff(true) else if (!l.isNullOrEmpty()) useLines(l) else Players.late = late } } } }
    private fun useLines(l: List<Subs.Line>) { lines = l; cues = emptyList(); said = "\u0000"; textOff(true); draw(true) }
    private fun textOff(off: Boolean) { p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, off).build() }
    private fun siblings() { row = emptyList(); here = -1; before.alpha = .35f; after.alpha = .35f; if (secret || path.isEmpty()) return; bg { val m = Lib.byPath(path) ?: Lib.byId(id) ?: return@bg; val l = Lib.open().filter { it.video && it.bucket == m.bucket }.sortedBy { order(it.name) }; ui { row = l; here = l.indexOf(m); before.alpha = if (here > 0) 1f else .35f; after.alpha = if (here in 0 until l.size - 1) 1f else .35f } } }
    private fun go(d: Int) { val m = row.getOrNull(here + d); if (m == null || here < 0) { toast(if (d > 0) "This is the last video of this folder" else "This is the first video of this folder"); return }; keep(); uri = m.uri; id = m.id; name = m.name; path = m.path; key = Watch.key(m); Viewing.last = m; load() }

    // ── what the window shows ──
    private fun label(s: String, z: Float, bold: Boolean = false) = Ui.label(this, s, z, Color.WHITE, bold)
    private fun round(icon: String, about: String, dp: Int, ic: Int, fill: Int = 0x40000000, act: () -> Unit) = FrameLayout(this).apply { val s = Ui.dp(context, dp); layoutParams = LinearLayout.LayoutParams(s, s); background = Ui.roundBg(context, fill, 99, 0); addView(IconView(context, icon, Color.WHITE, ic), FrameLayout.LayoutParams(Ui.dp(context, ic), Ui.dp(context, ic), Gravity.CENTER)); contentDescription = about; isFocusable = true; Ui.pressable(this); setOnClickListener { act(); stay() } }
    private fun keyBtn(icon: String, n: String, about: String = n, act: () -> Unit) = vbox(this).apply { gravity = Gravity.CENTER; minimumHeight = Ui.dp(context, 54); addView(IconView(context, icon, Color.WHITE, 22)); addView(label(n, 10.5f, true).apply { gravity = Gravity.CENTER; maxLines = 1; setPadding(0, Ui.dp(context, 5), 0, 0) }); contentDescription = about; isFocusable = true; Ui.pressable(this); setOnClickListener { act(); stay() } }
    private fun build() { box = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }; stage = FrameLayout(this); box.addView(stage, FrameLayout.LayoutParams(-1, -1)); words = SubtitleView(this); box.addView(words, FrameLayout.LayoutParams(-1, -1)); wordLook(); box.addView(Touch(this), FrameLayout.LayoutParams(-1, -1))
        fun flash(g: Int) = label("", 15f, true).apply { gravity = Gravity.CENTER; alpha = 0f; background = GradientDrawable().apply { setColor(0x40FFFFFF); val r = Ui.dp(context, 400).toFloat(); cornerRadii = if (g == Gravity.START) floatArrayOf(0f, 0f, r, r, r, r, 0f, 0f) else floatArrayOf(r, r, 0f, 0f, 0f, 0f, r, r) } }
        left = flash(Gravity.START); right = flash(Gravity.END); box.addView(left, FrameLayout.LayoutParams(1, -1, Gravity.START)); box.addView(right, FrameLayout.LayoutParams(1, -1, Gravity.END))
        fun shade(up: Boolean) = GradientDrawable(if (up) GradientDrawable.Orientation.TOP_BOTTOM else GradientDrawable.Orientation.BOTTOM_TOP, intArrayOf(0xCC000000.toInt(), 0x66000000, 0x00000000))
        title = label("", 16f, true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }; under = label("", 12f).apply { setTextColor(0xFFD0D0D0.toInt()); maxLines = 1; setPadding(0, Ui.dp(context, 3), 0, 0) }
        top = hbox(this).apply { background = shade(true); addView(round("back", "Back", 46, 22) { leave() }); addView(vbox(context).apply { addView(title); addView(under) }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = Ui.dp(context, 10); marginEnd = Ui.dp(context, 8) }); if (!secret) { addView(round("share", "Share", 46, 21) { share() }); addView(View(context), LinearLayout.LayoutParams(Ui.dp(context, 8), 1)) }; addView(round("sliders", "Equalizer", 46, 21) { tune() }); addView(View(context), LinearLayout.LayoutParams(Ui.dp(context, 8), 1)); addView(round("dots", "More", 46, 21) { more() }) }
        playIcon = IconView(this, "pause", Color.WHITE, 34); play = round("pause", "Pause", 74, 34, 0x66000000) { flip() }.apply { removeAllViews(); addView(playIcon, FrameLayout.LayoutParams(Ui.dp(context, 34), Ui.dp(context, 34), Gravity.CENTER)) }
        before = round("prev", "Video before", 48, 22) { go(-1) }; after = round("next", "Next video", 48, 22) { go(1) }
        mid = hbox(this).apply { gravity = Gravity.CENTER; clipChildren = false; for ((i, v) in listOf(before, round("ten-", "10 seconds back", 54, 28) { jump(-10_000) }, play, round("ten+", "10 seconds on", 54, 28) { jump(10_000) }, after).withIndex()) addView(v, (v.layoutParams as LinearLayout.LayoutParams).apply { if (i > 0) marginStart = Ui.dp(context, 14) }) }
        now = label("0:00", 13f, true).apply { fontFeatureSettings = "tnum"; minWidth = Ui.dp(context, 44); gravity = Gravity.CENTER }; whole = label("0:00", 13f, true).apply { fontFeatureSettings = "tnum"; minWidth = Ui.dp(context, 44); gravity = Gravity.CENTER; minHeight = Ui.dp(context, 40); setOnClickListener { remain = !remain; tell(); stay() } }
        var was = false; bar = FilmBar(this, { was = p.playWhenReady; p.pause(); stay(60_000) }, { t -> val d = p.duration; if (d > 0) { scrub((d * t).toLong()); now.text = Media.clock((d * t).toLong()) } }, { t -> val d = p.duration; if (d > 0) land((d * t).toLong()); p.playWhenReady = was; stay() })
        keys = hbox(this); for ((v, w) in listOf(keyBtn("lock", "Lock", "Lock the screen") { lock(true) } to 1f, keyBtn("screenturn", "Rotate") { rotate() } to 1f, keyBtn("size", "Size") { sizes() } to 1f, keyBtn("words", "Subtitles") { subs() } to 1.15f, keyBtn("volume", "Sound") { sounds() } to 1f, keyBtn("speed", "Speed") { speeds() } to 1f, keyBtn("window", "Window", "Small window over other apps") { pip() } to 1.05f)) keys.addView(v, LinearLayout.LayoutParams(0, -2, w))
        foot = vbox(this).apply { background = shade(false); addView(hbox(context).apply { addView(now); addView(bar, LinearLayout.LayoutParams(0, Ui.dp(context, 44), 1f)); addView(whole) }); addView(keys, LinearLayout.LayoutParams(-1, -2)) }
        box.addView(top, FrameLayout.LayoutParams(-1, -2, Gravity.TOP)); box.addView(foot, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)); box.addView(mid, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        bubbleIcon = IconView(this, "volume", Color.WHITE, 22); bubbleText = label("", 17f, true).apply { fontFeatureSettings = "tnum" }; bubble = hbox(this).apply { background = Ui.roundBg(context, 0xB3000000.toInt(), 99, 0); val q = Ui.dp(context, 18); setPadding(q, Ui.dp(context, 11), q, Ui.dp(context, 11)); addView(bubbleIcon); addView(bubbleText, LinearLayout.LayoutParams(-2, -2).apply { marginStart = Ui.dp(context, 10) }); visibility = View.GONE }; box.addView(bubble, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        again = label("", 14f, true).apply { background = Ui.roundBg(context, 0xCC202226.toInt(), 99, 0x33FFFFFF); val q = Ui.dp(context, 18); setPadding(q, Ui.dp(context, 13), q, Ui.dp(context, 13)); isFocusable = true; Ui.pressable(this); setOnClickListener { p.seekTo(0); visibility = View.GONE }; visibility = View.GONE }; box.addView(again, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        unlock = hbox(this).apply { background = Ui.roundBg(context, 0xCC202226.toInt(), 99, 0x33FFFFFF); val q = Ui.dp(context, 18); setPadding(q, Ui.dp(context, 13), q, Ui.dp(context, 13)); addView(IconView(context, "unlock", Color.WHITE, 20)); addView(label("Unlock", 14f, true).apply { setPadding(Ui.dp(context, 9), 0, 0, 0) }); contentDescription = "Unlock"; isFocusable = true; Ui.pressable(this); setOnClickListener { lock(false) }; visibility = View.GONE }; box.addView(unlock, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        setContentView(box); WindowCompat.getInsetsController(window, box).apply { isAppearanceLightStatusBars = false; isAppearanceLightNavigationBars = false; systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE }
        ViewCompat.setOnApplyWindowInsetsListener(box) { _, w -> val s = w.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()); ins.set(s.left, s.top, s.right, s.bottom); room(); w }
        box.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob -> if (r - l != or - ol || b - t != ob - ot) box.post { room(); lay(); if (chrome) lift() } } }
    private fun room() { val q = Ui.dp(this, 10); top.setPadding(ins.left + q, ins.top + q, ins.right + q, Ui.dp(this, 26)); foot.setPadding(ins.left + q, Ui.dp(this, 24), ins.right + q, ins.bottom + Ui.dp(this, 6)); fun low(v: View, m: Int) { (v.layoutParams as FrameLayout.LayoutParams).bottomMargin = m; v.requestLayout() }; low(again, ins.bottom + Ui.dp(this, 128)); low(unlock, ins.bottom + Ui.dp(this, 34)); (bubble.layoutParams as FrameLayout.LayoutParams).topMargin = ins.top + Ui.dp(this, 76); bubble.requestLayout(); val third = box.width / 3; left.layoutParams.width = third; right.layoutParams.width = third; left.requestLayout(); right.requestLayout() }
    /** the picture in its size, turned, mirrored and drawn near as the owner likes */
    private fun lay() { val v = pic ?: return; val w = box.width.toFloat(); val h = box.height.toFloat(); if (w <= 0 || h <= 0) return; val side = turn % 2 == 1; val (x, y) = fit(if (small) 0 else size, if (side) 1 / ratio else ratio, w, h, if (side) own / ratio else own)
        v.layoutParams = FrameLayout.LayoutParams((if (side) y else x).roundToInt(), (if (side) x else y).roundToInt(), Gravity.CENTER); v.rotation = turn * 90f; val z = if (small) 1f else zoom; panX = panX.coerceIn(-max(0f, x * z - w) / 2, max(0f, x * z - w) / 2); panY = panY.coerceIn(-max(0f, y * z - h) / 2, max(0f, y * z - h) / 2); v.scaleX = z * (if (mirror && !side) -1 else 1); v.scaleY = z * (if (mirror && side) -1 else 1); v.translationX = panX; v.translationY = panY
        // the words stand on the lower edge of the picture, wherever that is
        (words.layoutParams as FrameLayout.LayoutParams).bottomMargin = if (small) 0 else max(0f, (h - y * z) / 2 - panY).coerceAtMost(h * 0.62f).toInt(); words.requestLayout(); if (!small && zoom == 1f && canPip()) params() }
    private fun surface() { val t = turn != 0 || mirror; if (pic is TextureView && t || pic is SurfaceView && !t) { lay(); return }; p.clearVideoSurface(); stage.removeAllViews(); val v = if (t) TextureView(this) else SurfaceView(this); pic = v; stage.addView(v, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER)); if (v is TextureView) p.setVideoTextureView(v) else p.setVideoSurfaceView(v as SurfaceView); lay() }

    // ── the player tells ──
    private val listen = object : Player.Listener {
        override fun onVideoSizeChanged(s: VideoSize) { if (s.width == 0 || s.height == 0) return; ratio = s.width * s.pixelWidthHeightRatio / s.height; own = s.width * s.pixelWidthHeightRatio; if (!known) { known = true; if (!small && sp.getInt("film_turn", 2) == 2 && requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED; if (!small && sp.getInt("film_turn", 2) == 0) requestedOrientation = if (ratio > 1.05f) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else if (ratio < 0.95f) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }; lay() }
        override fun onCues(g: CueGroup) { cues = g.cues; if (lines == null) words.setCues(plain(g.cues)) }
        override fun onIsPlayingChanged(on: Boolean) { val i = if (p.playWhenReady && p.playbackState != Player.STATE_ENDED) "pause" else "play"; playIcon.set(i, Color.WHITE); play.contentDescription = if (i == "pause") "Pause" else "Play"; if (canPip()) params(); if (on) { stay(); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) } else { keep(); if (!p.playWhenReady) window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) } }
        override fun onPlayWhenReadyChanged(on: Boolean, why: Int) = onIsPlayingChanged(p.isPlaying)
        override fun onPlaybackStateChanged(s: Int) { if (s == Player.STATE_ENDED) { Watch.put(key, p.duration, p.duration); if (sleepEnd) { sleepEnd = false; p.pause() } else if (Opt.bool("film_next", false) && here in 0 until row.size - 1) { go(1); return }; onIsPlayingChanged(false); show(true) } }
        override fun onTracksChanged(t: Tracks) { val v = t.groups.filter { it.type == C.TRACK_TYPE_VIDEO }; val a = t.groups.filter { it.type == C.TRACK_TYPE_AUDIO }; if (t.groups.isEmpty()) return; if (v.isNotEmpty() && v.none { it.isSupported(true) }) say("info", "This phone cannot show this kind of picture", 5000) else if (a.isNotEmpty() && a.none { it.isSupported(true) }) say("mute", "This phone cannot play this kind of sound", 5000); under.text = info(t) }
        override fun onPlayerError(e: PlaybackException) { android.util.Log.w("SyedGallery", "film", e); Sheet(this@VideoActivity, "This video cannot be played", when (e.errorCode) { PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND, PlaybackException.ERROR_CODE_IO_NO_PERMISSION -> "The file is not there any more, or another app has it."; PlaybackException.ERROR_CODE_DECODER_INIT_FAILED, PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED, PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES -> "The phone has nothing that can read this kind of picture."; else -> if (online) "The site does not give it, or the internet stopped." else "The file may be broken or not complete." }).apply { row("restore", "Try again") { p.prepare(); p.play() }; row("share", "Open with another app") { outside() } }.show() }
    }
    private fun info(t: Tracks): String { val v = t.groups.firstOrNull { it.type == C.TRACK_TYPE_VIDEO && it.isSelected }?.getTrackFormat(0); return listOfNotNull(v?.takeIf { it.width > 0 }?.let { "${it.width} × ${it.height}" }, v?.sampleMimeType?.let { codec(it) }, FilmName.of(name).let { if (it.season > 0) "Season ${it.season}, part ${it.part}" else null }).joinToString("  ·  ") }
    private fun codec(m: String) = when (m) { "video/hevc" -> "HEVC"; "video/avc" -> "H.264"; "video/av01" -> "AV1"; "video/x-vnd.on2.vp9" -> "VP9"; "video/dolby-vision" -> "Dolby Vision"; "audio/mp4a-latm" -> "AAC"; "audio/ac3" -> "Dolby"; "audio/eac3", "audio/eac3-joc" -> "Dolby Plus"; "audio/vnd.dts" -> "DTS"; "audio/vnd.dts.hd" -> "DTS HD"; "audio/true-hd" -> "TrueHD"; "audio/mpeg" -> "MP3"; else -> m.substringAfter('/').removePrefix("x-").uppercase().take(12) }

    // ── time ──
    private val tick = object : Runnable { var n = 0; override fun run() { if (isDestroyed) return; draw(); n++; if (chrome && !small) tell(); if (n % 50 == 0 && p.isPlaying) keep(); if (loopB > loopA && loopA >= 0 && p.currentPosition >= loopB) { p.setSeekParameters(SeekParameters.EXACT); p.seekTo(loopA); p.setSeekParameters(SeekParameters.CLOSEST_SYNC) }; if (sleepAt > 0 && System.currentTimeMillis() > sleepAt) { sleepAt = 0; p.pause(); say("moon", "Good night", 4000) }; mainHandler.postDelayed(this, 100) } }
    private fun tell() { val d = max(0L, p.duration); val t = p.currentPosition; if (scrubbing < 0) { now.text = Media.clock(t); if (d > 0) bar.put(t.toFloat() / d) }; whole.text = if (remain) "-" + Media.clock(max(0, d - t)) else Media.clock(d) }
    private fun draw(force: Boolean = false) { val l = lines ?: return; val s = Subs.at(l, p.currentPosition - late); if (s == said && !force) return; said = s; words.setCues(if (s.isEmpty()) emptyList() else listOf(Cue.Builder().setText(styled(s)).build())) }
    private fun styled(s: String): CharSequence = if ('<' !in s) s else android.text.Html.fromHtml(s.replace("\n", "<br>"), android.text.Html.FROM_HTML_MODE_LEGACY)
    /** the words of the film itself, without a place of their own, so that they stand where all others stand */
    private fun plain(l: List<Cue>) = l.map { if (it.bitmap != null || it.text == null) it else it.buildUpon().setLine(Cue.DIMEN_UNSET, Cue.TYPE_UNSET).setPosition(Cue.DIMEN_UNSET).setLineAnchor(Cue.TYPE_UNSET).setPositionAnchor(Cue.TYPE_UNSET).setTextAlignment(null).setSize(Cue.DIMEN_UNSET).build() }.let { x -> if (x.count { it.bitmap == null } > 1) { val t = android.text.SpannableStringBuilder(); for (c in x) if (c.bitmap == null) { if (t.isNotEmpty()) t.append("\n"); t.append(c.text) }; listOf(Cue.Builder().setText(t).build()) } else x }
    private fun wordLook() { if (!::words.isInitialized) return; val col = COLOURS[sp.getInt("film_wcol", 0).coerceIn(0, COLOURS.size - 1)].second; val back = sp.getInt("film_wback", 0); val z = sp.getFloat("film_wsize", 19f); words.setApplyEmbeddedStyles(false); words.setApplyEmbeddedFontSizes(false); words.setStyle(CaptionStyleCompat(col, if (back == 1) 0xB3000000.toInt() else 0, 0, if (back == 0) CaptionStyleCompat.EDGE_TYPE_OUTLINE else if (back == 2) CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW else CaptionStyleCompat.EDGE_TYPE_NONE, Color.BLACK, android.graphics.Typeface.create("sans-serif-medium", if (Opt.bool("film_wbold", false)) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)))
        words.setFixedTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, if (small) 8f else z); words.setBottomPaddingFraction(if (small) 0.04f else sp.getFloat("film_whigh", 0.05f)) }
    private val COLOURS = listOf("White" to Color.WHITE, "Yellow" to 0xFFFFE34D.toInt(), "Green" to 0xFF9CF08A.toInt(), "Blue" to 0xFF9AD8FF.toInt(), "Grey" to 0xFFC8C8C8.toInt())

    // ── going through the film ──
    private var scrubbing = -1L; private var lastSeek = 0L; private var wanted = -1L
    /** while the finger moves, the picture follows; not more often than the phone can draw it */
    private fun scrub(t: Long) { scrubbing = t; val n = System.currentTimeMillis(); if (n - lastSeek > 140) { lastSeek = n; p.seekTo(t) } }
    private fun land(t: Long) { scrubbing = -1; p.setSeekParameters(SeekParameters.EXACT); p.seekTo(t); p.setSeekParameters(SeekParameters.CLOSEST_SYNC); draw(true); bar.put(t.toFloat() / max(1, p.duration)) }
    private fun jump(d: Long) { val e = p.duration.takeIf { it > 0 } ?: Long.MAX_VALUE; land((p.currentPosition + d).coerceIn(0, max(0, e - 500))); if (p.playbackState == Player.STATE_ENDED) p.play() }
    /** the buttons of a headset and of the small window reach the film, not the music; a hidden film stays unknown to the phone */
    private var session: androidx.media3.session.MediaSession? = null
    private fun remote() { if (!secret) session = try { androidx.media3.session.MediaSession.Builder(this, p).setId("film" + System.identityHashCode(this)).build() } catch (_: Exception) { null } }
    private fun flip() { if (p.playbackState == Player.STATE_ENDED) { p.seekTo(0); p.play() } else if (p.playbackState == Player.STATE_IDLE) { p.prepare(); p.play() } else p.playWhenReady = !p.playWhenReady }
    private fun keep() { if (!::p.isInitialized) return; val d = p.duration; if (d < 60_000 || p.playbackState == Player.STATE_IDLE || scrubbing >= 0) return; val t = p.currentPosition; if (t > 3000) Watch.put(key, t, d) }

    // ── showing and hiding ──
    private val hide = Runnable { if (p.isPlaying && !small) show(false) }
    private fun stay(ms: Long = 3500) { box.removeCallbacks(hide); box.postDelayed(hide, (getSystemService(ACCESSIBILITY_SERVICE) as android.view.accessibility.AccessibilityManager).getRecommendedTimeoutMillis(ms.toInt(), android.view.accessibility.AccessibilityManager.FLAG_CONTENT_CONTROLS).toLong()) }
    private fun show(on: Boolean) { chrome = on && !locked && !small; for (v in listOf(top, mid, foot)) { v.animate().cancel(); if (chrome) { v.visibility = View.VISIBLE; v.animate().alpha(1f).setDuration(150).start() } else v.animate().alpha(0f).setDuration(150).withEndAction { if (!chrome) v.visibility = View.GONE }.start() }; if (chrome) { tell(); stay() }
        WindowCompat.getInsetsController(window, box).apply { if (chrome) show(WindowInsetsCompat.Type.systemBars()) else hide(WindowInsetsCompat.Type.systemBars()) }; box.post { lift() } }
    /** the words go up a little while the buttons are there, so nothing stands on top of them */
    private fun lift() { val low = (words.layoutParams as FrameLayout.LayoutParams).bottomMargin; val line = foot.height - foot.paddingTop + Ui.dp(this, 2); val own = box.height * (if (small) 0.04f else sp.getFloat("film_whigh", 0.05f)); words.animate().translationY(if (chrome) min(0f, low + own - line) else 0f).setDuration(150).start(); mid.translationY = if (box.width > box.height) -box.height * 0.05f else 0f }
    private fun say(icon: String, t: String, ms: Long = 700) { bubbleIcon.set(icon, Color.WHITE); bubbleText.text = t; bubble.animate().cancel(); bubble.alpha = 1f; bubble.visibility = View.VISIBLE; bubble.removeCallbacks(quiet); bubble.postDelayed(quiet, ms) }
    private val quiet = Runnable { bubble.animate().alpha(0f).setDuration(200).withEndAction { bubble.visibility = View.GONE }.start() }
    private fun lock(on: Boolean) { locked = on; unlock.visibility = View.GONE; if (on) { show(false); say("lock", "Locked. Touch the screen to unlock.", 1800) } else show(true) }
    private val hideLock = Runnable { unlock.visibility = View.GONE }

    // ── louder, brighter ──
    private val am by lazy { getSystemService(AudioManager::class.java) }; private var loud = -1f; private var light = -1f
    private fun loudNow(): Float { val m = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat(); val s = am.getStreamVolume(AudioManager.STREAM_MUSIC) / m; return if (Ear.boost > 1f) Ear.boost else if (loud in 0f..1f && kotlin.math.ceil(loud * m) / m == s) loud else s * p.volume.let { if (it < 1f && loud >= 0) it else 1f } }
    /** 0 to 1 is what the phone can do, up to 2 is made louder by the app */
    private fun setLoud(v: Float) { val x = v.coerceIn(0f, 2f); loud = x; val m = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC); val i = kotlin.math.ceil(min(1f, x) * m).toInt(); try { if (am.getStreamVolume(AudioManager.STREAM_MUSIC) != i) am.setStreamVolume(AudioManager.STREAM_MUSIC, i, 0) } catch (_: SecurityException) { }; p.volume = if (x <= 0f) 0f else if (x < 1f) x * m / i else 1f; Ear.boost = max(1f, x); say(if (x <= 0f) "mute" else "volume", "${(x * 100).roundToInt()}%") }
    private fun lightNow(): Float { if (light < 0) { val b = window.attributes.screenBrightness; light = kotlin.math.sqrt(if (b >= 0) b else try { android.provider.Settings.System.getInt(contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS) / 255f } catch (_: Exception) { 0.5f }).coerceIn(0f, 1f) }; return light }
    private fun setLight(v: Float) { light = v.coerceIn(0f, 1f); window.attributes = window.attributes.apply { screenBrightness = max(0.004f, light * light) }; say("sun", "${(light * 100).roundToInt()}%") }
    override fun onKeyDown(k: Int, e: KeyEvent): Boolean { when (k) { KeyEvent.KEYCODE_VOLUME_UP -> { setLoud(loudNow() + if (loudNow() >= 1f) 0.1f else 1 / 15f); return true }; KeyEvent.KEYCODE_VOLUME_DOWN -> { setLoud(loudNow() - if (loudNow() > 1f) 0.1f else 1 / 15f); return true }; KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> { flip(); return true }; KeyEvent.KEYCODE_MEDIA_PAUSE -> { p.pause(); return true }; KeyEvent.KEYCODE_MEDIA_PLAY -> { if (!p.isPlaying) flip(); return true }; KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> { jump(-10_000); return true }; KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { jump(10_000); return true }; KeyEvent.KEYCODE_MEDIA_NEXT -> { go(1); return true }; KeyEvent.KEYCODE_MEDIA_PREVIOUS -> { go(-1); return true } }; return super.onKeyDown(k, e) }

    /** all that the fingers do on the picture */
    @SuppressLint("ViewConstructor", "ClickableViewAccessibility")
    private inner class Touch(c: Context) : View(c) {
        private val d = resources.displayMetrics.density; private val slop = 10 * d; private var mode = 0; private var x0 = 0f; private var y0 = 0f; private var v0 = 0f; private var t0 = 0L; private var goal = 0L; private var was = false; private var fx = 0f; private var fy = 0f; private var tapAt = 0L; private var tapSide = 0; private var chain = 0L; private var run = 0L
        init { contentDescription = "The film" }
        private val hold = Runnable { if (mode == 1 && p.isPlaying) { mode = 6; performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); p.setPlaybackSpeed(2f); say("speed", "2× while you hold", 600_000) } }
        private val pinch = ScaleGestureDetector(c, object : ScaleGestureDetector.SimpleOnScaleGestureListener() { override fun onScale(s: ScaleGestureDetector): Boolean { zoom = (zoom * s.scaleFactor).coerceIn(0.5f, 6f); lay(); say("search", "${(zoom * 100).roundToInt()}%"); return true } }).apply { isQuickScaleEnabled = false }
        private fun part(x: Float) = if (x < width / 3f) -1 else if (x > width * 2 / 3f) 1 else 0
        private val once = Runnable { show(!chrome) }
        override fun onTouchEvent(e: MotionEvent): Boolean { if (locked) { if (e.actionMasked == MotionEvent.ACTION_UP) { unlock.visibility = VISIBLE; removeCallbacks(hideLock); postDelayed(hideLock, 3000) }; return true }
            pinch.onTouchEvent(e); when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { mode = 1; x0 = e.x; y0 = e.y; postDelayed(hold, 480) }
                MotionEvent.ACTION_POINTER_DOWN -> { removeCallbacks(hold); if (mode == 4) letGo(false); if (mode == 6) slow(); mode = 5; fx = pinch.focusX; fy = pinch.focusY }
                MotionEvent.ACTION_POINTER_UP -> mode = 9
                MotionEvent.ACTION_MOVE -> { val dx = e.x - x0; val dy = e.y - y0; when (mode) {
                    1 -> if (abs(dx) > slop || abs(dy) > slop) { removeCallbacks(hold); val edge = 26 * d; if (y0 < edge || y0 > height - edge) mode = 9
                        else if (abs(dy) > abs(dx)) { val r = x0 > width / 2f; mode = if (r != Opt.bool("film_sides", false)) 2 else 3; v0 = if (mode == 2) loudNow() else lightNow(); y0 = e.y }
                        else if (p.duration > 0 && p.isCurrentMediaItemSeekable) { mode = 4; x0 = e.x; t0 = p.currentPosition; goal = t0; was = p.playWhenReady; p.pause() } else mode = 9 }
                    2 -> setLoud(v0 - dy / height * 1.5f); 3 -> setLight(v0 - dy / height * 1.4f)
                    4 -> { val span = (p.duration / 5).coerceIn(min(p.duration, 60_000), 900_000); goal = (t0 + (dx / width * span).toLong()).coerceIn(0, p.duration); scrub(goal); val g = goal - t0; say(if (g < 0) "prev" else "next", "${Media.clock(goal)}   ${if (g < 0) "-" else "+"}${Media.clock(abs(g))}") }
                    5 -> { val nx = pinch.focusX; val ny = pinch.focusY; if (e.pointerCount > 1) { panX += nx - fx; panY += ny - fy; lay() }; fx = nx; fy = ny } } }
                MotionEvent.ACTION_UP -> { removeCallbacks(hold); val m = mode; mode = 0; when (m) { 1 -> tap(e.x); 4 -> letGo(true); 5, 9 -> if (abs(zoom - 1f) < 0.06f) { zoom = 1f; panX = 0f; panY = 0f; lay() }; 6 -> slow() } }
                MotionEvent.ACTION_CANCEL -> { removeCallbacks(hold); if (mode == 4) letGo(false); if (mode == 6) slow(); mode = 0 } }; return true }
        private fun slow() { p.setPlaybackSpeed(speed); say("speed", "${speedName(speed)}") }
        private fun letGo(ok: Boolean) { land(if (ok) goal else t0); p.playWhenReady = was }
        private fun tap(x: Float) { val n = System.currentTimeMillis(); val s = part(x)
            if (n < chain && s == tapSide && s != 0) { more(s, n); return }
            if (n - tapAt < 300 && s == tapSide) { removeCallbacks(once); tapAt = 0; if (s == 0) { flip(); say(if (p.playWhenReady) "play" else "pause", if (p.playWhenReady) "Play" else "Pause") } else { run = 0; more(s, n) }; return }
            tapAt = n; tapSide = s; removeCallbacks(once); postDelayed(once, 290) }
        /** each further touch on the same side adds the same step again */
        private fun more(s: Int, n: Long) { chain = n + 750; run += step; jump(step * s); val t = if (s < 0) this@VideoActivity.left else this@VideoActivity.right; t.text = "${if (s < 0) "‹‹" else ""} ${run / 1000} s ${if (s > 0) "››" else ""}".trim(); t.animate().cancel(); t.alpha = 1f; t.animate().alpha(0f).setStartDelay(500).setDuration(250).start(); performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
    }

    // ── the buttons ──
    private fun rotate() { val lying = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE; requestedOrientation = if (lying) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE }
    private fun turnPic(k: Int) { turn = (turn + k + 4) % 4; zoom = 1f; panX = 0f; panY = 0f; surface() }
    private fun sheet(t: String, sub: String = "") = Sheet(this, t, sub).also { it.d.window?.setDimAmount(0.2f) }
    private fun chips(s: Sheet, l: List<String>, now: Int, act: (Int) -> Unit) { val f = flow(this); fun fill(k: Int) { f.removeAllViews(); for ((i, n) in l.withIndex()) f.addView(Ui.chip(this, n, i == k) { fill(i); act(i) }) }; fill(now); s.box.addView(f) }
    private fun head(s: Sheet, t: String) = s.box.addView(Ui.label(this, t, 13f, Ui.muted, true).apply { setPadding(0, Ui.dp(context, 14), 0, Ui.dp(context, 6)) })
    private fun sizes() = sheet("Size of the picture", "Two fingers on the picture make it any size.").apply { chips(this, SIZES, size) { i -> size = i; zoom = 1f; panX = 0f; panY = 0f; lay(); if (i < 2) sp.edit().putInt("film_size", i).apply() }; head(this, "Turn the picture itself"); chips(this, listOf("Turn left", "Turn right", "Mirror", "As it was"), -1) { i -> when (i) { 0 -> turnPic(-1); 1 -> turnPic(1); 2 -> { mirror = !mirror; surface() }; else -> { turn = 0; mirror = false; zoom = 1f; surface() } } } }.show().let { }
    private fun speedName(v: Float) = (if (v == v.toInt().toFloat()) v.toInt().toString() else "%.2f".format(Locale.US, v).trimEnd('0')) + "×"
    private fun speeds() { val l = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f); sheet("Speed").apply { chips(this, l.map { speedName(it) }, l.indexOfFirst { it == speed }) { speed = l[it]; p.setPlaybackSpeed(speed) } }.show() }
    private fun trackName(f: androidx.media3.common.Format, i: Int): String { val g = f.language?.takeIf { it != "und" }?.let { Locale.forLanguageTag(it).getDisplayLanguage(Locale.ENGLISH) }; return listOfNotNull(g ?: f.label ?: "Track ${i + 1}", f.label?.takeIf { g != null && !it.equals(g, true) }).joinToString("  ·  ") }
    private fun sounds() { val s = sheet("Sound"); val l = p.currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }; val all = l.flatMap { g -> (0 until g.length).map { g to it } }; val off = C.TRACK_TYPE_AUDIO in p.trackSelectionParameters.disabledTrackTypes
        if (all.isEmpty()) s.box.addView(Ui.label(this, "This video has no sound.", 14f, Ui.muted)) else { head(s, if (all.size == 1) "The sound of this film" else "${all.size} sounds to choose from"); for ((i, x) in all.withIndex()) { val (g, k) = x; val f = g.getTrackFormat(k); val on = g.isTrackSelected(k) && !off; s.row(if (on) "check" else "audio", trackName(f, i), listOfNotNull(f.sampleMimeType?.let { codec(it) }, when (f.channelCount) { 1 -> "Mono"; 2 -> "Stereo"; 6 -> "5.1"; 8 -> "7.1"; else -> null }, if (!g.isTrackSupported(k)) "This phone cannot play it" else null).joinToString("  ·  "), if (on) Ui.accent else Ui.text) { p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false).setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, k)).build(); f.language?.let { v -> sp.edit().putString("film_voice", v).apply(); if (!secret) Watch.edit(key) { it.audio = v } } } }; s.row(if (off) "check" else "mute", "No sound", "", if (off) Ui.accent else Ui.text) { p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true).build() } }
        head(s, "How it sounds"); s.row("sliders", "Equalizer", if (Ear.on) Ear.name.ifEmpty { "Your own" } else "Off") { tune() }; s.box.addView(optRow(this, "Same loudness", "Quiet talk comes up, loud noise comes down", SwitchView(this, Ear.even) { Ear.even = it; Ear.changed() })); s.show() }
    private fun tune() { val s = sheet("Equalizer"); s.box.addView(EarPanel(this)); s.show() }

    private fun subs() { val s = sheet("Subtitles"); val g = p.currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }; val all = g.flatMap { x -> (0 until x.length).map { x to it } }; val off = C.TRACK_TYPE_TEXT in p.trackSelectionParameters.disabledTrackTypes; val none = off && lines == null; val f = if (path.isEmpty()) null else File(path); val mine = Watch.of(key)?.subs ?: ""
        s.row(if (none) "check" else "close", "No subtitles", "", if (none) Ui.accent else Ui.text) { lines = null; textOff(true); words.setCues(emptyList()); note("off") }
        s.row("search", "Search online", "In Bangla, English and other languages") { ear = p.isPlaying; p.pause(); SubNet.open(this, name) { t, n -> put(t, n) } }; s.row("folder", "Choose a file", "SRT, ASS, VTT or ZIP") { ask(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")) { r -> val u = r.data?.data ?: return@ask; bg { val x = try { Subs.open(this, u) } catch (_: Exception) { null }; val n = try { contentResolver.query(u, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } } catch (_: Exception) { null }; ui { if (x == null) toast("There are no words in this file") else put(x.first, (n ?: "words").removeSuffix(".zip")) } } } }
        if (all.isNotEmpty()) head(s, "Inside this film"); for ((i, x) in all.withIndex()) { val (t, k) = x; val on = !off && t.isTrackSelected(k); s.row(if (on) "check" else "words", trackName(t.getTrackFormat(k), i), "", if (on) Ui.accent else Ui.text) { lines = null; Players.late = late; p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setOverrideForType(TrackSelectionOverride(t.mediaTrackGroup, k)).build(); t.getTrackFormat(k).language?.let { sp.edit().putString("film_words", it).apply() }; note("in") } }
        val near = if (f != null && Safe.allowed()) try { Subs.beside(f) } catch (_: Exception) { emptyList() } else emptyList(); val had = listOfNotNull(File(mine).takeIf { mine.length > 3 && it.isFile && it !in near }) + near; if (had.isNotEmpty()) head(s, "Files on the phone"); for (x in had.take(30)) { val on = lines != null && (mine == x.path || mine.isEmpty() && near.firstOrNull { f != null && Subs.fits(f, it) } == x); s.row(if (on) "check" else "words", if (x.parentFile?.name == "subs") x.nameWithoutExtension.substringAfter('-') else x.name, "", if (on) Ui.accent else Ui.text) { bg { val l = try { Subs.open(x) } catch (_: Exception) { emptyList() }; ui { if (l.isEmpty()) toast("There are no words in this file") else { useLines(l); note(x.path) } } } } }
        head(s, "More"); s.row("clock", "Too early or too late?", if (late == 0L) "They come on time" else "${if (late > 0) "Later" else "Earlier"} by ${"%.1f".format(Locale.US, abs(late) / 1000f)} s") { lateness() }; s.row("edit", "Size, colour and place") { looks() }; s.show() }
    private fun put(t: String, n: String) { bg { val f = Subs.keep(applicationContext, key, n, t); val l = Subs.read(t); ui { if (isDestroyed) return@ui; useLines(l); note(f.path); say("words", "Subtitles are on", 1500); if (ear) p.play(); ear = false } } }
    private fun note(v: String) { if (!secret) Watch.edit(key) { it.subs = v } }
    private fun lateness() { val s = sheet("When the words come", "Watch a person speak, and touch until it fits."); val t = Ui.bigNum(this, "", 26f).apply { gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(context, 6); bottomMargin = Ui.dp(context, 12) } }; fun tell() { t.text = if (late == 0L) "On time" else "%+.1f s".format(Locale.US, late / 1000f) }
        fun add(v: Long) { late = if (v == 0L) 0 else (late + v).coerceIn(-600_000, 600_000); Players.late = if (lines == null) late else 0; if (!secret) Watch.edit(key) { it.late = late }; tell(); draw(true) }; s.box.addView(t); s.box.addView(tiles(this, *listOf(-500L to "-0.5 s", -100L to "-0.1 s", 0L to "On time", 100L to "+0.1 s", 500L to "+0.5 s").map { (v, n) -> Ui.button(this, n, false) { add(v) } }.toTypedArray())); s.box.addView(Ui.label(this, "Minus: the words come earlier. Plus: later.", 12.5f, Ui.muted)); s.box.addView(tiles(this, Ui.button(this, "-5 s", false) { add(-5000) }, Ui.button(this, "+5 s", false) { add(5000) })); tell(); s.show() }
    private fun looks() { val s = sheet("How the words look"); fun slide(n: String, k: String, d: Float, a: Float, b: Float) { head(s, n); s.box.addView(android.widget.SeekBar(this).apply { max = 100; progress = ((sp.getFloat(k, d) - a) / (b - a) * 100).roundToInt(); progressTintList = android.content.res.ColorStateList.valueOf(Ui.accent); thumbTintList = progressTintList; minimumHeight = Ui.dp(context, 44); contentDescription = n; Soft.seek(this); setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener { override fun onProgressChanged(x: android.widget.SeekBar, v: Int, u: Boolean) { if (u) { sp.edit().putFloat(k, a + (b - a) * v / 100).apply(); wordLook() } }; override fun onStartTrackingTouch(x: android.widget.SeekBar) {}; override fun onStopTrackingTouch(x: android.widget.SeekBar) {} }) }) }
        slide("Size", "film_wsize", 19f, 11f, 44f); slide("How high", "film_whigh", 0.05f, 0f, 0.6f); head(s, "Colour"); chips(s, COLOURS.map { it.first }, sp.getInt("film_wcol", 0)) { sp.edit().putInt("film_wcol", it).apply(); wordLook() }; head(s, "Behind the words"); chips(s, listOf("Outline", "Dark box", "Shadow"), sp.getInt("film_wback", 0)) { sp.edit().putInt("film_wback", it).apply(); wordLook() }; s.box.addView(optRow(this, "Bold", "", SwitchView(this, Opt.bool("film_wbold", false)) { Opt.set("film_wbold", it); wordLook() })); s.show() }

    private fun more() = sheet(name.substringBeforeLast('.'), if (p.duration > 0) Media.clock(p.duration) else "").apply { val a = this@VideoActivity
        row("moon", "Stop by itself", if (sleepAt > 0) "In ${max(1, (sleepAt - System.currentTimeMillis()) / 60_000)} minutes" else if (sleepEnd) "At the end of this video" else "Sleep timer") { sheet("Stop by itself").apply { val l = listOf(0, 15, 30, 45, 60, 90, -1); chips(this, l.map { if (it == 0) "Off" else if (it < 0) "At the end" else "$it minutes" }, if (sleepEnd) 6 else if (sleepAt == 0L) 0 else -1) { i -> sleepEnd = l[i] < 0; sleepAt = if (l[i] > 0) System.currentTimeMillis() + l[i] * 60_000L else 0 } }.show() }
        row("audio", "Play only the sound", "Goes on with the screen off and in other apps") { asSound(true) }
        row("restore", if (loopA >= 0) "Stop repeating this part" else "Repeat a part", if (loopA >= 0) "From ${Media.clock(loopA)}${if (loopB > 0) " to ${Media.clock(loopB)}" else ""}" else "From here to a place you choose") { if (loopA >= 0 && loopB > 0) { loopA = -1; loopB = -1 } else { loopA = p.currentPosition; loopB = -1; mainHandler.post { partEnd() } }; mark() }
        row("image", "Save this picture", "As a photo in the gallery") { grab() }; row("info", "About this video") { about() }; if (!secret) row("share", "Open with another app") { outside() }
        head(this, "Always"); fun opt(t: String, u: String, k: String, d: Boolean, f: (Boolean) -> Unit = {}) = box.addView(optRow(a, t, u, SwitchView(a, Opt.bool(k, d)) { Opt.set(k, it); f(it) }))
        opt("Small window when you leave", "The film goes on over other apps", "film_pip", true) { if (canPip()) params() }; opt("Sound goes on without the window", "When the screen goes off", "film_sound", false); opt("Next video by itself", "The next one of this folder", "film_next", false); opt("Again and again", "Starts over at the end", "loop", false) { p.repeatMode = if (it) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF }; opt("Sound left, light right", "The two sides change places", "film_sides", false)
        head(this, "Turn the screen"); chips(this, listOf("As the film is", "As I hold the phone", "Only when I press Rotate"), sp.getInt("film_turn", 2)) { sp.edit().putInt("film_turn", it).apply(); requestedOrientation = if (it == 2) ActivityInfo.SCREEN_ORIENTATION_LOCKED else if (it == 1) ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR else if (ratio > 1.05f) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT }
        head(this, "Two touches at a side jump"); val st = listOf(5, 10, 15, 30, 60); chips(this, st.map { "$it s" }, st.indexOf(sp.getInt("film_step", 10))) { sp.edit().putInt("film_step", st[it]).apply() } }.show().let { }
    private fun partEnd() { sheet("Repeat a part", "It begins at ${Media.clock(loopA)}. Let it play, and touch here where it should end.").apply { d.window?.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL); buttons("It ends here") { loopB = p.currentPosition; if (loopB < loopA + 500) { loopA = -1; loopB = -1; toast("The end must come after the beginning") } else p.play(); mark(); true }; d.setOnDismissListener { if (loopB < 0) { loopA = -1; mark() } } }.show(); p.play() }
    private fun mark() { val d = max(1L, p.duration).toFloat(); bar.marks(if (loopA < 0) -1f else loopA / d, if (loopB < 0) -1f else loopB / d) }
    private fun grab() { val t = p.currentPosition; toast("Saving…"); bg { val ok = try { val r = MediaMetadataRetriever(); val b = try { r.setDataSource(this, uri); r.getFrameAtTime(t * 1000, MediaMetadataRetriever.OPTION_CLOSEST) } finally { r.release() }; b != null && Tools.saveImage(this, b, "Film", false) != null } catch (_: Throwable) { false }; ui { toast(if (ok) "Saved in Photos" else "That did not work"); if (ok) Lib.load(applicationContext, true) } } }
    private fun about() { val t = p.currentTracks.groups; val s = sheet("About this video"); fun r(k: String, v: String?) { if (!v.isNullOrBlank()) s.box.addView(Ui.row(this, k, v)) }; r("Name", name); r("Folder", path.substringBeforeLast('/').removePrefix(Safe.storage.path).trimStart('/')); if (path.isNotEmpty()) File(path).length().let { if (it > 0) r("Size", Tools.size(it)) }; r("Length", Media.clock(max(0, p.duration)))
        for (g in t) for (i in 0 until g.length) { val f = g.getTrackFormat(i); when (g.type) { C.TRACK_TYPE_VIDEO -> r("Picture", listOfNotNull(f.takeIf { it.width > 0 }?.let { "${it.width} × ${it.height}" }, f.sampleMimeType?.let { codec(it) }, f.frameRate.takeIf { it > 0 }?.let { "${it.roundToInt()} a second" }, f.bitrate.takeIf { it > 0 }?.let { "${it / 1000} kbps" }).joinToString(", ")); C.TRACK_TYPE_AUDIO -> r("Sound", listOfNotNull(trackName(f, i), f.sampleMimeType?.let { codec(it) }, f.sampleRate.takeIf { it > 0 }?.let { "${it / 1000f} kHz" }).joinToString(", ")); C.TRACK_TYPE_TEXT -> r("Words", trackName(f, i)) } }; s.show() }
    /** to the MacBook, a phone nearby or another app; an online film gives its link */
    private fun share() { p.pause(); val f = File(path); try { if (path.isNotEmpty() && f.isFile) shareFiles(this, listOf(f)) else if (uri.scheme?.startsWith("http") == true) shareText(this, uri.toString()) else startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(intent.type ?: "video/*").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null)) } catch (_: Exception) { toast("No app can take it") } }
    private fun outside() { p.pause(); try { startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW).setDataAndType(uri, intent.type ?: "video/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null).putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(android.content.ComponentName(this, ViewerActivity::class.java)))) } catch (_: Exception) { toast("No app can open it") } }

    // ── the small window ──
    private fun canPip() = ::p.isInitialized && !secret && packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)
    private fun remote(icon: Int, t: String, k: Int) = RemoteAction(Icon.createWithResource(this, icon), t, t, PendingIntent.getBroadcast(this, 70 + k, Intent(DO).setPackage(packageName).putExtra("do", k), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
    private fun params(): PictureInPictureParams { val on = p.playWhenReady && p.playbackState != Player.STATE_ENDED; val r = (if (turn % 2 == 1) 1 / ratio else ratio).coerceIn(0.42f, 2.38f); val b = PictureInPictureParams.Builder().setAspectRatio(Rational((r * 1000).roundToInt(), 1000)).setAutoEnterEnabled(on && Opt.bool("film_pip", true) && !locked).setSeamlessResizeEnabled(true).setActions(listOf(remote(R.drawable.film_back, "10 seconds back", 1), if (on) remote(R.drawable.film_pause, "Pause", 2) else remote(R.drawable.film_play, "Play", 2), remote(R.drawable.film_on, "10 seconds on", 3)))
        pic?.let { v -> val q = Rect(); if (v.getGlobalVisibleRect(q) && !small) b.setSourceRectHint(q) }; return b.build().also { try { setPictureInPictureParams(it) } catch (_: Exception) { } } }
    private fun pip() { if (!canPip()) { toast("The small window is off for this video"); return }; show(false); try { if (!enterPictureInPictureMode(params())) toast("Allow the small window for Gallery in the settings of the phone") } catch (_: Exception) { toast("Allow the small window for Gallery in the settings of the phone") } }
    private val taps = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { when (i.getIntExtra("do", 0)) { 1 -> jump(-10_000); 2 -> flip(); 3 -> jump(10_000) } } }
    override fun onPictureInPictureModeChanged(on: Boolean, c: Configuration) { super.onPictureInPictureModeChanged(on, c); small = on; wordLook(); if (on) { for (v in listOf(top, mid, foot, bubble, again, unlock)) { v.animate().cancel(); v.visibility = View.GONE }; chrome = false; words.translationY = 0f; lay() } else { lay(); if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) show(true) else quit() } }
    /** closed, wherever it is */
    fun quit() { keep(); if (::p.isInitialized) p.pause(); finish() }

    // ── only the sound ──
    private var handed = false
    private fun asSound(close: Boolean) { keep(); val t = p.currentPosition; val s = p.playbackParameters.speed; p.pause(); Jukebox.film(applicationContext, uri, name.substringBeforeLast('.'), t, s); if (close) finish() else handed = true }
    override fun onStart() { super.onStart(); mainHandler.removeCallbacks(tick); mainHandler.post(tick); if (handed) { handed = false; Jukebox.back(uri) { t, on -> p.seekTo(t); p.playWhenReady = on } } }
    override fun onStop() { super.onStop(); keep(); val on = p.isPlaying; mainHandler.removeCallbacks(tick); if (!isFinishing && on && !secret && Opt.bool("film_sound", false) && !small) asSound(false) else p.pause() }
    override fun onResume() { super.onResume(); if (secret && !Lock.openPrivate) finish() }
    override fun leave() { if (locked) { lock(true); unlock.visibility = View.VISIBLE; return }; quit() }
    override fun onConfigurationChanged(c: Configuration) { super.onConfigurationChanged(c); box.post { room(); lay(); lift() } }
    override fun onDestroy() { super.onDestroy(); mainHandler.removeCallbacks(tick); if (live?.get() === this) { live = null; Ear.boost = 1f; Players.late = 0 }; try { unregisterReceiver(taps) } catch (_: Exception) { }; session?.release(); session = null; if (::p.isInitialized) p.release() }
}
