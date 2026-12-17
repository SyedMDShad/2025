package bd.shad.browser

import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Settings. Kept in the app's own storage, so they stay through every update. */
class Prefs(ctx: Context) {
    private val p: SharedPreferences = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var engine by mutableIntStateOf(p.getInt("engine", 0))
    var themeMode by mutableIntStateOf(p.getInt("themeMode", 0))
    var darkPages by mutableStateOf(p.getBoolean("darkPages", true))
    var adblock by mutableStateOf(p.getBoolean("adblock", true))
    var popups by mutableStateOf(p.getBoolean("blockPopups", true))
    var thirdParty by mutableStateOf(p.getBoolean("thirdPartyCookies", true))
    var suggest by mutableStateOf(p.getBoolean("suggest", true))
    var textZoom by mutableIntStateOf(p.getInt("textZoom", 100))
    var savePasswords by mutableStateOf(p.getBoolean("savePasswords", true))
    var askDownload by mutableStateOf(p.getBoolean("askDownload", true))
    var totalBlocked by mutableLongStateOf(p.getLong("totalBlocked", 0L))
    var filtersUpdated by mutableLongStateOf(p.getLong("filtersUpdated", 0L))
    var bgPlay by mutableStateOf(p.getBoolean("bgPlay", true))
    var autoPip by mutableStateOf(p.getBoolean("autoPip", true))
    val askedNotify: Boolean get() = p.getBoolean("askedNotify", false)
    fun saveAskedNotify() { set("askedNotify", true) }

    fun set(key: String, v: Any) {
        p.edit().apply {
            when (v) {
                is Boolean -> putBoolean(key, v); is Int -> putInt(key, v); is Long -> putLong(key, v); is String -> putString(key, v)
            }
        }.apply()
    }

    fun saveEngine(v: Int) { engine = v; set("engine", v) }
    fun saveTheme(v: Int) { themeMode = v; set("themeMode", v) }
    fun saveDarkPages(v: Boolean) { darkPages = v; set("darkPages", v) }
    fun saveAdblock(v: Boolean) { adblock = v; set("adblock", v) }
    fun savePopups(v: Boolean) { popups = v; set("blockPopups", v) }
    fun saveThirdParty(v: Boolean) { thirdParty = v; set("thirdPartyCookies", v) }
    fun saveSuggest(v: Boolean) { suggest = v; set("suggest", v) }
    fun saveTextZoom(v: Int) { textZoom = v; set("textZoom", v) }
    fun saveSavePasswords(v: Boolean) { savePasswords = v; set("savePasswords", v) }
    fun saveAskDownload(v: Boolean) { askDownload = v; set("askDownload", v) }
    fun saveFiltersUpdated(v: Long) { filtersUpdated = v; set("filtersUpdated", v) }
    fun saveBgPlay(v: Boolean) { bgPlay = v; set("bgPlay", v) }
    fun saveAutoPip(v: Boolean) { autoPip = v; set("autoPip", v) }
    fun addBlocked(n: Int) { totalBlocked += n; set("totalBlocked", totalBlocked) }

    var session: String
        get() = p.getString("session", "") ?: ""
        set(v) { p.edit().putString("session", v).apply() }

    companion object {
        val ENGINES = listOf("Google", "DuckDuckGo", "Bing", "Brave")
    }

    fun searchUrl(q: String): String {
        val e = java.net.URLEncoder.encode(q, "UTF-8")
        return when (engine) {
            1 -> "https://duckduckgo.com/?q=$e"
            2 -> "https://www.bing.com/search?q=$e"
            3 -> "https://search.brave.com/search?q=$e"
            else -> "https://www.google.com/search?q=$e"
        }
    }
}

data class Bookmark(val id: Long, val url: String, val title: String)
data class Visit(val id: Long, val url: String, val title: String, val time: Long)
data class Login(val id: Long, val host: String, val user: String, val secret: ByteArray, val time: Long)
data class Dl(val id: Long, val dmId: Long, val name: String, val url: String, val uri: String, val mime: String, val size: Long, val time: Long,
              val done: Long = 0, val state: Int = 1)

/**
 * Bookmarks, history, saved logins and downloads in one small database on the phone.
 * New versions only ever ADD tables or columns (onUpgrade never drops anything), so nothing is lost on update.
 */
