package bd.shad.madrasa.data

import org.json.JSONArray
import org.json.JSONObject

/** Deleting puts the record, and everything that hangs on it, aside for 90 days, so it can be put back whole. */
object Trash {
    private data class Link(val table: String, val col: String, val parent: String, val cascade: Boolean)
    private var links: List<Link>? = null

    private fun links(db: Sql): List<Link> = links ?: db.query("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'") { it.str(0)!! }.flatMap { t ->
        db.query("PRAGMA foreign_key_list($t)") { r -> val m = r.names.withIndex().associate { it.value to r.str(it.index) }; Link(t, m["from"]!!, m["table"]!!, m["on_delete"] == "CASCADE") to m["on_delete"] }
            .filter { it.second == "CASCADE" || it.second == "SET NULL" }.map { it.first }
    }.also { links = it }

    /** Deletes one record. [what] is the word people see, like "Student". */
    fun remove(db: Sql, table: String, id: Long, what: String, title: String) = db.tx {
        val rows = JSONArray(); val relink = JSONArray()
        val seen = HashSet<Pair<String, Rec>>() // a payment line hangs on both its payment and its charge
        fun take(t: String, rs: List<Rec>) {
            for (r in rs) {
                if (!seen.add(t to r)) continue
                rows.put(JSONObject().put("t", t).put("f", JSONObject(r.f as Map<*, *>)))
                if (r.id == 0L) continue
                for (l in links(db).filter { it.parent == t }) {
                    if (l.cascade) take(l.table, db.recs("SELECT * FROM ${l.table} WHERE ${l.col}=?", r.id))
                    else if ("id" in db.columns(l.table)) db.recs("SELECT id FROM ${l.table} WHERE ${l.col}=?", r.id).forEach { x -> relink.put(JSONObject().put("t", l.table).put("c", l.col).put("id", x.id).put("p", r.id)) }
                }
            }
        }
        take(table, db.recs("SELECT * FROM $table WHERE id=?", id))
        if (rows.length() > 0) {
            db.insert("INSERT INTO trash(at,what,title,data) VALUES(?,?,?,?)", Fmt.today(), what, title, JSONObject().put("rows", rows).put("links", relink).toString())
            db.exec("DELETE FROM $table WHERE id=?", id)
        }
    }

    /** Puts a deleted record back with everything that was on it. */
    fun putBack(db: Sql, trashId: Long) = db.tx {
        val t = db.byId("trash", trashId) ?: return@tx
        val o = JSONObject(t["data"]); val rows = o.getJSONArray("rows"); val rel = o.getJSONArray("links")
        val waiting = (0 until rows.length()).map { rows.getJSONObject(it) }.toMutableList()
        // parents come first in the list, but a row may also point to something deleted later: those get another try
        var guard = 0
        while (waiting.isNotEmpty()) {
            val before = waiting.size
            waiting.removeAll { w -> runCatching { db.tx { insertRow(db, w.getString("t"), w.getJSONObject("f")) } }.isSuccess }
            if (waiting.size == before || guard++ > 20) error("Something this record belongs to is gone. Put that back first.")
        }
        for (i in 0 until rel.length()) { val l = rel.getJSONObject(i)
            db.exec("UPDATE ${l.getString("t")} SET ${l.getString("c")}=? WHERE id=? AND ${l.getString("c")} IS NULL", l.getLong("p"), l.getLong("id")) }
        db.exec("DELETE FROM trash WHERE id=?", trashId)
    }

    private fun insertRow(db: Sql, t: String, f: JSONObject) {
        val cols = db.columns(t); val keys = f.keys().asSequence().filter { it in cols }.toList()
        db.insert("INSERT INTO $t(" + keys.joinToString() + ") VALUES(" + keys.joinToString { "?" } + ")",
            *keys.map { k -> val v = f.getString(k); when { cols[k]!!.startsWith("INT") -> v.toLongOrNull(); cols[k]!!.startsWith("REAL") -> v.toDoubleOrNull(); else -> v } }.toTypedArray())
    }

    /** Empties what is older than 90 days; gives back photo files nothing uses any more. */
    fun tidy(db: Sql, photos: List<String>): List<String> {
        db.exec("DELETE FROM trash WHERE at<?", Fmt.plusDays(Fmt.today(), -90))
        val used = db.query("SELECT photo FROM student WHERE photo<>'' UNION SELECT photo FROM staff WHERE photo<>''") { it.str(0)!! }.toSet()
        val inTrash = db.query("SELECT data FROM trash") { it.str(0)!! }
        return photos.filter { p -> p !in used && inTrash.none { it.contains(p) } }
    }
}
