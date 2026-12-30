package com.shad.photosearch

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.media3.effect.*
import androidx.media3.transformer.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.max
import kotlin.math.min

private fun FloatArray.json() = JSONArray().also { a -> for (x in this) a.put(x.toDouble()) }

fun Edit.json(): JSONObject = JSONObject().put("v", v.json()).put("f", filter).put("s", strength.toDouble()).put("h", hsl.json()).put("g", grade.json()).put("c", JSONArray().also { a -> for (x in curve) a.put(x.json()) })

private fun JSONArray.into(t: FloatArray) { for (i in 0 until min(length(), t.size)) t[i] = optDouble(i, 0.0).toFloat() }

fun editOf(o: JSONObject?): Edit = Edit().apply { if (o == null) return@apply; o.optJSONArray("v")?.into(v); filter = o.optInt("f").coerceIn(0, FILTERS.size - 1); strength = o.optDouble("s", 1.0).toFloat(); o.optJSONArray("h")?.into(hsl); o.optJSONArray("g")?.into(grade); o.optJSONArray("c")?.let { a -> for (i in 0 until min(4, a.length())) { val q = a.getJSONArray(i); if (q.length() >= 4) curve[i] = FloatArray(q.length()).also { q.into(it) } } } }

/** One piece of the film: a part of a video, or a photo. Times in thousandths of a second. */
class Cut(var uri: String, val photo: Boolean, /** length of the whole video */ val dur: Long, val w: Int, val h: Int, val sound: Boolean) {
    var start = 0L; var end = dur; var speed = 1f; var vol = 1f; var turn = 0; var flip = false; var zoom = 1f; var dx = 0f; var dy = 0f
    /** how it comes in, and how it moves while it shows */
    var enter = 0; var move = 0; var look = Edit()
    val blank get() = uri.startsWith(BLANK)
    val len get() = max(1L, ((end - start) / speed).toLong())
    fun copy(): Cut = Cut(uri, photo, dur, w, h, sound).also { it.start = start; it.end = end; it.speed = speed; it.vol = vol; it.turn = turn; it.flip = flip; it.zoom = zoom; it.dx = dx; it.dy = dy; it.enter = enter; it.move = move; it.look = look.copy() }
    fun json(): JSONObject = JSONObject().put("u", uri).put("p", photo).put("d", dur).put("w", w).put("h", h).put("a", sound).put("s", start).put("e", end).put("sp", speed.toDouble()).put("v", vol.toDouble()).put("t", turn).put("f", flip).put("z", zoom.toDouble()).put("x", dx.toDouble()).put("y", dy.toDouble()).put("in", enter).put("m", move).put("l", look.json())
    companion object { const val PHOTO = 600_000L; /** a clip of one colour; the colour stands behind it */ const val BLANK = "blank:"
        fun blank(col: Int, aspect: Float) = Cut(BLANK + "%08X".format(col), true, PHOTO, max(1, (1000 * aspect).toInt()), 1000, false).apply { end = 4000 }
        fun colour(uri: String) = try { uri.substringAfter(BLANK).toLong(16).toInt() } catch (_: Exception) { Color.BLACK }
        /** a photo or a clip of one colour as a picture */
        fun still(c: Context, uri: String, most: Int): Bitmap = if (uri.startsWith(BLANK)) Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(colour(uri)) } else Tools.load(c, Uri.parse(uri), most)
        val ENTERS = listOf("None", "Fade", "White flash", "Zoom", "Slide", "Turn"); val MOVES = listOf("Still", "Come closer", "Go away", "To the side", "Upwards")
        fun of(o: JSONObject) = Cut(o.getString("u"), o.getBoolean("p"), o.getLong("d"), o.getInt("w"), o.getInt("h"), o.getBoolean("a")).apply { start = o.getLong("s"); end = o.getLong("e"); speed = o.getDouble("sp").toFloat(); vol = o.getDouble("v").toFloat(); turn = o.getInt("t"); flip = o.getBoolean("f"); zoom = o.getDouble("z").toFloat(); dx = o.getDouble("x").toFloat(); dy = o.getDouble("y").toFloat(); enter = o.optInt("in"); move = o.optInt("m"); look = editOf(o.optJSONObject("l")) }
        /** reads what a video or a photo is; null when it cannot be used */
        fun read(c: Context, u: Uri): Cut? { val t = c.contentResolver.getType(u) ?: ""
            if (t.startsWith("image")) { val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }; try { c.contentResolver.openInputStream(u)?.use { android.graphics.BitmapFactory.decodeStream(it, null, o) } } catch (_: Exception) { return null }; return Cut(u.toString(), true, PHOTO, max(1, o.outWidth), max(1, o.outHeight), false).apply { end = 4000 } }
            val r = MediaMetadataRetriever(); return try { r.setDataSource(c, u); fun g(k: Int) = r.extractMetadata(k)
                val d = g(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0; if (d < 100 || g(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) != "yes") null else { val w = g(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 16; val h = g(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 9; val q = (g(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0) % 180 != 0; Cut(u.toString(), false, d, if (q) h else w, if (q) w else h, g(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes") } } catch (_: Exception) { null } finally { try { r.release() } catch (_: Exception) { } } } }
}

/** Words on the film. [x], [y] and [size] are parts of the frame. */
class Words(var text: String, var from: Long, var to: Long) { var x = 0.5f; var y = 0.8f; var size = 0.07f; var col = Color.WHITE; var style = 0; var font = 0
    /** a sticker of [Stamp], or a drawing whose lines stand in [ink]; [text] is then only its name */ var art = ""; var ink = ""
    val key get() = "$text|$size|$col|$style|$font|$art|${ink.hashCode()}"
    fun grow(k: Float) { size = (size * k).coerceIn(if (art.isEmpty()) 0.02f else 0.04f, if (art.isEmpty()) 0.4f else 1.6f) }
    fun copy() = Words(text, from, to).also { it.x = x; it.y = y; it.size = size; it.col = col; it.style = style; it.font = font; it.art = art; it.ink = ink }
    fun json(): JSONObject = JSONObject().put("t", text).put("a", from).put("b", to).put("x", x.toDouble()).put("y", y.toDouble()).put("s", size.toDouble()).put("c", col).put("k", style).put("f", font).apply { if (art.isNotEmpty()) put("r", art); if (ink.isNotEmpty()) put("i", ink) }
    /** the words as a picture for a frame of this width */
    fun picture(frame: Int): Bitmap { if (art == Pad.ART) return Pad.picture(ink, size * frame); if (art.isNotEmpty()) return Stamp.picture(art, col, size * frame); val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = max(6f, size * frame); typeface = face(font); color = col; textAlign = Paint.Align.CENTER }; val lines = text.split("\n").flatMap { wrap(it, p, frame * 0.94f) }; val m = p.fontMetrics; val lh = m.descent - m.ascent; val pad = p.textSize * 0.42f; val w = lines.maxOf { p.measureText(it) } + pad * 2; val h = lh * lines.size + pad
        val b = Bitmap.createBitmap(max(1, w.toInt() + 1), max(1, h.toInt() + 1), Bitmap.Config.ARGB_8888); val c = Canvas(b); val dark = Color.luminance(col) > 0.4f
        if (style == 1) c.drawRoundRect(RectF(0f, 0f, w, h), pad * 0.8f, pad * 0.8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (dark) 0xB3000000.toInt() else 0xD9FFFFFF.toInt() }); if (style == 0) p.setShadowLayer(p.textSize * 0.1f, 0f, p.textSize * 0.03f, if (dark) 0xB3000000.toInt() else 0x99FFFFFF.toInt())
        lines.forEachIndexed { i, s -> val y = pad / 2 - m.ascent + lh * i; if (style == 2) { val q = Paint(p).apply { this.style = Paint.Style.STROKE; strokeWidth = p.textSize * 0.14f; strokeJoin = Paint.Join.ROUND; color = if (dark) Color.BLACK else Color.WHITE }; c.drawText(s, w / 2, y, q) }; c.drawText(s, w / 2, y, p) }; return b }
    private fun wrap(s: String, p: Paint, most: Float): List<String> { if (p.measureText(s) <= most) return listOf(s); val o = ArrayList<String>(); var now = ""; for (w in s.split(" ")) { val t = if (now.isEmpty()) w else "$now $w"; if (now.isNotEmpty() && p.measureText(t) > most) { o += now; now = w } else now = t }; if (now.isNotEmpty()) o += now; return o }
    companion object { val STYLES = listOf("Shadow", "Box", "Outline"); val FONTS = listOf("Bold", "Light", "Serif", "Typewriter", "Handwriting")
        fun face(i: Int): Typeface = when (i) { 1 -> Typeface.create("sans-serif-light", Typeface.NORMAL); 2 -> Typeface.create("serif", Typeface.BOLD); 3 -> Typeface.create("monospace", Typeface.BOLD); 4 -> Typeface.create("cursive", Typeface.BOLD); else -> Typeface.create("sans-serif-medium", Typeface.BOLD) }
        fun of(o: JSONObject) = Words(o.getString("t"), o.getLong("a"), o.getLong("b")).apply { x = o.getDouble("x").toFloat(); y = o.getDouble("y").toFloat(); size = o.getDouble("s").toFloat(); col = o.getInt("c"); style = o.optInt("k"); font = o.optInt("f"); art = o.optString("r"); ink = o.optString("i") } }
}

class Tune(val uri: String, val name: String, val dur: Long, var start: Long = 0, var vol: Float = 0.6f) { fun copy() = Tune(uri, name, dur, start, vol); fun json(): JSONObject = JSONObject().put("u", uri).put("n", name).put("d", dur).put("s", start).put("v", vol.toDouble()); companion object { fun of(o: JSONObject) = Tune(o.getString("u"), o.getString("n"), o.getLong("d"), o.optLong("s"), o.optDouble("v", 0.6).toFloat()) } }

/** Where a piece stands at one moment. [tx] and [ty] in parts of the frame, down is plus. */
class Pose(var scale: Float = 1f, var tx: Float = 0f, var ty: Float = 0f, var turn: Float = 0f, var black: Float = 0f, var white: Float = 0f)

class Film { val cuts = ArrayList<Cut>(); val words = ArrayList<Words>(); var tune: Tune? = null; /** 0 = as the first piece */ var shape = 0; var fill = false; var quality = 1
    /** its place among the drafts; the name is empty until the owner gives one; [at] = last worked on */
    var id = java.lang.Long.toString(System.nanoTime(), 36) + (0..999).random(); var name = ""; var at = 0L
    val len get() = cuts.sumOf { it.len }
    fun from(i: Int): Long { var s = 0L; for (k in 0 until min(i, cuts.size)) s += cuts[k].len; return s }
    /** the piece at this time and the time inside it */
    fun at(t: Long): Pair<Int, Long> { var s = 0L; for (i in cuts.indices) { val l = cuts[i].len; if (t < s + l) return i to t - s; s += l }; return if (cuts.isEmpty()) 0 to 0L else cuts.size - 1 to cuts.last().len }
    fun copy() = Film().also { f -> f.cuts += cuts.map { it.copy() }; f.words += words.map { it.copy() }; f.tune = tune?.copy(); f.shape = shape; f.fill = fill; f.quality = quality; f.id = id; f.name = name; f.at = at }
    fun json(): JSONObject = JSONObject().put("c", JSONArray(cuts.map { it.json() })).put("w", JSONArray(words.map { it.json() })).put("m", tune?.json()).put("s", shape).put("f", fill).put("q", quality)
    /** without a name, the day it was last worked on */
    val title get() = name.ifEmpty { "Video of ${java.text.SimpleDateFormat("d MMM", java.util.Locale.ENGLISH).format(java.util.Date(if (at > 0) at else System.currentTimeMillis()))}" }
    fun aspect(): Float { val k = SHAPES[shape].second; if (k > 0) return k; val c = cuts.firstOrNull() ?: return 16f / 9; val a = if (c.turn % 2 == 0) c.w / c.h.toFloat() else c.h / c.w.toFloat(); return a.coerceIn(0.4f, 2.6f) }
    fun size(): Pair<Int, Int> { val a = aspect(); val s = intArrayOf(720, 1080, 2160)[quality.coerceIn(0, 2)]; return if (a >= 1) ((s * a).toInt() and 1.inv()) to s else s to ((s / a).toInt() and 1.inv()) }

    fun pose(i: Int, t: Long, p: Pose = Pose()): Pose { val c = cuts[i]; p.scale = c.zoom; p.tx = c.dx; p.ty = c.dy; p.turn = 0f; p.black = 0f; p.white = 0f; val q = (t.toFloat() / c.len).coerceIn(0f, 1f)
        when (c.move) { 1 -> p.scale *= 1 + 0.18f * q; 2 -> p.scale *= 1.18f - 0.18f * q; 3 -> { p.scale *= 1.16f; p.tx += (0.5f - q) * 0.14f }; 4 -> { p.scale *= 1.16f; p.ty += (0.5f - q) * 0.14f } }
        val half = min(380L, c.len / 3).toFloat(); if (t < half && c.enter > 0) go(p, c.enter, 1 - t / half, 1f)
        val n = cuts.getOrNull(i + 1); if (n != null && n.enter > 0) { val e = min(380L, c.len / 3).toFloat(); val left = c.len - t; if (left < e) go(p, n.enter, 1 - left / e, -1f) }; return p }
    private fun go(p: Pose, kind: Int, k0: Float, side: Float) { val k = k0.coerceIn(0f, 1f); val s = k * k * (3 - 2 * k); when (kind) { 1 -> p.black = s; 2 -> p.white = s; 3 -> { p.scale *= 1 + 0.9f * s; p.black = max(p.black, max(0f, k - 0.55f) * 2.2f) }; 4 -> p.tx += side * s; 5 -> { p.turn += -side * 90 * s; p.scale *= 1 - 0.5f * s; p.black = max(p.black, max(0f, k - 0.6f) * 2.5f) } } }

    companion object { val SHAPES = listOf("Original" to 0f, "9:16" to 9f / 16, "16:9" to 16f / 9, "1:1" to 1f, "4:5" to 0.8f, "4:3" to 4f / 3)
        val QUALITY = listOf("720p", "1080p", "4K")
        fun of(o: JSONObject) = Film().apply { o.getJSONArray("c").let { a -> for (i in 0 until a.length()) cuts += Cut.of(a.getJSONObject(i)) }; o.getJSONArray("w").let { a -> for (i in 0 until a.length()) words += Words.of(a.getJSONObject(i)) }; tune = o.optJSONObject("m")?.let { Tune.of(it) }; shape = o.optInt("s").coerceIn(0, SHAPES.size - 1); fill = o.optBoolean("f"); quality = o.optInt("q", 1).coerceIn(0, 2) }
        /** every film has a draft of its own */
        private fun dir(c: Context) = File(c.filesDir, "studio").apply { mkdirs() }
        private fun file(c: Context, id: String) = File(dir(c), "$id.json")
        @Synchronized fun keep(c: Context, f: Film) = try { if (f.cuts.isEmpty()) file(c, f.id).delete() else { f.at = System.currentTimeMillis(); write(c, f) } } catch (_: Exception) { false }
        private fun write(c: Context, f: Film): Boolean { val t = File(dir(c), "new.tmp"); t.writeText(f.json().put("n", f.name).put("at", f.at).toString()); return t.renameTo(file(c, f.id)) }
        private fun read(x: File): Film? = try { val o = JSONObject(x.readText()); of(o).apply { id = x.nameWithoutExtension; name = o.optString("n"); at = o.optLong("at", x.lastModified()) }.takeIf { it.cuts.isNotEmpty() } } catch (_: Exception) { null }
        fun kept(c: Context, id: String): Film? = file(c, id).takeIf { it.isFile }?.let { read(it) }
        /** the last worked on first; the one draft of the versions before 2.4 moves in here */
        @Synchronized fun drafts(c: Context): List<Film> { val old = File(c.filesDir, "studio.json"); if (old.isFile) { val f = read(old); if (f == null) old.delete() else { f.id = "first"; if (write(c, f)) old.delete() } }
            return dir(c).listFiles { x -> x.name.endsWith(".json") }.orEmpty().mapNotNull { read(it) }.sortedByDescending { it.at } }
        fun rename(c: Context, id: String, t: String) { kept(c, id)?.let { it.name = t; write(c, it) } }
        fun drop(c: Context, id: String) { file(c, id).delete() } }
}
