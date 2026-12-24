package bd.shad.madrasa.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Where the records live: one database file and a folder of photos, inside the app's own storage.
 * Android keeps both through every update. All writing goes through [write], one at a time, all or nothing.
 */
object Data {
    lateinit var root: File; private set
    private lateinit var opener: (File) -> Sql
    @Volatile private var open: Sql? = null
    private val lock = Any()
    /** Goes up after every change, so open pages read again. */
    var version by mutableIntStateOf(0); private set
    /** What came over from the old app, to show once. */
    var moved: Legacy.Report? = null; private set

    private val dbFile get() = File(root, "madrasa.db")
    val photos get() = File(root, "photos").apply { mkdirs() }
    private val autoDir get() = File(root, "autobackup").apply { mkdirs() }
    private val oldDir get() = File(root, "data")

    /** Opens the records; the first time after the big update it brings the old ones over. Call it off the main thread. */
    fun start(dir: File, how: (File) -> Sql) = synchronized(lock) {
        if (open != null && dir == root) return@synchronized
        root = dir; opener = how
        val ready = File(root, "restore-ready")
        if (File(ready, "madrasa.db").exists()) swapIn(ready)
        if (!dbFile.exists()) {
            val tmp = File(root, "new.db"); wipe(tmp)
            val db = opener(tmp)
            try {
                Schema.migrate(db)
                if (Legacy.found(oldDir)) {
                    val r = Legacy.read(oldDir, db)
                    check(db)
                    moved = r
                    Meta.set(db, "moved", JSONObject().put("counts", JSONObject(r.counts as Map<*, *>)).put("notes", r.notes.joinToString("\n")).toString())
                }
                checkpoint(db)
            } finally { db.close() }
            if (!tmp.renameTo(dbFile)) { tmp.copyTo(dbFile, true); tmp.delete() }
        }
        val db = opener(dbFile)
        if (Schema.version(db) < Schema.latest) { snapshot(File(root, "before-update-${Schema.version(db)}.db")) }
        try { Schema.migrate(db) } catch (e: Throwable) { db.close(); throw e }
        open = db
        write { Money.writeMonths(this) }
    }

    private fun check(db: Sql) {
        val s = db.str("PRAGMA integrity_check"); if (s != "ok") error("The records could not be checked: $s")
        val bad = db.query("PRAGMA foreign_key_check") { it.str(0) }; if (bad.isNotEmpty()) error("Some records did not fit together (${bad.first()})")
    }
    private fun checkpoint(db: Sql) { db.query("PRAGMA wal_checkpoint(TRUNCATE)") { } }
    /**
     * A copy of the database in one file. New records may still be in the "-wal" file beside it, and an open page can keep them
     * there, so both are copied (nothing can be written meanwhile) and joined in the copy.
     */
    private fun snapshot(to: File) {
        wipe(to); dbFile.copyTo(to, true); File(dbFile.path + "-wal").takeIf { it.exists() && it.length() > 0 }?.copyTo(File(to.path + "-wal"), true)
        val c = opener(to); try { checkpoint(c); c.query("PRAGMA journal_mode=DELETE") { } } finally { c.close() }
        listOf("-wal", "-shm", "-journal").forEach { File(to.path + it).delete() }
    }
    private fun wipe(f: File) = listOf("", "-wal", "-shm", "-journal").forEach { File(f.path + it).delete() }

    val db: Sql get() = open ?: error("The records are not open")
    val isOpen get() = open != null
    fun <T> read(block: Sql.() -> T): T = db.block()
    fun <T> write(block: Sql.() -> T): T {
        val r = synchronized(lock) { db.tx { db.block() } }
        version++
        return r
    }
    fun stop() = synchronized(lock) { open?.close(); open = null; moved = null; forgetColumns() }

    // ---------- backups ----------
    private const val NOTE = "madrasa-backup.json"
    fun stamp(): String = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm"))
    data class About(val made: String, val students: Int, val receipts: Int, val photos: Boolean)

