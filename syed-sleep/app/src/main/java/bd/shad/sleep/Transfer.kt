package bd.shad.sleep

import android.content.Context
import android.net.Uri
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** One backup file (.zip) with every night and every snore recording. */
object Transfer {
    fun save(ctx: Context, uri: Uri) {
        val st = Store.get(ctx)
        ZipOutputStream(ctx.contentResolver.openOutputStream(uri, "wt")!!.buffered()).use { z ->
            z.putNextEntry(ZipEntry("sleep.json")); z.write(st.exportText().toByteArray()); z.closeEntry()
            st.clipDir.listFiles()?.filter { it.isFile }?.forEach { f ->
                z.putNextEntry(ZipEntry("clips/" + f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry()
            }
        }
    }

    /** Adds the nights of a backup to what is here; nothing here is removed. Returns how many were added, or -1 for another kind of file. */
    fun load(ctx: Context, uri: Uri): Int {
        val st = Store.get(ctx)
        val tmp = File(ctx.cacheDir, "sleep-restore").apply { deleteRecursively(); mkdirs() }
        var text: String? = null
        try {
            ZipInputStream(ctx.contentResolver.openInputStream(uri)!!.buffered()).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    if (e.name == "sleep.json") text = z.readBytes().toString(Charsets.UTF_8)
                    else if (e.name.startsWith("clips/") && !e.isDirectory) File(tmp, File(e.name).name).outputStream().use { z.copyTo(it) }
                }
            }
            val t = text ?: return -1
            val n = st.mergeText(t)
            if (n >= 0) tmp.listFiles()?.forEach { f -> val to = File(st.clipDir, f.name); if (!to.exists()) f.copyTo(to) }
            return n
        } finally { tmp.deleteRecursively() }
    }
}
