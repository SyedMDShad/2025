package com.shad.photosearch

import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionToken
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

class Song(val id: Long, val name: String, val by: String, val dur: Long, val folder: String, val path: String = "", val size: Long = 0, val time: Long = 0, val album: String = "", val track: Int = 0) { val uri: Uri get() = ContentUris.withAppendedId(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL), id)
    /** a talk, a khutbah, a book: such a thing goes on where it was left */
    val long get() = dur > 600_000
    val key get() = Watch.key(File(path).name.ifEmpty { name }, size)
    fun item(): MediaItem = MediaItem.Builder().setMediaId(id.toString()).setUri(uri).setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build()).setMediaMetadata(MediaMetadata.Builder().setTitle(name).setArtist(by.ifEmpty { folder }).setAlbumTitle(album.ifEmpty { folder }).build()).build()
    companion object {
        /** the list that was read last; the page of the song looks things up in it */
        @Volatile var known: Map<String, Song> = emptyMap()
        /** every sound file of a second or more, newest first; ringtones stay out */
        fun all(c: Context): List<Song> { val o = ArrayList<Song>(); try { c.contentResolver.query(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL), arrayOf("_id", "title", "artist", "duration", "relative_path", "_display_name", "_data", "_size", "date_modified", "date_added", "album", "track"), "duration > 1000 AND is_ringtone = 0 AND is_notification = 0 AND is_alarm = 0", null, "date_added DESC")?.use { q -> while (q.moveToNext()) { val by = q.getString(2) ?: ""; o += Song(q.getLong(0), (q.getString(1) ?: "").ifBlank { q.getString(5) ?: "Sound" }, if (by.startsWith("<")) "" else by, q.getLong(3), (q.getString(4) ?: "").trimEnd('/').substringAfterLast('/').ifEmpty { "Phone storage" }, q.getString(6) ?: "", q.getLong(7), (q.getLong(8).takeIf { it > 0 } ?: q.getLong(9)) * 1000, (q.getString(10) ?: "").takeIf { !it.startsWith("<") } ?: "", q.getInt(11)) } } } catch (_: Exception) { }; known = o.associateBy { it.id.toString() }; return o } } }

/** The pictures of the songs. */
object Art { private val line = Executors.newFixedThreadPool(2); private val kept = object : LruCache<String, Bitmap>(24 * 1024) { override fun sizeOf(k: String, b: Bitmap) = b.byteCount / 1024 }; private val none = java.util.Collections.synchronizedSet(HashSet<Long>())
    fun has(id: Long) = id !in none
    fun get(c: Context, u: Uri, id: Long, px: Int, then: (Bitmap?) -> Unit) { if (id in none) { then(null); return }; val k = "$id-$px"; kept.get(k)?.let { then(it); return }; val app = c.applicationContext; line.execute { val b = try { app.contentResolver.loadThumbnail(u, Size(px, px), null) } catch (_: Exception) { null } catch (_: OutOfMemoryError) { null }; if (b != null) kept.put(k, b) else none += id; ui { then(b) } } }
    /** two colours for a song that has no picture; always the same ones for the same name */
    fun colours(n: String): Pair<Int, Int> { val h = (n.hashCode() and 0x7fffffff) % 360; return Color.HSVToColor(floatArrayOf(h.toFloat(), .55f, .62f)) to Color.HSVToColor(floatArrayOf((h + 55) % 360f, .7f, .34f)) }
    fun fill(n: String) = android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR, colours(n).toList().toIntArray())
}

/** Lists made by the owner, and what was played how often. */
object Lists {
    private fun read(k: String) = try { JSONObject(Api.sp.getString(k, "{}")!!) } catch (_: Exception) { JSONObject() }
    fun names(): List<String> = read("song_lists").keys().asSequence().toList().sortedBy { it.lowercase() }
    /** by path, so that a list still fits after the phone has counted its files anew */
    fun of(n: String): List<String> { val a = read("song_lists").optJSONArray(n) ?: return emptyList(); return (0 until a.length()).map { a.getString(it) } }
    fun put(n: String, l: List<String>) { Api.sp.edit().putString("song_lists", read("song_lists").put(n, JSONArray(l)).toString()).apply() }
    fun drop(n: String) { val o = read("song_lists"); o.remove(n); Api.sp.edit().putString("song_lists", o.toString()).apply() }
    fun played(id: String) { val o = read("song_plays"); val a = o.optJSONArray(id); o.put(id, JSONArray().put((a?.optInt(0) ?: 0) + 1).put(System.currentTimeMillis())); if (o.length() > 1500) o.keys().asSequence().toList().sortedBy { o.getJSONArray(it).optLong(1) }.take(300).forEach { o.remove(it) }; Api.sp.edit().putString("song_plays", o.toString()).apply() }
    fun plays(): Map<String, Pair<Int, Long>> { val o = read("song_plays"); return o.keys().asSequence().associateWith { k -> o.getJSONArray(k).let { it.optInt(0) to it.optLong(1) } } }
    val loved get() = Api.sp.getStringSet("songs", null) ?: emptySet<String>()
    fun love(id: String): Boolean { val x = loved.toMutableSet(); val on = x.add(id); if (!on) x.remove(id); Api.sp.edit().putStringSet("songs", x).apply(); return on }
}

