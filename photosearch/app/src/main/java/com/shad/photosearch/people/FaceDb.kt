package com.shad.photosearch

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.graphics.RectF
import com.shad.syed.core.*
import kotlin.math.max
import kotlin.math.min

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