class Db private constructor(ctx: Context) : SQLiteOpenHelper(ctx, "browser.db", null, 2) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE bookmarks(id INTEGER PRIMARY KEY AUTOINCREMENT, url TEXT NOT NULL, title TEXT NOT NULL, created INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE history(id INTEGER PRIMARY KEY AUTOINCREMENT, url TEXT NOT NULL UNIQUE, title TEXT NOT NULL, visited INTEGER NOT NULL, visits INTEGER NOT NULL DEFAULT 1)")
        db.execSQL("CREATE INDEX history_time ON history(visited)")
        db.execSQL("CREATE TABLE logins(id INTEGER PRIMARY KEY AUTOINCREMENT, host TEXT NOT NULL, user TEXT NOT NULL, secret BLOB NOT NULL, created INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE never_save(host TEXT PRIMARY KEY)")
        db.execSQL("CREATE TABLE allow_ads(host TEXT PRIMARY KEY)")
        db.execSQL("CREATE TABLE downloads(id INTEGER PRIMARY KEY AUTOINCREMENT, dm_id INTEGER NOT NULL, name TEXT NOT NULL, url TEXT NOT NULL, uri TEXT NOT NULL, mime TEXT NOT NULL, size INTEGER NOT NULL, created INTEGER NOT NULL)")
        addV2(db)
    }

    /** Version 2: the app's own downloader keeps how far each file got, so it can pause and resume. */
    private fun addV2(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE downloads ADD COLUMN done INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE downloads ADD COLUMN state INTEGER NOT NULL DEFAULT 1")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // only add, never drop
        if (oldVersion < 2) addV2(db)
    }

    // ---------- bookmarks
    fun bookmarks(q: String = ""): List<Bookmark> {
        val out = ArrayList<Bookmark>()
        readableDatabase.rawQuery(
            "SELECT id,url,title FROM bookmarks WHERE url LIKE ? OR title LIKE ? ORDER BY created DESC",
            arrayOf("%$q%", "%$q%")
        ).use { c -> while (c.moveToNext()) out += Bookmark(c.getLong(0), c.getString(1), c.getString(2)) }
        return out
    }
    fun bookmarkId(url: String): Long? =
        readableDatabase.rawQuery("SELECT id FROM bookmarks WHERE url=? LIMIT 1", arrayOf(url)).use { if (it.moveToFirst()) it.getLong(0) else null }
    fun addBookmark(url: String, title: String) {
        if (bookmarkId(url) != null) return
        writableDatabase.insert("bookmarks", null, ContentValues().apply {
            put("url", url); put("title", title.ifBlank { url }); put("created", System.currentTimeMillis())
        })
    }
    fun updateBookmark(id: Long, url: String, title: String) {
        writableDatabase.update("bookmarks", ContentValues().apply { put("url", url); put("title", title.ifBlank { url }) }, "id=?", arrayOf("$id"))
    }
    fun deleteBookmark(id: Long) { writableDatabase.delete("bookmarks", "id=?", arrayOf("$id")) }

    // ---------- history
    fun addVisit(url: String, title: String) {
        val now = System.currentTimeMillis()
        val db = writableDatabase
        val n = db.update("history", ContentValues().apply { put("title", title.ifBlank { url }); put("visited", now) }, "url=?", arrayOf(url))
        if (n == 0) db.insert("history", null, ContentValues().apply {
            put("url", url); put("title", title.ifBlank { url }); put("visited", now); put("visits", 1)
        }) else db.execSQL("UPDATE history SET visits=visits+1 WHERE url=?", arrayOf(url))
    }
    fun setTitle(url: String, title: String) {
        if (title.isBlank()) return
        writableDatabase.update("history", ContentValues().apply { put("title", title) }, "url=?", arrayOf(url))
    }
    fun history(q: String = "", limit: Int = 500): List<Visit> {
        val out = ArrayList<Visit>()
        readableDatabase.rawQuery(
            "SELECT id,url,title,visited FROM history WHERE url LIKE ? OR title LIKE ? ORDER BY visited DESC LIMIT $limit",
            arrayOf("%$q%", "%$q%")
        ).use { c -> while (c.moveToNext()) out += Visit(c.getLong(0), c.getString(1), c.getString(2), c.getLong(3)) }
        return out
    }
    /** Places the address bar suggests while you type: bookmarks first, then the most visited pages. */
    fun suggest(q: String): List<Bookmark> {
        if (q.isBlank()) return emptyList()
        val out = LinkedHashMap<String, Bookmark>()
        bookmarks(q).take(3).forEach { out[it.url] = it }
        readableDatabase.rawQuery(
            "SELECT id,url,title FROM history WHERE url LIKE ? OR title LIKE ? ORDER BY visits DESC, visited DESC LIMIT 6",
            arrayOf("%$q%", "%$q%")
        ).use { c -> while (c.moveToNext()) { val u = c.getString(1); if (u !in out) out[u] = Bookmark(c.getLong(0), u, c.getString(2)) } }
        return out.values.take(6)
    }
    fun topSites(n: Int): List<Bookmark> {
        val out = ArrayList<Bookmark>()
        readableDatabase.rawQuery("SELECT id,url,title FROM history ORDER BY visits DESC, visited DESC LIMIT $n", null)
            .use { c -> while (c.moveToNext()) out += Bookmark(c.getLong(0), c.getString(1), c.getString(2)) }
        return out
    }
    fun historyCount(): Long = readableDatabase.rawQuery("SELECT COUNT(*) FROM history", null).use { it.moveToFirst(); it.getLong(0) }
    fun deleteVisit(id: Long) { writableDatabase.delete("history", "id=?", arrayOf("$id")) }
    fun clearHistory() { writableDatabase.delete("history", null, null) }

    // ---------- logins (password is encrypted by Vault before it gets here)
    fun logins(host: String? = null): List<Login> {
        val out = ArrayList<Login>()
        val (w, a) = if (host == null) "" to emptyArray<String>() else "WHERE host=?" to arrayOf(host)
        readableDatabase.rawQuery("SELECT id,host,user,secret,created FROM logins $w ORDER BY host, user", a)
            .use { c -> while (c.moveToNext()) out += Login(c.getLong(0), c.getString(1), c.getString(2), c.getBlob(3), c.getLong(4)) }
        return out
    }
    fun hasLogins(host: String): Boolean =
        readableDatabase.rawQuery("SELECT 1 FROM logins WHERE host=? LIMIT 1", arrayOf(host)).use { it.moveToFirst() }
    fun saveLogin(host: String, user: String, secret: ByteArray) {
        val db = writableDatabase
        val v = ContentValues().apply { put("host", host); put("user", user); put("secret", secret); put("created", System.currentTimeMillis()) }
        if (db.update("logins", v, "host=? AND user=?", arrayOf(host, user)) == 0) db.insert("logins", null, v)
    }
    fun updateLogin(id: Long, user: String, secret: ByteArray) {
        writableDatabase.update("logins", ContentValues().apply { put("user", user); put("secret", secret) }, "id=?", arrayOf("$id"))
    }
    fun deleteLogin(id: Long) { writableDatabase.delete("logins", "id=?", arrayOf("$id")) }
    fun neverSave(host: String): Boolean = readableDatabase.rawQuery("SELECT 1 FROM never_save WHERE host=?", arrayOf(host)).use { it.moveToFirst() }
    fun addNeverSave(host: String) { writableDatabase.insertWithOnConflict("never_save", null, ContentValues().apply { put("host", host) }, SQLiteDatabase.CONFLICT_IGNORE) }
    fun removeNeverSave(host: String) { writableDatabase.delete("never_save", "host=?", arrayOf(host)) }
    fun neverSaveList(): List<String> = readableDatabase.rawQuery("SELECT host FROM never_save ORDER BY host", null)
        .use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }

    // ---------- ad block allow list (sites where you turned blocking off)
    fun allowedSites(): Set<String> = readableDatabase.rawQuery("SELECT host FROM allow_ads", null)
        .use { c -> buildSet { while (c.moveToNext()) add(c.getString(0)) } }
    fun setAllowed(host: String, allowed: Boolean) {
        if (allowed) writableDatabase.insertWithOnConflict("allow_ads", null, ContentValues().apply { put("host", host) }, SQLiteDatabase.CONFLICT_IGNORE)
        else writableDatabase.delete("allow_ads", "host=?", arrayOf(host))
    }

    // ---------- downloads
    fun addDownload(dmId: Long, name: String, url: String, uri: String, mime: String, size: Long): Long =
        writableDatabase.insert("downloads", null, ContentValues().apply {
            put("dm_id", dmId); put("name", name); put("url", url); put("uri", uri); put("mime", mime); put("size", size)
            put("created", System.currentTimeMillis())
        })
    fun downloads(): List<Dl> {
        val out = ArrayList<Dl>()
        readableDatabase.rawQuery("SELECT id,dm_id,name,url,uri,mime,size,created,done,state FROM downloads ORDER BY created DESC", null).use { c ->
            while (c.moveToNext()) out += Dl(c.getLong(0), c.getLong(1), c.getString(2), c.getString(3), c.getString(4), c.getString(5), c.getLong(6), c.getLong(7),
                c.getLong(8), c.getInt(9))
        }
        return out
    }
    fun download(id: Long): Dl? = downloads().firstOrNull { it.id == id }
    fun setDownload(id: Long, done: Long, size: Long, state: Int, name: String? = null) {
        writableDatabase.update("downloads", ContentValues().apply {
            put("done", done); put("size", size); put("state", state); if (name != null) put("name", name)
        }, "id=?", arrayOf("$id"))
    }
    fun deleteDownload(id: Long) { writableDatabase.delete("downloads", "id=?", arrayOf("$id")) }

    companion object {
        @Volatile private var inst: Db? = null
        fun get(ctx: Context): Db = inst ?: synchronized(this) { inst ?: Db(ctx.applicationContext).also { inst = it } }
    }
}
