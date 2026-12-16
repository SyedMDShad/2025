package bd.shad.cam

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class Clip(val file: File, val mode: Mode, val start: Long, val locked: Boolean) {
    val name: String get() = file.name
    val size: Long get() = file.length()
}

/** Recordings live in the app's own folder on this phone. They stay across app updates. */
object Clips {
    private val re = Regex("^(CCTV|BABY|DASH)_(\\d{8}_\\d{6})(_L)?\\.mp4$")
    val nameOk = re
    private val durCache = ConcurrentHashMap<String, Long>()
    /** Files that are being written right now (not finished yet). */
    val active: MutableSet<String> = ConcurrentHashMap.newKeySet()

    fun dir(ctx: Context): File {
        val d = ctx.getExternalFilesDir("clips") ?: File(ctx.filesDir, "clips")
        d.mkdirs()
        return d
    }

    private fun thumbDir(ctx: Context) = File(ctx.filesDir, "thumbs").apply { mkdirs() }

    fun prefix(m: Mode) = when (m) { Mode.CCTV -> "CCTV"; Mode.BABY -> "BABY"; Mode.DASH -> "DASH" }

    fun newFile(ctx: Context, m: Mode, t: Long): File {
        var f = File(dir(ctx), "${prefix(m)}_${Fmt.fileStamp(t)}.mp4")
        var n = 1L
        while (f.exists()) f = File(dir(ctx), "${prefix(m)}_${Fmt.fileStamp(t + 1000 * n++)}.mp4")
        return f
    }

    fun parse(f: File): Clip? {
        val m = re.matchEntire(f.name) ?: return null
        val mode = when (m.groupValues[1]) { "BABY" -> Mode.BABY; "DASH" -> Mode.DASH; else -> Mode.CCTV }
        val t = runCatching { SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).parse(m.groupValues[2])!!.time }.getOrDefault(f.lastModified())
        return Clip(f, mode, t, m.groupValues[3].isNotEmpty())
    }

    fun list(ctx: Context): List<Clip> =
        (dir(ctx).listFiles() ?: emptyArray()).filter { it.name !in active && it.length() > 0 }
            .mapNotNull { parse(it) }.sortedByDescending { it.start }

    fun find(ctx: Context, name: String): File? {
        if (!re.matches(name)) return null
        val f = File(dir(ctx), name)
        return if (f.exists()) f else null
    }

    /** Lock keeps a clip safe from loop recording. Locked clips end in _L. */
    fun setLocked(ctx: Context, c: Clip, lock: Boolean): File {
        if (c.locked == lock) return c.file
        val base = c.name.removeSuffix(".mp4").removeSuffix("_L")
        val to = File(c.file.parentFile, if (lock) "${base}_L.mp4" else "$base.mp4")
        if (c.file.renameTo(to)) {
            durCache.remove(c.name)?.let { durCache[to.name] = it }
            val oldThumb = File(thumbDir(ctx), c.name + ".jpg")
            if (oldThumb.exists()) oldThumb.renameTo(File(thumbDir(ctx), to.name + ".jpg"))
            return to
        }
        return c.file
    }

    fun delete(ctx: Context, c: Clip) {
        c.file.delete()
        File(thumbDir(ctx), c.name + ".jpg").delete()
        durCache.remove(c.name)
    }

    fun usedBytes(ctx: Context) = list(ctx).sumOf { it.size }

    fun freeBytes(ctx: Context): Long = runCatching { StatFs(dir(ctx).path).availableBytes }.getOrDefault(0L)

    /**
     * Loop recording: removes the oldest clips that are not locked until the clips fit in the space
     * the user set, and the phone keeps at least 700 MB free. Returns how many were removed.
     */
    fun prune(ctx: Context, limitBytes: Long): Int {
        val unlocked = list(ctx).filter { !it.locked }.sortedBy { it.start }.toMutableList()
        var total = list(ctx).sumOf { it.size }
        var removed = 0
        val minFree = 700L shl 20
        while (unlocked.isNotEmpty() && (total > limitBytes || freeBytes(ctx) < minFree)) {
            val c = unlocked.removeAt(0)
            total -= c.size
            delete(ctx, c)
            removed++
        }
        return removed
    }

    fun durationMs(f: File): Long {
        durCache[f.name]?.let { return it }
        val r = MediaMetadataRetriever()
        val d = runCatching {
            r.setDataSource(f.path)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 0L
        }.getOrDefault(0L)
        runCatching { r.release() }
        if (d > 0) durCache[f.name] = d
        return d
    }

    fun thumb(ctx: Context, f: File): Bitmap? {
        val tf = File(thumbDir(ctx), f.name + ".jpg")
        if (tf.exists()) return BitmapFactory.decodeFile(tf.path)
        val r = MediaMetadataRetriever()
        val bmp = runCatching {
            r.setDataSource(f.path)
            r.getScaledFrameAtTime(1_000_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 320, 320)
        }.getOrNull()
        runCatching { r.release() }
        if (bmp != null) runCatching { tf.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 78, it) } }
        return bmp
    }

    fun thumbFile(ctx: Context, f: File): File? {
        thumb(ctx, f)
        val tf = File(thumbDir(ctx), f.name + ".jpg")
        return if (tf.exists()) tf else null
    }

    /** Copies a clip into the phone's gallery (Movies/SYED Cam). The original stays here. */
    fun saveToGallery(ctx: Context, f: File): Boolean = runCatching {
        val v = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, f.name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/SYED Cam")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = ctx.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v)!!
        ctx.contentResolver.openOutputStream(uri)!!.use { o -> f.inputStream().use { it.copyTo(o, 256 * 1024) } }
        v.clear(); v.put(MediaStore.Video.Media.IS_PENDING, 0)
        ctx.contentResolver.update(uri, v, null, null)
        true
    }.getOrDefault(false)

    /** Saves a picture into the phone's gallery (Pictures/SYED Cam). */
    fun savePicture(ctx: Context, jpeg: ByteArray, name: String): Boolean = runCatching {
        val v = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/SYED Cam")
        }
        val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)!!
        ctx.contentResolver.openOutputStream(uri)!!.use { it.write(jpeg) }
        true
    }.getOrDefault(false)

    /** Saves a clip from a camera phone into this phone's gallery (Movies/SYED Cam). */
    fun saveStream(ctx: Context, name: String, open: () -> Net.Resp): Boolean {
        val r = open()
        if (r.code != 200) { r.close(); return false }
        var uri: android.net.Uri? = null
        return try {
            val v = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, name)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/SYED Cam")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            uri = ctx.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v)!!
            val len = r.headers["content-length"]?.toLongOrNull() ?: -1L
            var got = 0L
            ctx.contentResolver.openOutputStream(uri)!!.use { o ->
                val buf = ByteArray(256 * 1024)
                while (len < 0 || got < len) {
                    val n = r.body.read(buf)
                    if (n <= 0) break
                    o.write(buf, 0, n); got += n
                }
            }
            if (len > 0 && got < len) error("short")
            v.clear(); v.put(MediaStore.Video.Media.IS_PENDING, 0)
            ctx.contentResolver.update(uri, v, null, null)
            true
        } catch (t: Throwable) {
            uri?.let { runCatching { ctx.contentResolver.delete(it, null, null) } }
            false
        } finally { r.close() }
    }
}
