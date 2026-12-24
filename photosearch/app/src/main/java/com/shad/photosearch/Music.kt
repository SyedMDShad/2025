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

class Song(val id: Long, val name: String, val by: String, val dur: Long, val folder: String) { val uri: Uri get() = ContentUris.withAppendedId(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL), id)
    companion object { /** every sound file of a second or more, newest first; ringtones stay out */
        fun all(c: Context): List<Song> { val o = ArrayList<Song>(); try { c.contentResolver.query(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL), arrayOf("_id", "title", "artist", "duration", "relative_path", "_display_name"), "duration > 1000 AND is_ringtone = 0 AND is_notification = 0 AND is_alarm = 0", null, "date_added DESC")?.use { q -> while (q.moveToNext()) { val by = q.getString(2) ?: ""; o += Song(q.getLong(0), (q.getString(1) ?: "").ifBlank { q.getString(5) ?: "Sound" }, if (by.startsWith("<")) "" else by, q.getLong(3), (q.getString(4) ?: "").trimEnd('/').substringAfterLast('/')) } } } catch (_: Exception) { }; return o } } }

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
    private val box = vbox(a); override val view: View = box; override val title = "Music"; private val list = RecyclerView(a); private val bar = vbox(a); private val chips = vbox(a); private var all: List<Song> = emptyList(); private var l: List<Song> = emptyList(); private var q = ""; private var only = 0
    private var wait: ListenableFuture<MediaController>? = null; private var p: MediaController? = null; private lateinit var now: TextView; private lateinit var who: TextView; private lateinit var seek: SeekBar; private lateinit var play: FrameLayout; private lateinit var clock: TextView; private lateinit var mix: View; private lateinit var loop: View; private var pulling = false; private val empty = Ui.label(a, "Looking for songs…", 14f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 40), 0, 0) }
    private val loved get() = Api.sp.getStringSet("songs", null) ?: emptySet()
    private class H(val row: LinearLayout) : RecyclerView.ViewHolder(row)
    private val ad = object : RecyclerView.Adapter<H>() { override fun getItemCount() = l.size; override fun onCreateViewHolder(v: ViewGroup, t: Int) = H(hbox(a).apply { layoutParams = RecyclerView.LayoutParams(-1, -2); minimumHeight = Ui.dp(a, 60); isFocusable = true; Ui.pressable(this) })
        override fun onBindViewHolder(h: H, i: Int) { val s = l[i]; val on = p?.currentMediaItem?.mediaId == s.id.toString(); h.row.removeAllViews(); h.row.addView(iconTile(a, "audio", if (on) Ui.accent else Ui.muted, 42)); h.row.addView(vbox(a).apply { addView(Ui.label(a, s.name, 15f, if (on) Ui.accent else Ui.text, on).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }); addView(Ui.label(a, listOf(s.by.ifEmpty { s.folder }, Media.clock(s.dur)).filter { it.isNotEmpty() }.joinToString("  ·  "), 12f, Ui.muted).apply { maxLines = 1; setPadding(0, Ui.dp(a, 4), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f))
            val love = s.id.toString() in loved; h.row.addView(FrameLayout(a).apply { layoutParams = LinearLayout.LayoutParams(Ui.dp(a, 44), Ui.dp(a, 48)); addView(IconView(a, if (love) "hearton" else "heart", if (love) Ui.accent else Ui.muted, 20), FrameLayout.LayoutParams(Ui.dp(a, 20), Ui.dp(a, 20), Gravity.CENTER)); contentDescription = "Favorite"; setOnClickListener { val x = loved.toMutableSet(); if (!x.remove(s.id.toString())) x += s.id.toString(); Api.sp.edit().putStringSet("songs", x).apply(); if (only == 1) filter() else notifyItemChanged(h.bindingAdapterPosition) } })
            h.row.setOnClickListener { start(h.bindingAdapterPosition) } } }
    init { val m = Ui.dp(a, 14); val f = edit(a, "Search songs"); f.addTextChangedListener(object : android.text.TextWatcher { override fun afterTextChanged(s: android.text.Editable) { q = s.toString().trim(); filter() }; override fun beforeTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}; override fun onTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {} }); box.setPadding(m, 0, m, 0); box.addView(f); box.addView(chips); list.layoutManager = LinearLayoutManager(a); list.adapter = ad; list.itemAnimator = null; val hold = FrameLayout(a); hold.addView(list, FrameLayout.LayoutParams(-1, -1)); hold.addView(empty, FrameLayout.LayoutParams(-1, -2)); box.addView(hold, LinearLayout.LayoutParams(-1, 0, 1f)); player(); chip() }
    private fun chip() { chips.removeAllViews(); chips.addView(hbox(a).apply { for ((i, n) in listOf("All", "Favorites").withIndex()) addView(Ui.chip(a, n, i == only) { only = i; chip(); filter() }); addView(Ui.chip(a, "Play all mixed", false) { if (l.isNotEmpty()) { p?.shuffleModeEnabled = true; start((0 until l.size).random()) } }) }) }
    private fun filter() { l = all.filter { (only == 0 || it.id.toString() in loved) && (q.isEmpty() || it.name.contains(q, true) || it.by.contains(q, true) || it.folder.contains(q, true)) }; empty.visibility = if (l.isEmpty()) View.VISIBLE else View.GONE; empty.text = if (all.isEmpty()) "No songs on this phone" else "Nothing found"; ad.notifyDataSetChanged() }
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
