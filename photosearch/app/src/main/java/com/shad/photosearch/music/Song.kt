package com.shad.photosearch

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.shad.syed.core.*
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
