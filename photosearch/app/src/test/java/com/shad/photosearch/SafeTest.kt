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
}
