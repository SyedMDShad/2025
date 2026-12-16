package bd.shad.cloud

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.Random

/** A store kept in memory, standing in for Telegram or a Google account. */
class MemStore(override val id: String, var free: Long = Long.MAX_VALUE) : PartStore {
    override val label = id
    val files = HashMap<String, ByteArray>()
    val names = HashMap<String, String>()
    private var n = 0
    override suspend fun put(file: File, name: String, mime: String, progress: (Long) -> Unit): String {
        val b = file.readBytes(); if (b.size > free) error("full")
        val r = "r${++n}"; files[r] = b; names[r] = name; free -= b.size; progress(b.size.toLong()); return r
    }
    override suspend fun get(ref: String, size: Long, dest: File, progress: (Long) -> Unit) { dest.writeBytes(files.getValue(ref)); progress(size) }
    override suspend fun delete(refs: List<String>) { refs.forEach { files.remove(it)?.let { b -> free += b.size } } }
    override suspend fun freeBytes() = free
}

class CoreTest {
    private val tmp: File = Files.createTempDirectory("syc").toFile()
    private fun data(n: Int, seed: Long = 7) = ByteArray(n).also { Random(seed).nextBytes(it) }

    @Test fun vaultLockCode() {
        val (h, master) = VaultHeader.create("1234-abcd", light = true)
        assertArrayEquals(master, h.unlock("1234-abcd"))
        try { h.unlock("wrong"); fail("wrong code opened the vault") } catch (e: BadKeyException) {}
        // Saved and read back (as on a new phone).
        val h2 = VaultHeader.parse(h.toString())
        assertArrayEquals(master, h2.unlock("1234-abcd"))
        // New code, same master key.
        val h3 = h2.rewrap(master, "new code", light = true)
        assertArrayEquals(master, h3.unlock("new code"))
        assertEquals(h.id, h3.id)
        try { h3.unlock("1234-abcd"); fail("old code still works") } catch (e: BadKeyException) {}
    }

    @Test fun argon2Known() {
        // Same input always gives the same key, different salt gives another key.
        val a = Crypto.argon2("pw", ByteArray(16) { 1 }, 1024, 1, 1)
        val b = Crypto.argon2("pw", ByteArray(16) { 1 }, 1024, 1, 1)
        val c = Crypto.argon2("pw", ByteArray(16) { 2 }, 1024, 1, 1)
        assertArrayEquals(a, b); assertFalse(a.contentEquals(c)); assertEquals(32, a.size)
    }

    @Test fun indexSealAndSearch() {
        val (h, master) = VaultHeader.create("x", light = true)
        val ix = CloudIndex()
        val f = Node(Node.newId(), "", "Family", true).also { ix.put(it) }
        ix.put(Node(Node.newId(), f.id, "Eid photo 2026.jpg", false, 1000, "image/jpeg"))
        ix.put(Node(Node.newId(), f.id, "Notes.pdf", false, 50))
        assertEquals("Eid photo 2026 (2).jpg", ix.freeName(f.id, "Eid photo 2026.jpg"))
        assertEquals(1, ix.search("eid 2026").size)
        val blob = IndexFile.pack(h, ix.seal(master, "tg"))
        val (h2, sealed) = IndexFile.unpack(blob)
        val back = CloudIndex.open(h2.unlock("x"), "tg", sealed)
        assertEquals(3, back.size)
        assertEquals(2, back.children(f.id).size)
        assertEquals(1050L, back.totals().bytes)
        assertEquals(Kind.IMAGE, back.search("eid").first().kind)
        // Index for one section can't be opened as the other.
        try { CloudIndex.open(master, "gd", sealed); fail() } catch (e: BadKeyException) {}
        val deep = ix.ensurePath("", listOf("Auto backup", "Camera"))
        assertEquals(listOf("Auto backup", "Camera"), ix.path(deep).map { it.name })
        assertEquals(deep, ix.ensurePath("", listOf("Auto backup", "Camera")))
        assertTrue(ix.isInside(deep, ix.folderByName("", "Auto backup")!!.id))
    }

    private fun roundTrip(size: Int, pieceMiB: Int, enc: Boolean, stores: List<MemStore>) {
        val src = data(size, size.toLong())
        val plan = UpPlan.new("file.bin", size.toLong(), "application/octet-stream", enc, pieceMiB)
        val reserved = HashMap<String, Long>()
        val parts = runBlocking {
            Engine.upload(plan, { ByteArrayInputStream(src) }, { need -> Engine.pickByFree(stores, need, reserved) }, tmp, {}, {}, { false })
        }
        assertEquals(plan.partCount, parts.size)
        if (enc) assertEquals(Seg.encSize(size.toLong()), parts.sumOf { it.size })
        val node = Engine.nodeFor(plan, "", parts, 0)
        // Stored pieces must not contain the plain data.
        if (enc && size > 64) stores.forEach { s -> s.files.values.forEach { b -> assertFalse(String(b, Charsets.ISO_8859_1).contains(String(src, 0, 64, Charsets.ISO_8859_1))) } }
        val out = ByteArrayOutputStream()
        runBlocking { Engine.download(Node.from(node.json()), { id -> stores.first { it.id == id } }, out, tmp, {}, { false }) }
        assertArrayEquals(src, out.toByteArray())
    }