/** A button of a headset while nothing plays: it goes on with the last song, and does nothing when there is none (Android would stop the app for a player that starts without a song). */
@OptIn(UnstableApi::class) class SoundButton : android.content.BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { Api.init(c.applicationContext); if ((MusicService.me?.p?.mediaItemCount ?: 0) > 0 || Jukebox.queue(c) != null) try { androidx.media3.session.MediaButtonReceiver().onReceive(c, i) } catch (_: Exception) { } } }

/** Keeps the music on while the screen is off or another app is open. It stops by itself when nothing plays. */
@OptIn(UnstableApi::class)
class MusicService : MediaSessionService() {
    companion object { @Volatile var me: MusicService? = null; /** a film of which only the sound plays */ @Volatile var film: Uri? = null
        /** the moment at which the music stops by itself; -1 = at the end of this song */ @Volatile var sleep = 0L }
    private var session: MediaSession? = null; lateinit var p: ExoPlayer; private var fading = 1f; private var counted = ""; private var beat = 0
    override fun onCreate() { super.onCreate(); Api.init(this); p = Players.make(this, false); options(); me = this; p.addListener(ear)
        session = MediaSession.Builder(this, p).setSessionActivity(android.app.PendingIntent.getActivity(this, 5, launchIntent(this).putExtra("music", true), android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)).setCallback(object : MediaSession.Callback {
            /** Android takes the address away on the way here; it comes back from the second place where it is written */
            override fun onAddMediaItems(s: MediaSession, c: MediaSession.ControllerInfo, l: MutableList<MediaItem>): ListenableFuture<MutableList<MediaItem>> = Futures.immediateFuture(l.map { x -> if (x.localConfiguration != null) x else x.buildUpon().setUri(x.requestMetadata.mediaUri ?: Song.known[x.mediaId]?.uri ?: Uri.EMPTY).build() }.toMutableList())
            /** the play button of a headset, or of the phone, long after the app was closed */
            override fun onPlaybackResumption(s: MediaSession, c: MediaSession.ControllerInfo): ListenableFuture<MediaSession.MediaItemsWithStartPosition> { val x = kept(this@MusicService); return if (x == null) Futures.immediateFailedFuture(UnsupportedOperationException()) else Futures.immediateFuture(x) } }).build()
        getSystemService(AudioManager::class.java).registerAudioDeviceCallback(plugs, mainHandler); mainHandler.postDelayed(idle, 600_000) }
    fun options() { p.skipSilenceEnabled = Opt.bool("song_skip", false); p.setHandleAudioBecomingNoisy(Opt.bool("song_unplug", true)) }
    override fun onGetSession(c: MediaSession.ControllerInfo) = session
    override fun onTaskRemoved(i: Intent?) { val p = session?.player; if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf() }
    override fun onDestroy() { keep(); mainHandler.removeCallbacks(tick); mainHandler.removeCallbacks(idle); getSystemService(AudioManager::class.java).unregisterAudioDeviceCallback(plugs); me = null; film = null; session?.run { player.release(); release() }; session = null; super.onDestroy() }

    private var wasIn = false; private var first = true
    private val plugs = object : AudioDeviceCallback() { private fun ears(l: Array<out AudioDeviceInfo>) = l.any { it.isSink && it.type in listOf(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET) }
        // the first call only tells what is there already
        override fun onAudioDevicesAdded(l: Array<out AudioDeviceInfo>) { if (first) { first = false; return }; if (ears(l) && wasIn && !p.isPlaying && p.mediaItemCount > 0 && Opt.bool("song_plug", false)) { wasIn = false; p.play() } }
        override fun onAudioDevicesRemoved(l: Array<out AudioDeviceInfo>) { if (ears(l)) wasIn = true } }

