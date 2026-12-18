package bd.shad.islam

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * Everything the app keeps: saved answers, history, recent searches and every answer you opened (to read
 * offline). It lives in the app's own storage, which Android keeps when the app is updated.
 */
object FatwaStore {
    private lateinit var dir: File
    private lateinit var answersDir: File
    private lateinit var prefs: SharedPreferences

    val saved = mutableStateListOf<FEntry>()
    val history = mutableStateListOf<FEntry>()
    val searches = mutableStateListOf<String>()

    var theme by mutableIntStateOf(0)
    var fontScale by mutableFloatStateOf(1f)
    var enabled by mutableStateOf(setOf<String>())

    fun init(ctx: Context) {
        if (::dir.isInitialized) return
        dir = File(ctx.filesDir, "fatwa").apply { mkdirs() }
        answersDir = File(dir, "answers").apply { mkdirs() }
        prefs = ctx.getSharedPreferences("fatwa", Context.MODE_PRIVATE)
        theme = prefs.getInt("theme", 0)
        fontScale = prefs.getFloat("font", 1f)
        enabled = prefs.getStringSet("sources", null)?.toSet() ?: FSources.ALL.filter { it.defaultOn }.map { it.id }.toSet()
        load()
    }

    fun changeTheme(v: Int) { theme = v; prefs.edit().putInt("theme", v).apply() }
    fun changeFont(v: Float) { fontScale = v.coerceIn(0.8f, 1.8f); prefs.edit().putFloat("font", fontScale).apply() }
    fun setSource(id: String, on: Boolean) {
        val n = if (on) enabled + id else enabled - id
        if (n.isEmpty()) return // keep at least one
        enabled = n; prefs.edit().putStringSet("sources", n).apply()
    }
    fun activeSources(): List<FSource> = FSources.ALL.filter { it.id in enabled }

    // ----- list file (saved, history, searches) -----

    private val listFile get() = File(dir, "lists.json")
    private val listBak get() = File(dir, "lists.json.bak")

    private fun load() {
        val txt = listOf(listFile, listBak).firstNotNullOfOrNull { f ->
            runCatching { f.readText().takeIf { it.isNotBlank() }?.also { JSONObject(it) } }.getOrNull()
        } ?: return
        val o = JSONObject(txt)
        saved.clear(); saved.addAll(entries(o.optJSONArray("saved")))
        history.clear(); history.addAll(entries(o.optJSONArray("history")))
        searches.clear()
        o.optJSONArray("searches")?.let { a -> for (i in 0 until a.length()) searches.add(a.getString(i)) }
    }

    private fun entries(a: JSONArray?): List<FEntry> {
        a ?: return emptyList()
        return (0 until a.length()).mapNotNull { i ->
            val e = a.optJSONObject(i) ?: return@mapNotNull null
            FEntry(e.optString("url"), e.optString("title"), e.optString("src"), e.optLong("time"))
        }.filter { it.url.isNotBlank() }
    }

    private fun json(list: List<FEntry>) = JSONArray().apply {
        list.forEach { put(JSONObject().put("url", it.url).put("title", it.title).put("src", it.sourceId).put("time", it.time)) }
    }

    @Synchronized
    private fun persist() {
        val o = JSONObject().put("v", 1)
            .put("saved", json(saved.toList())).put("history", json(history.toList()))
            .put("searches", JSONArray(searches.toList()))
        val tmp = File(dir, "lists.json.tmp")
        tmp.writeText(o.toString())
        if (listFile.exists()) listFile.copyTo(listBak, overwrite = true)
        if (!tmp.renameTo(listFile)) { listFile.writeText(o.toString()); tmp.delete() }
    }

    // ----- answers kept for reading offline -----

    private fun key(url: String): String {
        val d = MessageDigest.getInstance("SHA-1").digest(Parse.answerKey(url).toByteArray())
        return d.joinToString("") { "%02x".format(it) }
    }

    fun answer(url: String): FAnswer? {
        val f = File(answersDir, key(url) + ".json")
        if (!f.exists()) return null
        return runCatching {
            val o = JSONObject(f.readText())
            val p = o.getJSONArray("paras")
            FAnswer(o.getString("url"), o.getString("title"), (0 until p.length()).map { p.getString(it) }, o.optString("src"), o.optLong("at"))
        }.getOrNull()
    }

    fun keep(a: FAnswer) {
        val o = JSONObject().put("url", a.url).put("title", a.title).put("src", a.sourceId).put("at", a.fetchedAt)
            .put("paras", JSONArray(a.paras))
        val f = File(answersDir, key(a.url) + ".json")
        val tmp = File(answersDir, key(a.url) + ".tmp")
        tmp.writeText(o.toString())
        if (!tmp.renameTo(f)) { f.writeText(o.toString()); tmp.delete() }
    }

    fun hasOffline(url: String): Boolean = File(answersDir, key(url) + ".json").exists()

    fun opened(a: FAnswer) {
        keep(a)
        val k = Parse.answerKey(a.url)
        history.removeAll { Parse.answerKey(it.url) == k }
        history.add(0, FEntry(a.url, a.title, a.sourceId, System.currentTimeMillis()))
        // Saved entries take the newest title.
        val i = saved.indexOfFirst { Parse.answerKey(it.url) == k }
        if (i >= 0 && saved[i].title != a.title) saved[i] = saved[i].copy(title = a.title)
        persist()
    }

    fun isSaved(url: String): Boolean { val k = Parse.answerKey(url); return saved.any { Parse.answerKey(it.url) == k } }

    fun toggleSaved(a: FAnswer): Boolean {
        val k = Parse.answerKey(a.url)
        val on = if (saved.any { Parse.answerKey(it.url) == k }) { saved.removeAll { Parse.answerKey(it.url) == k }; false }
        else { keep(a); saved.add(0, FEntry(a.url, a.title, a.sourceId, System.currentTimeMillis())); true }
        persist(); return on
    }

    fun unsave(url: String) { val k = Parse.answerKey(url); saved.removeAll { Parse.answerKey(it.url) == k }; persist() }

    fun removeHistory(url: String) {
        val k = Parse.answerKey(url)
        history.removeAll { Parse.answerKey(it.url) == k }
        if (!isSaved(url)) File(answersDir, key(url) + ".json").delete()
        persist()
    }

    fun clearHistory() {
        history.toList().forEach { if (!isSaved(it.url)) File(answersDir, key(it.url) + ".json").delete() }
        history.clear(); searches.clear(); persist()
    }

    fun searched(q: String) {
        val t = q.trim(); if (t.isEmpty()) return
        searches.remove(t); searches.add(0, t)
        while (searches.size > 30) searches.removeAt(searches.size - 1)
        persist()
    }

    /** Looks through answers kept on this phone (works with no internet). */
    fun searchOffline(q: String): List<FEntry> {
        val words = q.trim().split(Regex("\\s+")).filter { it.length >= 2 }
        if (words.isEmpty()) return emptyList()
        val all = (saved + history).distinctBy { Parse.answerKey(it.url) }
        return all.filter { e ->
            val a = answer(e.url)
            val hay = (e.title + " " + (a?.paras?.joinToString(" ") ?: "")).lowercase()
            words.all { hay.contains(it.lowercase()) }
        }.take(20)
    }
}
