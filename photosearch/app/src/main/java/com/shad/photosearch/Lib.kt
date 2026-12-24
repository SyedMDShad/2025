package com.shad.photosearch

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File
import java.util.concurrent.Executors

class Album(val key: String, val name: String, val dir: File?, val items: List<Media>) { val locked get() = Opt.locked(key) }

/** What the owner chose. */
object Opt {
    private val sp get() = Api.sp
    fun bool(k: String, d: Boolean) = sp.getBoolean(k, d)
    fun set(k: String, v: Boolean) = sp.edit().putBoolean(k, v).apply()
    var newest get() = bool("newest", true); set(v) = set("newest", v)
    /** 0 days, 1 months */
    var group get() = sp.getInt("group", 0); set(v) = sp.edit().putInt("group", v).apply()
    var columns get() = sp.getInt("columns", 4).coerceIn(2, 8); set(v) = sp.edit().putInt("columns", v).apply()
    var albumSort get() = sp.getInt("album_sort", 0); set(v) = sp.edit().putInt("album_sort", v).apply()
    /** what the first page shows under All; the chips and Albums always have everything */
    var homeShots get() = bool("home_shots", true); set(v) { set("home_shots", v); Lib.sort() }
    var homeVideos get() = bool("home_videos", true); set(v) { set("home_videos", v); Lib.sort() }
    private fun names(k: String) = sp.getStringSet(k, emptySet()) ?: emptySet()
    private fun flip(k: String, x: String) { val s = names(k).toMutableSet(); if (!s.remove(x)) s += x; sp.edit().putStringSet(k, s).apply(); Lib.sort() }
    fun locked(k: String) = k in names("locked")
    fun lockFlip(k: String) = flip("locked", k)
    /** folders that do not show under All on the first page; they stay in Albums, in search and on the phone */
    fun quiet(k: String) = k in names("home_off")
    fun quietFlip(k: String) = flip("home_off", k)
    fun quietNames(): Set<String> = names("home_off")
    /** 1.0.16 kept this under another name */
    fun move() { if (sp.contains("quiet")) sp.edit().putStringSet("home_off", names("quiet") + names("home_off")).remove("quiet").apply() }
    fun anyLocked() = names("locked").isNotEmpty()
    fun recent(): List<String> = (sp.getString("recent", "") ?: "").split("\n").filter { it.isNotBlank() }
    fun remember(q: String) { val t = q.trim(); if (t.length < 2) return; sp.edit().putString("recent", (listOf(t) + recent().filter { !it.equals(t, true) }).take(10).joinToString("\n")).apply() }
    fun forget(q: String) = sp.edit().putString("recent", recent().filter { it != q }.joinToString("\n")).apply()
    fun forget() = sp.edit().remove("recent").apply()
}

/** The pictures and videos of the phone, read once and again only when Android says that something changed. */
object Lib {
    /** newest first; albums that are locked or left out are not in it */
    @Volatile var all: List<Media> = emptyList(); private set
    @Volatile var albums: List<Album> = emptyList(); private set
    @Volatile var bin: List<Media> = emptyList(); private set
    @Volatile var ready = false; private set
    @Volatile var version = 0; private set
    /** changes only when the pictures of the phone changed */
    @Volatile var version0 = 0; private set
    private var raw: List<Media> = emptyList(); private var stamp = ""
    private val line = Executors.newSingleThreadExecutor(); private val ears = LinkedHashSet<() -> Unit>(); private var watching = false
    fun listen(f: () -> Unit) { ears += f }
    fun unlisten(f: () -> Unit) { ears -= f }

