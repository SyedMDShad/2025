package bd.shad.madrasa

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** One saved item: a student, a receipt, a speaker... Every value is kept as text. */
data class Rec(val id: Long, val f: Map<String, String> = emptyMap()) {
    operator fun get(k: String): String = f[k] ?: ""
    fun num(k: String): Double = f[k]?.trim()?.replace(",", "")?.toDoubleOrNull() ?: 0.0
    fun long(k: String): Long = f[k]?.trim()?.toLongOrNull() ?: 0L
    fun int(k: String): Int = f[k]?.trim()?.toDoubleOrNull()?.toInt() ?: 0
    fun yes(k: String): Boolean = f[k] == "1"
    fun with(k: String, v: String): Rec = copy(f = f + (k to v))
    fun with(vararg p: Pair<String, String>): Rec = copy(f = f + p)
}

/**
 * All of the madrasa's records live in the app's own storage, one small file per kind of record.
 * Android keeps these files through every app update; they go only if you delete a record yourself
 * or uninstall the app. Each save writes a new file first and keeps the last good one as .bak,
 * and a daily copy is kept too, so a crash or full storage can never lose your data.
 */
object Db {
    private lateinit var dir: File
    lateinit var photoDir: File
        private set
    private lateinit var autoDir: File
    private val cache = HashMap<String, MutableList<Rec>>()
    private var lastId = 0L

    /** Bumped on every change so screens redraw. */
    var version by mutableIntStateOf(0)
        private set

    fun init(ctx: Context) {
        if (::dir.isInitialized) return
        dir = File(ctx.filesDir, "data").apply { mkdirs() }
        photoDir = File(ctx.filesDir, "photos").apply { mkdirs() }
        autoDir = File(ctx.filesDir, "autobackup").apply { mkdirs() }
        dailyCopy()
    }

    fun all(col: String): List<Rec> {
        @Suppress("UNUSED_VARIABLE") val v = version
        return list(col).toList()
    }

    fun get(col: String, id: Long): Rec? = all(col).firstOrNull { it.id == id }

    fun where(col: String, key: String, value: String): List<Rec> = all(col).filter { it[key] == value }

    private fun list(col: String): MutableList<Rec> = cache.getOrPut(col) { load(col) }

    @Synchronized
    fun newId(): Long {
        val now = System.currentTimeMillis()
        lastId = if (now > lastId) now else lastId + 1
        return lastId
    }

    @Synchronized
    fun put(col: String, rec: Rec): Rec {
        val l = list(col)
        val r = if (rec.id == 0L) rec.copy(id = newId()) else rec
        val i = l.indexOfFirst { it.id == r.id }
        if (i >= 0) l[i] = r else l.add(r)
        write(col)
        version++
        return r
    }

    @Synchronized
    fun putAll(col: String, recs: List<Rec>) {
        val l = list(col)
        for (rec in recs) {
            val r = if (rec.id == 0L) rec.copy(id = newId()) else rec
            val i = l.indexOfFirst { it.id == r.id }
            if (i >= 0) l[i] = r else l.add(r)
        }
        write(col)
        version++
    }

    @Synchronized
    fun delete(col: String, id: Long) {
        val l = list(col)
        val r = l.firstOrNull { it.id == id } ?: return
        l.remove(r)
        r.f.values.filter { it.startsWith("photo_") && it.endsWith(".jpg") }.forEach { File(photoDir, it).delete() }
        write(col)
        version++
    }

    @Synchronized
    fun deleteWhere(col: String, pred: (Rec) -> Boolean) {
        val l = list(col)
        if (l.removeAll(pred)) { write(col); version++ }
    }

    // ---------- the madrasa's own details (one record) ----------
    fun profile(): Rec = get("profile", 1L) ?: Rec(1L, mapOf(
        "nameEn" to "Khankaye Karamatia Sharif Complex",
        "address" to "Chilahati, Domar, Nilphamari",
        "printLang" to "bn"
    ))

    fun saveProfile(r: Rec) { put("profile", r.copy(id = 1L)) }

    /** Next running number for receipts, certificates and so on. */
    fun nextNumber(col: String, key: String): Int = (all(col).maxOfOrNull { it.int(key) } ?: 0) + 1

    // ---------- files ----------
    private fun fileOf(col: String) = File(dir, "$col.json")

    private fun load(col: String): MutableList<Rec> {
        val f = fileOf(col)
        val b = File(dir, "$col.json.bak")
        return parse(f) ?: parse(b) ?: mutableListOf()
    }

