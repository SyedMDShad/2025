package com.shad.photosearch

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.Executors
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// ───────────── Finding faces, all of it on this phone ─────────────

class FaceAt(val x: Float, val y: Float, val w: Float, val h: Float, val score: Float, /** eyes, nose, corners of the mouth */ val p: FloatArray)

/** The numbers around the two models, without the models, so they can be tested. */
object FaceMath {
    const val SIDE = 640; const val CUT = 112; const val LEN = 128
    /** what the three layers of the finder say, as faces in the 640 square */
    fun read(cls: Array<FloatArray>, obj: Array<FloatArray>, box: Array<FloatArray>, pts: Array<FloatArray>, least: Float = 0.8f): List<FaceAt> { val out = ArrayList<FaceAt>()
        for (l in 0..2) { val s = 8 shl l; val n = SIDE / s; for (i in 0 until n * n) { val q = sqrt(cls[l][i].coerceIn(0f, 1f) * obj[l][i].coerceIn(0f, 1f)); if (q < least) continue; val c = i % n; val r = i / n; val b = box[l]; val w = exp(b[i * 4 + 2]) * s; val h = exp(b[i * 4 + 3]) * s
            out += FaceAt((c + b[i * 4]) * s - w / 2, (r + b[i * 4 + 1]) * s - h / 2, w, h, q, FloatArray(10) { k -> (pts[l][i * 10 + k] + if (k % 2 == 0) c else r) * s }) } }
        val keep = ArrayList<FaceAt>(); for (f in out.sortedByDescending { it.score }) if (keep.none { over(it, f) > 0.3f }) keep += f; return keep }
    private fun over(a: FaceAt, b: FaceAt): Float { val w = min(a.x + a.w, b.x + b.w) - max(a.x, b.x); val h = min(a.y + a.h, b.y + b.h) - max(a.y, b.y); if (w <= 0 || h <= 0) return 0f; val i = w * h; return i / (a.w * a.h + b.w * b.h - i) }
    private val AT = floatArrayOf(38.2946f, 51.6963f, 73.5318f, 51.5014f, 56.0252f, 71.7366f, 41.5493f, 92.3655f, 70.7299f, 92.2041f)
    /** turn, size and shift that bring the five points of a face to where the second model wants them: x' = a·x − b·y + c, y' = b·x + a·y + d */
    fun fit(p: FloatArray): FloatArray { var px = 0f; var py = 0f; var tx = 0f; var ty = 0f; for (i in 0..4) { px += p[2 * i] / 5; py += p[2 * i + 1] / 5; tx += AT[2 * i] / 5; ty += AT[2 * i + 1] / 5 }; var d = 0f; var a = 0f; var b = 0f
        for (i in 0..4) { val x = p[2 * i] - px; val y = p[2 * i + 1] - py; val u = AT[2 * i] - tx; val v = AT[2 * i + 1] - ty; d += x * x + y * y; a += x * u + y * v; b += x * v - y * u }; if (d < 1e-6f) d = 1e-6f; a /= d; b /= d; return floatArrayOf(a, b, tx - (a * px - b * py), ty - (b * px + a * py)) }
    fun unit(v: FloatArray): FloatArray { var s = 0f; for (x in v) s += x * x; s = sqrt(s); if (s > 0) for (i in v.indices) v[i] /= s; return v }
    fun like(a: FloatArray, b: FloatArray): Float { var s = 0f; for (i in a.indices) s += a[i] * b[i]; return s }
    fun pack(v: FloatArray): ByteArray = ByteBuffer.allocate(v.size * 4).order(ByteOrder.LITTLE_ENDIAN).apply { asFloatBuffer().put(v) }.array()
    fun unpack(b: ByteArray): FloatArray = FloatArray(b.size / 4).also { ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(it) }
}

