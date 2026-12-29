package com.shad.photosearch

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.widget.ImageView
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min

object People {
    class P(val id: Long, val name: String, val hidden: Boolean, val ids: Set<Long>, private val shots: List<FaceDb.Shot>) { /** never a face out of a locked album */ val face get() = shots.firstOrNull { it.media !in Lib.shut } ?: shots[0] }
    @Volatile var list: List<P> = emptyList(); private set
    @Volatile var loaded = false; private set
    @Volatile var waiting = -1; private set
    /** videos not looked at yet; they wait for the charger and a dark screen */
    @Volatile var films = 0; private set
    private var db: FaceDb? = null; val line = Executors.newSingleThreadExecutor(); const val FEW = 3
    var on get() = Api.sp.getBoolean("people", true); set(v) = Api.sp.edit().putBoolean("people", v).apply()
    @Synchronized private fun db(c: Context) = db ?: FaceDb(c.applicationContext).also { db = it }
    private fun prefs(c: Context) = c.getSharedPreferences("mp", 0).getBoolean("people", true)
    fun mark(c: Context) = try { db(c).mark() } catch (_: Exception) { "" }
    fun save(c: Context, work: (SQLiteDatabase) -> Unit) = db(c).saved(work)
    fun takeBack(c: Context, old: SQLiteDatabase) = db(c).takeBack(old)
    /** pictures that can show people: no screenshots */
    private fun pics(c: Context): List<FaceDb.Pic> { val o = ArrayList<FaceDb.Pic>(); Db.get(c).readableDatabase.rawQuery("SELECT uri,name,size,folder FROM docs WHERE gone=0 AND mime LIKE 'image/%' ORDER BY mtime DESC", null).use { while (it.moveToNext()) { val n = it.getString(1) ?: ""; if (!(it.getString(3) ?: "").contains("screenshot", true) && !n.startsWith("screenshot", true)) o += FaceDb.Pic(it.getString(0), n, it.getLong(2)) } }; return o }
    /** how much of the picture its biggest face fills, for pictures that were looked at */
    fun biggest(c: Context): Map<Long, Float> { val o = HashMap<Long, Float>(); try { db(c).all { _, s, _ -> val i = s.uri.substringAfterLast('/').toLongOrNull(); if (i != null) { val z = s.at.width() * s.at.height(); if (z > (o[i] ?: 0f)) o[i] = z } } } catch (_: Exception) { }; return o }
    private const val FILM = "content://media/external/video/media/"
    /** videos that can show people: no recordings of the screen */
    private fun films(c: Context): List<FaceDb.Pic> { val o = ArrayList<FaceDb.Pic>(); try { c.contentResolver.query(android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI, arrayOf("_id", "_display_name", "_size", "relative_path"), null, null, "datetaken DESC")?.use { while (it.moveToNext()) { val n = it.getString(1) ?: ""; val f = it.getString(3) ?: ""; if (it.getLong(2) > 0 && listOf("screen", "capture").none { w -> f.contains(w, true) } && !n.startsWith("screen", true)) o += FaceDb.Pic(FILM + it.getLong(0), n, it.getLong(2)) } } } catch (_: Exception) { }; return o }
    private fun rest(c: Context): Pair<List<FaceDb.Pic>, List<FaceDb.Pic>> = db(c).left(pics(c) + films(c)).partition { !it.uri.startsWith(FILM) }.also { waiting = it.first.size; films = it.second.size }
    @JvmStatic fun left(c: Context): Int = try { if (!prefs(c)) 0 else rest(c).let { it.first.size + it.second.size } } catch (_: Exception) { 0 }
    interface Go { fun on(): Boolean; /** on the charger with the screen off: the only time for videos; waits for it, false = not in this run */ fun still(): Boolean; fun say(t: String) }
    /** Looks at the pictures that are left, then at the videos. False when it had to stop before the end. */
    @JvmStatic fun look(c: Context, go: Go): Boolean { if (!prefs(c)) return true; val d = db(c); val (l, v) = rest(c); if (l.isEmpty() && v.isEmpty()) return true; var n = 0
        val r = try { FaceReader(c) } catch (e: Throwable) { android.util.Log.e("Gallery", "faces do not start", e); return true }
        try { r.use { for (p in l) { if (!go.on() || !prefs(c)) return false; go.say("Looking for faces ${++n} of ${l.size}")
            // written first, so a picture that brings the app down is not tried again
            d.put(p.uri, p.name, p.size, emptyList())
            try { val b = Tools.load(c, Uri.parse(p.uri), 1600); val f = it.read(b); b.recycle(); if (f.isNotEmpty()) d.put(p.uri, p.name, p.size, f) } catch (e: Throwable) { android.util.Log.w("Gallery", "no faces from a picture", e) }
            waiting = l.size - n; if (n % 150 == 0) show(c) }
            n = 0; for (p in v) { if (!go.still()) break; if (!prefs(c)) return false; go.say("Looking for faces in videos ${++n} of ${v.size}"); d.put(p.uri, p.name, p.size, emptyList())
                try { val f = film(c, it, p.uri) { go.on() }; if (f.isNotEmpty()) d.put(p.uri, p.name, p.size, f) } catch (e: Throwable) { android.util.Log.w("Gallery", "no faces from a video", e) }
                films = v.size - n; if (n % 60 == 0) show(c) } }; d.gather(); d.spread(FEW); return true } finally { show(c) } }
    /** the moments of a video that are looked at: few, spread over all of it */
    fun moments(ms: Long): List<Long> { val k = if (ms < 4_000) 2 else if (ms < 30_000) 4 else if (ms < 180_000) 6 else 10; return List(k) { ms * (2 * it + 1) / (2 * k) } }
    /** a few pictures of the video; the same face in several of them counts once, the clearest one */
    private fun film(c: Context, r: FaceReader, uri: String, on: () -> Boolean): List<FaceReader.Got> { val out = ArrayList<FaceReader.Got>(); val m = android.media.MediaMetadataRetriever()
        try { m.setDataSource(c, Uri.parse(uri)); val ms = m.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: return out
            for (t in moments(ms)) { if (!on()) break; val b = still(m, t, 1280) ?: continue; for (g in r.read(b)) { g.at = t; once(out, g) }; b.recycle() } } finally { m.release() }; return out }
    /** [g] joins the faces of one video, or takes the place of a less clear picture of the same person */
    fun once(l: ArrayList<FaceReader.Got>, g: FaceReader.Got) { fun q(x: FaceReader.Got): Float { return x.face.w * x.face.h * x.face.score }; val i = l.indices.maxByOrNull { FaceMath.like(l[it].v, g.v) }?.takeIf { FaceMath.like(l[it].v, g.v) > FaceDb.JOIN }; if (i == null) l += g else if (q(g) > q(l[i])) l[i] = g }
    private fun still(m: android.media.MediaMetadataRetriever, ms: Long, max: Int): Bitmap? = m.getScaledFrameAtTime(ms * 1000, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC, max, max)
    /** reads who is in which picture, for the pages */
    fun show(c: Context) { val app = c.applicationContext; line.execute { try { File(app.cacheDir, "faces").let { if (it.isDirectory) it.deleteRecursively() }; val d = db(app).open(); val sp = app.getSharedPreferences("mp", 0); if (!sp.getBoolean("people_spread", false)) { d.spread(FEW); sp.edit().putBoolean("people_spread", true).apply() }; val ids = HashMap<Long, LinkedHashSet<Long>>(); val good = HashMap<Long, ArrayList<Pair<FaceDb.Shot, Float>>>(); d.all { p, s, q -> if (s.media == 0L) return@all; ids.getOrPut(p) { LinkedHashSet() } += s.media; val g = good.getOrPut(p) { ArrayList() }; g += s to if (s.video) q * 0.02f else q; if (g.size > 40) { g.sortByDescending { it.second }; while (g.size > TURNS) g.removeAt(g.size - 1) } }
        mix = turn(); val best = HashMap<Long, List<FaceDb.Shot>>(); for ((p, g) in good) { val one = pick(g, mix * 31 + p).first; best[p] = listOf(one) + g.sortedByDescending { it.second }.map { it.first }.filter { it !== one } }
        for ((p, u) in d.byHand()) { ids.getOrPut(p) { LinkedHashSet() } += u.substringAfterLast('/').toLongOrNull() ?: continue; if (p !in best) best[p] = listOf(FaceDb.Shot(-p, u, RectF(0.2f, 0.12f, 0.8f, 0.7f))) }
        list = synchronized(d) { d.who.values.mapNotNull { w -> best[w.id]?.let { P(w.id, w.name, w.hidden, ids[w.id]!!, it) } } }; loaded = true; Lib.sort() } catch (e: Exception) { android.util.Log.w("Gallery", "people", e) } } }
    // ── the picture of a person changes every half hour, among the clearest faces ──
    private const val TURNS = 12; private var mix = 0L; private fun turn() = System.currentTimeMillis() / 1_800_000
    fun pick(l: List<Pair<FaceDb.Shot, Float>>, seed: Long): Pair<FaceDb.Shot, Float> { val s = l.sortedByDescending { it.second }.take(TURNS); return s.filter { it.second >= s[0].second * 0.25f }.let { it[kotlin.random.Random(seed).nextInt(it.size)] } }
    /** for the pages: reads again when it is time for other pictures */
    fun fresh(c: Context) { if (!loaded || mix != turn()) show(c) }
    private fun change(c: Context, work: (FaceDb) -> Unit) { val app = c.applicationContext; line.execute { try { work(db(app)) } catch (e: Exception) { android.util.Log.w("Gallery", "people", e) } }; show(app) }
    fun name(c: Context, id: Long, t: String) = change(c) { it.name(id, t) }
    fun join(c: Context, from: Long, into: Long) = change(c) { it.join(from, into) }
    fun different(c: Context, a: Long, b: Long) = answered(a, b).let { change(c) { it.different(a, b) } }
    fun hide(c: Context, id: Long, on: Boolean) = change(c) { it.hide(id, on) }
    private fun uri(m: Media) = if (m.video) FILM + m.id else "content://media/external/images/media/${m.id}"
    fun out(c: Context, id: Long, l: List<Media>) = change(c) { it.out(id, l.map(::uri)) }
    fun into(c: Context, id: Long, l: List<Media>) = change(c) { it.into(id, l.map(::uri)) }
    fun born(c: Context, t: String, l: List<Media>) = change(c) { d -> d.into(d.born(t), l.map(::uri)) }
    fun wipe(c: Context) { File(c.cacheDir, "faces2").deleteRecursively(); small.evictAll(); change(c) { it.wipe() } }
    /** what was answered since the app started: a question that was on its way at that moment does not come back */
    private val said = HashSet<Set<Long>>(); fun answered(a: Long, b: Long) { said += setOf(a, b) }
    fun maybe(c: Context, then: (Pair<Long, Long>?) -> Unit) { val app = c.applicationContext; line.execute { val r = try { db(app).maybe(FEW) } catch (_: Exception) { null }; ui { then(r?.takeIf { setOf(it.first, it.second) !in said }) } } }

