package bd.shad.pdf

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

const val TAG = "SyedPdf"

/** One PDF in the library. The file itself lives at files/docs/<id>.pdf. */
data class Doc(
    val id: String,
    val name: String,
    val created: Long,
    val modified: Long,
    val pages: Int,
    val size: Long,
    val locked: Boolean,
    val text: String = "",        // words read from the pages (for search)
    val deletedAt: Long = 0L      // in Recently deleted when > 0
) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("created", created)
        .put("modified", modified).put("pages", pages).put("size", size).put("locked", locked)
        .put("text", text).put("deletedAt", deletedAt)

    companion object {
        fun from(o: JSONObject) = Doc(
            o.getString("id"), o.optString("name", "Document"), o.optLong("created"), o.optLong("modified"),
            o.optInt("pages"), o.optLong("size"), o.optBoolean("locked"), o.optString("text"), o.optLong("deletedAt")
        )
    }
}

/**
 * Keeps every document forever: the list is saved after each change (written to a new file first, then
 * swapped in, with a backup copy), and documents live in the app's own private storage, which Android
 * keeps across updates.
 */
class Store private constructor(private val ctx: Context) {
    val docsDir = File(ctx.filesDir, "docs").apply { mkdirs() }
    val signDir = File(ctx.filesDir, "signatures").apply { mkdirs() }
    private val indexFile = File(ctx.filesDir, "library.json")
    private val backupFile = File(ctx.filesDir, "library.bak.json")
    private val prefs: SharedPreferences = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _docs = MutableStateFlow<List<Doc>>(emptyList())
    val docs: StateFlow<List<Doc>> = _docs

    init { load() }

    // ---------- settings
    var smartScanner: Boolean
        get() = prefs.getBoolean("smartScanner", true)
        set(v) = prefs.edit().putBoolean("smartScanner", v).apply()
    var pageSize: String // A4, Letter, Fit
        get() = prefs.getString("pageSize", "A4") ?: "A4"
        set(v) = prefs.edit().putString("pageSize", v).apply()
    var quality: String // High, Standard
        get() = prefs.getString("quality", "High") ?: "High"
        set(v) = prefs.edit().putString("quality", v).apply()
    var ocrLang: String // ben+eng, eng
        get() = prefs.getString("ocrLang", "ben+eng") ?: "ben+eng"
        set(v) = prefs.edit().putString("ocrLang", v).apply()
    var defaultFilter: String
        get() = prefs.getString("defaultFilter", Filter.ENHANCE.name) ?: Filter.ENHANCE.name
        set(v) = prefs.edit().putString("defaultFilter", v).apply()
    var sort: String // new, name, size
        get() = prefs.getString("sort", "new") ?: "new"
        set(v) = prefs.edit().putString("sort", v).apply()

    // ---------- library
    @Synchronized
    private fun load() {
        val list = readIndex(indexFile) ?: readIndex(backupFile) ?: emptyList()
        // Any PDF file that is on disk but missing from the list is added back, so nothing is ever lost.
        val known = list.map { it.id }.toHashSet()
        val found = docsDir.listFiles { f -> f.name.endsWith(".pdf") && f.nameWithoutExtension !in known }.orEmpty().map { f ->
            Doc(f.nameWithoutExtension, "Recovered " + stamp(f.lastModified()), f.lastModified(), f.lastModified(),
                Pdf.pageCountSafe(f), f.length(), Pdf.isEncrypted(f))
        }
        val all = (list.filter { fileOf(it).exists() } + found)
        _docs.value = all
        if (found.isNotEmpty()) save()
    }

    private fun readIndex(f: File): List<Doc>? = try {
        if (!f.exists()) null else {
            val arr = JSONObject(f.readText()).getJSONArray("docs")
            (0 until arr.length()).map { Doc.from(arr.getJSONObject(it)) }
        }
    } catch (e: Exception) { Log.w(TAG, "index read failed: ${f.name}", e); null }

    @Synchronized
    private fun save() {
        val json = JSONObject().put("version", 1).put("docs", JSONArray().apply { _docs.value.forEach { put(it.toJson()) } }).toString()
        val tmp = File(ctx.filesDir, "library.tmp")
        tmp.writeText(json)
        if (indexFile.exists()) indexFile.copyTo(backupFile, overwrite = true)
        if (!tmp.renameTo(indexFile)) { indexFile.writeText(json); tmp.delete() }
    }