/** YuNet finds the faces, SFace turns each into 128 numbers that are near each other for the same person. */
class FaceReader(c: Context) : AutoCloseable {
    private val env = OrtEnvironment.getEnvironment(); private val find: OrtSession; private val know: OrtSession
    init { val o = OrtSession.SessionOptions().apply { setIntraOpNumThreads(3); setSessionLogLevel(ai.onnxruntime.OrtLoggingLevel.ORT_LOGGING_LEVEL_ERROR) }; fun load(n: String) = env.createSession(c.assets.open("faces/$n").use { it.readBytes() }, o)
        find = load("find.onnx"); know = load("know.onnx") }
    /** [at]: in a video, the moment in milliseconds */
    class Got(val face: FaceAt, val v: FloatArray, var at: Long = 0)
    /** [b]: the picture the right way up; the faces come back in parts of its width and height */
    fun read(b: Bitmap): List<Got> { val n = FaceMath.SIDE; val k = n.toFloat() / max(b.width, b.height); val s = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); val small = Bitmap.createScaledBitmap(b, max(1, (b.width * k).toInt()), max(1, (b.height * k).toInt()), true); Canvas(s).apply { drawColor(Color.BLACK); drawBitmap(small, 0f, 0f, null) }; if (small !== b) small.recycle()
        val faces = OnnxTensor.createTensor(env, numbers(s, false), longArrayOf(1, 3, n.toLong(), n.toLong())).use { t -> find.run(mapOf("input" to t)).use { r -> fun all(w: String): Array<FloatArray> { return Array(3) { l -> val f = (r.get("${w}_${8 shl l}").get() as OnnxTensor).floatBuffer; FloatArray(f.remaining()).also { f.get(it) } } }; FaceMath.read(all("cls"), all("obj"), all("bbox"), all("kps")) } }; s.recycle()
        val name = know.inputNames.first(); return faces.filter { it.w / k >= 36 && it.h / k >= 36 }.take(40).map { f -> val m = FaceMath.fit(FloatArray(10) { f.p[it] / k }); val cut = Bitmap.createBitmap(FaceMath.CUT, FaceMath.CUT, Bitmap.Config.ARGB_8888); Canvas(cut).drawBitmap(b, Matrix().apply { setValues(floatArrayOf(m[0], -m[1], m[2], m[1], m[0], m[3], 0f, 0f, 1f)) }, Paint(Paint.FILTER_BITMAP_FLAG))
            val v = OnnxTensor.createTensor(env, numbers(cut, true), longArrayOf(1, 3, FaceMath.CUT.toLong(), FaceMath.CUT.toLong())).use { t -> know.run(mapOf(name to t)).use { r -> val q = (r.get(0) as OnnxTensor).floatBuffer; FloatArray(q.remaining()).also { q.get(it) } } }; cut.recycle(); val w = b.width * k; val h = b.height * k
            Got(FaceAt(f.x / w, f.y / h, f.w / w, f.h / h, f.score, f.p), FaceMath.unit(v)) } }
    private fun numbers(b: Bitmap, rgb: Boolean): FloatBuffer { val n = b.width * b.height; val p = IntArray(n); b.getPixels(p, 0, b.width, 0, 0, b.width, b.height); val o = ByteBuffer.allocateDirect(n * 12).order(ByteOrder.nativeOrder()).asFloatBuffer(); val a = if (rgb) 16 else 0; val z = if (rgb) 0 else 16; for (i in 0 until n) { o.put(i, ((p[i] shr a) and 255).toFloat()); o.put(n + i, ((p[i] shr 8) and 255).toFloat()); o.put(2 * n + i, ((p[i] shr z) and 255).toFloat()) }; return o }
    override fun close() { find.close(); know.close() }
}

// ───────────── Who is who ─────────────

/** Faces and people in a file of their own, so nothing here can harm the text index. What the owner says always wins. */
class FaceDb(c: Context, file: String = "faces.db") : SQLiteOpenHelper(c, file, null, 3) {
    init { setWriteAheadLoggingEnabled(true) }
    override fun onCreate(d: SQLiteDatabase) {
        d.execSQL("CREATE TABLE pics(uri TEXT PRIMARY KEY, name TEXT, size INTEGER, gone INTEGER DEFAULT 0)")
        d.execSQL("CREATE TABLE faces(id INTEGER PRIMARY KEY, uri TEXT, x REAL, y REAL, w REAL, h REAL, score REAL, v BLOB, person INTEGER, at INTEGER DEFAULT 0)"); d.execSQL("CREATE INDEX faces_uri ON faces(uri)"); d.execSQL("CREATE INDEX faces_person ON faces(person)")
        d.execSQL("CREATE TABLE people(id INTEGER PRIMARY KEY, name TEXT DEFAULT '', hidden INTEGER DEFAULT 0, sum BLOB, n INTEGER DEFAULT 0)")
        d.execSQL("CREATE TABLE nots(face INTEGER, person INTEGER, PRIMARY KEY(face, person))"); d.execSQL("CREATE TABLE apart(a INTEGER, b INTEGER, PRIMARY KEY(a, b))"); hand(d) }
    /** 3: [at], the moment of a video in which the face was seen */
    override fun onUpgrade(d: SQLiteDatabase, a: Int, b: Int) { hand(d); if (a < 3) d.execSQL("ALTER TABLE faces ADD COLUMN at INTEGER DEFAULT 0") }
    /** what the owner put in by hand: this person is in this picture, whatever the phone saw */
    private fun hand(d: SQLiteDatabase) { d.execSQL("CREATE TABLE IF NOT EXISTS byhand(uri TEXT, person INTEGER, PRIMARY KEY(uri, person))") }