    private fun parse(f: File): MutableList<Rec>? {
        if (!f.exists()) return null
        return try {
            val o = JSONObject(f.readText())
            val arr = o.getJSONArray("items")
            val out = ArrayList<Rec>(arr.length())
            for (i in 0 until arr.length()) {
                val it = arr.getJSONObject(i)
                val id = it.getLong("id")
                if (id > lastId) lastId = id
                val fo = it.optJSONObject("f") ?: JSONObject()
                val m = LinkedHashMap<String, String>()
                fo.keys().forEach { k -> m[k] = fo.optString(k) }
                out.add(Rec(id, m))
            }
            out
        } catch (e: Exception) { null }
    }

    private fun write(col: String) {
        val arr = JSONArray()
        for (r in list(col)) {
            val fo = JSONObject()
            r.f.forEach { (k, v) -> if (v.isNotEmpty()) fo.put(k, v) }
            arr.put(JSONObject().put("id", r.id).put("f", fo))
        }
        val text = JSONObject().put("v", 1).put("items", arr).toString()
        val f = fileOf(col)
        val tmp = File(dir, "$col.json.tmp")
        tmp.writeText(text)
        if (f.exists()) f.copyTo(File(dir, "$col.json.bak"), overwrite = true)
        if (!tmp.renameTo(f)) { f.writeText(text); tmp.delete() }
    }

    // ---------- backups ----------
    /** Writes every record and photo into one zip file. */
    fun exportZip(out: OutputStream) {
        ZipOutputStream(out).use { z ->
            dir.listFiles()?.filter { it.name.endsWith(".json") }?.forEach { f ->
                z.putNextEntry(ZipEntry("data/" + f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry()
            }
            photoDir.listFiles()?.forEach { f ->
                z.putNextEntry(ZipEntry("photos/" + f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry()
            }
            z.putNextEntry(ZipEntry("syed-madrasa.txt"))
            z.write("SYED Madrasa backup ${stamp()}".toByteArray())
            z.closeEntry()
        }
    }

    /** Puts a backup zip back. Returns how many record files it had; the old data is kept aside first. */
    @Synchronized
    fun importZip(input: InputStream): Int {
        val tmp = File(dir.parentFile, "restore-tmp").apply { deleteRecursively(); mkdirs() }
        var count = 0
        var marker = false
        ZipInputStream(input).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val name = e.name
                if (e.isDirectory || name.contains("..")) continue
                if (name == "syed-madrasa.txt") marker = true
                val ok = (name.startsWith("data/") && name.endsWith(".json")) || name.startsWith("photos/")
                if (!ok) continue
                val f = File(tmp, name); f.parentFile?.mkdirs()
                f.outputStream().use { z.copyTo(it) }
                if (name.startsWith("data/")) {
                    if (parse(f) == null) error("Damaged file in backup: $name")
                    count++
                }
            }
        }
        if (!marker || count == 0) { tmp.deleteRecursively(); error("This is not a SYED Madrasa backup") }
        // keep what is there now, just in case
        File(autoDir, "before-restore-${stamp()}.zip").outputStream().use { exportZip(it) }
        dir.listFiles()?.forEach { it.delete() }
        photoDir.listFiles()?.forEach { it.delete() }
        File(tmp, "data").listFiles()?.forEach { it.copyTo(File(dir, it.name), overwrite = true) }
        File(tmp, "photos").listFiles()?.forEach { it.copyTo(File(photoDir, it.name), overwrite = true) }
        tmp.deleteRecursively()
        cache.clear()
        version++
        return count
    }

    fun autoBackups(): List<File> = autoDir.listFiles()?.filter { it.name.endsWith(".zip") }?.sortedByDescending { it.lastModified() } ?: emptyList()

    /** Once a day, keeps a copy of all records (last 14 days). */
    private fun dailyCopy() {
        try {
            val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val f = File(autoDir, "daily-$day.zip")
            val hasData = dir.listFiles()?.any { it.name.endsWith(".json") } == true
            if (!f.exists() && hasData) f.outputStream().use { exportZip(it) }
            autoDir.listFiles()?.filter { it.name.startsWith("daily-") }?.sortedByDescending { it.name }?.drop(14)?.forEach { it.delete() }
        } catch (_: Exception) { }
    }

    fun stamp(): String = SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US).format(Date())
}