    fun fileOf(d: Doc) = File(docsDir, d.id + ".pdf")
    fun fileOf(id: String) = File(docsDir, "$id.pdf")
    fun get(id: String): Doc? = _docs.value.firstOrNull { it.id == id }

    fun newFile(): Pair<String, File> {
        val id = UUID.randomUUID().toString().replace("-", "").take(16)
        return id to File(docsDir, "$id.pdf")
    }

    /** Adds a finished PDF file (already inside docsDir) to the library. */
    @Synchronized
    fun add(id: String, name: String, text: String = "", pages: Int? = null): Doc {
        val f = fileOf(id)
        val now = System.currentTimeMillis()
        val count = Pdf.pageCountSafe(f).takeIf { it > 0 } ?: pages ?: 0
        val d = Doc(id, uniqueName(cleanName(name)), now, now, count, f.length(), Pdf.isEncrypted(f), text)
        _docs.value = listOf(d) + _docs.value
        save()
        return d
    }

    /** The file of this document was changed in place. */
    @Synchronized
    fun touched(id: String, text: String? = null) {
        _docs.value = _docs.value.map {
            if (it.id != id) it else {
                val f = fileOf(id)
                it.copy(modified = System.currentTimeMillis(), pages = Pdf.pageCountSafe(f).takeIf { n -> n > 0 } ?: it.pages, size = f.length(),
                    locked = Pdf.isEncrypted(f), text = text ?: it.text)
            }
        }
        save()
    }

    @Synchronized
    fun rename(id: String, name: String) {
        val n = cleanName(name); if (n.isBlank()) return
        _docs.value = _docs.value.map { if (it.id == id) it.copy(name = uniqueName(n, id), modified = System.currentTimeMillis()) else it }
        save()
    }

    @Synchronized
    fun setText(id: String, text: String) {
        _docs.value = _docs.value.map { if (it.id == id) it.copy(text = text) else it }
        save()
    }

    @Synchronized
    fun trash(id: String) {
        _docs.value = _docs.value.map { if (it.id == id) it.copy(deletedAt = System.currentTimeMillis()) else it }
        save()
    }

    @Synchronized
    fun restore(id: String) {
        _docs.value = _docs.value.map { if (it.id == id) it.copy(deletedAt = 0L) else it }
        save()
    }

    @Synchronized
    fun deleteForever(id: String) {
        fileOf(id).delete()
        _docs.value = _docs.value.filter { it.id != id }
        save()
    }

    fun active(): List<Doc> = _docs.value.filter { it.deletedAt == 0L }
    fun trashed(): List<Doc> = _docs.value.filter { it.deletedAt > 0L }.sortedByDescending { it.deletedAt }

    fun cleanName(n: String) = n.replace(Regex("[\\\\/:*?\"<>|\\n\\r\\t]"), " ").trim().removeSuffix(".pdf").removeSuffix(".PDF").trim().take(120)

    private fun uniqueName(n: String, selfId: String? = null): String {
        val base = n.ifBlank { "Document" }
        val taken = _docs.value.filter { it.id != selfId && it.deletedAt == 0L }.map { it.name.lowercase() }.toHashSet()
        if (base.lowercase() !in taken) return base
        var i = 2
        while ("$base ($i)".lowercase() in taken) i++
        return "$base ($i)"
    }

    fun usedBytes(): Long = docsDir.listFiles().orEmpty().sumOf { it.length() }

    // ---------- signatures
    fun signatures(): List<File> = signDir.listFiles { f -> f.name.endsWith(".png") }.orEmpty().sortedByDescending { it.lastModified() }
    fun newSignatureFile() = File(signDir, "sign_${System.currentTimeMillis()}.png")

    companion object {
        @Volatile private var inst: Store? = null
        fun get(ctx: Context): Store = inst ?: synchronized(this) { inst ?: Store(ctx.applicationContext).also { inst = it } }
        fun stamp(t: Long = System.currentTimeMillis()): String = SimpleDateFormat("yyyy-MM-dd HH.mm", Locale.US).format(Date(t))
    }
}