    private val ear = object : Player.Listener {
        override fun onMediaItemTransition(m: MediaItem?, why: Int) { if ((why == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || why == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) && sleep == -1L) { sleep = 0; p.pause() }; if (m?.mediaId?.startsWith("film") != true) film = null; keep() }
        override fun onIsPlayingChanged(on: Boolean) { mainHandler.removeCallbacks(tick); mainHandler.removeCallbacks(idle); if (on) mainHandler.post(tick) else { keep(); mainHandler.postDelayed(idle, 600_000) } }
        override fun onPositionDiscontinuity(a: Player.PositionInfo, b: Player.PositionInfo, why: Int) { if (a.mediaItemIndex != b.mediaItemIndex) place(a.mediaItem, if (why == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) Long.MAX_VALUE else a.positionMs) }
        override fun onPlayerError(e: PlaybackException) { android.util.Log.w("SyedGallery", "song", e); if (p.hasNextMediaItem()) { p.seekToNextMediaItem(); p.prepare(); p.play() } } }
    /** remembers the place in a long recording */
    private fun place(m: MediaItem?, t: Long) { val s = Song.known[m?.mediaId ?: return] ?: return; if (s.long && Opt.bool("song_place", true)) Watch.put(s.key, minOf(t, s.dur), s.dur) }
    private fun keep() { if (!::p.isInitialized || p.mediaItemCount == 0 || film != null) return; place(p.currentMediaItem, p.currentPosition); val n = p.mediaItemCount; val i = p.currentMediaItemIndex; val a = (i - 200).coerceAtLeast(0); val l = JSONArray(); for (k in a until minOf(n, a + 500)) l.put(p.getMediaItemAt(k).mediaId); Api.sp.edit().putString("song_queue", JSONObject().put("l", l).put("i", i - a).put("t", p.currentPosition).put("r", p.repeatMode).put("s", p.shuffleModeEnabled).toString()).apply() }
    /** quiet at the end of one song and at the beginning of the next, the timer, and the count of what was heard */
    private val tick = object : Runnable { override fun run() { val on = p.isPlaying; if (on) { val f = Api.sp.getInt("song_fade", 0) * 1000L; val t = p.currentPosition; val d = p.duration; var v = 1f; if (f > 0 && d > f * 3) { if (t < f) v = minOf(v, 0.08f + 0.92f * t / f); if (d - t < f && p.hasNextMediaItem()) v = minOf(v, 0.05f + 0.95f * (d - t) / f) }
            if (sleep > 0) { val left = sleep - System.currentTimeMillis(); if (left <= 0) { sleep = 0; p.pause(); v = 1f } else if (left < 20_000) v *= left / 20_000f }; if (v != fading) { fading = v; p.volume = v }
            val id = p.currentMediaItem?.mediaId ?: ""; if (id != counted && (t > 30_000 || d in 1..60_000 && t > d / 2)) { counted = id; if (film == null) Lists.played(id) }; if (++beat % 40 == 0) keep(); mainHandler.postDelayed(this, 250) } } }
    /** ten minutes without a song: the player goes away, and the place is kept */
    private val idle = Runnable { if (!p.isPlaying && !Opt.bool("song_plug", false)) { keep(); stopSelf() } }

    private fun kept(c: Context): MediaSession.MediaItemsWithStartPosition? = Jukebox.queue(c)?.let { MediaSession.MediaItemsWithStartPosition(it.first, it.second, it.third) }
}

/** The way to the running music from anywhere in the app. */
@OptIn(UnstableApi::class)
object Jukebox {
    fun connect(c: Context, then: (MediaController) -> Unit): ListenableFuture<MediaController> { val f = MediaController.Builder(c, SessionToken(c, ComponentName(c, MusicService::class.java))).buildAsync(); f.addListener({ try { then(f.get()) } catch (_: Exception) { } }, c.mainExecutor); return f }
    /** does one thing and lets go again; the music itself goes on */
    private fun once(c: Context, act: (MediaController) -> Unit) { var f: ListenableFuture<MediaController>? = null; f = connect(c) { act(it); mainHandler.postDelayed({ f?.let { x -> MediaController.releaseFuture(x) } }, 4000) } }
    fun film(c: Context, u: Uri, name: String, at: Long, speed: Float) = once(c) { m -> MusicService.film = u; m.setMediaItems(listOf(MediaItem.Builder().setMediaId("film").setUri(u).setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(u).build()).setMediaMetadata(MediaMetadata.Builder().setTitle(name).setArtist("Only the sound").build()).build()), 0, at); m.setPlaybackSpeed(speed); MusicService.me?.p?.let { it.trackSelectionParameters = it.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build() }; m.prepare(); m.play() }
    /** the film comes back into its window: where is it now? */
    fun back(u: Uri, then: (Long, Boolean) -> Unit) { val s = MusicService.me ?: return; if (MusicService.film != u || s.p.mediaItemCount == 0) return; val t = s.p.currentPosition; val on = s.p.playWhenReady; s.p.stop(); s.p.clearMediaItems(); MusicService.film = null; then(t, on) }
    /** the songs that were on when the app was closed */
    fun queue(c: Context): Triple<List<MediaItem>, Int, Long>? = try { val o = JSONObject(Api.sp.getString("song_queue", null) ?: ""); if (Song.known.isEmpty()) Song.all(c); val a = o.getJSONArray("l"); val i = o.getInt("i"); var at = 0; val l = ArrayList<MediaItem>(); for (k in 0 until a.length()) { if (k == i) at = l.size; Song.known[a.getString(k)]?.let { l += it.item() } }; if (l.isEmpty()) null else Triple(l, at.coerceIn(0, l.size - 1), o.optLong("t")) } catch (_: Exception) { null }
    /** plays [l] from [i] on; a very long list is given in part, around the chosen song */
    fun play(c: Player, l: List<Song>, i: Int) { val s = l.getOrNull(i) ?: return; val from = (i - 400).coerceAtLeast(0); val part = l.subList(from, (from + 1000).coerceAtMost(l.size)); val t = if (s.long && Opt.bool("song_place", true)) (Watch.of(s.key)?.pos ?: 0).let { if (it > 15_000) it - 2000 else 0 } else 0; c.setMediaItems(part.map { it.item() }, i - from, t); c.prepare(); c.play() }
}