    @Test fun encryptedSizes() {
        val one = MemStore("tg")
        for (s in listOf(0, 1, 100, Seg.SIZE - 1, Seg.SIZE, Seg.SIZE + 1, 3 * Seg.SIZE + 5)) roundTrip(s, 1, true, listOf(one))
        roundTrip(5 * Seg.SIZE + 123, 2, true, listOf(one))       // 3 pieces
        roundTrip(4 * Seg.SIZE, 2, true, listOf(one))             // exactly 2 pieces
    }

    @Test fun plainCopyAndSplitAcrossAccounts() {
        val a = MemStore("a", 3L * Seg.SIZE); val b = MemStore("b", 3L * Seg.SIZE)
        roundTrip(5 * Seg.SIZE, 2, false, listOf(a, b))             // 3 plain pieces across 2 accounts
        assertTrue(a.files.isNotEmpty() && b.files.isNotEmpty())
        roundTrip(10, 2, false, listOf(MemStore("c")))
        assertEquals("file.bin", MemStore("d").let { d -> runBlocking {
            val p = UpPlan.new("file.bin", 10, "", false, 2)
            Engine.upload(p, { ByteArrayInputStream(ByteArray(10)) }, { d }, tmp, {}, {}, { false }); d.names.values.first() } })
    }

    @Test fun notEnoughSpace() {
        val a = MemStore("a", 100)
        try { runBlocking { Engine.pickByFree(listOf(a), 200, HashMap()) }; fail() } catch (e: IllegalStateException) {}
    }

    @Test fun resumeAfterStop() {
        val size = 5 * Seg.SIZE + 9
        val src = data(size)
        val st = MemStore("tg")
        val plan = UpPlan.new("v.mp4", size.toLong(), "video/mp4", true, 2)
        val saved = ArrayList<Part>()
        var calls = 0
        try {
            runBlocking {
                Engine.upload(plan, { ByteArrayInputStream(src) }, { st }, tmp, { saved.add(it) }, {}, { calls++ > 3 })
            }
            fail("should have stopped")
        } catch (e: StopException) {}
        assertTrue(saved.size in 0..2)
        val again = plan.copy(done = saved.toList())
        val parts = runBlocking { Engine.upload(again, { ByteArrayInputStream(src) }, { st }, tmp, {}, {}, { false }) }
        assertEquals(3, parts.size)
        val out = ByteArrayOutputStream()
        runBlocking { Engine.download(Engine.nodeFor(again, "", parts, 0), { st }, out, tmp, {}, { false }) }
        assertArrayEquals(src, out.toByteArray())
    }

    @Test fun tamperIsCaught() {
        val st = MemStore("tg")
        val src = data(3 * Seg.SIZE)
        val plan = UpPlan.new("a", src.size.toLong(), "", true, 1)
        val parts = runBlocking { Engine.upload(plan, { ByteArrayInputStream(src) }, { st }, tmp, {}, {}, { false }) }
        val node = Engine.nodeFor(plan, "", parts, 0)
        // Change one byte.
        st.files[parts[1].ref]!![10] = (st.files[parts[1].ref]!![10] + 1).toByte()
        try { runBlocking { Engine.download(node, { st }, ByteArrayOutputStream(), tmp, {}, { false }) }; fail() } catch (e: BadKeyException) {}
        // Drop the last piece.
        st.files[parts[1].ref]!![10] = (st.files[parts[1].ref]!![10] - 1).toByte()
        val cut = node.copy(parts = parts.dropLast(1))
        try { runBlocking { Engine.download(cut, { st }, ByteArrayOutputStream(), tmp, {}, { false }) }; fail() } catch (e: Exception) {}
        // Swap pieces.
        val swapped = node.copy(parts = listOf(parts[1], parts[0], parts[2]))
        try { runBlocking { Engine.download(swapped, { st }, ByteArrayOutputStream(), tmp, {}, { false }) }; fail() } catch (e: BadKeyException) {}
    }

    @Test fun deleteFreesSpace() {
        val st = MemStore("a", 10L * Seg.SIZE)
        val plan = UpPlan.new("x", 2L * Seg.SIZE, "", true, 1)
        val parts = runBlocking { Engine.upload(plan, { ByteArrayInputStream(ByteArray(2 * Seg.SIZE)) }, { st }, tmp, {}, {}, { false }) }
        runBlocking { Engine.deleteParts(listOf(Engine.nodeFor(plan, "", parts, 0)), { st }) }
        assertTrue(st.files.isEmpty()); assertEquals(10L * Seg.SIZE, st.free)
    }

    @Test fun sizes() {
        assertEquals("1.00 KB", Fmt.size(1024)); assertEquals("1.50 GB", Fmt.size(1536L * 1024 * 1024))
        assertEquals(Kind.VIDEO, Kind.of("a.MKV", "")); assertEquals(Kind.PDF, Kind.of("x", "application/pdf"))
    }
}
