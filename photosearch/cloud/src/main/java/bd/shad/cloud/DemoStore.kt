package bd.shad.cloud

import java.io.File

/** Demo mode storage: a folder on this phone that acts like Telegram or a Google account. */
class DemoStore(override val id: String, override val label: String, private val capacity: Long) : PartStore, IndexHome {
    private val dir get() = File(Bus.app.partFiles, "demo/$id").apply { mkdirs() }
    private fun used() = dir.listFiles()?.filter { it.name.startsWith("p_") }?.sumOf { it.length() } ?: 0L

    override suspend fun put(file: File, name: String, mime: String, progress: (Long) -> Unit): String {
        val ref = "p_" + Node.newId()
        val out = File(dir, ref)
        file.inputStream().use { i -> out.outputStream().use { o ->
            val buf = ByteArray(256 * 1024); var n: Int; var sent = 0L
            while (i.read(buf).also { n = it } >= 0) { o.write(buf, 0, n); sent += n; progress(sent) }
        } }
        return ref
    }

    override suspend fun get(ref: String, size: Long, dest: File, progress: (Long) -> Unit) {
        val f = File(dir, ref)
        if (!f.exists()) throw java.io.IOException("A piece of this file is missing")
        f.copyTo(dest, true); progress(f.length())
    }

    override suspend fun delete(refs: List<String>) { refs.forEach { File(dir, it).delete() } }

    override suspend fun freeBytes(): Long = if (capacity == Long.MAX_VALUE) capacity else maxOf(0, capacity - used())
    fun usedBytes() = used()
    val limit get() = capacity

    override suspend fun saveIndex(bytes: ByteArray, dir: File) { File(this.dir, "index.syc").writeAtomic(bytes) }
    override suspend fun loadIndex(dir: File): ByteArray? = File(this.dir, "index.syc").takeIf { it.exists() }?.readBytes()
}
