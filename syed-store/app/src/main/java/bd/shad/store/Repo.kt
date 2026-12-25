package bd.shad.store

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

const val LOG = "SyedStore"
private const val API = "https://api.github.com/repos/SyedMDShad/2025"
private const val INDEX_URL = "https://raw.githubusercontent.com/SyedMDShad/2025/store-index/index.json"
private const val CATALOG_URL = "https://raw.githubusercontent.com/SyedMDShad/2025/store/syed-store/app/src/main/assets/catalog.json"
// Second copies on another server, for networks where GitHub's file server is slow or blocked.
private const val INDEX_URL2 = "https://cdn.jsdelivr.net/gh/SyedMDShad/2025@store-index/index.json"
private const val CATALOG_URL2 = "https://cdn.jsdelivr.net/gh/SyedMDShad/2025@store/syed-store/app/src/main/assets/catalog.json"
// GitHub's public web pages (no per-network check limit): the newest releases, and the files of one release.
private const val WEB = "https://github.com/SyedMDShad/2025"

private const val OLD_LIST = "The list of apps could not be renewed, so this is the saved one. Apps that left the Store may still show. Try again in a while."

/** Settings and small saved values. Kept in the app's own storage, so they stay across updates. */
object Prefs {
    private lateinit var p: SharedPreferences
    fun init(ctx: Context) { p = ctx.getSharedPreferences("store", Context.MODE_PRIVATE) }
    var theme: Int
        get() = p.getInt("theme", 0)
        set(v) = p.edit().putInt("theme", v).apply()
    var autoCheck: Boolean
        get() = p.getBoolean("autoCheck", true)
        set(v) = p.edit().putBoolean("autoCheck", v).apply()
    var autoUpdate: Boolean
        get() = p.getBoolean("autoUpdate", true)
        set(v) = p.edit().putBoolean("autoUpdate", v).apply()
    /** App ids already seen, so a brand-new app can be announced once. */
    var knownIds: Set<String>
        get() = p.getStringSet("knownIds", null) ?: emptySet()
        set(v) = p.edit().putStringSet("knownIds", HashSet(v)).apply()
    var showOlder: Boolean
        get() = p.getBoolean("showOlder", true)
        set(v) = p.edit().putBoolean("showOlder", v).apply()
    /** 0 = newest build first, 1 = A to Z */
    var sort: Int
        get() = p.getInt("sort", 0).coerceIn(0, 1)
        set(v) = p.edit().putInt("sort", v).apply()
    var askedNotify: Boolean
        get() = p.getBoolean("askedNotify", false)
        set(v) = p.edit().putBoolean("askedNotify", v).apply()
    /** The build of the Store that ran last, to write its own updates into the history. */
    var lastBuild: Int
        get() = p.getInt("lastBuild", 0)
        set(v) = p.edit().putInt("lastBuild", v).apply()
    /** A build Android would not install without a tap. It is not tried quietly again, so nothing is downloaded twice. */
    fun needsTap(id: String): Int = p.getInt("tap_$id", 0)
    fun setNeedsTap(id: String, build: Int) = p.edit().putInt("tap_$id", build).apply()
    /** Starts of the screen that have not been seen to work yet. Written at once, because the next thing may be a crash. */
    var starts: Int
        get() = p.getInt("starts", 0)
        set(v) { p.edit().putInt("starts", v).commit() }
    var lastCheck: Long
        get() = p.getLong("lastCheck", 0)
        set(v) = p.edit().putLong("lastCheck", v).apply()
    var lastNotified: String
        get() = p.getString("lastNotified", "") ?: ""
        set(v) = p.edit().putString("lastNotified", v).apply()
    fun etag(key: String): String? = p.getString("etag_$key", null)
    fun setEtag(key: String, v: String?) = p.edit().putString("etag_$key", v).apply()
}

data class Installed(val code: Long, val name: String)

/** Every install the store did, kept forever on the phone. */
data class HistoryItem(val at: Long, val name: String, val version: String, val ok: Boolean, val note: String)

object History {
    private fun file(ctx: Context) = File(ctx.filesDir, "history.json")
    fun load(ctx: Context): List<HistoryItem> = runCatching {
        val a = JSONArray(file(ctx).readText())
        (0 until a.length()).map { val o = a.getJSONObject(it)
            HistoryItem(o.getLong("at"), o.getString("name"), o.optString("version"), o.optBoolean("ok"), o.optString("note")) }
    }.getOrDefault(emptyList())

