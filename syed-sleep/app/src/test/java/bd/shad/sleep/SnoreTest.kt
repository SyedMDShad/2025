package bd.shad.sleep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SnoreTest {
    private fun run(sens: Int): Pair<Int, List<ClipInfo>> {
        val pcm = TestSound.night()
        val clips = ArrayList<ClipInfo>()
        val sink = object : ClipSink {
            override fun open(index: Int, startSample: Long) {}
            override fun write(buf: ShortArray, off: Int, len: Int) {}
            override fun close(keep: Boolean) {}
        }
        val eng = SnoreEngine(sens, sink) { clips.add(it) }
        val f = ShortArray(FRAME)
        var i = 0
        while (i + FRAME <= pcm.size) { System.arraycopy(pcm, i, f, 0, FRAME); eng.feed(f); i += FRAME }
        eng.finish()
        return eng.snoreCount to clips
    }

    @Test fun findsEverySnoreAndNothingElse() {
        for (sens in 0..2) {
            val (count, clips) = run(sens)
            assertEquals("snores at sensitivity $sens", TestSound.EXPECTED_SNORES, count)
            // Talking at 125 s, a door at 140 s and talking at 150 s must not make a clip.
            assertTrue(clips.none { it.endSample > SAMPLE_RATE * 122L && it.startSample > SAMPLE_RATE * 118L })
            assertTrue(clips.all { it.startSample >= SAMPLE_RATE * 28L })
        }
    }

    @Test fun quietRoomSavesNothing() {
        val sink = object : ClipSink {
            override fun open(index: Int, startSample: Long) {}
            override fun write(buf: ShortArray, off: Int, len: Int) {}
            override fun close(keep: Boolean) {}
        }
        var clips = 0
        val eng = SnoreEngine(2, sink) { clips++ }
        val f = ShortArray(FRAME)
        val rnd = java.util.Random(1)
        repeat(2000) { for (k in f.indices) f[k] = (rnd.nextGaussian() * 50).toInt().toShort(); eng.feed(f) }
        eng.finish()
        assertEquals(0, clips)
    }
}
