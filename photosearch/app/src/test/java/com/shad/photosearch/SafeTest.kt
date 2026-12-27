package com.shad.photosearch

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Hiding, bringing back, the private bin, moving and copying, on real files. No picture may ever get lost or change. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], application = android.app.Application::class)
class SafeTest {
    private val c: Context get() = ApplicationProvider.getApplicationContext()
    private val cam get() = File(Safe.storage, "DCIM/Camera").apply { mkdirs() }
    private fun make(n: String, k: Int, dir: File = cam): Media { val f = File(dir, n); f.writeBytes(ByteArray(50_000 + k) { (it * k).toByte() }); return Media().apply { path = f.path; name = n; taken = 1_700_000_000_000L + k; id = k.toLong(); size = f.length() } }
    private fun same(f: File, k: Int) { assertTrue("${f.path} is not there", f.isFile); assertArrayEquals(ByteArray(50_000 + k) { (it * k).toByte() }, f.readBytes()) }
    private val no: (Int) -> Unit = {}

    @Test fun hideAndBack() { val l = listOf(make("a.jpg", 1), make("b.mp4", 2))
        assertEquals(2, Safe.hide(c, l, "Trip", no).done); assertFalse(File(cam, "a.jpg").exists()); assertTrue(File(Safe.privateDir, ".nomedia").exists()); val p = Safe.privateAlbums()["Trip"]!!; assertEquals(2, p.size); same(File(Safe.privateDir, "Trip/a.jpg"), 1); assertEquals(l[1].taken, p[0].taken); assertTrue(p[0].video)
        make("a.jpg", 9)   // another picture took the name in the meantime
        assertEquals(2, Safe.unhide(c, p, no).done); same(File(cam, "a.jpg"), 9); same(File(cam, "a (1).jpg"), 1); same(File(cam, "b.mp4"), 2); assertEquals(0, Safe.privateAlbums()["Trip"]!!.size) }
    @Test fun lostBook() { Safe.hide(c, listOf(make("a.jpg", 3)), "Private", no); for (f in Safe.privateDir.listFiles()!!) if (f.name.endsWith(".json")) f.delete()
        val p = Safe.privateAlbums()["Private"]!!; assertEquals(1, p.size); assertEquals(1, Safe.unhide(c, p, no).done); same(File(Safe.storage, "Pictures/SYED Gallery/a.jpg"), 3) }
    @Test fun privateBin() { Safe.hide(c, listOf(make("a.jpg", 4), make("b.jpg", 5)), "Private", no); val p = Safe.privateAlbums()["Private"]!!
        assertEquals(0, Safe.privateErase(p, no).done); assertEquals(2, Safe.privateAlbums()["Private"]!!.size)   // only from the bin can something go for good
        assertEquals(2, Safe.privateTrash(p, no).done); val b = Safe.privateBin(); assertEquals(2, b.size); assertEquals(1, Safe.privateErase(b.filter { it.name == "b.jpg" }, no).done); assertEquals(1, Safe.privateMove(Safe.privateBin(), "Private", no).done); assertEquals(1, Safe.unhide(c, Safe.privateAlbums()["Private"]!!, no).done); same(File(cam, "a.jpg"), 4) }
    @Test fun moveCopyRename() { val t = File(Safe.storage, "Pictures/Trip"); t.mkdirs(); make("a.jpg", 6, t); val m = make("a.jpg", 7)
        assertEquals(1, Safe.copy(c, listOf(m), t, no).done); same(File(cam, "a.jpg"), 7); same(File(t, "a.jpg"), 6); same(File(t, "a (1).jpg"), 7)
        assertEquals(1, Safe.move(c, listOf(m), t, no).done); assertFalse(File(cam, "a.jpg").exists()); same(File(t, "a (2).jpg"), 7)
        val x = make("v.mp4", 8); make("taken.mp4", 9); assertNotNull(Safe.rename(c, x, "taken")); same(File(cam, "taken.mp4"), 9); same(File(cam, "v.mp4"), 8); assertNull(Safe.rename(c, x, "My new name")); same(File(cam, "My new name.mp4"), 8)
        val gone = Media().apply { path = File(cam, "gone.jpg").path; name = "gone.jpg" }; val r = Safe.move(c, listOf(gone), t, no); assertEquals(0, r.done); assertEquals(1, r.failed.size) }
    /** a whole folder with a PDF in it, a private folder that gets another name, and back again */
    @Test fun hideFiles() { val d = File(Safe.storage, "Pictures/Papers"); val m = make("a.jpg", 11, d.apply { mkdirs() }); make("deed.pdf", 12, d); make("list.txt", 13, d); val o = Safe.others(d); assertEquals(2, o.size)
        assertEquals(1, Safe.hide(c, listOf(m), "Papers", no).done); assertEquals(2, Safe.hideFiles(c, o, "Papers", no).done); assertFalse(File(d, "deed.pdf").exists()); assertEquals(1, Safe.privateAlbums()["Papers"]!!.size); assertEquals(2, Safe.privateDocs().size); assertFalse(Safe.dropPrivateAlbum("Papers"))
        assertTrue(Safe.renamePrivateAlbum("Papers", "Home")); same(File(Safe.privateDir, "Home/deed.pdf"), 12); Safe.newPrivateAlbum("Papers"); assertFalse(Safe.renamePrivateAlbum("Home", "Papers"))
        val x = Safe.asMedia(Safe.privateDocs()); assertEquals(2, Safe.privateTrash(x, no).done); assertEquals(0, Safe.privateDocs().size); assertEquals(2, Safe.privateDocsBin().size); assertEquals(2, Safe.privateMove(Safe.asMedia(Safe.privateDocsBin()), "Home", no).done)
        assertEquals(2, Safe.unhide(c, Safe.asMedia(Safe.privateDocs()), no).done); assertEquals(1, Safe.unhide(c, Safe.privateAlbums()["Home"]!!, no).done); same(File(d, "a.jpg"), 11); same(File(d, "deed.pdf"), 12); same(File(d, "list.txt"), 13) }
    @Test fun groups() { assertEquals(listOf("g:nid"), Groups.sort("government of the people's republic of bangladesh national id card name saad father karim date of birth 1 jan 1990 id no 123")); assertEquals(listOf("g:passport"), Groups.sort("passport nationality bangladeshi place of birth nilphamari")); assertEquals(listOf("g:medical"), Groups.sort("city hospital patient name x tablet 1+0+1")); assertEquals(emptyList<String>(), Groups.sort("good morning friends")) }
    /** everything that was read by the version before stays when the index gets its new column */
    @Test fun oldIndex() { val f = c.getDatabasePath("old.db"); f.parentFile!!.mkdirs(); android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(f, null).use { d ->
            d.execSQL("CREATE TABLE docs(id INTEGER PRIMARY KEY, uri TEXT UNIQUE, name TEXT, folder TEXT, mime TEXT, mtime INTEGER, size INTEGER, text TEXT DEFAULT '', btext TEXT DEFAULT '', en INTEGER DEFAULT 0, bn INTEGER DEFAULT 0, seen INTEGER DEFAULT 1, tries INTEGER DEFAULT 0, gone INTEGER DEFAULT 0, deep INTEGER DEFAULT 0, page INTEGER DEFAULT 0)")
            d.execSQL("INSERT INTO docs(uri,name,folder,mime,mtime,size,text,en,bn) VALUES('content://media/1','a.jpg','DCIM','image/jpeg',5,9,'hello',1,1)"); d.version = 2 }
        val d = Db(c, "old.db"); assertEquals("hello", d.textOf("content://media/1")); assertEquals(1, d.codesLeft(9).size); d.code(d.codesLeft(9)[0].id, 2); assertEquals(listOf("content://media/1"), d.withCode()); assertEquals(0, d.codesLeft(9).size); d.close() }
    private fun le(k: Int) = java.nio.ByteBuffer.allocate(4).order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt(k).array()
    private fun be(k: Int) = java.nio.ByteBuffer.allocate(4).putInt(k).array()
    private fun look(b: ByteArray): Pair<Long, Long>? { val f = File(c.cacheDir, "m.jpg"); f.writeBytes(b); return java.io.FileInputStream(f).channel.use { Live.inside(it) } }
    /** the film inside a motion photo is found where it really begins */
    @Test fun livePhoto() { val film = ByteArray(5000); "0000ftypmp42".toByteArray().copyInto(film)
        val jpg = byteArrayOf(-1, -40, -1, -31) + ByteArray(900); assertNull(look(jpg + film))
        val g = jpg + "<Container:Item Item:Mime=\"video/mp4\" Item:Semantic=\"MotionPhoto\" Item:Length=\"5000\" Item:Padding=\"0\"/> Camera:MotionPhoto=\"1\"".toByteArray() + ByteArray(300); assertEquals(g.size.toLong() to 5000L, look(g + film))
        val n = "MotionPhoto_Data".toByteArray(); val part = byteArrayOf(0, 0, 48, 10) + le(n.size) + n + film
        assertEquals((jpg.size + 24).toLong() to 5000L, look(jpg + part + "SEFH".toByteArray() + le(106) + le(1) + byteArrayOf(0, 0, 48, 10) + le(part.size) + le(part.size) + le(24) + "SEFT".toByteArray()))
        val h = be(16) + "ftypheic0000".toByteArray() + be(100) + "mdat".toByteArray() + ByteArray(92); assertEquals((h.size + 8).toLong() to 5000L, look(h + be(5008) + "mpvd".toByteArray() + film)) }
    /** a dark spot on a wall that gets lighter from left to right goes away, and nothing around it changes */
    @Test fun healed() { val w = 120; val wall = IntArray(w * w) { val v = 90 + it % w + (it / w * 7 + it % w * 3) % 5; (0xFF shl 24) or (v shl 16) or (v shl 8) or v }; val hole = BooleanArray(w * w); val ring = BooleanArray(w * w); val mask = ByteArray(w * w); val sick = wall.copyOf()
        for (i in wall.indices) { val d = kotlin.math.hypot(i % w - 60.0, i / w - 60.0); if (d < 8) { hole[i] = true; mask[i] = -1; sick[i] = 0xFF202020.toInt() }; if (d < 13) ring[i] = true }
        val (x, y) = Healer.search(sick, w, w, hole, ring, 8f); assertTrue(kotlin.math.hypot(x, y) > 16); val src = IntArray(w * w) { val a = (it % w + x.toInt()).coerceIn(0, w - 1); val b = (it / w + y.toInt()).coerceIn(0, w - 1); sick[b * w + a] }; val out = sick.copyOf(); Healer.blend(out, src, mask, w, w)
        for (i in wall.indices) assertTrue("at $i: ${out[i] and 255}, wanted ${wall[i] and 255}", kotlin.math.abs((out[i] and 255) - (wall[i] and 255)) <= if (hole[i]) 9 else 0) }
    @Test fun curves() { val p = Curve.table(Curve.line()); for (k in 0..255) assertEquals(k / 255f, p[k], 0.002f); val s = Curve.table(floatArrayOf(0f, 0f, 0.25f, 0.1f, 0.75f, 0.9f, 1f, 1f)); for (k in 1..255) assertTrue(s[k] >= s[k - 1]); assertEquals(0.1f, s[64], 0.01f) }
    @Test fun collages() { for (n in 2..9) { val l = Layouts.of(n); assertTrue(l.size >= 3); for (r in l) { assertEquals(n, r.size); assertEquals(1f, r.map { it.width() * it.height() }.sum(), 0.001f) } } }
    /** a look with nothing in it changes no colour; a look with something in it does */
    @Test fun looks() { val m = Grade.Maker(Edit()); val c = FloatArray(3); for (r in 0..4) for (g in 0..4) for (b in 0..4) { c[0] = r / 4f; c[1] = g / 4f; c[2] = b / 4f; m.at(c); assertEquals(r / 4f, c[0], 0.004f); assertEquals(g / 4f, c[1], 0.004f); assertEquals(b / 4f, c[2], 0.004f) }
        for (i in FILTERS.indices) { val q = Grade.cube(Edit().apply { filter = i; hsl[4] = 0.5f; grade[1] = 0.4f; curve[0] = floatArrayOf(0f, 0f, 0.5f, 0.6f, 1f, 1f) }); assertEquals(33, q.size); assertTrue((q[32][32][32] and 255) > (q[0][0][0] and 255)) }
        val red = floatArrayOf(0.8f, 0.2f, 0.2f); Grade.Maker(Edit().apply { hsl[1] = -1f }).at(red); assertEquals(red[0], red[2], 0.01f); val blue = floatArrayOf(0.2f, 0.2f, 0.8f); Grade.Maker(Edit().apply { hsl[1] = -1f }).at(blue); assertEquals(0.8f, blue[2], 0.01f) }
    /** the film keeps its times, its edges meet, and it comes back whole from the file */
    @Test fun film() { val f = Film(); f.cuts += Cut("content://media/1", false, 10_000, 1920, 1080, true).apply { start = 1000; end = 5000; speed = 2f; look.hsl[3] = 0.5f; look.filter = 2 }; f.cuts += Cut("content://media/2", true, Cut.PHOTO, 3000, 4000, false).apply { end = 3000; enter = 4; move = 1 }; f.words += Words("হ্যালো", 0, 900); f.tune = Tune("content://media/3", "Song", 60_000)
        assertEquals(5000L, f.len); assertEquals(0 to 1999L, f.at(1999)); assertEquals(1 to 0L, f.at(2000)); assertEquals(1 to 3000L, f.at(9999)); assertEquals(1920 to 1080, f.size()); assertEquals(0f, f.pose(0, 0).tx, 0f); assertEquals(-1f, f.pose(0, 2000).tx, 0.001f); assertEquals(1f, f.pose(1, 0).tx, 0.001f); assertEquals(0f, f.pose(1, 1500).tx, 0.001f)
        f.name = "Trip"; Film.keep(c, f); val g = Film.kept(c, f.id)!!; assertEquals("Trip", g.name); assertEquals(f.json().toString(), g.json().toString()); g.shape = 1; assertEquals(1080 to 1920, g.size()); val two = Film().apply { cuts += f.cuts[0].copy() }; Thread.sleep(5); Film.keep(c, two); assertEquals(listOf(two.id, f.id), Film.drafts(c).map { it.id }); Film.rename(c, two.id, "Second"); assertEquals("Second", Film.kept(c, two.id)!!.name); assertEquals("a copy is the same draft", f.id, f.copy().id)
        // the one draft of an older version is still there
        java.io.File(c.filesDir, "studio.json").writeText(f.json().toString()); val l = Film.drafts(c); assertEquals(3, l.size); assertFalse(java.io.File(c.filesDir, "studio.json").exists()); assertEquals(f.json().toString(), l.first { it.id == "first" }.json().toString()); for (x in l) Film.drop(c, x.id); assertTrue(Film.drafts(c).isEmpty()) }
    /** an old picture that comes back from Private stands with today's, before what is only new */
    @Test fun recent() { val old = make("old.jpg", 21); Safe.hide(c, listOf(old), "Private", no); Safe.unhide(c, Safe.privateAlbums()["Private"]!!.filter { it.name == "old.jpg" }, no); val now = System.currentTimeMillis() / 1000; old.added = 5
        val new = Media().apply { path = "/x/new.jpg"; id = 77; taken = now * 1000; added = now }; val far = Media().apply { path = "/x/far.jpg"; id = 78; taken = now * 1000; added = now - 90L * 86400 }
        assertEquals(listOf("old.jpg", "new.jpg"), Recent.list(listOf(new, far, old)).map { File(it.path).name }); assertEquals(Recent.UNHIDDEN, Recent.of(old).second); assertEquals(Recent.NEW, Recent.of(new).second) }
}
