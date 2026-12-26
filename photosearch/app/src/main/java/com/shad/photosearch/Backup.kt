package com.shad.photosearch

import android.content.Context
import android.content.SharedPreferences
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.shad.syed.core.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * What the app has learned (the words in the pictures, the faces and names, the groups, the settings) also lies in a hidden folder of the phone.
 * It is written by itself, and taken back by itself when the app was removed and comes again, so nothing has to be read twice. The PIN is never in it.
 */
object Backup {
    var place: () -> File? = { if (Safe.allowed()) File(Safe.storage, ".Gallery Backup") else null }
    private val SMALL = listOf("paper.bin", "alike.bin", "recent.json", "power.json"); private val OUT = listOf("pin_", "lock_app", "near_id", "was_", "at_", "pg_", "fresh_", "bk_", "asked", "face_due", "go_look", "aw_last", "pw_try", "pw_done", "pw_uri", "mb_")
    private fun info(d: File) = try { JSONObject(File(d, "info.json").readText()) } catch (_: Exception) { null }
    private fun put(f: File, s: String) { val t = File(f.parentFile, f.name + ".new"); t.writeText(s); if (!t.renameTo(f)) error("not written") }
    private fun copy(a: File, b: File) { val t = File(b.parentFile, b.name + ".new"); a.copyTo(t, true); if (!t.renameTo(b)) error("not copied") }
    private fun snap(d: SQLiteDatabase, to: File) { val t = File(to.parentFile, to.name + ".new"); t.delete(); d.execSQL("VACUUM INTO '" + t.path.replace("'", "''") + "'"); if (t.length() == 0L || !t.renameTo(to)) error("not written") }

    /** while a long reading goes on: now and then */
    @JvmStatic fun during(c: Context) { if (System.currentTimeMillis() - Api.sp.getLong("bk_at", 0) > 3_600_000L) keep(c, 3000) }
    /** after each reading; the big files at most once a day, unless much is new or something was named or sorted by hand */
    @JvmStatic fun after(c: Context) = keep(c, 20)
    private fun keep(c: Context, much: Int) { try { val sp = Api.sp; val db = Db.get(c); val done = db.count("en<>0"); val d = place() ?: return; val old = info(d)
        // a new installation does not write over what an older one left, before that was taken back
        if (!sp.getBoolean("bk_seen", false)) { if (old != null && old.optInt("done") > done) return; sp.edit().putBoolean("bk_seen", true).apply() }
        val mark = "$done|${db.count("bn<>0")}|${db.count("code<>0")}|${People.mark(c)}"; val last = sp.getLong("bk_at", 0); val read = done + db.count("bn<>0"); val fresh = read - sp.getInt("bk_done", 0); val hand = People.mark(c).split("-").drop(2).joinToString("-"); if (done == 0) return
        if (!d.isDirectory && !d.mkdirs()) return; File(d, ".nomedia").createNewFile(); prefs(c, d)
        if (old != null && (mark == sp.getString("bk_mark", "") || System.currentTimeMillis() - last < 20 * 3_600_000L && fresh < maxOf(much, done / 50) && hand == sp.getString("bk_hand", hand))) return
        snap(db.writableDatabase, File(d, "index.db")); People.save(c) { snap(it, File(d, "faces.db")) }; for (n in SMALL) File(c.filesDir, n).let { if (it.isFile) copy(it, File(d, n)) }
        put(File(d, "info.json"), JSONObject().put("v", 1).put("done", done).put("at", System.currentTimeMillis()).toString()); sp.edit().putString("bk_mark", mark).putLong("bk_at", System.currentTimeMillis()).putInt("bk_done", read).putString("bk_hand", hand).apply()
        } catch (e: Throwable) { android.util.Log.w("SyedGallery", "backup", e) } }
    private fun prefs(c: Context, d: File) { val o = JSONObject(); for (n in listOf("mp", "scans")) o.put(n, JSONObject().apply { for ((k, v) in c.getSharedPreferences(n, 0).all) if (n != "mp" || OUT.none { k.startsWith(it) }) when (v) { is Boolean -> put(k, JSONArray().put("b").put(v)); is Int -> put(k, JSONArray().put("i").put(v)); is Long -> put(k, JSONArray().put("l").put(v)); is Float -> put(k, JSONArray().put("f").put(v.toDouble())); is String -> put(k, JSONArray().put("s").put(v)); is Set<*> -> put(k, JSONArray().put("t").put(JSONArray(v.map { it.toString() }))) } }); val s = o.toString(); val f = File(d, "settings.json"); if (!f.isFile || f.readText() != s) put(f, s) }
    private fun prefsBack(c: Context, d: File) { val o = JSONObject(File(d, "settings.json").readText()); for (n in o.keys()) { if (n != "mp" && n != "scans") continue; val e: SharedPreferences.Editor = c.getSharedPreferences(n, 0).edit(); val x = o.getJSONObject(n); for (k in x.keys()) { if (n == "mp" && OUT.any { k.startsWith(it) }) continue; val a = x.getJSONArray(k); when (a.getString(0)) { "b" -> e.putBoolean(k, a.getBoolean(1)); "i" -> e.putInt(k, a.getInt(1)); "l" -> e.putLong(k, a.getLong(1)); "f" -> e.putFloat(k, a.getDouble(1).toFloat()); "s" -> e.putString(k, a.getString(1)); "t" -> e.putStringSet(k, a.getJSONArray(1).let { l -> (0 until l.length()).map { l.getString(it) }.toSet() }) } }; e.apply() } }