    class Who(val id: Long, var name: String, var hidden: Boolean, var sum: FloatArray, var n: Int) { private var mid: FloatArray? = null
        fun middle() = mid ?: FaceMath.unit(sum.copyOf()).also { mid = it }
        fun add(v: FloatArray, k: Int) { for (i in sum.indices) sum[i] += v[i] * k; n += k; mid = null } }
    val who = LinkedHashMap<Long, Who>(); private var ready = false
    @Synchronized fun open(): FaceDb { if (!ready) { readableDatabase.rawQuery("SELECT id,name,hidden,sum,n FROM people", null).use { while (it.moveToNext()) who[it.getLong(0)] = Who(it.getLong(0), it.getString(1) ?: "", it.getInt(2) == 1, FaceMath.unpack(it.getBlob(3)), it.getInt(4)) }; ready = true }; return this }
    private fun one(sql: String): Long = readableDatabase.rawQuery(sql, null).use { if (it.moveToFirst()) it.getLong(0) else 0 }
    private fun ids(sql: String, vararg a: String): List<Long> = readableDatabase.rawQuery(sql, a).use { val o = ArrayList<Long>(); while (it.moveToNext()) o += it.getLong(0); o }
    private fun keep(w: Who) = writableDatabase.execSQL("UPDATE people SET sum=?, n=?, name=?, hidden=? WHERE id=?", arrayOf<Any>(FaceMath.pack(w.sum), w.n, w.name, if (w.hidden) 1 else 0, w.id))
    private fun fresh(): Who { writableDatabase.execSQL("INSERT INTO people(sum) VALUES(?)", arrayOf<Any>(FaceMath.pack(FloatArray(FaceMath.LEN)))); val id = one("SELECT last_insert_rowid()").takeIf { it > 0 && it !in who } ?: one("SELECT max(id) FROM people"); return Who(id, "", false, FloatArray(FaceMath.LEN), 0).also { who[id] = it } }
    private fun <T> whole(work: () -> T): T { val d = writableDatabase; d.beginTransaction(); try { val r = work(); d.setTransactionSuccessful(); return r } catch (e: Throwable) { ready = false; who.clear(); throw e } finally { d.endTransaction() } }

    /** the person this face belongs to, or nobody; never one that is in [taken] or that the owner took it out of */
    private fun best(v: FloatArray, taken: Set<Long>, not: Set<Long>): Who? { var b: Who? = null; var s = JOIN; for (w in who.values) if (w.n > 0 && w.id !in taken && w.id !in not) { val q = FaceMath.like(v, w.middle()); if (q > s) { s = q; b = w } }; return b }
    /** one picture was looked at; its faces find their people */
    @Synchronized fun put(uri: String, name: String, size: Long, l: List<FaceReader.Got>) { open(); whole { drop(uri); val d = writableDatabase; d.execSQL("INSERT OR REPLACE INTO pics(uri,name,size,gone) VALUES(?,?,?,0)", arrayOf<Any>(uri, name, size)); val used = HashSet<Long>()
        for (g in l.sortedByDescending { it.face.w * it.face.score }) { val w = best(g.v, used, emptySet()) ?: fresh(); used += w.id; w.add(g.v, 1); keep(w); val f = g.face; d.execSQL("INSERT INTO faces(uri,x,y,w,h,score,v,person,at) VALUES(?,?,?,?,?,?,?,?,?)", arrayOf<Any>(uri, f.x, f.y, f.w, f.h, f.score, FaceMath.pack(g.v), w.id, g.at)) } } }
    private fun drop(uri: String) { val l = ArrayList<Triple<Long, Long, FloatArray>>(); readableDatabase.rawQuery("SELECT id,person,v FROM faces WHERE uri=?", arrayOf(uri)).use { while (it.moveToNext()) l += Triple(it.getLong(0), it.getLong(1), FaceMath.unpack(it.getBlob(2))) }
        for ((id, p, v) in l) { who[p]?.let { it.add(v, -1); keep(it) }; writableDatabase.execSQL("DELETE FROM nots WHERE face=$id"); writableDatabase.execSQL("DELETE FROM faces WHERE id=$id") }; tidy() }
    private fun tidy() { for (w in who.values.filter { it.n <= 0 && it.name.isEmpty() }) { who.remove(w.id); writableDatabase.execSQL("DELETE FROM people WHERE id=${w.id}"); writableDatabase.execSQL("DELETE FROM nots WHERE person=${w.id}"); writableDatabase.execSQL("DELETE FROM apart WHERE a=${w.id} OR b=${w.id}") } }

    class Pic(val uri: String, val name: String, val size: Long)
    /** compares with the pictures of the phone: what still has to be looked at. A picture that got a new address (moved, or back from Private) keeps its faces. */
    @Synchronized fun left(now: List<Pic>, at: Long = System.currentTimeMillis() / 1000): List<Pic> { open(); val old = HashMap<String, Triple<String, Long, Long>>(); readableDatabase.rawQuery("SELECT uri,name,size,gone FROM pics", null).use { while (it.moveToNext()) old[it.getString(0)] = Triple(it.getString(1), it.getLong(2), it.getLong(3)) }
        val here = now.map { it.uri }.toHashSet(); val lost = HashMap<String, String>(); for ((u, x) in old) if (u !in here && x.second > 0) lost["${x.second}|${x.first}"] = u; val todo = ArrayList<Pic>()
        whole { val d = writableDatabase; for (p in now) { val x = old[p.uri]; if (x != null && x.second == p.size) { if (x.third != 0L) d.execSQL("UPDATE pics SET gone=0 WHERE uri=?", arrayOf(p.uri)); continue }
                val was = if (x == null) lost.remove("${p.size}|${p.name}") else null; if (was != null) { d.execSQL("UPDATE pics SET uri=?, gone=0 WHERE uri=?", arrayOf(p.uri, was)); d.execSQL("UPDATE faces SET uri=? WHERE uri=?", arrayOf(p.uri, was)); d.execSQL("UPDATE OR REPLACE byhand SET uri=? WHERE uri=?", arrayOf(p.uri, was)); old.remove(was) } else todo += p }
            if (now.isNotEmpty()) for ((u, x) in old) if (u !in here) { if (x.third == 0L) d.execSQL("UPDATE pics SET gone=$at WHERE uri=?", arrayOf(u)) else if (at - x.third > 60L * 86400) { drop(u); d.execSQL("DELETE FROM pics WHERE uri=?", arrayOf(u)); d.execSQL("DELETE FROM byhand WHERE uri=?", arrayOf(u)) } } }; return todo }