    @Synchronized fun add(ctx: Context, item: HistoryItem) {
        val list = (listOf(item) + load(ctx)).take(500)
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("at", it.at).put("name", it.name).put("version", it.version).put("ok", it.ok).put("note", it.note)) }
        val f = file(ctx); val tmp = File(f.path + ".tmp")
        tmp.writeText(a.toString()); tmp.renameTo(f)
    }
}

class NetError(msg: String) : Exception(msg)

object Net {
    fun bytes(url: String): ByteArray {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 30000
        c.setRequestProperty("User-Agent", "SYED-Store-Android")
        try {
            if (c.responseCode != 200) throw NetError("The server answered ${c.responseCode}.")
            return c.inputStream.use { it.readBytes() }
        } finally { c.disconnect() }
    }

    class Resp(val code: Int, val body: String, val etag: String?)

    /** [get] with an end: a blocked server has several addresses, and waiting for each one takes two minutes. */
    fun quick(url: String, seconds: Long): Resp {
        val t = java.util.concurrent.FutureTask { get(url) }
        Thread(t).apply { isDaemon = true }.start()
        return try { t.get(seconds, java.util.concurrent.TimeUnit.SECONDS) }
        catch (e: java.util.concurrent.ExecutionException) { throw e.cause ?: e }
        catch (e: java.util.concurrent.TimeoutException) { throw NetError("No answer in $seconds seconds.") }
    }

    fun get(url: String, etag: String? = null): Resp {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 30000
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("User-Agent", "SYED-Store-Android")
        if (etag != null) c.setRequestProperty("If-None-Match", etag)
        try {
            val code = c.responseCode
            if (code == 304) return Resp(304, "", etag)
            if (code == 403 || code == 429) {
                if (c.getHeaderField("X-RateLimit-Remaining") == "0" || code == 429)
                    throw NetError("Too many checks from this network for now. This is the saved list. Try again in a while.")
            }
            if (code != 200) throw NetError("The server answered $code. Try again later.")
            return Resp(code, c.inputStream.bufferedReader().use { it.readText() }, c.getHeaderField("ETag"))
        } finally { c.disconnect() }
    }
}

/** The app list, what is installed, and loading it all from GitHub. */
object Repo {
    var apps by mutableStateOf<List<StoreApp>>(emptyList())
    val installed = mutableStateMapOf<String, Installed?>()
    var refreshing by mutableStateOf(false)
    var error by mutableStateOf("")
    private var notice = ""
    var checkedAt by mutableLongStateOf(0L)

    private lateinit var app: Context
    private var catalog: Catalog? = null

    fun init(ctx: Context) {
        app = ctx.applicationContext
        Prefs.init(app)
        checkedAt = Prefs.lastCheck
        catalog = loadCatalog(app)
        apps = CatalogParser.group(catalog!!, cachedPages(app) + cachedIndex(app))
        scanInstalled()
    }

    private fun cacheFile(ctx: Context, name: String) = File(ctx.filesDir, name)

    /** Writes beside the file and then swaps, so a stop in the middle never leaves half a file. */
    @Synchronized private fun save(ctx: Context, name: String, text: String) {
        val f = cacheFile(ctx, name); val tmp = File(f.path + ".tmp")
        tmp.writeText(text); tmp.renameTo(f)
    }

    private fun loadCatalog(ctx: Context): Catalog {
        val saved = cacheFile(ctx, "catalog.json")
        val builtIn = ctx.assets.open("catalog.json").bufferedReader().use { it.readText() }
        val base = CatalogParser.parseCatalog(builtIn)
        val remote = runCatching { CatalogParser.parseCatalog(saved.readText()) }.getOrNull() ?: return base
        if (remote.rev < base.rev) return base // the saved list is from before this version of the Store
        // The online list wins for apps it knows; apps only in the built-in list are kept too.
        val ids = remote.apps.map { it.id }.toSet()
        return Catalog(remote.apps + base.apps.filter { it.id !in ids }, (remote.ignore + base.ignore).distinct(), remote.rev)
    }

    private fun cachedPages(ctx: Context): List<String> = runCatching {
        val a = JSONArray(cacheFile(ctx, "releases.json").readText())
        (0 until a.length()).map { a.getString(it) }
    }.getOrDefault(emptyList())

