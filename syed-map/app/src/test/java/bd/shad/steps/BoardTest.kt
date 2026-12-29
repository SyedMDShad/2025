package bd.shad.steps

import com.shad.syed.core.Api
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate

/** The boxes of the page, the body, and the sums of days, weeks, months and years. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class BoardTest {
    private val c get() = RuntimeEnvironment.getApplication()
    @Before fun begin() { Api.init(c); Api.sp.edit().clear().commit(); Board.again() }
    @Test fun order() {
        val first = Board.read(null).map { it.key }; assertEquals(10, first.size); assertEquals(first, Board.read("nonsense").map { it.key })
        val x = Board.read("""[{"k":"share","w":false,"s":true,"on":false},{"k":"gone"},{"k":"today","w":true},{"k":"today"}]"""); assertEquals(10, x.size); assertEquals(first.toSet(), x.map { it.key }.toSet())
        assertEquals("share", x[0].key); assertFalse(x[0].wide); assertTrue(x[0].small); assertFalse(x[0].on); assertEquals("chart", x[x.indexOfFirst { it.key == "today" } + 1].key)
        Board.move(0, 3); assertEquals("today", Board.all()[3].key); Board.again(); assertEquals("today", Board.all()[3].key); Board.reset(); assertEquals(first, Board.all().map { it.key }) }
    @Test fun body() {
        assertEquals(0.75, Body.step(), 1e-9); Api.sp.edit().putInt("st_height", 163).putInt("st_len", 70).commit(); assertEquals("what was set before 1.5 stays", 0.70, Body.step(), 1e-9); assertEquals(64, Body.inches)
        Body.setOwn(0); assertEquals("2 ft 2.5 in", Body.feet(Body.step())); Body.setOwn(711); assertEquals("2 ft 4 in", Body.feet(Body.step())); assertTrue(Body.auto(64, 75) < Body.auto(64, 30)); assertEquals("1 ft 0 in", Body.feet(0.3048)) }
    @Test fun spans() {
        val t = LocalDate.of(2026, 12, 29); val o = HashMap<String, Double>(); var d = LocalDate.of(2025, 3, 3); while (!d.isAfter(t)) { o["$d"] = 1000.0; d = d.plusDays(1) }; o["2026-12-21"] = 5000.0; val x = Data(t, o)
        assertEquals(LocalDate.of(2025, 3, 3), x.first); val m = x.span(Span.MONTH); assertEquals(33000.0, m.total, 0.1); assertEquals(29, m.days.size); assertEquals(31, m.bits.size); assertTrue(m.bits[30].later); assertEquals(LocalDate.of(2026, 12, 21), m.best!!.key); assertNull(m.step(1)); assertEquals("14% more than the same days of November", m.compared())
        assertEquals("November 2026", m.step(-1)!!.title); assertNull(x.span(Span.MONTH, x.first).step(-1)); assertEquals(x.total, x.span(Span.ALL).total, 0.1); assertEquals(2, x.span(Span.ALL).bits.size); assertEquals(x.total, x.months.values.sum(), 0.1); assertEquals(x.total, x.weeks.values.sum(), 0.1)
        assertEquals("Today, Tue 29 Dec", x.span(Span.DAY).title); assertEquals("Yesterday, Mon 28 Dec", x.span(Span.DAY).step(-1)!!.title); assertEquals("Today", x.span(Span.DAY).step(-1)!!.step(1)!!.short); assertEquals(12, x.span(Span.YEAR).bits.size) }
}
