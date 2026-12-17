package bd.shad.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextTest {
    @Test fun bangla() {
        assertTrue(hasBangla("আমি ভালো আছি"))
        assertFalse(hasBangla("Hello there"))
    }

    @Test fun shortTextStaysWhole() {
        assertEquals(listOf("Hello."), splitText("  Hello.  ", 100))
        assertEquals(emptyList<String>(), splitText("   ", 100))
    }

    @Test fun longTextSplitsAtSentences() {
        val s = (1..60).joinToString(" ") { "Sentence number $it is here." }
        val parts = splitText(s, 200)
        assertTrue(parts.all { it.length <= 200 })
        assertTrue(parts.all { it.endsWith(".") })
        assertEquals(s.replace(" ", ""), parts.joinToString("").replace(" ", ""))
    }

    @Test fun banglaSplitsAtDari() {
        val s = (1..50).joinToString(" ") { "এটা বাক্য নম্বর $it।" }
        val parts = splitText(s, 150)
        assertTrue(parts.all { it.length <= 150 && it.endsWith("।") })
    }
}