    private fun cachedIndex(ctx: Context): List<String> =
        runCatching { listOf(cacheFile(ctx, "index.json").readText()) }.getOrDefault(emptyList())

    /** The store's own snapshot of all releases, kept on GitHub's file server, which has no per-network limit. */
    private fun fetchIndex(ctx: Context): String? = runCatching {
        val body = runCatching { Net.quick(INDEX_URL, 20).body.also { JSONArray(it) } }.getOrElse { Net.get(INDEX_URL2).body }
        JSONArray(body) // check it reads before saving
        save(ctx, "index.json", body)
        body
    }.onFailure { Log.i(LOG, "release index not read: ${it.message}") }.getOrNull()

    /**
     * The newest releases straight from GitHub's public releases page, so a build shows the moment it is published,
     * even when the GitHub API refuses this network. Returns them in the same shape as the API, or null if unreadable.
     */
    private fun recentFromWeb(cat: Catalog, known: List<String>): String? = runCatching {
        val have = HashSet<String>()
        for (page in known) runCatching { val a = JSONArray(page); for (i in 0 until a.length()) have += a.getJSONObject(i).optString("tag_name") }
        val feed = Net.get("$WEB/releases.atom").body
        val out = JSONArray()
        val entries = Regex("<entry>([\\s\\S]*?)</entry>").findAll(feed).map { it.groupValues[1] }.toList()
        for (en in entries.take(20)) {
            val tag = Regex("/releases/tag/([^\"<>/]+)\"").find(en)?.groupValues?.get(1)?.let { java.net.URLDecoder.decode(it, "UTF-8") } ?: continue
            if (tag in have || cat.ignore.any { tag.startsWith(it) }) continue
            if (cat.apps.none { tag.startsWith(it.tag) } && !Regex("^[a-z0-9]+-build-\\d+$").matches(tag)) continue
            val title = Regex("<title[^>]*>([^<]*)</title>").find(en)?.groupValues?.get(1) ?: "" // it holds the version, like "Gallery 1.3"
            val updated = Regex("<updated>([^<]+)</updated>").find(en)?.groupValues?.get(1) ?: ""
            val html = runCatching { Net.get("$WEB/releases/expanded_assets/$tag").body }.getOrNull() ?: continue
            val assets = JSONArray()
            val sums = Regex("value=\"(sha256:[0-9a-f]{64})\"").findAll(html).map { it.groupValues[1] }.toList()
            val links = Regex("href=\"/SyedMDShad/2025/releases/download/${Regex.escape(tag)}/([^\"]+\\.apk)\"").findAll(html).toList()
            for (m in links) {
                val name = m.groupValues[1]
                val after = html.substring(m.range.last, minOf(html.length, m.range.last + 1500))
                val size = Regex("([0-9.]+)\\s*(KB|MB|GB|Bytes)").find(after)?.let {
                    val v = it.groupValues[1].toDoubleOrNull() ?: 0.0
                    (v * when (it.groupValues[2]) { "GB" -> 1 shl 30; "MB" -> 1 shl 20; "KB" -> 1 shl 10; else -> 1 }).toLong()
                } ?: 0L
                assets.put(JSONObject().put("name", name).put("size", size).put("exact", false).put("state", "uploaded")
                    // With one file on the page there is no doubt which sum is its own.
                    .apply { if (sums.size == 1 && links.size == 1) put("digest", sums[0]) }
                    .put("browser_download_url", "$WEB/releases/download/$tag/$name"))
            }
            if (assets.length() == 0) continue
            out.put(JSONObject().put("tag_name", tag).put("name", title).put("draft", false).put("prerelease", false)
                .put("published_at", updated).put("body", "").put("target_commitish", "").put("assets", assets))
        }
        out.toString()
    }.onFailure { Log.i(LOG, "releases page not read: ${it.message}") }.getOrNull()

    private fun savePages(ctx: Context, pages: List<String>) {
        val a = JSONArray(); pages.forEach { a.put(it) }
        save(ctx, "releases.json", a.toString())
    }

    fun scanInstalled() {
        val pm = app.packageManager
        val all = apps.map { it.app.pkg }.toSet()
        all.forEach { pkg -> installed[pkg] = installedInfo(pm, pkg) }
        installed.keys.filter { it !in all }.forEach { installed.remove(it) }
    }

