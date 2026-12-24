package com.shad.photosearch

import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionToken
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.common.util.concurrent.ListenableFuture
import com.shad.syed.core.*
import com.shad.syed.core.Ui

class Song(val id: Long, val name: String, val by: String, val dur: Long, val folder: String, val path: String = "", val size: Long = 0, val time: Long = 0, val album: String = "") { val uri: Uri get() = ContentUris.withAppendedId(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL), id)
    companion object { /** every sound file of a second or more, newest first; ringtones stay out */
        fun all(c: Context): List<Song> { val o = ArrayList<Song>(); try { c.contentResolver.query(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL), arrayOf("_id", "title", "artist", "duration", "relative_path", "_display_name", "_data", "_size", "date_modified", "date_added", "album"), "duration > 1000 AND is_ringtone = 0 AND is_notification = 0 AND is_alarm = 0", null, "date_added DESC")?.use { q -> while (q.moveToNext()) { val by = q.getString(2) ?: ""; o += Song(q.getLong(0), (q.getString(1) ?: "").ifBlank { q.getString(5) ?: "Sound" }, if (by.startsWith("<")) "" else by, q.getLong(3), (q.getString(4) ?: "").trimEnd('/').substringAfterLast('/').ifEmpty { "Phone storage" }, q.getString(6) ?: "", q.getLong(7), (q.getLong(8).takeIf { it > 0 } ?: q.getLong(9)) * 1000, (q.getString(10) ?: "").takeIf { !it.startsWith("<") } ?: "") } } } catch (_: Exception) { }; return o } } }

/** Keeps the music on while the screen is off or another app is open. It stops by itself when nothing plays. */
@androidx.annotation.OptIn(UnstableApi::class)
class MusicService : MediaSessionService() { private var session: MediaSession? = null
    override fun onCreate() { super.onCreate(); val p = ExoPlayer.Builder(this).setHandleAudioBecomingNoisy(true).setWakeMode(C.WAKE_MODE_LOCAL).setAudioAttributes(AudioAttributes.Builder().setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).setUsage(C.USAGE_MEDIA).build(), true).build()
        session = MediaSession.Builder(this, p).setSessionActivity(android.app.PendingIntent.getActivity(this, 5, launchIntent(this).putExtra("music", true), android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)).build() }
    override fun onGetSession(c: MediaSession.ControllerInfo) = session
    override fun onTaskRemoved(i: android.content.Intent?) { val p = session?.player; if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf() }
    override fun onDestroy() { session?.run { player.release(); release() }; session = null; super.onDestroy() } }