    /** two groups that are surely one person become one; asks nobody only when they are very near */
    @Synchronized fun gather() { open(); for (round in 1..6) { val no = apart(); val l = who.values.filter { it.n > 0 }.sortedByDescending { it.n }; val c = ArrayList<Triple<Float, Long, Long>>()
        for (i in 0 until min(400, l.size)) for (j in i + 1 until l.size) { val q = FaceMath.like(l[i].middle(), l[j].middle()); if (q > SAME) c += Triple(q, l[i].id, l[j].id) }; val used = HashSet<Long>()
        for ((_, x, y) in c.sortedByDescending { it.first }) { if (x in used || y in used || pair(x, y) in no || who[x]!!.name.isNotEmpty() && who[y]!!.name.isNotEmpty() || together(x, y)) continue; used += x; used += y; join(y, x) }; if (used.isEmpty()) return } }
    /**
     * Faces that found nobody, mostly turned aside or small in a picture of several people, go to the person they are clearly nearest to. So a picture with three
     * people stands in the album of each of them. Never to somebody who is in that picture already, and never against the owner's word.
     */
    @Synchronized fun spread(few: Int = 3): Int { open(); val no = apart(); val big = who.values.filter { it.n >= few || it.n > 0 && it.name.isNotEmpty() }.sortedByDescending { it.n }.take(80).map { it.id }.toSet(); if (big.isEmpty()) return 0
        class One(val id: Long, val uri: String, val v: FloatArray, val w: Long, val q: Float); val alone = ArrayList<One>(); val know = HashMap<Long, ArrayList<One>>(); val inside = HashMap<String, HashSet<Long>>()
        readableDatabase.rawQuery("SELECT id,uri,v,person,score*w*h FROM faces", null).use { while (it.moveToNext()) { val p = it.getLong(3); val u = it.getString(1); inside.getOrPut(u) { HashSet() } += p; if (p in big) { val l = know.getOrPut(p) { ArrayList() }; val q = it.getFloat(4); if (l.size < 24 || q > l.last().q) { l += One(it.getLong(0), u, FaceMath.unpack(it.getBlob(2)), p, q); l.sortByDescending { x -> x.q }; if (l.size > 24) l.removeAt(24) } } else alone += One(it.getLong(0), u, FaceMath.unpack(it.getBlob(2)), p, 0f) } }
        val not = HashSet<Pair<Long, Long>>(); readableDatabase.rawQuery("SELECT face,person FROM nots", null).use { while (it.moveToNext()) not += it.getLong(0) to it.getLong(1) }; var moved = 0
        val to = ArrayList<Pair<One, Long>>(); for (f in alone) { if (who[f.w]?.hidden == true) continue; var a = 0f; var b = 0f; var best = 0L; for ((p, l) in know) { if (l.isEmpty()) continue; val three = l.map { FaceMath.like(f.v, it.v) }.sortedDescending().take(3); val s = max(three.average().toFloat(), FaceMath.like(f.v, who[p]!!.middle())); if (s > a) { b = a; a = s; best = p } else if (s > b) b = s }
            if (a >= NEAR && a - b >= CLEAR && best !in inside[f.uri]!! && (f.id to best) !in not && pair(f.w, best) !in no) { to += f to best; inside[f.uri]!! += best } }
        whole { for ((f, p) in to) { who[f.w]?.let { it.add(f.v, -1); keep(it) }; val t = who[p]!!; t.add(f.v, 1); keep(t); writableDatabase.execSQL("UPDATE faces SET person=$p WHERE id=${f.id}"); moved++ }; tidy() }; return moved }
    /** both in one picture, or the owner took a face of one out of the other: two people */
    private fun together(a: Long, b: Long) = one("SELECT count(*) FROM nots WHERE person=$a AND face IN (SELECT id FROM faces WHERE person=$b) OR person=$b AND face IN (SELECT id FROM faces WHERE person=$a)") > 0 || one("SELECT count(*) FROM (SELECT uri FROM faces WHERE person=$a INTERSECT SELECT uri FROM faces WHERE person=$b)") > 0
    private fun pair(a: Long, b: Long) = min(a, b) to max(a, b)
    private fun apart(): Set<Pair<Long, Long>> = readableDatabase.rawQuery("SELECT a,b FROM apart", null).use { val o = HashSet<Pair<Long, Long>>(); while (it.moveToNext()) o += it.getLong(0) to it.getLong(1); o }
    @Synchronized fun different(a: Long, b: Long) { val (x, y) = pair(a, b); writableDatabase.execSQL("INSERT OR IGNORE INTO apart VALUES($x,$y)") }
    /** the nearest two that could be one person, to be asked about. Every "two people" about somebody makes the next question about them harder to come up, so it does not go on without end. */
    @Synchronized fun maybe(few: Int): Pair<Long, Long>? { open(); val no = apart(); val said = HashMap<Long, Int>(); for ((x, y) in no) { said[x] = (said[x] ?: 0) + 1; said[y] = (said[y] ?: 0) + 1 }; val l = who.values.filter { !it.hidden && (it.n >= few || it.name.isNotEmpty() && it.n > 0) }.sortedByDescending { it.n }.take(150); val c = ArrayList<Triple<Float, Long, Long>>()
        for (i in l.indices) for (j in i + 1 until l.size) { if (l[i].name.isNotEmpty() && l[j].name.isNotEmpty()) continue; val q = FaceMath.like(l[i].middle(), l[j].middle()); if (q > ASK + MORE * max(said[l[i].id] ?: 0, said[l[j].id] ?: 0) && pair(l[i].id, l[j].id) !in no) c += Triple(q, l[i].id, l[j].id) }; return c.sortedByDescending { it.first }.firstOrNull { !together(it.second, it.third) }?.let { it.second to it.third } }
    /** [from] goes into [into] */
    @Synchronized fun join(from: Long, into: Long) { open(); if (from == into) return; val f = who[from] ?: return; val t = who[into] ?: return; whole { for (i in t.sum.indices) t.sum[i] += f.sum[i]; t.n += f.n; t.add(FloatArray(FaceMath.LEN), 0); if (t.name.isEmpty()) t.name = f.name; keep(t); val d = writableDatabase; d.execSQL("DELETE FROM nots WHERE person=$from OR person=$into AND face IN (SELECT id FROM faces WHERE person=$from)"); d.execSQL("UPDATE faces SET person=$into WHERE person=$from"); for (o in ids("SELECT a+b-$from FROM apart WHERE a=$from OR b=$from")) if (o != into) { val (x, y) = pair(o, into); d.execSQL("INSERT OR IGNORE INTO apart VALUES($x,$y)") }; d.execSQL("DELETE FROM apart WHERE a=$from OR b=$from"); d.execSQL("UPDATE OR REPLACE byhand SET person=$into WHERE person=$from"); d.execSQL("DELETE FROM people WHERE id=$from"); who.remove(from) } }
    @Synchronized fun name(id: Long, t: String) { open(); val w = who[id] ?: return; w.name = t.trim(); keep(w) }
    @Synchronized fun hide(id: Long, on: Boolean) { open(); val w = who[id] ?: return; w.hidden = on; keep(w) }
    /** these pictures do not show this person: the faces look for somebody else and never come back */
    @Synchronized fun out(id: Long, uris: List<String>) { open(); whole { for (u in uris) { writableDatabase.execSQL("DELETE FROM byhand WHERE uri=? AND person=$id", arrayOf(u)); val l = ArrayList<Pair<Long, FloatArray>>(); readableDatabase.rawQuery("SELECT id,v FROM faces WHERE uri=? AND person=$id", arrayOf(u)).use { while (it.moveToNext()) l += it.getLong(0) to FaceMath.unpack(it.getBlob(1)) }
        for ((f, v) in l) { who[id]?.let { it.add(v, -1); keep(it) }; writableDatabase.execSQL("INSERT OR IGNORE INTO nots VALUES($f,$id)"); val not = ids("SELECT person FROM nots WHERE face=$f").toSet(); val used = ids("SELECT person FROM faces WHERE uri=?", u).toSet(); val w = best(v, used, not) ?: fresh(); w.add(v, 1); keep(w); writableDatabase.execSQL("UPDATE faces SET person=${w.id} WHERE id=$f") } }; tidy() } }
    /** the owner says that this person is in these pictures; the only face of a picture, when it had no name yet, goes to this person too, so the phone learns from it */
    @Synchronized fun into(id: Long, uris: List<String>) { open(); val w = who[id] ?: return; whole { for (u in uris) { writableDatabase.execSQL("INSERT OR IGNORE INTO byhand VALUES(?,$id)", arrayOf(u)); val l = ArrayList<Triple<Long, Long, FloatArray>>(); readableDatabase.rawQuery("SELECT id,person,v FROM faces WHERE uri=?", arrayOf(u)).use { while (it.moveToNext()) l += Triple(it.getLong(0), it.getLong(1), FaceMath.unpack(it.getBlob(2))) }
        val f = l.singleOrNull() ?: continue; val o = who[f.second]; if (f.second == id || o == null || o.name.isNotEmpty()) continue; o.add(f.third, -1); keep(o); w.add(f.third, 1); keep(w); writableDatabase.execSQL("DELETE FROM nots WHERE face=${f.first} AND person=$id"); writableDatabase.execSQL("UPDATE faces SET person=$id WHERE id=${f.first}") }; tidy() } }
    /** somebody whose face the phone never found; lives by its name */
    @Synchronized fun born(name: String): Long { open(); var id = 0L; whole { val w = fresh(); w.name = name.trim(); keep(w); id = w.id }; return id }
    @Synchronized fun byHand(): List<Pair<Long, String>> = readableDatabase.rawQuery("SELECT person,uri FROM byhand", null).use { val o = ArrayList<Pair<Long, String>>(); while (it.moveToNext()) o += it.getLong(0) to it.getString(1); o }
    class Shot(val id: Long, val uri: String, val at: RectF, val time: Long = 0) { val video get() = "/video/" in uri; val media = uri.substringAfterLast('/').toLongOrNull() ?: 0L }
    @Synchronized fun all(each: (Long, Shot, Float) -> Unit) { readableDatabase.rawQuery("SELECT person,id,uri,x,y,w,h,score,at FROM faces", null).use { while (it.moveToNext()) { val x = it.getFloat(3); val y = it.getFloat(4); each(it.getLong(0), Shot(it.getLong(1), it.getString(2), RectF(x, y, x + it.getFloat(5), y + it.getFloat(6)), it.getLong(8)), it.getFloat(7) * it.getFloat(5) * it.getFloat(6)) } } }
    /** everything another installation of the app knew comes in the place of the little that is here */
    @Synchronized fun takeBack(old: SQLiteDatabase) { val d = writableDatabase; d.beginTransaction(); try { for (t in listOf("pics", "faces", "people", "nots", "apart", "byhand")) { val q = try { old.rawQuery("SELECT * FROM $t", null) } catch (_: Exception) { null } ?: continue; d.execSQL("DELETE FROM $t"); q.use { while (it.moveToNext()) { val v = android.content.ContentValues(); for (k in 0 until it.columnCount) { val n = it.getColumnName(k); when (it.getType(k)) { android.database.Cursor.FIELD_TYPE_NULL -> v.putNull(n); android.database.Cursor.FIELD_TYPE_INTEGER -> v.put(n, it.getLong(k)); android.database.Cursor.FIELD_TYPE_FLOAT -> v.put(n, it.getDouble(k)); android.database.Cursor.FIELD_TYPE_BLOB -> v.put(n, it.getBlob(k)); else -> v.put(n, it.getString(k)) } }; d.insertWithOnConflict(t, null, v, SQLiteDatabase.CONFLICT_REPLACE) } } }; d.setTransactionSuccessful() } finally { d.endTransaction() }; ready = false; who.clear() }
    @Synchronized fun mark() = "${one("SELECT count(*) FROM pics")}-${one("SELECT count(*) FROM faces")}-${one("SELECT count(*) FROM people WHERE name<>''")}-${one("SELECT count(*) FROM byhand")}-${one("SELECT count(*) FROM apart")}"
    @Synchronized fun saved(work: (SQLiteDatabase) -> Unit) = work(writableDatabase)
    @Synchronized fun wipe() { whole { for (t in listOf("pics", "faces", "people", "nots", "apart", "byhand")) writableDatabase.execSQL("DELETE FROM $t") }; who.clear(); try { writableDatabase.execSQL("VACUUM") } catch (_: Exception) { } }
    companion object { /** on test pictures the same person gave 0.52 and more, two people 0.30 and less */ const val JOIN = 0.50f; const val SAME = 0.62f; const val ASK = 0.46f; const val MORE = 0.03f; /** the makers of the model call 0.363 the same person */ const val NEAR = 0.42f; const val CLEAR = 0.06f }
}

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

