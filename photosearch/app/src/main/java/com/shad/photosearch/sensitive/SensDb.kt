package com.shad.photosearch

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** What was looked at and what was seen, in a file of its own. The numbers are kept and not the verdict, so another strictness needs no new scan. What the owner says always wins. */
class SensDb(c: Context, file: String = "sensitive.db") : SQLiteOpenHelper(c, file, null, 1) {
    init { setWriteAheadLoggingEnabled(true) }
    override fun onCreate(d: SQLiteDatabase) {
        // said: 0 nothing, -1 not sensitive, or the group the owner chose; home: the folder it was taken out of
        d.execSQL("CREATE TABLE pics(uri TEXT PRIMARY KEY, name TEXT, size INTEGER, gone INTEGER DEFAULT 0, at INTEGER DEFAULT 0, said INTEGER DEFAULT 0, home TEXT DEFAULT '')")
        d.execSQL("CREATE TABLE looks(uri TEXT, t INTEGER, s BLOB)"); d.execSQL("CREATE INDEX looks_uri ON looks(uri)") }
    override fun onUpgrade(d: SQLiteDatabase, a: Int, b: Int) {}
    private fun whole(work: (SQLiteDatabase) -> Unit) { val d = writableDatabase; d.beginTransaction(); try { work(d); d.setTransactionSuccessful() } finally { d.endTransaction() } }

    class Row(val uri: String, val at: Long, val said: Int, val home: String) { val looks = ArrayList<SensFinder.Look>() }
    /** everything in which something was seen, or about which the owner said something */
    @Synchronized fun rows(): List<Row> { val o = LinkedHashMap<String, Row>(); readableDatabase.rawQuery("SELECT p.uri,p.at,p.said,p.home,l.t,l.s FROM pics p LEFT JOIN looks l ON l.uri=p.uri WHERE p.gone=0 AND (p.said<>0 OR l.uri IS NOT NULL)", null).use { while (it.moveToNext()) { val u = it.getString(0); val r = o.getOrPut(u) { Row(u, it.getLong(1), it.getInt(2), it.getString(3) ?: "") }; if (!it.isNull(5)) r.looks += SensFinder.Look(it.getLong(4), FaceMath.unpack(it.getBlob(5))) } }; return o.values.toList() }

    /** Compares with what is on the phone and tells what still has to be looked at. A file that got a new address (moved, or back from Private) keeps what is known about it. */
    @Synchronized fun left(now: List<Media>, at: Long = System.currentTimeMillis() / 1000): List<Media> { class Was(val name: String, val size: Long, val gone: Long); val old = HashMap<String, Was>(); readableDatabase.rawQuery("SELECT uri,name,size,gone FROM pics", null).use { while (it.moveToNext()) old[it.getString(0)] = Was(it.getString(1) ?: "", it.getLong(2), it.getLong(3)) }
        val here = HashSet<String>(now.size * 2); for (m in now) here += m.uri.toString(); val lost = HashMap<String, String>(); for ((u, x) in old) if (u !in here && x.size > 0) lost["${x.size}|${x.name}"] = u; val todo = ArrayList<Media>()
        whole { d -> for (m in now) { val u = m.uri.toString(); val x = old[u]; if (x != null && x.size == m.size) { if (x.gone != 0L) d.execSQL("UPDATE pics SET gone=0 WHERE uri=?", arrayOf(u)); if (x.name != m.name) d.execSQL("UPDATE pics SET name=? WHERE uri=?", arrayOf(m.name, u)); continue }
                val was = if (x == null) lost.remove("${m.size}|${m.name}") else null; if (was != null) { d.execSQL("UPDATE pics SET uri=?, gone=0 WHERE uri=?", arrayOf(u, was)); d.execSQL("UPDATE looks SET uri=? WHERE uri=?", arrayOf(u, was)); old.remove(was) } else todo += m }
            // an empty list means that the phone did not answer, not that everything is gone
            if (now.isNotEmpty()) for ((u, x) in old) if (u !in here) { if (x.gone == 0L) d.execSQL("UPDATE pics SET gone=$at WHERE uri=?", arrayOf(u)) else if (at - x.gone > 60L * 86400) { d.execSQL("DELETE FROM looks WHERE uri=?", arrayOf(u)); d.execSQL("DELETE FROM pics WHERE uri=?", arrayOf(u)) } } }
        return todo }
    internal fun saved(work: (SQLiteDatabase) -> Unit) = whole(work)
    /** written before the look, so a file that brings the app down is not tried again */
    @Synchronized fun begin(m: Media, at: Long = System.currentTimeMillis()) = whole { d -> val u = m.uri.toString(); d.execSQL("DELETE FROM looks WHERE uri=?", arrayOf(u)); d.execSQL("INSERT OR REPLACE INTO pics(uri,name,size,at) VALUES(?,?,?,?)", arrayOf<Any>(u, m.name, m.size, at)) }
    /** the look was broken off: another time */
    @Synchronized fun undo(m: Media) = writableDatabase.execSQL("DELETE FROM pics WHERE uri=?", arrayOf(m.uri.toString()))
    @Synchronized fun put(m: Media, l: List<SensFinder.Look>) { if (l.isNotEmpty()) whole { d -> for (x in l) d.execSQL("INSERT INTO looks(uri,t,s) VALUES(?,?,?)", arrayOf<Any>(m.uri.toString(), x.at, FaceMath.pack(x.s))) } }
    @Synchronized fun say(l: List<Media>, what: Int) = whole { d -> for (m in l) d.execSQL("UPDATE pics SET said=$what WHERE uri=?", arrayOf(m.uri.toString())) }
    @Synchronized fun home(l: List<Media>) = whole { d -> for (m in l) d.execSQL("UPDATE pics SET home=? WHERE uri=?", arrayOf(java.io.File(m.path).parent ?: "", m.uri.toString())) }
}