/** The songs of the phone: all, by folder, album, singer or list, with the running one below. */
class MusicPage(private val a: MainActivity) : Screen {
    private val box = vbox(a); override val view: View = box; override val title = "Music"; override val tag = "music"; private val list = RecyclerView(a); private val bar = vbox(a); private val chips = vbox(a); private var all: List<Song> = emptyList(); private var l: List<Song> = emptyList(); /** a heading, the place of a song in [l], or a [Pile] */ private var rows: List<Any> = emptyList(); private var q = ""; private var order = 0; private var kind = Api.sp.getInt("song_kind", 0).coerceIn(0, KINDS.size - 1); /** the opened folder, album, singer or list */ private var inside: String? = null
    private var wait: ListenableFuture<MediaController>? = null; private var p: MediaController? = null; private lateinit var now: TextView; private lateinit var who: TextView; private lateinit var play: FrameLayout; private lateinit var art: FrameLayout; private lateinit var line: View; private val empty = Ui.label(a, "Looking for songs…", 14f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 40), 0, 0) }; private var part = 0f
    private class Pile(val key: String, val name: String, val songs: List<Song>, val icon: String)
    private class H(val row: LinearLayout) : RecyclerView.ViewHolder(row)
    private val ad = object : RecyclerView.Adapter<H>() { override fun getItemCount() = rows.size; override fun getItemViewType(i: Int) = when (rows[i]) { is String -> 1; is Pile -> 2; else -> 0 }
        override fun onCreateViewHolder(v: ViewGroup, t: Int) = H(hbox(a).apply { layoutParams = RecyclerView.LayoutParams(-1, -2); if (t != 1) { minimumHeight = Ui.dp(a, 66); isFocusable = true; Ui.pressable(this) } })
        override fun onBindViewHolder(h: H, k: Int) { h.row.removeAllViews(); val x = rows[k]; if (x is String) { val c = l.count { head(it) == x }; h.row.setPadding(Ui.dp(a, 4), Ui.dp(a, if (k == 0) 8 else 20), 0, Ui.dp(a, 6)); h.row.addView(Ui.label(a, x, 15f, Ui.text, true).apply { typeface = Ui.head }, LinearLayout.LayoutParams(0, -2, 1f)); h.row.addView(Ui.label(a, n(c, "file"), 12f, Ui.muted)); return }
            if (x is Pile) { h.row.addView(cover(x.songs.firstOrNull(), x.name, x.icon, 50)); h.row.addView(vbox(a).apply { addView(one(x.name, 15.5f, Ui.text, true)); addView(one("${n(x.songs.size, "song")}  ·  ${dur(x.songs.sumOf { it.dur } / 1000)}", 12.5f, Ui.muted).apply { setPadding(0, Ui.dp(a, 5), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f)); h.row.addView(if (kind == 4) dots { listMenu(x.name) } else Ui.label(a, "›", 22f, Ui.muted).apply { setPadding(Ui.dp(a, 8), 0, Ui.dp(a, 8), 0) }); h.row.setOnClickListener { inside = x.key; fill(); list.scrollToPosition(0) }; h.row.setOnLongClickListener { if (kind == 4) listMenu(x.name); kind == 4 }; return }
            val s = l[x as Int]; val on = p?.currentMediaItem?.mediaId == s.id.toString(); h.row.addView(cover(s, s.name, "audio", 50))
            h.row.addView(vbox(a).apply { addView(hbox(a).apply { addView(one(s.name, 15f, if (on) Ui.accent else Ui.text, true), LinearLayout.LayoutParams(-2, -2, 0f)); if (s.id.toString() in Lists.loved) addView(IconView(a, "hearton", Ui.accent, 13), LinearLayout.LayoutParams(Ui.dp(a, 13), Ui.dp(a, 13)).apply { marginStart = Ui.dp(a, 7) }) })
                val seen = if (s.long) Watch.of(s.key) else null; addView(one(listOf(Media.clock(s.dur), s.by.ifEmpty { s.folder }, if (order == 1) fmtBytes(s.size.toDouble()) else day(s.time)).filter { it.isNotEmpty() }.joinToString("  ·  "), 12.5f, Ui.muted).apply { setPadding(0, Ui.dp(a, 5), 0, 0) }); if (seen != null && seen.pos > 0) addView(one("${Media.clock(s.dur - seen.pos)} left", 12f, Ui.accent).apply { setPadding(0, Ui.dp(a, 3), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f))
            h.row.addView(dots { more(s) }); h.row.setOnClickListener { start(l.indexOf(s)) }; h.row.setOnLongClickListener { more(s); true } } }
    private fun one(t: String, z: Float, col: Int, b: Boolean = false) = Ui.label(a, t, z, col, b).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
    private fun dots(act: () -> Unit) = FrameLayout(a).apply { layoutParams = LinearLayout.LayoutParams(Ui.dp(a, 44), Ui.dp(a, 56)); addView(IconView(a, "dots", Ui.muted, 20), FrameLayout.LayoutParams(Ui.dp(a, 20), Ui.dp(a, 20), Gravity.CENTER)); contentDescription = "More"; setOnClickListener { act() } }
    private fun cover(s: Song?, n: String, icon: String, dp: Int): View = songArt(a, s?.uri, s?.id ?: -1, n, icon, dp).apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(a, 13) }
    private fun head(s: Song) = when { kind != 0 && inside == null || kind == 6 || kind == 7 -> ""; order == 0 && kind != 2 && kind != 4 -> java.text.SimpleDateFormat("MMMM yyyy", java.util.Locale.ENGLISH).format(java.util.Date(s.time)); order == 3 -> s.folder; else -> "" }

    /** everything about one file, and what can be done with it */
    private fun more(s: Song) { val f = File(s.path); val id = s.id.toString(); val love = id in Lists.loved; Sheet(a, s.name, listOf(s.by, s.album, Media.clock(s.dur)).filter { it.isNotEmpty() }.joinToString("  ·  ")).apply {
        row("next", "Play after this one") { p?.let { it.addMediaItem(if (it.mediaItemCount == 0) 0 else it.currentMediaItemIndex + 1, s.item()); if (it.mediaItemCount == 1) { it.prepare(); it.play() }; a.toast("It comes next") } }; row("queue", "Play at the end") { p?.let { it.addMediaItem(s.item()); if (it.mediaItemCount == 1) { it.prepare(); it.play() }; a.toast("It comes at the end") } }
        row(if (love) "hearton" else "heart", if (love) "Take out of Loved" else "Add to Loved") { Lists.love(id); fill() }; row("plus", "Add to a list") { toList(a, listOf(s)) { fill() } }; if (kind == 4 && inside != null) row("close", "Take out of this list") { Lists.put(inside!!, Lists.of(inside!!) - s.path); fill() }
        row("send", "Share") { Docs.share(a, f) }; row("upload", "Upload to Drive", "Into a folder you choose") { Drive.send(a, listOf(Drive.of(s))) }; row("noiseclean", "Cut and edit") { a.startActivity(Intent(a, ToolActivity::class.java).putExtra("tool", Tools.AUDIO).putParcelableArrayListExtra("uris", arrayListOf<Uri>(s.uri))) }; row("info", "About this file") { about(s) }
        row("trash", "Delete", "", Ui.bad) { Sheet(a, "Delete this file for good?", "${f.name}, ${fmtBytes(s.size.toDouble())}. There is no bin for sound files.").apply { buttons("Delete for good", true) { bg { val k = Safe.eraseFiles(a.applicationContext, listOf(f)); val x = Song.all(a); ui { a.toast(if (k == 1) "Deleted" else "It could not be deleted"); all = x; fill() } }; true } }.show() } }.show() }
    private fun about(s: Song) { val f = File(s.path); Sheet(a, s.name).apply { for ((k, v) in listOf("Folder" to f.parent.orEmpty().removePrefix(Safe.storage.path).trimStart('/').ifEmpty { s.folder }, "Date" to java.text.SimpleDateFormat("EEEE, d MMMM yyyy, h:mm a", java.util.Locale.ENGLISH).format(java.util.Date(s.time)), "Length" to Media.clock(s.dur), "Size" to fmtBytes(s.size.toDouble()), "File" to f.name, "Singer" to s.by, "Album" to s.album)) if (v.isNotEmpty()) box.addView(Ui.row(a, k, v)) }.show() }
    private fun listMenu(name: String) = Sheet(a, name, n(Lists.of(name).size, "song")).apply { row("edit", "Rename") { Act.askName(a, "Rename this list", name, "Name", "Save") { t -> if (t != name && t in Lists.names()) "There is a list with this name" else { val x = Lists.of(name); Lists.drop(name); Lists.put(t, x); inside = null; fill(); null } } }; row("trash", "Delete this list", "The songs stay", Ui.bad) { askDelete(a, "Delete the list $name?", "The songs stay on the phone.") { Lists.drop(name); inside = null; fill() } } }.show().let { }

    override fun onBack(): Boolean { if (inside == null) return false; inside = null; fill(); return true }
    override fun head(box: LinearLayout) { if (kind == 4 && inside == null) box.addView(NamedBtn(a, "plus", "New list") { newList(a, emptyList()) { fill() } }); box.addView(NamedBtn(a, "sliders", "Sound", if (Ear.on) Ui.accent else Ui.text, "Equalizer") { Sheet(a, "Equalizer").apply { this.box.addView(EarPanel(a)) }.show() }); box.addView(NamedBtn(a, "sort", "Order") { sortSheet(a, listOf("Newest", "Biggest", "Name", "Folder"), order) { order = it; fill() } }); box.addView(NamedBtn(a, "gear", "Options") { songOptions(a) }) }
    init { val m = Ui.dp(a, 14); val f = edit(a, "Search songs"); f.addTextChangedListener(object : android.text.TextWatcher { override fun afterTextChanged(s: android.text.Editable) { q = s.toString().trim(); fill() }; override fun beforeTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}; override fun onTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {} }); box.setPadding(m, 0, m, 0); box.addView(f); box.addView(chips); list.layoutManager = LinearLayoutManager(a); list.adapter = ad; list.itemAnimator = null; list.overScrollMode = View.OVER_SCROLL_NEVER; val hold = FrameLayout(a); hold.addView(list, FrameLayout.LayoutParams(-1, -1)); hold.addView(empty, FrameLayout.LayoutParams(-1, -2)); box.addView(hold, LinearLayout.LayoutParams(-1, 0, 1f)); player(); chip() }
    private fun chip() { chips.removeAllViews(); val s = android.widget.HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER }; val h = hbox(a); for ((i, n) in KINDS.withIndex()) h.addView(Ui.chip(a, n, i == kind) { kind = i; inside = null; Api.sp.edit().putInt("song_kind", i).apply(); chip(); fill(); list.scrollToPosition(0) }); s.addView(h); chips.addView(s); s.post { h.getChildAt(kind)?.let { s.scrollTo(it.left - s.width / 2 + it.width / 2, 0) } } }
    private fun find(s: Song) = q.isEmpty() || s.name.contains(q, true) || s.by.contains(q, true) || s.album.contains(q, true) || s.folder.contains(q, true)
    private fun sorted(x: List<Song>) = when (order) { 1 -> x.sortedByDescending { it.size }; 2 -> x.sortedBy { VideoActivity.order(it.name) }; 3 -> x.sortedWith(compareBy<Song> { it.folder.lowercase() }.thenByDescending { it.time }); else -> x.sortedByDescending { it.time } }
    private fun piles(): List<Pile> { fun g(icon: String, f: (Song) -> String) = all.filter { f(it).isNotEmpty() }.groupBy(f).map { Pile(it.key, it.key, it.value, icon) }.sortedBy { it.name.lowercase() }
            return when (kind) { 1 -> g("folder") { it.folder }.sortedByDescending { it.songs.size }; 2 -> g("compass") { it.album }; 3 -> g("people") { it.by }; 4 -> { val by = all.associateBy { it.path }; Lists.names().map { n -> Pile(n, n, Lists.of(n).mapNotNull { by[it] }, "queue") } }; else -> emptyList() }.filter { q.isEmpty() || it.name.contains(q, true) || it.songs.any { s -> find(s) } } }
    private fun fill() { val pile = kind in 1..4 && inside == null; val say: String
        if (pile) { val x = piles(); l = emptyList(); rows = x; say = n(x.size, listOf("", "folder", "album", "singer", "list")[kind]); empty.text = if (all.isEmpty()) "No sound files on this phone" else if (kind == 4) "No list yet. Touch New list, or add a song with its three dots." else "Nothing found" }
        else { val plays = if (kind >= 6) Lists.plays() else emptyMap(); l = when (kind) { 1 -> sorted(all.filter { it.folder == inside }); 2 -> all.filter { it.album == inside }.sortedWith(compareBy({ it.track }, { VideoActivity.order(it.name) })); 3 -> sorted(all.filter { it.by == inside }); 4 -> all.associateBy { it.path }.let { m -> Lists.of(inside!!).mapNotNull { m[it] } }; 5 -> sorted(all.filter { it.id.toString() in Lists.loved }); 6 -> all.filter { (plays[it.id.toString()]?.first ?: 0) > 0 }.sortedByDescending { plays[it.id.toString()]!!.first }.take(100); 7 -> all.filter { it.id.toString() in plays }.sortedByDescending { plays[it.id.toString()]!!.second }.take(200); else -> sorted(all) }.filter { find(it) }
            rows = ArrayList<Any>().apply { var was = ""; l.forEachIndexed { i, s -> val h = head(s); if (h.isNotEmpty() && h != was) { add(h); was = h }; add(i) } }; say = "${n(l.size, "file")}, ${fmtBytes(l.sumOf { it.size }.toDouble())}"; empty.text = if (all.isEmpty()) "No sound files on this phone" else if (kind == 5) "Touch the heart of a song, and it stands here" else if (kind >= 6) "What you hear will stand here" else "Nothing found" }
        if (a.page === this) a.headline(inside ?: title, say); empty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE; ad.notifyDataSetChanged() }
    private fun start(i: Int) { val c = p ?: return; if (i !in l.indices) return; if (c.currentMediaItem?.mediaId == l[i].id.toString() && c.mediaItemCount > 0) { SongActivity.open(a); if (!c.isPlaying) c.play(); return }; Jukebox.play(c, l, i); show()
        if (android.os.Build.VERSION.SDK_INT >= 33 && a.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED && !Opt.bool("asked_note", false)) { Opt.set("asked_note", true); a.askPerms(android.Manifest.permission.POST_NOTIFICATIONS) { } } }

    private fun btn(icon: String, about: String, big: Boolean = false, f: () -> Unit) = FrameLayout(a).apply { val s = Ui.dp(a, 46); layoutParams = LinearLayout.LayoutParams(s, s).apply { marginStart = Ui.dp(a, 6) }; background = if (big) Ui.fillBg(a, 99) else Ui.glass(a, 99); addView(IconView(a, icon, if (big) Ui.onFill else Ui.text, 21), FrameLayout.LayoutParams(Ui.dp(a, 21), Ui.dp(a, 21), Gravity.CENTER)); contentDescription = about; isFocusable = true; Ui.pressable(this); setOnClickListener { f() } }
    /** the small bar: a touch opens the whole player */
    private fun player() { bar.background = Ui.cardBg(a); val g = Ui.dp(a, 10); bar.setPadding(g, g, g, g); bar.isFocusable = true; bar.contentDescription = "Open the player"; bar.setOnClickListener { SongActivity.open(a) }; now = one("", 15f, Ui.text, true); who = one("", 12f, Ui.muted).apply { setPadding(0, Ui.dp(a, 4), 0, 0) }; art = FrameLayout(a); play = btn("play", "Play", true) { p?.let { if (it.isPlaying) it.pause() else { if (it.playbackState == Player.STATE_IDLE) it.prepare(); it.play() } } }
        bar.addView(hbox(a).apply { addView(art, LinearLayout.LayoutParams(Ui.dp(a, 48), Ui.dp(a, 48)).apply { marginEnd = Ui.dp(a, 12) }); addView(vbox(a).apply { addView(now); addView(who) }, LinearLayout.LayoutParams(0, -2, 1f)); addView(play); addView(btn("next", "Next song") { p?.seekToNextMediaItem() }) })
        line = object : View(a) { val pt = Paint(Paint.ANTI_ALIAS_FLAG); override fun onDraw(c: Canvas) { val h = height.toFloat(); pt.color = Ui.track; c.drawRoundRect(0f, 0f, width.toFloat(), h, h / 2, h / 2, pt); pt.color = Ui.accent; c.drawRoundRect(0f, 0f, width * part, h, h / 2, h / 2, pt) } }; bar.addView(line, LinearLayout.LayoutParams(-1, Ui.dp(a, 3)).apply { topMargin = Ui.dp(a, 9) }); bar.visibility = View.GONE; box.addView(bar, LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(a, 8) }) }
    private var iconNow = ""; private var artNow = ""
    private fun show() { val c = p; if (c == null || c.mediaItemCount == 0) { bar.visibility = View.GONE; return }; bar.visibility = View.VISIBLE; val m = c.mediaMetadata; now.text = m.title ?: ""; who.text = m.artist ?: ""; val i = if (c.isPlaying) "pause" else "play"; if (i != iconNow) { iconNow = i; play.removeAllViews(); play.addView(IconView(a, i, Ui.onFill, 22), FrameLayout.LayoutParams(Ui.dp(a, 22), Ui.dp(a, 22), Gravity.CENTER)); play.contentDescription = if (c.isPlaying) "Pause" else "Play" }
        val id = c.currentMediaItem?.mediaId ?: ""; if (id != artNow) { artNow = id; val s = Song.known[id]; art.removeAllViews(); art.addView(songArt(a, s?.uri, s?.id ?: -1, s?.name ?: id, "audio", 48)) }; val d = c.duration.takeIf { it > 0 } ?: Song.known[id]?.dur?.takeIf { it > 0 } ?: Long.MAX_VALUE; part = (c.currentPosition.toFloat() / d).coerceIn(0f, 1f); line.invalidate() }
    private val tick: Runnable = object : Runnable { override fun run() { show(); PageClock.next(this, 500) } }
    private val ear = object : Player.Listener { override fun onMediaItemTransition(m: MediaItem?, why: Int) { ad.notifyDataSetChanged(); show() }; override fun onPlayerError(e: PlaybackException) { a.toast("This song cannot be played") } }
    override fun start() { box.setPadding(Ui.dp(a, 14), 0, Ui.dp(a, 14), a.bottomInset + Ui.dp(a, 10)); if (all.isEmpty()) bg { val x = Song.all(a); ui { all = x; fill() } } else fill()
        if (wait == null) { var f: ListenableFuture<MediaController>? = null; f = Jukebox.connect(a) { c -> if (wait === f) { p = c; c.addListener(ear); if (c.mediaItemCount == 0) bg { val k = Jukebox.queue(a.applicationContext); ui { if (p === c && c.mediaItemCount == 0 && k != null) { c.setMediaItems(k.first, k.second, k.third); show() } } }; ad.notifyDataSetChanged(); show() } }; wait = f }; PageClock.stop(tick); PageClock.next(tick, 300) }
    override fun stop() { PageClock.stop(tick); p?.removeListener(ear); p = null; wait?.let { MediaController.releaseFuture(it) }; wait = null }
    companion object { val KINDS = listOf("Songs", "Folders", "Albums", "Singers", "Lists", "Loved", "Most played", "Last played"); fun open(a: MainActivity) = Act.ready(a) { a.open("Music", MusicPage(a)) } }
}

/** the picture of a song, or a coloured tile with a sign */
fun songArt(c: Context, u: Uri?, id: Long, n: String, icon: String, dp: Int): View = FrameLayout(c).apply { layoutParams = LinearLayout.LayoutParams(Ui.dp(c, dp), Ui.dp(c, dp)); background = Art.fill(n); rounded(this, 12); val i = IconView(c, icon, 0xE6FFFFFF.toInt(), dp * 2 / 5); addView(i, FrameLayout.LayoutParams(Ui.dp(c, dp * 2 / 5), Ui.dp(c, dp * 2 / 5), Gravity.CENTER)); if (u != null && Art.has(id)) { val v = ImageView(c).apply { scaleType = ImageView.ScaleType.CENTER_CROP }; addView(v, FrameLayout.LayoutParams(-1, -1)); Art.get(c, u, id, 256) { b -> if (b != null) v.setImageBitmap(b) } } }

fun newList(a: android.app.Activity, l: List<Song>, then: () -> Unit) = Act.askName(a, "A new list", "", "Name", "Make") { t -> if (t in Lists.names()) "There is a list with this name" else { Lists.put(t, l.map { it.path }); then(); null } }
fun toList(a: android.app.Activity, l: List<Song>, then: () -> Unit) = Sheet(a, "Add to a list").apply { row("plus", "A new list") { newList(a, l, then) }; for (x in Lists.names()) row("queue", x, n(Lists.of(x).size, "song")) { Lists.put(x, (Lists.of(x) + l.map { it.path }).distinct()); android.widget.Toast.makeText(a, "Added to $x", android.widget.Toast.LENGTH_SHORT).show(); then() } }.show().let { }

/** how the player behaves */
fun songOptions(a: android.app.Activity) { val s = Sheet(a, "Options of the player"); fun opt(t: String, u: String, k: String, d: Boolean) = s.box.addView(optRow(a, t, u, SwitchView(a, Opt.bool(k, d)) { Opt.set(k, it); MusicService.me?.options() }))
    s.box.addView(Ui.label(a, "Soft change from song to song", 15f, Ui.text)); val f = flow(a); val l = listOf(0, 2, 4, 6, 10); fun fill(i: Int) { f.removeAllViews(); for ((k, x) in l.withIndex()) f.addView(Ui.chip(a, if (x == 0) "Off" else "$x s", k == i) { fill(k); Api.sp.edit().putInt("song_fade", x).apply() }) }; fill(l.indexOf(Api.sp.getInt("song_fade", 0))); s.box.addView(f)
    opt("Leave out silence", "Quiet places in talks and songs are skipped", "song_skip", false); opt("Long recordings go on where you stopped", "From 10 minutes", "song_place", true); opt("Stop when the headset is taken off", "", "song_unplug", true); opt("Go on when the headset comes back", "", "song_plug", false); s.show() }

/** choosing one song for a video */
object SongSheet { fun pick(a: Host, then: (Song) -> Unit) = Act.ready(a) { val s = Sheet(a, "Choose a song"); val f = edit(a, "Search"); val list = vbox(a); s.box.addView(f); s.box.addView(list); var all = emptyList<Song>()
    fun draw(q: String) { list.removeAllViews(); val l = all.filter { q.isEmpty() || it.name.contains(q, true) || it.by.contains(q, true) }; if (l.isEmpty()) list.addView(Ui.label(a, if (all.isEmpty()) "No songs on this phone" else "Nothing found", 14f, Ui.muted)); for (x in l.take(80)) list.addView(linkRow(a, "audio", x.name, listOf(x.by, Media.clock(x.dur)).filter { it.isNotEmpty() }.joinToString("  ·  ")) { s.close(); then(x) }) }
    f.addTextChangedListener(object : android.text.TextWatcher { override fun afterTextChanged(t: android.text.Editable) = draw(t.toString().trim()); override fun beforeTextChanged(t: CharSequence?, x: Int, y: Int, z: Int) {}; override fun onTextChanged(t: CharSequence?, x: Int, y: Int, z: Int) {} }); s.show(); bg { val x = Song.all(a); ui { all = x; draw("") } } } }
