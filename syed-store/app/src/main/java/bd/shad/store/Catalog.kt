package bd.shad.store

import org.json.JSONArray
import org.json.JSONObject

/** One app the store knows about. [tag] is the start of its release tags, the build number follows it. */
data class CatalogApp(
    val id: String,
    val name: String,
    val pkg: String,
    val tag: String,
    val about: String = "",
    val group: String = GROUP_MAIN,
    val note: String = "",
    val discovered: Boolean = false
)

const val GROUP_MAIN = "main"
const val GROUP_OLDER = "older"
const val SELF_ID = "store"

data class Catalog(val apps: List<CatalogApp>, val ignore: List<String>)

/** The newest public build of one app, read from a GitHub release. */
data class Release(
    val build: Int,
    val tag: String,
    val apkUrl: String,
    val apkName: String,
    val size: Long,
    val publishedAt: String,
    val notes: String,
    val commit: String
)

data class StoreApp(val app: CatalogApp, val latest: Release?)

object CatalogParser {
    private val buildTag = Regex("^([a-z][a-z0-9]*)-build-(\\d+)$")

    fun parseCatalog(text: String): Catalog {
        val o = JSONObject(text)
        val arr = o.optJSONArray("apps") ?: JSONArray()
        val apps = ArrayList<CatalogApp>()
        for (i in 0 until arr.length()) {
            val a = arr.getJSONObject(i)
            val id = a.optString("id").trim()
            val pkg = a.optString("pkg").trim()
            val tag = a.optString("tag").trim()
            if (id.isEmpty() || pkg.isEmpty() || tag.isEmpty()) continue
            apps += CatalogApp(
                id = id, name = a.optString("name", id), pkg = pkg, tag = tag,
                about = a.optString("about"), group = a.optString("group", GROUP_MAIN), note = a.optString("note")
            )
        }
        val ign = o.optJSONArray("ignore") ?: JSONArray()
        return Catalog(apps, (0 until ign.length()).map { ign.getString(it) })
    }

    /** Turns pages of the GitHub releases list into the newest build of every app. Drafts and pre-releases are never used. */
    fun group(catalog: Catalog, pages: List<String>): List<StoreApp> {
        val best = LinkedHashMap<String, Release>()
        val found = LinkedHashMap<String, CatalogApp>()
        val byLongest = catalog.apps.sortedByDescending { it.tag.length }
        for (page in pages) {
            val arr = runCatching { JSONArray(page) }.getOrNull() ?: continue
            for (i in 0 until arr.length()) {
                val r = arr.optJSONObject(i) ?: continue
                if (r.optBoolean("draft") || r.optBoolean("prerelease")) continue
                val tag = r.optString("tag_name")
                if (tag.isEmpty() || catalog.ignore.any { tag.startsWith(it) }) continue
                var app: CatalogApp? = null
                var build: Int? = null
                for (c in byLongest) {
                    if (tag.startsWith(c.tag)) {
                        val n = tag.removePrefix(c.tag).toIntOrNull()
                        if (n != null) { app = c; build = n; break }
                    }
                }
                if (app == null) {
                    val m = buildTag.matchEntire(tag) ?: continue
                    val id = m.groupValues[1]
                    app = found[id] ?: CatalogApp(
                        id = id, name = "SYED " + prettyName(id), pkg = "bd.shad.$id", tag = "$id-build-",
                        about = "A new SYED app.", discovered = true
                    )
                    build = m.groupValues[2].toInt()
                }
                val apk = pickApk(r.optJSONArray("assets"), app.id) ?: continue
                val rel = Release(
                    build = build!!, tag = tag,
                    apkUrl = apk.optString("browser_download_url"), apkName = apk.optString("name"),
                    size = apk.optLong("size"), publishedAt = r.optString("published_at"),
                    notes = (r.optString("body").takeIf { it != "null" }?.trim().orEmpty())
                        .ifEmpty { r.optString("whats_new").trim() },
                    commit = r.optString("target_commitish")
                )
                if (rel.apkUrl.isEmpty()) continue
                if (app.discovered) found[app.id] = app
                val old = best[app.id]
                if (old == null || rel.build > old.build) best[app.id] = rel
            }
        }
        val out = ArrayList<StoreApp>()
        catalog.apps.forEach { out += StoreApp(it, best[it.id]) }
        found.values.forEach { out += StoreApp(it, best[it.id]) }
        return out
    }

    private fun pickApk(assets: JSONArray?, id: String): JSONObject? {
        if (assets == null) return null
        val apks = (0 until assets.length()).mapNotNull { assets.optJSONObject(it) }
            .filter { it.optString("name").endsWith(".apk", ignoreCase = true) && it.optString("state", "uploaded") == "uploaded" }
        if (apks.isEmpty()) return null
        return apks.firstOrNull { it.optString("name").contains(id, ignoreCase = true) } ?: apks.first()
    }

    fun prettyName(id: String): String = id.replaceFirstChar { it.uppercase() }
}

enum class Action { INSTALL, UPDATE, OPEN, NONE }

/** What the main button of an app should do, from what is on the phone and the newest build. */
fun actionFor(latest: Release?, installedCode: Long?): Action = when {
    installedCode == null && latest == null -> Action.NONE
    installedCode == null -> Action.INSTALL
    latest != null && latest.build > installedCode -> Action.UPDATE
    else -> Action.OPEN
}