    @Suppress("DEPRECATION")
    fun installedInfo(pm: PackageManager, pkg: String): Installed? = try {
        val info = if (Build.VERSION.SDK_INT >= 33) pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0)) else pm.getPackageInfo(pkg, 0)
        Installed(info.longVersionCode, info.versionName ?: "")
    } catch (e: PackageManager.NameNotFoundException) { null }

    /**
     * Reads the online app list. The copy on the second server under the branch's name can be hours old, so the newest
     * change is asked by its own number first, and a list older than the one here is never saved.
     * True when the list is surely the newest one.
     */
    private fun fetchCatalog(ctx: Context): Boolean {
        val have = loadCatalog(ctx).rev
        val places = listOf<Pair<Boolean, () -> String>>(true to { CATALOG_URL }, true to { newestCopy() }, false to { CATALOG_URL2 })
        for ((sure, url) in places) runCatching {
            val body = Net.quick(url(), if (sure) 8 else 20).body
            val got = CatalogParser.parseCatalog(body) // check it reads before saving
            if (got.apps.isEmpty() || got.rev < have) error("an older list")
            save(ctx, "catalog.json", body)
            return sure
        }.onFailure { Log.i(LOG, "online app list not read: ${it.message}") }
        return false
    }

    /** The app list as of the newest change, on the second server. GitHub's web page tells the number of that change. */
    private fun newestCopy(): String {
        val sha = Regex("Commit/([0-9a-f]{40})").find(Net.quick("$WEB/commits/store.atom", 8).body)?.groupValues?.get(1) ?: error("no change found")
        return CATALOG_URL2.replace("@store/", "@$sha/")
    }

    /** Fetches the online app list and the releases. Blocking; call off the main thread. */
    fun fetch(ctx: Context): List<StoreApp> {
        val sure = fetchCatalog(ctx)
        val cat = loadCatalog(ctx)
        val old = cachedPages(ctx)
        val pages = ArrayList<String>()
        try {
            for (page in 1..5) {
                val key = "p$page"
                val r = Net.get("$API/releases?per_page=100&page=$page", Prefs.etag(key).takeIf { old.size >= page })
                val body = if (r.code == 304) old[page - 1] else r.body.also { Prefs.setEtag(key, r.etag) }
                pages += body
                if (JSONArray(body).length() < 100) break
            }
        } catch (e: Exception) {
            // GitHub's API allows 60 checks an hour per network without a sign-in, and a shared VPN address can use
            // them up. Fall back to the store's own release list so the apps still show and install.
            val idx = fetchIndex(ctx) ?: cachedIndex(ctx).firstOrNull()
            val recent = recentFromWeb(cat, listOfNotNull(idx) + old)
            if (idx == null && recent == null) throw e
            catalog = cat
            notice = if (!sure) OLD_LIST else if (recent != null) "" else
                "The network is busy, so this is the Store's saved list. The very newest versions may show a little later."
            Log.i(LOG, "releases ok: from the store index and the web page (${e.message})")
            return CatalogParser.group(cat, old + listOfNotNull(idx, recent))
        }
        savePages(ctx, pages)
        runCatching { cacheFile(ctx, "index.json").delete() }
        catalog = cat
        notice = if (sure) "" else OLD_LIST
        Log.i(LOG, "releases ok: ${pages.size} page(s)")
        return CatalogParser.group(cat, pages)
    }

    suspend fun refresh() {
        if (refreshing) return
        refreshing = true; error = ""
        val r = withContext(Dispatchers.IO) { runCatching { fetch(app) } }
        r.onSuccess { apps = it; checkedAt = System.currentTimeMillis(); Prefs.lastCheck = checkedAt; error = notice }
            .onFailure { error = if (it is NetError) it.message ?: "" else "No connection to the Store. Check the internet and try again."; Log.w(LOG, "refresh failed", it) }
        scanInstalled()
        refreshing = false
    }

    /** Only notes that were written for people; an old commit text once told of another app. */
    fun whatsNew(rel: Release): String = rel.notes

    fun visible(): List<StoreApp> = apps.filter { it.latest != null || installed[it.app.pkg] != null }
    fun action(a: StoreApp): Action = actionFor(a.latest, installed[a.app.pkg]?.code)
    fun updates(): List<StoreApp> = visible().filter { action(it) == Action.UPDATE }
}