    fun of(id: Long) = list.firstOrNull { it.id == id }
    fun key(p: P) = "p:${p.id}"
    fun word(p: P) = p.name.ifEmpty { "Add a name" }
    fun album(key: String, all: List<Media>): Album? { val p = of(key.substring(2).toLongOrNull() ?: return null) ?: return null; return Album(key, p.name.ifEmpty { "Person" }, null, all.filter { it.id in p.ids }) }
    /** shown on the page: with a name, or in some pictures; the ones with most pictures first */
    fun shown(all: Boolean = false): List<Pair<P, Int>> { val here = Lib.all.mapTo(HashSet()) { it.id }; return list.filter { !it.hidden }.map { p -> p to p.ids.count { it in here } }.filter { it.second >= FEW || it.second > 0 && (all || it.first.name.isNotEmpty()) }.sortedWith(compareByDescending<Pair<P, Int>> { it.first.name.isNotEmpty() }.thenByDescending { it.second }) }
    val ORDERS = listOf("A to Z", "Z to A", "Last update", "Size", "Most pictures", "Fewest pictures")
    var order get() = Api.sp.getInt("people_order", 0).coerceIn(0, 5); set(v) = Api.sp.edit().putInt("people_order", v).apply()
    /** in the order the owner chose; by name, those without one stand at the end */
    fun ordered(l: List<Pair<P, Int>>, o: Int): List<Pair<P, Int>> { if (o == 4) return l.sortedByDescending { it.second }; if (o == 5) return l.sortedBy { it.second }
        if (o < 2) { val (a, b) = l.partition { it.first.name.isNotEmpty() }; val s = a.sortedBy { it.first.name.lowercase() }; return (if (o == 0) s else s.reversed()) + b.sortedByDescending { it.second } }
        val by = Lib.all.associateBy { it.id }; val v = l.associate { (p, _) -> p.id to if (o == 2) p.ids.maxOf { by[it]?.taken ?: 0L } else p.ids.sumOf { by[it]?.size ?: 0L } }; return l.sortedByDescending { v[it.first.id] ?: 0L } }
    fun search(q: String): Set<Long> { val t = Db.norm(q); if (t.length < 2) return emptySet(); return list.filter { it.name.isNotEmpty() && Db.norm(it.name).contains(t) }.flatMapTo(HashSet()) { it.ids } }

