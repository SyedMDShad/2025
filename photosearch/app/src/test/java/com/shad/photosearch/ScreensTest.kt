package com.shad.photosearch

import android.content.Intent
import android.os.Looper
import com.shad.syed.core.Host
import com.shad.syed.core.Screen
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/** Opens the pages for real, so that a page that crashes at once never reaches the Store again. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], application = android.app.Application::class, qualifiers = "w412dp-h915dp-xxhdpi")
class ScreensTest {
    private fun rest() { repeat(12) { Thread.sleep(40); shadowOf(Looper.getMainLooper()).idle() } }
    private fun file(n: String, t: String) = File(Safe.storage, n).apply { parentFile?.mkdirs(); writeText(t) }
    @Before fun begin() { org.robolectric.shadows.ShadowEnvironment.addExternalDir("phone"); val c = org.robolectric.RuntimeEnvironment.getApplication(); com.shad.syed.core.Api.init(c); Notes.init(c); Recent.init(c) }

    @Test fun textOpens() { val f = file("Download/list.txt", "rice 5 kg\nমুরগি 2 কেজি"); val c = Robolectric.buildActivity(FileActivity::class.java, Intent().putExtra("path", f.path)).setup(); rest(); assertFalse(c.get().isFinishing); c.pause().stop().destroy() }
    /** this machine cannot draw a PDF, but opening one must never end in a crash */
    @Test fun pdfOpens() { val f = file("Download/paper.pdf", "%PDF-1.4 broken"); val c = Robolectric.buildActivity(FileActivity::class.java, Intent().putExtra("path", f.path)).setup(); rest(); c.pause().stop().destroy() }
    @Test fun activities() { for (k in listOf(CollageActivity::class.java, CutoutActivity::class.java, LiveActivity::class.java, StudioActivity::class.java, PhotoEditor::class.java, CameraActivity::class.java, PickActivity::class.java, ViewerActivity::class.java, NearActivity::class.java, VideoActivity::class.java, SongActivity::class.java)) try { Robolectric.buildActivity(k).get() } catch (e: Throwable) { throw AssertionError("${k.simpleName} cannot even be made", e) } }
    @Test fun pages() { org.robolectric.Shadows.shadowOf(org.robolectric.RuntimeEnvironment.getApplication()).declareComponentUnbindable(android.content.ComponentName(org.robolectric.RuntimeEnvironment.getApplication(), MusicService::class.java)); val c = Robolectric.buildActivity(HomeActivity::class.java, Intent(Intent.ACTION_MAIN)).setup(); rest(); val a = c.get(); val m = { n: String, s: Screen -> try { a.open(n, s); rest(); a.pop() } catch (e: Throwable) { throw AssertionError("$n crashes", e) } }
        m("Settings", SettingsPage(a)); m("Look", LookPage(a)); m("Files", FilesPage(a)); m("Clean", CleanPage(a)); m("Bin", BinPage(a)); m("Recent", RecentPage(a)); Notes.open.all().add(Note(5, "Bazar", true, arrayListOf(Line("Rice", true), Line("Oil")), 2, true)); Notes.open.all().add(Note(6, "", false, arrayListOf(Line("Text")))); m("Notes", NotesPage(a)); m("Home", HomePage(a)); m("Walls", WallPage(a)); m("Arrange", ArrangePage(a, "tools")); m("People", PeoplePage(a)); m("Share", SharePage(a)); m("Scan", ScanPage(a)); m("Scanned", ScansPage(a)); m("New PDF", BuildPage(a)); m("List", NotePage(a, Note(5, "Bazar", true, arrayListOf(Line("Rice", true), Line("Oil"))), false)); m("Note", NotePage(a, Note(6, "Plan", false, arrayListOf(Line("Text")), 3), false)); m("All files", AllPage(a)); m("Music", MusicPage(a)); m("Search", SearchPage(a)); m("App icon", FacePage(a)); m("Electricity", PowerPage(a)); m("Capture", CapturePage(a)); m("Clean voice", HushPage(a)); m("Paper", PaperPage(a)); for (t in listOf("Viewing", "Private", "Text in pictures")) m(t, OptPage(a, t)); c.pause() }

    /** the tools stand in their groups; what was turned off before the groups stays off, and an own order stays inside its group */
    @Test fun boxes() { val sp = com.shad.syed.core.Api.sp; sp.edit().clear().commit(); val l = Boxes.places("tools"); assertEquals(Boxes.TOOLS.map { it.id }, l.map { it.box.id }); assertTrue(l.all { it.on }); assertEquals(Boxes.GROUPS, l.map { it.box.group }.distinct()); assertEquals(26, l.size)
        for (id in "files near edit notes video compress capture player music audio hush voice collage wall gphotos drive clean power scan paper".split(" ")) assertTrue("$id is still there", l.any { it.box.id == id })
        sp.edit().putString("boxes_tools", "files:1:1,near:2:1,edit:1:0,notes:1:1").commit(); val m = Boxes.places("tools"); assertEquals(Boxes.TOOLS.map { it.id }, m.map { it.box.id }); assertEquals(listOf("edit"), m.filter { !it.on }.map { it.box.id })
        sp.edit().putString("boxes_tools2", "notes:1:1,files:1:0,wall:1:1").commit(); val k = Boxes.places("tools"); assertEquals(listOf("wall", "edit"), k.take(2).map { it.box.id }); assertEquals(listOf("notes", "files", "scan", "paper"), k.filter { it.box.group == "Doc" }.map { it.box.id }); assertEquals(26, k.size); assertFalse(k.first { it.box.id == "files" }.on)
        sp.edit().clear().putString("boxes_albums", "private:1:1,bin:1:1,recent:1:1").commit(); assertEquals("Private lives in Settings now", listOf("bin", "recent", "favorites", "videos", "screenshots", "camera"), Boxes.places("albums").map { it.box.id }); sp.edit().clear().commit() }
    private fun words(s: String) = Groups.sort(Db.norm(s))
    @Test fun documents() { val para = "The committee met in the main office and agreed that the work on the northern building will begin after the monsoon season with the money already collected from donors and members of the society. "
        assertEquals(listOf("g:docs"), words("Government of Bangladesh. Subject: permission. Dear Sir, $para$para Signature and date, authorized officer."))
        assertTrue(words(para + para).isEmpty())   // a long post without any sign of a paper
        val noise = StringBuilder(); val r = java.util.Random(4); repeat(400) { repeat(1 + r.nextInt(4)) { "কখগঘচছজঝটঠডঢ।|.,-০১২".let { x -> noise.append(x[r.nextInt(x.length)]) } }; noise.append(' ') }; assertTrue("a reader's nonsense", words(noise.toString() + " তারিখ").isEmpty())
        assertTrue(words("beautiful sunset with memory of the decgh serums").isEmpty())
        assertEquals(listOf("g:medical"), words("Dr Rahman MBBS, FCPS. Patient name Karim. Tab napa 500 mg")) }
    @Test fun paper() { val n = 64; val r = java.util.Random(1); fun rgb(a: Int, b: Int, c: Int) = (255 shl 24) or (a shl 16) or (b shl 8) or c
        val page = IntArray(n * n) { val x = it % n; val y = it / n; if (x < 6 || y < 5 || x > 58 || y > 60) rgb(120, 80, 50) else if (y % 4 == 0 && r.nextInt(10) < 6) rgb(90, 90, 95) else rgb(225, 222, 214) }
        val field = IntArray(n * n) { if (it / n < 20) rgb(120, 170, 235) else rgb(60 + r.nextInt(50), 120 + r.nextInt(40), 40) }
        assertTrue("page ${Paper.share(page, n)}", Groups.isPaper(Paper.share(page, n), 0f)); assertFalse("field ${Paper.share(field, n)}", Groups.isPaper(Paper.share(field, n), 0f)); assertFalse(Groups.isPaper(90, 0.2f)) }
    @Test fun lowerQuality() { fun m(w: Int, h: Int, b: Long, s: Long) = Media().apply { width = w; height = h; bucket = b; size = s }
        val a = m(4000, 3000, 1, 5_000_000); assertTrue(Alike.maybe(a, m(1600, 1200, 2, 300_000))); assertFalse("two shots of one camera", Alike.maybe(a, m(4000, 3000, 1, 5_100_000))); assertFalse(Alike.maybe(a, m(1600, 1600, 2, 300_000))); assertEquals(a, listOf(m(1600, 1200, 2, 300_000), a).sortedWith(Alike.BEST)[0])
        val r = java.util.Random(2); val p = IntArray(48 * 48) { r.nextInt(200) }; assertTrue(Alike.same(p, IntArray(p.size) { p[it] + r.nextInt(5) })); assertFalse("a face that moved", Alike.same(p, IntArray(p.size) { val x = it % 48; val y = it / 48; if (x in 12..17 && y in 12..17) 230 else p[it] })) }
}
