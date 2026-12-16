package bd.shad.cam

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DetectorTest {
    private val n = 64 * 64

    @Test fun stillPictureIsNotMotion() {
        val d = MotionDetector(n)
        val g = IntArray(n) { 100 + (it % 7) }
        d.update(g, 6)
        repeat(5) { assertTrue(d.update(g, 6) < d.trigger(6)) }
    }

    @Test fun movingThingIsMotion() {
        val d = MotionDetector(n)
        d.update(IntArray(n) { 100 }, 6)
        val moved = IntArray(n) { if (it < n / 5) 200 else 100 }
        assertTrue(d.update(moved, 6) > d.trigger(6))
    }

    @Test fun lightsOnIsNotMotion() {
        val d = MotionDetector(n)
        d.update(IntArray(n) { 60 }, 10)
        assertEquals(0f, d.update(IntArray(n) { 160 }, 10))
    }

    @Test fun cryingGivesCryAlert() {
        val s = SoundDetector()
        var got: String? = null
        repeat(100) { s.feed(-15.0, 1200f, 6)?.let { got = it } }
        assertEquals("cry", got)
    }

    @Test fun lowHumGivesLoudNotCry() {
        val s = SoundDetector()
        var got: String? = null
        repeat(100) { s.feed(-15.0, 120f, 6)?.let { got = it } }
        assertEquals("loud", got)
    }

    @Test fun quietRoomGivesNothing() {
        val s = SoundDetector()
        repeat(300) { assertNull(s.feed(-70.0, 1000f, 6)) }
    }

    @Test fun shortBangIsIgnored() {
        val s = SoundDetector()
        repeat(10) { assertNull(s.feed(-5.0, 1000f, 6)) }
        repeat(200) { assertNull(s.feed(-70.0, 1000f, 6)) }
    }
}