// ───────────── Pages ─────────────

class PeoplePage(private val a: MainActivity) : Screen {
    override val title = "People"; override val tag = "people"; private val box = vbox(a); override val view: View = scroll(a, box); private val state = Ui.card(a); private val ask = Ui.card(a); private val grid = vbox(a); private var all = false; private var on = false; private var seen = -1; private var most = 300
    private val line = Ui.label(a, "", 14f, Ui.text).apply { setLineSpacing(0f, 1.15f) }; private val go = Ui.button(a, "Look now", false) { now() }
    init { state.addView(line); state.addView(go, LinearLayout.LayoutParams(-2, -2).apply { topMargin = Ui.dp(a, 12) }); box.addView(state); box.addView(ask); box.addView(grid); ask.visibility = View.GONE }
    private val ear: () -> Unit = { if (seen != Lib.version) draw() }
    private val beat = object : Runnable { override fun run() { say(); if (on) PageClock.next(this, 1500) } }
    override fun start() { on = true; Lib.listen(ear); People.fresh(a); bg { People.left(a.applicationContext) }; draw(); PageClock.stop(beat); beat.run() }
    override fun stop() { on = false; Lib.unlisten(ear); PageClock.stop(beat) }
    override fun head(box: LinearLayout) { box.addView(NamedBtn(a, "sort", "Order") { sortSheet(a, People.ORDERS, People.order) { People.order = it; draw() } }); box.addView(NamedBtn(a, "dots", "More") { menu() }) }
    private fun now() { a.askPerms(android.Manifest.permission.POST_NOTIFICATIONS) { Indexer.facesFirst = true; a.startForegroundService(Intent(a, ScanService::class.java)); a.toast("It looks while Gallery is open. After that it goes on when the phone charges") } }
    private fun say() { val w = People.waiting; val s = Indexer.status; val busy = Indexer.running && s.isNotEmpty(); state.visibility = if (People.on && w <= 0 && !busy && People.list.isNotEmpty()) View.GONE else View.VISIBLE
        line.text = if (!People.on) "People is off. No faces are looked for." else if (busy) "$s. You can leave this page." else if (w > 0) "${n(w, "picture")} still to look at. It is done by itself while the phone charges, and nothing leaves the phone." else if (People.list.isEmpty()) "No faces found yet. New pictures are looked at while the phone charges, and nothing leaves the phone." else ""
        go.text = if (People.on) "Look now" else "Turn on"; go.visibility = if (busy || People.on && w <= 0) View.GONE else View.VISIBLE; go.setOnClickListener { if (People.on) now() else { People.on = true; bg { People.left(a.applicationContext) }; say() } } }
    private fun draw() { seen = Lib.version; grid.removeAllViews(); val z = People.ordered(People.shown(all), People.order); val l = z.take(most); val g = Ui.dp(a, 5); var row: LinearLayout? = null
        l.forEachIndexed { i, (p, k) -> if (i % 3 == 0) { row = LinearLayout(a); grid.addView(row, LinearLayout.LayoutParams(-1, -2)) }; row!!.addView(vbox(a).apply { gravity = Gravity.CENTER_HORIZONTAL; setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 8)); addView(People.round(a, p.face, 92)); addView(Ui.label(a, People.word(p), 13.5f, if (p.name.isEmpty()) Ui.accent else Ui.text, true).apply { gravity = Gravity.CENTER; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(0, Ui.dp(a, 8), 0, 0); if (p.name.isEmpty()) setOnClickListener { rename(a, p.id) } }); addView(Ui.label(a, "%,d".format(java.util.Locale.ENGLISH, k), 12f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 3), 0, 0) })
            contentDescription = "${p.name.ifEmpty { "Person without a name" }}, ${n(k, "picture")}"; isFocusable = true; Ui.pressable(this); setOnClickListener { a.open(p.name.ifEmpty { "Person" }, AlbumPage(a, People.key(p), p.name.ifEmpty { "Person" })) }; setOnLongClickListener { personMenu(a, p.id); true } }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(g, 0, g, 0) }) }
        row?.let { while (it.childCount < 3) it.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f).apply { setMargins(g, 0, g, 0) }) }
        if (z.size > most) grid.addView(flow(a).apply { setPadding(0, Ui.dp(a, 10), 0, 0); addView(Ui.chip(a, "Show ${n(z.size - most, "more person", "more people")}", false) { most += 300; draw() }) })
        val more = People.shown(true).size - People.shown(false).size; if (more > 0) grid.addView(flow(a).apply { setPadding(0, Ui.dp(a, 10), 0, 0); addView(Ui.chip(a, if (all) "Only those in $FEW pictures or more" else "Show ${n(more, "person", "people")} with fewer pictures", false) { all = !all; draw() }) })
        a.headline(title, if (l.isEmpty()) "" else n(z.size, "person", "people") + if (People.on && People.films > 0) ", ${n(People.films, "video")} wait for the charger" else ""); People.maybe(a) { same(it) } }
    private val FEW get() = People.FEW
    /** two that look alike: one tap makes them one, or keeps them two for good */
    private fun same(p: Pair<Long, Long>?) { ask.removeAllViews(); val x = p?.let { People.of(it.first) }; val y = p?.let { People.of(it.second) }; if (x == null || y == null) { ask.visibility = View.GONE; return }; ask.visibility = View.VISIBLE; ask.addView(Ui.title(a, if (x.name.isNotEmpty() || y.name.isNotEmpty()) "Is this also ${x.name.ifEmpty { y.name }}?" else "Is this the same person?"))
        ask.addView(hbox(a).apply { for (q in listOf(x, y)) addView(People.round(a, q.face, 84).apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(a, 12); setOnClickListener { a.open(q.name.ifEmpty { "Person" }, AlbumPage(a, People.key(q), q.name.ifEmpty { "Person" })) } }) })
        ask.addView(flow(a).apply { setPadding(0, Ui.dp(a, 12), 0, 0); addView(Ui.button(a, "Yes, the same") { ask.visibility = View.GONE; People.answered(x.id, y.id); val (from, into) = if (x.name.isEmpty() && y.name.isNotEmpty()) x to y else y to x; People.join(a, from.id, into.id) }); addView(Ui.button(a, "No, two people", false) { ask.visibility = View.GONE; People.different(a, x.id, y.id) }) }) }
    private fun menu() = Sheet(a, "People", "Faces are found and compared on this phone only.").apply { val h = People.list.filter { it.hidden }
        if (h.isNotEmpty()) row("restore", "Show hidden people", n(h.size, "person", "people")) { val s = Sheet(a, "Hidden people"); for (p in h) s.box.addView(hbox(a).apply { setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 6)); addView(People.round(a, p.face, 54)); addView(Ui.label(a, p.name.ifEmpty { "No name" }, 15f, Ui.text).apply { setPadding(Ui.dp(a, 12), 0, 0, 0) }, LinearLayout.LayoutParams(0, -2, 1f)); addView(Ui.chip(a, "Show", false) { s.close(); People.hide(a, p.id, false) }) }); s.show() }
        if (People.on) row("moon", "Turn off", "No more faces are looked for. Names stay") { People.on = false; say() }
        row("trash", "Delete everything about faces", "Names and groups go. No picture is touched", Ui.bad) { Sheet(a, "Delete all names and groups of People?", "Your pictures stay as they are. People is turned off too.").apply { buttons("Delete", true) { People.on = false; People.wipe(a); true } }.show() } }.show()
}

