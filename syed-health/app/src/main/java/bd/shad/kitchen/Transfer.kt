package bd.shad.kitchen

import android.content.Context
import android.net.Uri
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** One backup file (.zip) with everything Repo.backupText holds and the recipe photos. Older .json backups are read too. */
object Transfer {
    fun save(ctx: Context, uri: Uri, text: String) {
        ZipOutputStream(ctx.contentResolver.openOutputStream(uri, "wt")!!.buffered()).use { z ->
            z.putNextEntry(ZipEntry("kitchen.json")); z.write(text.toByteArray()); z.closeEntry()
            Repo.photoDir.listFiles()?.filter { it.isFile }?.forEach { f ->
                z.putNextEntry(ZipEntry("photos/" + f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry()
            }
        }
    }

    /** The backup's text for Repo.restore; photos are copied in. Null when the file can't be read. */
    fun load(ctx: Context, uri: Uri): String? {
        val zip = ctx.contentResolver.openInputStream(uri)!!.use { val b = ByteArray(2); it.read(b) == 2 && b[0] == 'P'.code.toByte() && b[1] == 'K'.code.toByte() }
        if (!zip) return ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
        var text: String? = null
        ZipInputStream(ctx.contentResolver.openInputStream(uri)!!.buffered()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (e.name == "kitchen.json") text = z.readBytes().toString(Charsets.UTF_8)
                else if (e.name.startsWith("photos/") && !e.isDirectory) {
                    val f = File(Repo.photoDir, File(e.name).name)
                    if (!f.exists()) f.outputStream().use { z.copyTo(it) }
                }
            }
        }
        return text
    }
}
