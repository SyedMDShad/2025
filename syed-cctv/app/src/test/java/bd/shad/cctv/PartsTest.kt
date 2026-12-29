package bd.shad.cctv

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDateTime

/** The new downloads against a stand-in recorder: every picture once, in order, also after a drop and from a slow recorder. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], application = android.app.Application::class)
class PartsTest {
    private val t0 = LocalDateTime.of(2026, 3, 5, 9, 0, 0)

    /** Downloads [a]..[b] minutes and compares the joined video with what was recorded. Returns the seconds it took. */
    private fun get(r: FakeRecorder, id: String, a: Long, b: Long, during: (File) -> Unit = {}): Double {
        val ctx = RuntimeEnvironment.getApplication(); Store.init(ctx)
        val serial = "T$id"; Store.sites.removeAll { it.serial == serial }; Store.sites += Site(serial, serial, "M", "N", "127.0.0.1")
        val dir = File(ctx.filesDir, "dl/$id"); val from = t0.plusMinutes(a); val to = t0.plusMinutes(b)
        val plan = PartPlan.make(dir, listOf(r.seg), from, to)
        assertEquals((b - a) * 60.0, plan.total, 0.1)
        val s = System.nanoTime(); val th = Thread { during(dir) }.apply { start() }
        PartRunner(serial, 1, plan, listOf(r.seg), { r.ep }, {}) {}.run()
        th.join(); val took = (System.nanoTime() - s) / 1e9
        val all = File(dir, "all.ps"); assertTrue(all.outputStream().buffered().use { o -> Join.run(plan.parts.map { it.file }, LongArray(plan.parts.size) { (plan.parts[it].secs * 90000).toLong() }, o) })
        val heard = ArrayList<Sound>()
        val got = PsFrames(all.inputStream()) { heard += it }.let { f -> generateSequence { f.next() }.toList() }
        val want = r.frames.filter { it.ts in a * 60 * 90000..(b * 60 + 4) * 90000 }
        println("$id: ${"%.1f".format((b - a) * 60 / took)}x, parts ${plan.parts.size}, at once ${r.peak}, refused ${r.refused}, whole ${r.wholeReads}")
        assertEquals("first picture", Nal.mark(want.first().nals, false), Nal.mark(got.first().nals, false))
        for (i in got.indices) { assertEquals("picture $i", Nal.mark(want[i].nals, false), Nal.mark(got[i].nals, false)); assertEquals("time $i", want[i].ts - want[0].ts, got[i].ts - got[0].ts) }
        // every piece of sound once, in order, and at its own time beside the pictures
        val s0 = want.first().ts
        val sound = r.sounds.filter { it.ts >= s0 }
        assertTrue("sound pieces ${heard.size}", heard.size >= ((b - a) * 60 - 1) * 25)
        for (i in heard.indices) { assertEquals("sound $i", sound[i].data.toList(), heard[i].data.toList()); assertTrue("sound time $i", kotlin.math.abs((sound[i].ts - s0) - (heard[i].ts - got[0].ts)) <= 3600) }
        val need = want.count { it.ts < b * 60 * 90000 }; assertTrue("${got.size} of $need", got.size >= need)
        return took
    }

    @Test fun moreAtOnceUntilTheRecorderRefuses() { val r = FakeRecorder(t0, 1800, 30.0, 5); try { get(r, "a", 5, 25); assertTrue("at once ${r.peak}", r.peak.get() in 4..5) } finally { r.close() } }
    @Test fun aDropCostsNothingThatIsHere() { val r = FakeRecorder(t0, 1800, 40.0, 4)
        try { var kept = 0; get(r, "b", 0, 20) { d -> while (d.listFiles()!!.count { it.name.endsWith(".part") } < 2) Thread.sleep(50); val old = d.listFiles()!!.filter { it.name.endsWith(".part") }.associate { it.name to it.lastModified() }
            r.drop(5000); kept = old.size; Thread.sleep(500); for ((n, m) in old) assertEquals(m, File(d, n).lastModified()) }; assertTrue(kept >= 2) } finally { r.close() } }
    @Test fun aSlowRecorderIsReadAsAWholeFile() { val r = FakeRecorder(t0, 3600, 4.0, 2, httpBps = 700_000.0); try { get(r, "c", 10, 50); assertTrue(r.wholeReads.get() >= 2) } finally { r.close() } }
    @Test fun aRecorderThatCutsClips() { val r = FakeRecorder(t0, 1800, 1.0, 1, clips = true); try { get(r, "d", 3, 28); assertEquals("clip", Store.dlMode("Td")); assertEquals(0, r.peak.get()) } finally { r.close() } }

    @Test fun soundOnlyInTheFile() { val r = FakeRecorder(t0, 1800, 30.0, 5, voice = false); try { Store.init(RuntimeEnvironment.getApplication()); Store.setDlMode("Te", "rtsp"); get(r, "e", 5, 15); assertTrue(r.wholeReads.get() >= 1) } finally { r.close() } }

    @Test fun plan() {
        fun s(a: Int, b: Int) = Seg(t0.plusSeconds(a.toLong()), t0.plusSeconds(b.toLong()), "")
        assertEquals(11, PartPlan.cut(listOf(s(0, 9000)), t0.plusMinutes(10), t0.plusMinutes(65)).size)
        assertEquals("one short clip stays whole", 1, PartPlan.cut(listOf(s(0, 9000)), t0, t0.plusSeconds(50)).size)
        val c = PartPlan.cut(listOf(s(0, 600), s(600, 1200), s(1500, 1800)), t0, t0.plusSeconds(1700))
        assertEquals(t0, c.first().first); assertEquals(t0.plusSeconds(1700), c.last().second); assertEquals(1400L, c.sumOf { java.time.Duration.between(it.first, it.second).seconds }); assertTrue(c.none { it.first < t0.plusSeconds(1400) && it.second > t0.plusSeconds(1200) })
        assertEquals("motion recordings in a row", 1, PartPlan.cut((0 until 6).map { s(it * 10, it * 10 + 10) }, t0, t0.plusSeconds(60)).size)
    }
}