/** The songs of the phone, with a player below. */
class MusicPage(private val a: MainActivity) : Screen {
    private val box = vbox(a); override val view: View = box; override val title = "Music"; private val list = RecyclerView(a); private val bar = vbox(a); private val chips = vbox(a); private var all: List<Song> = emptyList(); private var l: List<Song> = emptyList(); /** a heading or the place of a song in [l] */ private var rows: List<Any> = emptyList(); private var q = ""; private var only = 0; private var order = 0; private var dir = ""
    private var wait: ListenableFuture<MediaController>? = null; private var p: MediaController? = null; private lateinit var now: TextView; private lateinit var who: TextView; private lateinit var seek: SeekBar; private lateinit var play: FrameLayout; private lateinit var clock: TextView; private lateinit var mix: View; private lateinit var loop: View; private var pulling = false; private val empty = Ui.label(a, "Looking for songs…", 14f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 40), 0, 0) }
    private val loved get() = Api.sp.getStringSet("songs", null) ?: emptySet()
    private class H(val row: LinearLayout) : RecyclerView.ViewHolder(row)
    private val ad = object : RecyclerView.Adapter<H>() { override fun getItemCount() = rows.size; override fun getItemViewType(i: Int) = if (rows[i] is String) 1 else 0
        override fun onCreateViewHolder(v: ViewGroup, t: Int) = H(hbox(a).apply { layoutParams = RecyclerView.LayoutParams(-1, -2); if (t == 0) { minimumHeight = Ui.dp(a, 72); isFocusable = true; Ui.pressable(this) } })
        override fun onBindViewHolder(h: H, k: Int) { h.row.removeAllViews(); val x = rows[k]; if (x is String) { val c = l.count { head(it) == x }; h.row.setPadding(Ui.dp(a, 4), Ui.dp(a, if (k == 0) 8 else 20), 0, Ui.dp(a, 6)); h.row.addView(Ui.label(a, x, 15f, Ui.text, true).apply { typeface = Ui.head }, LinearLayout.LayoutParams(0, -2, 1f)); h.row.addView(Ui.label(a, n(c, "file"), 12f, Ui.muted)); return }
            val s = l[x as Int]; val on = p?.currentMediaItem?.mediaId == s.id.toString(); h.row.addView(iconTile(a, "audio", if (on) Ui.accent else Ui.muted, 46))
            h.row.addView(vbox(a).apply { addView(hbox(a).apply { addView(Ui.label(a, s.name, 15f, if (on) Ui.accent else Ui.text, true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(-2, -2, 0f)); if (s.id.toString() in loved) addView(IconView(a, "hearton", Ui.accent, 13), LinearLayout.LayoutParams(Ui.dp(a, 13), Ui.dp(a, 13)).apply { marginStart = Ui.dp(a, 7) }) })
                addView(Ui.label(a, "${s.folder}  ·  ${day(s.time)}", 12.5f, Ui.muted).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.MIDDLE; setPadding(0, Ui.dp(a, 5), 0, 0) }); addView(Ui.label(a, listOf(Media.clock(s.dur), fmtBytes(s.size.toDouble()), s.by).filter { it.isNotEmpty() }.joinToString("  ·  "), 12.5f, Ui.muted).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(0, Ui.dp(a, 3), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f))
            h.row.addView(FrameLayout(a).apply { layoutParams = LinearLayout.LayoutParams(Ui.dp(a, 44), Ui.dp(a, 56)); addView(IconView(a, "dots", Ui.muted, 20), FrameLayout.LayoutParams(Ui.dp(a, 20), Ui.dp(a, 20), Gravity.CENTER)); contentDescription = "More"; setOnClickListener { more(s) } })
            h.row.setOnClickListener { start(l.indexOf(s)) }; h.row.setOnLongClickListener { more(s); true } } }
    private fun head(s: Song) = when (order) { 0 -> java.text.SimpleDateFormat("MMMM yyyy", java.util.Locale.ENGLISH).format(java.util.Date(s.time)); 3 -> s.folder; else -> "" }
    /** everything about one file, and what can be done with it */
    private fun more(s: Song) { val f = java.io.File(s.path); val love = s.id.toString() in loved; Sheet(a, s.name).apply {
        for ((k, v) in listOf("Folder" to f.parent.orEmpty().removePrefix(Safe.storage.path).trimStart('/').ifEmpty { s.folder }, "Date" to java.text.SimpleDateFormat("EEEE, d MMMM yyyy, h:mm a", java.util.Locale.ENGLISH).format(java.util.Date(s.time)), "Length" to Media.clock(s.dur), "Size" to fmtBytes(s.size.toDouble()), "File" to f.name, "Singer" to s.by, "Album" to s.album)) if (v.isNotEmpty()) box.addView(hbox(a).apply { gravity = Gravity.TOP; setPadding(0, Ui.dp(a, 5), 0, Ui.dp(a, 5)); addView(Ui.label(a, k, 13.5f, Ui.muted), LinearLayout.LayoutParams(Ui.dp(a, 74), -2)); addView(Ui.label(a, v, 13.5f, Ui.text), LinearLayout.LayoutParams(0, -2, 1f)) }); box.addView(View(a), LinearLayout.LayoutParams(1, Ui.dp(a, 8)))
        row(if (love) "hearton" else "heart", if (love) "Take out of Favorites" else "Add to Favorites") { val x = loved.toMutableSet(); if (!x.remove(s.id.toString())) x += s.id.toString(); Api.sp.edit().putStringSet("songs", x).apply(); filter() }
        row("send", "Share") { Docs.share(a, f) }; row("noiseclean", "Cut and edit") { a.startActivity(android.content.Intent(a, ToolActivity::class.java).putExtra("tool", Tools.AUDIO).putParcelableArrayListExtra("uris", arrayListOf<Uri>(s.uri))) }
        row("trash", "Delete", "", Ui.bad) { Sheet(a, "Delete this file for good?", "${f.name}, ${fmtBytes(s.size.toDouble())}. There is no bin for sound files.").apply { buttons("Delete for good", true) { bg { val k = Safe.eraseFiles(a.applicationContext, listOf(f)); val x = Song.all(a); ui { a.toast(if (k == 1) "Deleted" else "It could not be deleted"); all = x; filter() } }; true } }.show() } }.show() }
    private fun folders() { val g = all.groupBy { it.folder }.map { Triple(it.key, it.value.size, it.value.sumOf { s -> s.size }) }.sortedByDescending { it.third }; Sheet(a, "Folders", "The biggest first").apply { row("folder", "All folders") { dir = ""; chip(); filter() }; for ((d, k, z) in g) row("folder", d, "${n(k, "file")}  ·  ${fmtBytes(z.toDouble())}") { dir = d; chip(); filter() } }.show() }
    override fun head(box: LinearLayout) { box.addView(NamedBtn(a, "sort", "Order") { sortSheet(a, listOf("Newest", "Biggest", "Name", "Folder"), order) { order = it; filter() } }) }
    init { val m = Ui.dp(a, 14); val f = edit(a, "Search songs"); f.addTextChangedListener(object : android.text.TextWatcher { override fun afterTextChanged(s: android.text.Editable) { q = s.toString().trim(); filter() }; override fun beforeTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}; override fun onTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {} }); box.setPadding(m, 0, m, 0); box.addView(f); box.addView(chips); list.layoutManager = LinearLayoutManager(a); list.adapter = ad; list.itemAnimator = null; val hold = FrameLayout(a); hold.addView(list, FrameLayout.LayoutParams(-1, -1)); hold.addView(empty, FrameLayout.LayoutParams(-1, -2)); box.addView(hold, LinearLayout.LayoutParams(-1, 0, 1f)); player(); chip() }
    private fun chip() { chips.removeAllViews(); chips.addView(hbox(a).apply { for ((i, n) in listOf("All", "Favorites").withIndex()) addView(Ui.chip(a, n, i == only) { only = i; chip(); filter() }); addView(Ui.chip(a, dir.ifEmpty { "Folders" } + "  ⌄", dir.isNotEmpty()) { folders() }); addView(Ui.chip(a, "Mix", false) { if (l.isNotEmpty()) { p?.shuffleModeEnabled = true; start((0 until l.size).random()) } }) }) }
    private fun filter() { l = all.filter { (only == 0 || it.id.toString() in loved) && (dir.isEmpty() || it.folder == dir) && (q.isEmpty() || it.name.contains(q, true) || it.by.contains(q, true) || it.folder.contains(q, true)) }.let { x -> when (order) { 1 -> x.sortedByDescending { it.size }; 2 -> x.sortedBy { it.name.lowercase() }; 3 -> x.sortedWith(compareBy<Song> { it.folder.lowercase() }.thenByDescending { it.time }); else -> x.sortedByDescending { it.time } } }; rows = ArrayList<Any>().apply { var was = ""; l.forEachIndexed { i, s -> val h = head(s); if (h.isNotEmpty() && h != was) { add(h); was = h }; add(i) } }; a.headline(title, "${n(l.size, "file")}, ${fmtBytes(l.sumOf { it.size }.toDouble())}"); empty.visibility = if (l.isEmpty()) View.VISIBLE else View.GONE; empty.text = if (all.isEmpty()) "No sound files on this phone" else "Nothing found"; ad.notifyDataSetChanged() }
    private fun start(i: Int) { val c = p ?: return; if (i !in l.indices) return; if (c.currentMediaItem?.mediaId == l[i].id.toString()) { if (c.isPlaying) c.pause() else c.play(); return }
        // a very long list is given in part, around the chosen song
        val from = (i - 400).coerceAtLeast(0); val part = l.subList(from, (from + 1000).coerceAtMost(l.size)); c.setMediaItems(part.map { s -> MediaItem.Builder().setMediaId(s.id.toString()).setUri(s.uri).setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(s.uri).build()).setMediaMetadata(MediaMetadata.Builder().setTitle(s.name).setArtist(s.by.ifEmpty { s.folder }).build()).build() }, i - from, 0); c.prepare(); c.play()
        if (android.os.Build.VERSION.SDK_INT >= 33 && a.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED && !Opt.bool("asked_note", false)) { Opt.set("asked_note", true); a.askPerms(android.Manifest.permission.POST_NOTIFICATIONS) { } } }
    private fun btn(icon: String, about: String, big: Boolean = false, f: () -> Unit) = FrameLayout(a).apply { val s = Ui.dp(a, if (big) 54 else 46); layoutParams = LinearLayout.LayoutParams(s, s).apply { marginStart = Ui.dp(a, 5); marginEnd = Ui.dp(a, 5) }; background = if (big) Ui.fillBg(a, 99) else Ui.glass(a, 99); addView(IconView(a, icon, if (big) Ui.onFill else Ui.text, 21), FrameLayout.LayoutParams(Ui.dp(a, 21), Ui.dp(a, 21), Gravity.CENTER)); contentDescription = about; isFocusable = true; Ui.pressable(this); setOnClickListener { f() } }
    private fun player() { bar.background = Ui.cardBg(a); val g = Ui.dp(a, 16); bar.setPadding(g, Ui.dp(a, 12), g, Ui.dp(a, 12)); now = Ui.label(a, "", 15.5f, Ui.text, true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }; who = Ui.label(a, "", 12f, Ui.muted).apply { maxLines = 1; setPadding(0, Ui.dp(a, 4), 0, 0) }; clock = Ui.label(a, "", 12f, Ui.muted); bar.addView(hbox(a).apply { addView(vbox(a).apply { addView(now); addView(who) }, LinearLayout.LayoutParams(0, -2, 1f)); addView(clock) })
        seek = SeekBar(a).apply { max = 1000; progressTintList = android.content.res.ColorStateList.valueOf(Ui.accent); thumbTintList = android.content.res.ColorStateList.valueOf(Ui.accent); setPadding(Ui.dp(a, 6), Ui.dp(a, 10), Ui.dp(a, 6), Ui.dp(a, 10)); setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener { override fun onProgressChanged(s: SeekBar, v: Int, u: Boolean) {}; override fun onStartTrackingTouch(s: SeekBar) { pulling = true }; override fun onStopTrackingTouch(s: SeekBar) { pulling = false; p?.let { it.seekTo(it.duration.coerceAtLeast(0) * s.progress / 1000) } } }) }; bar.addView(seek, LinearLayout.LayoutParams(-1, -2))
        play = btn("play", "Play", true) { p?.let { if (it.isPlaying) it.pause() else it.play() } }; mix = btn("clone", "Mix the order") { p?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled; a.toast(if (it.shuffleModeEnabled) "Mixed order" else "In order"); show() } }; loop = btn("restore", "Repeat") { p?.let { it.repeatMode = when (it.repeatMode) { Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL; Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE; else -> Player.REPEAT_MODE_OFF }; a.toast(when (it.repeatMode) { Player.REPEAT_MODE_ALL -> "Repeat the list"; Player.REPEAT_MODE_ONE -> "Repeat this song"; else -> "No repeat" }); show() } }
        bar.addView(hbox(a).apply { gravity = Gravity.CENTER; addView(mix); addView(btn("prev", "Song before") { p?.seekToPrevious() }); addView(play); addView(btn("next", "Next song") { p?.seekToNext() }); addView(loop) }); bar.visibility = View.GONE; box.addView(bar, LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(a, 8) }) }
    private var iconNow = ""
    private fun show() { val c = p; if (c == null || c.mediaItemCount == 0) { bar.visibility = View.GONE; return }; bar.visibility = View.VISIBLE; val m = c.mediaMetadata; now.text = m.title ?: ""; who.text = m.artist ?: ""; val i = if (c.isPlaying) "pause" else "play"; if (i != iconNow) { iconNow = i; play.removeAllViews(); play.addView(IconView(a, i, Ui.onFill, 22), FrameLayout.LayoutParams(Ui.dp(a, 22), Ui.dp(a, 22), Gravity.CENTER)); play.contentDescription = if (c.isPlaying) "Pause" else "Play" }
        val d = c.duration.coerceAtLeast(0); clock.text = "${Media.clock(c.currentPosition)} / ${Media.clock(d)}"; if (!pulling && d > 0) seek.progress = (c.currentPosition * 1000 / d).toInt(); mix.alpha = if (c.shuffleModeEnabled) 1f else 0.45f; loop.alpha = if (c.repeatMode != Player.REPEAT_MODE_OFF) 1f else 0.45f }
    private val tick: Runnable = object : Runnable { override fun run() { show(); mainHandler.postDelayed(this, 500) } }
    private val ear = object : Player.Listener { override fun onMediaItemTransition(m: MediaItem?, why: Int) { ad.notifyDataSetChanged(); show() }; override fun onPlayerError(e: androidx.media3.common.PlaybackException) { a.toast("This song cannot be played"); p?.let { if (it.hasNextMediaItem()) { it.seekToNext(); it.prepare(); it.play() } } } }
    override fun start() { box.setPadding(Ui.dp(a, 14), 0, Ui.dp(a, 14), a.bottomInset + Ui.dp(a, 10)); if (all.isEmpty()) bg { val x = Song.all(a); ui { all = x; filter() } }; if (wait == null) { val f = MediaController.Builder(a, SessionToken(a, ComponentName(a, MusicService::class.java))).buildAsync(); wait = f; f.addListener({ try { val c = f.get(); if (wait === f) { p = c; c.addListener(ear); ad.notifyDataSetChanged(); show() } } catch (_: Exception) { } }, a.mainExecutor) }; mainHandler.removeCallbacks(tick); mainHandler.postDelayed(tick, 500) }
    override fun stop() { mainHandler.removeCallbacks(tick); p?.removeListener(ear); p = null; wait?.let { MediaController.releaseFuture(it) }; wait = null }
    companion object { fun open(a: MainActivity) = Act.ready(a) { a.open("Music", MusicPage(a)) } }
}

/** choosing one song for a video */
object SongSheet { fun pick(a: Host, then: (Song) -> Unit) = Act.ready(a) { val s = Sheet(a, "Choose a song"); val f = edit(a, "Search"); val list = vbox(a); s.box.addView(f); s.box.addView(list); var all = emptyList<Song>()
    fun draw(q: String) { list.removeAllViews(); val l = all.filter { q.isEmpty() || it.name.contains(q, true) || it.by.contains(q, true) }; if (l.isEmpty()) list.addView(Ui.label(a, if (all.isEmpty()) "No songs on this phone" else "Nothing found", 14f, Ui.muted)); for (x in l.take(80)) list.addView(linkRow(a, "audio", x.name, listOf(x.by, Media.clock(x.dur)).filter { it.isNotEmpty() }.joinToString("  ·  ")) { s.close(); then(x) }) }
    f.addTextChangedListener(object : android.text.TextWatcher { override fun afterTextChanged(t: android.text.Editable) = draw(t.toString().trim()); override fun beforeTextChanged(t: CharSequence?, x: Int, y: Int, z: Int) {}; override fun onTextChanged(t: CharSequence?, x: Int, y: Int, z: Int) {} }); s.show(); bg { val x = Song.all(a); ui { all = x; draw("") } } } }