    /** Everything in one zip file. The database is copied first, while nothing can change it. */
    fun export(out: OutputStream, withPhotos: Boolean = true) {
        val snap = File(root, "snapshot-${System.nanoTime()}.db")
        try {
            synchronized(lock) { snapshot(snap) }
            val note = JSONObject().put("app", "Madrasa").put("schema", Schema.latest).put("made", stamp()).put("photos", withPhotos).put("sha256", sha(snap))
                .put("students", read { long("SELECT COUNT(*) FROM student") }).put("receipts", read { long("SELECT COUNT(*) FROM receipt") })
            ZipOutputStream(out.buffered()).use { z ->
                z.putNextEntry(ZipEntry(NOTE)); z.write(note.toString().toByteArray()); z.closeEntry()
                z.putNextEntry(ZipEntry("madrasa.db")); snap.inputStream().use { it.copyTo(z) }; z.closeEntry()
                if (withPhotos) photos.listFiles()?.filter { it.isFile }?.forEach { f -> z.putNextEntry(ZipEntry("photos/" + f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry() }
            }
        } finally { wipe(snap) }
    }
    private fun sha(f: File): String { val d = MessageDigest.getInstance("SHA-256"); f.inputStream().use { i -> val b = ByteArray(65536); while (true) { val n = i.read(b); if (n < 0) break; d.update(b, 0, n) } }; return d.digest().joinToString("") { "%02x".format(it) } }

    /**
     * Puts a backup back. The file is unpacked and checked completely before anything here is touched, and what is here now is
     * saved first. Files made by SYED Madrasa 1.0.x work too. If the phone dies half way, the next start finishes it.
     */
    fun restore(input: InputStream) {
        val tmp = File(root, "restore-tmp").apply { deleteRecursively(); mkdirs() }
        try {
            var note: JSONObject? = null; var old = false; var any = false
            ZipInputStream(input.buffered()).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break; any = true
                    val n = e.name
                    if (e.isDirectory || n.contains("..") || n.contains('\\')) continue
                    when {
                        n == NOTE -> note = JSONObject(String(z.readBytes()))
                        n == "syed-madrasa.txt" -> old = true
                        n == "madrasa.db" || n.matches(Regex("photos/[^/]+")) || n.matches(Regex("data/[^/]+\\.json")) -> { val f = File(tmp, n); f.parentFile!!.mkdirs(); f.outputStream().use { z.copyTo(it) } }
                    }
                }
            }
            val file = File(tmp, "madrasa.db")
            when {
                note != null && file.exists() -> {
                    if (sha(file) != note!!.getString("sha256")) error("This backup file is damaged, so nothing was changed.")
                    if (note!!.optInt("schema") > Schema.latest) throw Schema.NewerData()
                }
                old && Legacy.found(File(tmp, "data")) -> { }
                else -> error(if (any) "This is not a Madrasa backup file." else "This file could not be opened as a backup.")
            }
            forgetColumns()
            val t = opener(file)
            try { Schema.migrate(t); if (old) Legacy.read(File(tmp, "data"), t); check(t); checkpoint(t) } finally { t.close(); forgetColumns() }
            // keep what is here now
            File(autoDir, "before-restore-${stamp()}.zip").outputStream().use { export(it, withPhotos = false) }
            synchronized(lock) {
                File(tmp, "data").deleteRecursively()
                val ready = File(root, "restore-ready"); ready.deleteRecursively()
                if (!tmp.renameTo(ready)) error("Could not put the backup in place. Nothing was changed.")
                open?.close(); open = null
                swapIn(ready)
                open = opener(dbFile)
            }
            write { Money.writeMonths(this) }
            runCatching { putAwayPhotos() }
        } finally { tmp.deleteRecursively() }
    }
    /** The last step of a restore: only moves files, and can safely run again. Photos here now stay. */
    private fun swapIn(ready: File) {
        File(ready, "photos").listFiles()?.forEach { it.copyTo(File(photos, it.name), true) }
        wipe(dbFile)
        val n = File(ready, "madrasa.db"); if (!n.renameTo(dbFile)) { n.copyTo(dbFile, true); n.delete() }
        ready.deleteRecursively(); forgetColumns()
    }

    /**
     * Photos nobody uses any more wait 90 days beside the others, and come back by themselves when a restored backup needs them.
     */
    private fun putAwayPhotos() {
        val away = File(root, "photos-old").apply { mkdirs() }; val now = System.currentTimeMillis(); val day = 86_400_000L
        read { recs("SELECT photo FROM student WHERE photo<>'' UNION SELECT photo FROM staff WHERE photo<>''") }.forEach { r -> val f = File(photos, r["photo"]); val old = File(away, r["photo"]); if (!f.exists() && old.exists()) old.renameTo(f) }
        write { Trash.tidy(this, photos.list()?.toList() ?: emptyList()) }.forEach { n -> val f = File(photos, n); if (now - f.lastModified() > day) { val to = File(away, n); if (f.renameTo(to)) to.setLastModified(now) } }
        away.listFiles()?.filter { now - it.lastModified() > 90 * day }?.forEach { it.delete() }
    }
    fun copies(): List<File> = autoDir.listFiles()?.filter { it.name.endsWith(".zip") }?.sortedByDescending { it.lastModified() } ?: emptyList()

    /**
     * Once a day: a copy of the records on this phone (14 newest stay). [outside] gets a full backup with photos for the
     * folder the person chose, so it is safe even when the app is removed. Gives back false when that failed.
     */
    fun daily(outside: ((String, (OutputStream) -> Unit) -> Unit)?): Boolean {
        val f = File(autoDir, "daily-${Fmt.today()}.zip")
        if (!f.exists() && read { long("SELECT COUNT(*) FROM student") + long("SELECT COUNT(*) FROM receipt") + long("SELECT COUNT(*) FROM staff") } > 0) {
            val t = File(autoDir, "daily.tmp"); t.outputStream().use { export(it, withPhotos = false) }; t.renameTo(f)
            autoDir.listFiles()?.filter { it.name.startsWith("daily-") }?.sortedByDescending { it.name }?.drop(14)?.forEach { it.delete() }
            copies().filter { it.name.startsWith("before-restore-") }.drop(5).forEach { it.delete() }
        }
        putAwayPhotos()
        if (outside == null || read { Meta.get(this, "outside_day") } == Fmt.today()) return true
        val ok = runCatching { outside("Madrasa backup ${Fmt.today()}.zip") { export(it) } }.isSuccess
        if (ok) write { Meta.set(this, "outside_day", Fmt.today()); Meta.set(this, "outside_ok", Fmt.today()) }
        return ok
    }
}
