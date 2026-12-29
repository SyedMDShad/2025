package bd.shad.cctv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Link codes out of whatever was typed or pasted. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], application = android.app.Application::class)
class CodeTest {
    private val c = "ABCD-EFGH-JKLM-NPQR-STUV-WXYZ"
    @Test fun find() {
        for (t in listOf(c, c.lowercase(), c.replace("-", ""), c.replace("-", " "), "CCTV code: $c", "Here it is $c bye", "code $c.", " ${c.replace("-", "")} \n", c.replace("-", " - "))) assertEquals(t, c, Crypto.find(t))
        for (t in listOf("", "hello", c + "A", c.dropLast(1), "Home phone", "0$c")) assertNull(t, Crypto.find(t))
        repeat(50) { val n = Crypto.newCode(); assertEquals(n, Crypto.find("look: $n")) }
    }
    @Test fun wrong() {
        assertNull(Crypto.wrong("")); assertNull(Crypto.wrong(c)); assertEquals("25 letters, but a code has 24. ", Crypto.wrong(c + "A")); assertNotNull(Crypto.wrong(c.dropLast(1) + "0"))
    }
    @Test fun day() {
        val a = java.time.LocalDateTime.of(2026, 12, 8, 18, 20)
        assertEquals(true, overDay(a, a.plusMinutes(1431))); assertEquals(false, overDay(a, a.plusHours(11))); assertEquals(false, overDay(a.withHour(5), a.withHour(20)))
    }
}