    private val pictures = Executors.newFixedThreadPool(2)
    /** the face itself, cut out of its picture and kept small in the cache */
    fun face(v: ImageView, s: FaceDb.Shot) { val c = v.context.applicationContext; v.tag = s.id; v.setImageDrawable(null); v.background = Ui.roundBg(v.context, Ui.track, 99, 0); val f = File(c.cacheDir, "faces2/${s.id}.jpg"); small.get(s.id)?.let { v.setImageBitmap(it); return }
        pictures.execute { val b = try { if (f.isFile) BitmapFactory.decodeFile(f.path) else { val w = if (s.video) android.media.MediaMetadataRetriever().let { m -> try { m.setDataSource(c, Uri.parse(s.uri)); still(m, s.time, 1280)!! } finally { m.release() } } else Tools.load(c, Uri.parse(s.uri), 1400); val r = min(max(s.at.width() * w.width, s.at.height() * w.height) * 0.78f, min(w.width, w.height) / 2f); val cx = (s.at.centerX() * w.width).coerceIn(r, w.width - r); val cy = (s.at.centerY() * w.height).coerceIn(r, w.height - r); val o = Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888); Canvas(o).apply { drawColor(Color.DKGRAY); drawBitmap(w, null as Rect?, RectF((0 - (cx - r)) * 120 / r, (0 - (cy - r)) * 120 / r, (w.width - (cx - r)) * 120 / r, (w.height - (cy - r)) * 120 / r), Paint(Paint.FILTER_BITMAP_FLAG)) }; w.recycle(); f.parentFile!!.mkdirs(); f.outputStream().use { o.compress(Bitmap.CompressFormat.JPEG, 88, it) }; o } } catch (_: Throwable) { null }
            ui { if (b != null) small.put(s.id, b); if (v.tag == s.id && b != null) v.setImageBitmap(b) } } }
    private val small = android.util.LruCache<Long, Bitmap>(48)
    fun round(a: Context, s: FaceDb.Shot, dp: Int) = ImageView(a).apply { scaleType = ImageView.ScaleType.CENTER_CROP; rounded(this, dp / 2); layoutParams = LinearLayout.LayoutParams(Ui.dp(a, dp), Ui.dp(a, dp)); face(this, s) }
    /** the first nine as one small board, for the page Albums */
    fun nine(a: Context, l: List<P>, dp: Int) = vbox(a).apply { val one = (dp - 20) / 3; val e = Ui.dp(a, 6); setPadding(e, e, 0, 0); background = Ui.roundBg(a, Ui.track, 22, 0); layoutParams = LinearLayout.LayoutParams(Ui.dp(a, dp), Ui.dp(a, dp))
        for (r in l.take(9).chunked(3)) addView(LinearLayout(a).apply { for (p in r) addView(round(a, p.face, one).apply { (layoutParams as LinearLayout.LayoutParams).setMargins(0, 0, Ui.dp(a, 4), Ui.dp(a, 4)) }) }) }
}