fun rename(a: MainActivity, id: Long, then: (String) -> Unit = {}) { val p = People.of(id) ?: return; Act.askName(a, if (p.name.isEmpty()) "Who is this?" else "Change the name", p.name, "Name", "Save") { t -> val o = People.list.firstOrNull { it.id != id && it.name.equals(t, true) }
        if (o == null) { People.name(a, id, t); then(t) } else Sheet(a, "$t is already there", "Is this the same $t? Then both become one.").apply { row("check", "Yes, the same person") { People.join(a, id, o.id); if (a.page is AlbumPage) a.pop() }; row("people", "No, somebody else with this name") { People.name(a, id, t); then(t) } }.show(); null } }

/** the owner chooses pictures of this person */
fun addTo(a: MainActivity, id: Long) { PickActivity.many = null; a.ask(Intent(a, PickActivity::class.java).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true).putExtra("inside", true)) { val p = PickActivity.many; PickActivity.many = null; if (!p.isNullOrEmpty()) { People.into(a, id, p); a.toast("${n(p.size, "picture")} added") } } }
/** who is in the chosen pictures: somebody known, or somebody new */
fun whoIs(a: MainActivity, l: List<Media>, end: () -> Unit) { if (!People.loaded) People.show(a); val s = Sheet(a, "Who is in ${if (l.size == 1) "this picture" else "these ${l.size} pictures"}?"); s.row("plus", "Somebody new") { Act.askName(a, "Who is this?", "", "Name", "Save") { t -> val o = People.list.firstOrNull { it.name.equals(t, true) }; if (o != null) People.into(a, o.id, l) else People.born(a, t, l); a.toast("Added to $t"); end(); null } }
    for ((q, k) in People.shown(true).take(200)) s.box.addView(hbox(a).apply { setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 6)); addView(People.round(a, q.face, 54)); addView(vbox(a).apply { setPadding(Ui.dp(a, 12), 0, 0, 0); addView(Ui.label(a, q.name.ifEmpty { "No name" }, 15f, Ui.text)); addView(Ui.label(a, n(k, "picture"), 12f, Ui.muted).apply { setPadding(0, Ui.dp(a, 3), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f)); isFocusable = true; Ui.pressable(this); setOnClickListener { s.close(); People.into(a, q.id, l); a.toast("Added" + if (q.name.isEmpty()) "" else " to ${q.name}"); end() } }); s.show() }

fun personMenu(a: MainActivity, id: Long) { val p = People.of(id) ?: return; val open = a.page is AlbumPage; fun again(t: String) { if (open) { a.pop(); mainHandler.postDelayed({ a.open(t, AlbumPage(a, "p:$id", t)) }, 250) } }
    Sheet(a, p.name.ifEmpty { "Person" }, n(p.ids.size, "picture")).apply { row("edit", if (p.name.isEmpty()) "Add a name" else "Change the name") { rename(a, id) { again(it) } }
        row("image", "Add pictures by hand", "Where the face was not found") { addTo(a, id) }
        row("clone", "Join with another", "When one person is here twice") { val s = Sheet(a, "Who is the same person?"); for ((q, k) in People.shown(true).filter { it.first.id != id }.take(120)) s.box.addView(hbox(a).apply { setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 6)); addView(People.round(a, q.face, 54)); addView(vbox(a).apply { setPadding(Ui.dp(a, 12), 0, 0, 0); addView(Ui.label(a, q.name.ifEmpty { "No name" }, 15f, Ui.text)); addView(Ui.label(a, n(k, "picture"), 12f, Ui.muted).apply { setPadding(0, Ui.dp(a, 3), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f)); isFocusable = true; Ui.pressable(this); setOnClickListener { s.close()
            Sheet(a, "Make them one person?", "This cannot be taken apart again in one step.").apply { buttons("Join") { val (from, into) = if (q.name.isEmpty() && p.name.isNotEmpty()) q.id to id else id to q.id; People.join(a, from, into); if (open && from == id) a.pop(); true } }.show() } }); s.show() }
        row("moon", "Hide this person", "The pictures stay everywhere else") { People.hide(a, id, true); if (open) a.pop() }
        row("info", "Somebody else in here?", "Select those pictures, More, Not this person") { } }.show() }