    fun allowed(c: Context) = Indexer.allowed(c)
    fun watch(c: Context) { if (watching) return; watching = true; val app = c.applicationContext
        app.contentResolver.registerContentObserver(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL), true, object : ContentObserver(mainHandler) { override fun onChange(self: Boolean) { mainHandler.removeCallbacks(later); if (App.visible) mainHandler.postDelayed(later, 700) }; private val later = Runnable { load(app) } }) }
    fun load(c: Context, force: Boolean = false, done: () -> Unit = {}) { val app = c.applicationContext
        line.execute { try { if (allowed(app)) { val now = try { MediaStore.getVersion(app) + MediaStore.getExternalVolumeNames(app).sorted().joinToString { "$it${MediaStore.getGeneration(app, it)}" } + Safe.allowed() } catch (_: Exception) { "" }
                if (force || now.isEmpty() || now != stamp || !ready) { val a = Media.load(app.contentResolver, false); bin = Media.load(app.contentResolver, true).reversed(); raw = a.reversed(); stamp = now; build(); ready = true; version++; version0++; ui { ears.toList().forEach { it() } } } } } catch (_: Exception) { }
            ui { done() } } }
    fun sort() { line.execute { build(); version++; ui { ears.toList().forEach { it() } } } }
    private fun build() { memo.clear(); val by = LinkedHashMap<Long, ArrayList<Media>>(); for (m in raw) by.getOrPut(m.bucket) { ArrayList() } += m
        val l = by.map { (k, v) -> val f = v[0]; Album(k.toString(), f.album, f.path.takeIf { it.isNotEmpty() }?.let { File(it).parentFile }, v) }
        albums = when (Opt.albumSort) { 1 -> l.sortedBy { it.name.lowercase() }; 2 -> l.sortedByDescending { it.items.size }; else -> l.sortedByDescending { it.items[0].taken } }
        val out = l.filter { it.locked }.map { it.key.toLong() }.toSet(); all = if (out.isEmpty()) raw else raw.filter { it.bucket !in out } }
    private val memo = java.util.concurrent.ConcurrentHashMap<String, Album>()
    /** the same list again as long as nothing changed, so a page knows that it has nothing to draw anew */
    fun album(key: String): Album? { val v = version; memo["$key#$v"]?.let { return it }; val x = find(key); if (memo.size > 40) memo.clear(); if (x != null) memo["$key#$v"] = x; return x }
    fun shot(m: Media) = !m.video && (m.folder.contains("screenshot", true) || m.name.startsWith("screenshot", true))
    private fun find(key: String): Album? = when (key) { "favorites" -> Album(key, "Favorites", null, all.filter { it.favorite }); "photos" -> Album(key, "Photos", null, all.filter { !it.video }); "videos" -> Album(key, "Videos", null, all.filter { it.video }); "screenshots" -> Album(key, "Screenshots", null, all.filter { shot(it) })
        "home" -> { val s = Opt.homeShots; val v = Opt.homeVideos; val off = Opt.quietNames().mapNotNull { it.toLongOrNull() }.toSet(); Album(key, "All", null, if (s && v && off.isEmpty()) all else all.filter { it.bucket !in off && (v || !it.video) && (s || !shot(it)) }) }
        "recent" -> Album(key, "Recent", null, Recent.list(all))
        "camera" -> Album(key, "Camera", null, all.filter { it.folder.startsWith("DCIM/Camera", true) }); "all" -> Album(key, "All photos", null, all); else -> if (key.startsWith("g:")) Groups.of(key)?.let { Album(key, it.name, null, Groups.list(key, all)) } else if (key.startsWith("p:")) People.album(key, all) else albums.firstOrNull { it.key == key } }
    /** everything but locked albums, also what is only left out of Photos */
    fun open(): List<Media> { val out = albums.filter { it.locked }.map { it.key.toLong() }.toSet(); return if (out.isEmpty()) raw else raw.filter { it.bucket !in out } }
    /** a list in the order in which its page shows it */
    fun ordered(key: String, big: Boolean): List<Media> { val l = album(key)?.items ?: return emptyList(); return if (big) l.sortedByDescending { it.size } else if (!Opt.newest) l.reversed() else l }
    fun byPath(p: String) = raw.firstOrNull { it.path == p }
    fun byId(id: Long) = raw.firstOrNull { it.id == id }
    fun size(l: List<Media>) = Tools.size(l.sumOf { it.size })
}

/** How the boxes look and where they stand. */
object Style {
    const val DASH = 2; const val BENTO = 3; const val PASTEL = 4
    val LIST = listOf(PASTEL, BENTO, DASH)
    fun name(i: Int) = when (i) { PASTEL -> "Pastel"; BENTO -> "Bento"; else -> "Dashboard" }
    fun about(i: Int) = when (i) { PASTEL -> "Soft colours and round shapes"; BENTO -> "Clean tiles, big numbers"; else -> "Quiet rows with every number" }
    @Volatile var now = PASTEL; private set
    fun load() { now = Api.sp.getInt("look_style", PASTEL).takeIf { it in LIST } ?: PASTEL }
    fun set(i: Int) { Api.sp.edit().putInt("look_style", i).apply(); now = i }
    private val L = intArrayOf(0xFFC9EFA4.toInt(), 0xFFC3DEFC.toInt(), 0xFFFFCDB8.toInt(), 0xFFE0D3FB.toInt(), 0xFFFBE7A1.toInt(), 0xFFF9CBE0.toInt())
    private val D = intArrayOf(0xFF26401F.toInt(), 0xFF1B3553.toInt(), 0xFF552C1E.toInt(), 0xFF39295C.toInt(), 0xFF4A3D12.toInt(), 0xFF4F2239.toInt())
    private val LT = intArrayOf(0xFF2F6B1E.toInt(), 0xFF1D5FC4.toInt(), 0xFFB23F15.toInt(), 0xFF6B3FC4.toInt(), 0xFF7D5A00.toInt(), 0xFFA8306B.toInt())
    private val DT = intArrayOf(0xFFA6E37F.toInt(), 0xFF8EC2FF.toInt(), 0xFFFFAC8A.toInt(), 0xFFC7B0FF.toInt(), 0xFFF3D36B.toInt(), 0xFFFF9FCB.toInt())
    fun fill(i: Int) = if (Ui.dark) D[i % 6] else L[i % 6]
    fun ink(i: Int) = if (Ui.dark) DT[i % 6] else LT[i % 6]
}