    /** Before a reading: is there more in the hidden folder than here? True when something was taken back. */
    @JvmStatic fun back(c: Context): Boolean { val sp = Api.sp; if (sp.getBoolean("bk_seen", false)) return false; val d = place() ?: return false; val i = info(d); val db = Db.get(c); if (i == null || i.optInt("done") <= db.count("en<>0")) { sp.edit().putBoolean("bk_seen", true).apply(); return false }
        return try { var n = 0; open(c, File(d, "index.db")) { n = docs(db.writableDatabase, it) }; try { open(c, File(d, "faces.db")) { x -> People.takeBack(c, x) } } catch (e: Exception) { android.util.Log.w("SyedGallery", "faces back", e) }
            for (s in SMALL) { val f = File(d, s); val to = File(c.filesDir, s); if (f.isFile && !to.isFile) try { copy(f, to) } catch (_: Exception) { } }; try { prefsBack(c, d) } catch (e: Exception) { android.util.Log.w("SyedGallery", "settings back", e) }
            sp.edit().putBoolean("bk_seen", true).putInt("bk_done", n).apply(); c.getSharedPreferences("index", 0).edit().remove("stamp").apply()
            ui { android.widget.Toast.makeText(c, "Everything Gallery had read before is back: ${"%,d".format(java.util.Locale.ENGLISH, n)}", android.widget.Toast.LENGTH_LONG).show(); restyle(c); Lib.sort(); People.show(c) }; true
        } catch (e: Throwable) { android.util.Log.e("SyedGallery", "back", e); val k = sp.getInt("bk_try", 0) + 1; sp.edit().putInt("bk_try", k).putBoolean("bk_seen", k >= 3).apply(); false } }
    private fun open(c: Context, f: File, work: (SQLiteDatabase) -> Unit) { val t = File(c.cacheDir, "back-" + f.name); try { f.copyTo(t, true); SQLiteDatabase.openDatabase(t.path, null, SQLiteDatabase.OPEN_READONLY).use { work(it) } } finally { t.delete(); File(t.path + "-journal").delete() } }
    private val COLS = listOf("uri", "name", "folder", "mime", "mtime", "size", "text", "btext", "en", "bn", "seen", "tries", "gone", "deep", "page", "code")
    /** what was read comes to the pictures that are listed already, and the others come in as they were; the next listing finds them by address, or by name and size */
    fun docs(d: SQLiteDatabase, old: SQLiteDatabase): Int { var n = 0; val here = HashMap<String, Triple<Long, Long, Int>>(); val twins = HashMap<String, ArrayList<Long>>(); d.rawQuery("SELECT id,uri,name,size,en FROM docs", null).use { while (it.moveToNext()) { here[it.getString(1)] = Triple(it.getLong(0), it.getLong(3), it.getInt(4)); if (it.getInt(4) == 0) twins.getOrPut("${it.getLong(3)}|${it.getString(2)}") { ArrayList() } += it.getLong(0) } }
        d.beginTransaction(); try { old.rawQuery("SELECT " + COLS.joinToString(",") + " FROM docs", null).use { q -> val ins = d.compileStatement("INSERT OR IGNORE INTO docs(" + COLS.joinToString(",") + ") VALUES(" + COLS.joinToString(",") { "?" } + ")"); val up = d.compileStatement("UPDATE docs SET text=?, btext=?, en=?, bn=?, deep=?, page=?, code=? WHERE id=?")
                fun bind(s: android.database.sqlite.SQLiteStatement, at: Int, q: Cursor, k: Int) { when (q.getType(k)) { Cursor.FIELD_TYPE_NULL -> s.bindNull(at); Cursor.FIELD_TYPE_INTEGER -> s.bindLong(at, q.getLong(k)); else -> s.bindString(at, q.getString(k)) } }
                while (q.moveToNext()) { val u = q.getString(0); val size = q.getLong(5); val read = q.getInt(8) != 0; val x = here[u]; val to = if (!read) emptyList() else if (x != null && x.second == size) (if (x.third == 0) listOf(x.first) else emptyList()) else (twins["$size|${q.getString(1)}"] ?: emptyList<Long>())
                    if (read) n++; for (id in to) { up.clearBindings(); listOf(6, 7, 8, 9, 13, 14, 15).forEachIndexed { i, k -> bind(up, i + 1, q, k) }; up.bindLong(8, id); up.executeUpdateDelete() }
                    if (x == null && to.isEmpty()) { ins.clearBindings(); for (k in COLS.indices) bind(ins, k + 1, q, k); ins.executeInsert() } } }; d.setTransactionSuccessful() } finally { d.endTransaction() }; return n }
}
