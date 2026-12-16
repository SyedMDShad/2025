package bd.shad.build

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class CalcTest {
    private val r = Rates()

    @Test fun lakhGrouping() {
        assertEquals("1,00,000", Fmt.group(100000))
        assertEquals("12,34,567", Fmt.group(1234567))
        assertEquals("999", Fmt.group(999))
        assertEquals("Tk 5,600", Fmt.tk(5600.4))
        assertEquals("2.5", Fmt.num(2.5))
    }

    @Test fun feetParsing() {
        assertEquals(10.5, Feet.parse("10.5")!!, 1e-9)
        assertEquals(10.5, Feet.parse("10'6")!!, 1e-9)
        assertEquals(10.5, Feet.parse("10ft 6in")!!, 1e-9)
        assertEquals(12.0, Feet.parse("12'")!!, 1e-9)
        assertNull(Feet.parse("abc"))
        assertEquals("12'6\"", Fmt.feet(12.5))
    }

    @Test fun paintRoom() {
        // 12 x 10 room, 10 ft high: walls 440, minus door 24.5 and window 20 = 395.5, plus ceiling 120
        val p = Calc.PaintIn(12.0, 10.0, 10.0, ceiling = true)
        assertEquals(515.5, Calc.paintArea(p), 1e-6)
        val res = Calc.paint(p, r)
        assertTrue(res.ok); assertTrue(res.cost > 0)
    }

    @Test fun paintCans() {
        val (b, m, s) = Calc.cans(20.0)
        assertTrue(b * 18.2 + m * 3.64 + s >= 20.0)
    }

    @Test fun tilesFloor() {
        // 12 x 10 floor = 120 sqft, 2x2 ft tiles = 4 sqft each, +10% => 33 pieces, 4 per box => 9 boxes
        val res = Calc.tiles(Calc.TileIn(0, 12.0, 10.0, tileW = 24.0, tileH = 24.0, perBox = 4, wastePct = 10.0, price = 85.0), r)
        assertTrue(res.ok)
        assertTrue(res.lines.any { it.value.contains("33") })
    }

    @Test fun brickWall() {
        // 10 x 10 ft, 10 inch wall = 83.33 cft -> about 960 bricks before waste
        val res = Calc.brickWall(Calc.BrickIn(10.0, 10.0, thicknessIn = 10, wastePct = 0.0), r)
        assertTrue(res.ok)
        assertTrue(res.cost > 960 * r.brick)
    }

    @Test fun concreteAndRod() {
        val c = Calc.concrete(Calc.ConcreteIn(Calc.Element.SLAB, 20.0, 15.0, 5.0), r)
        assertTrue(c.ok && c.cost > 0)
        assertEquals(0.616, Calc.rodKgPerFt(10) / 0.3048, 0.01)
        assertTrue(Calc.rod(Calc.RodIn(12, 40.0, 10), r).ok)
        assertFalse(Calc.plaster(Calc.PlasterIn(0.0), r).ok)
    }

    @Test fun mortarMix() {
        val m = Calc.mortar(10.0, 4.0)
        assertEquals(10.0 * 1.33 / 5, m.cementCft, 1e-6)
        assertEquals(m.cementCft * 4, m.sand, 1e-6)
        assertEquals(m.cementCft / 1.25, m.bags, 1e-6)
    }

    @Test fun dataRoundTrip() {
        val p = Project(name = "My House", budget = 500000.0)
        val w = Worker(projectId = p.id, name = "Karim", wage = 900.0)
        val d = AllData(listOf(p), emptyList(),
            listOf(LogEntry(projectId = p.id, day = "2026-12-16", title = "Cement", amount = 5600.0, photos = listOf("a.jpg"))),
            listOf(w), listOf(Attend(w.id, "2026-12-16", 1.0, 900.0)),
            listOf(Payment(workerId = w.id, projectId = p.id, day = "2026-12-16", amount = 500.0)),
            listOf(Plan(projectId = p.id, name = "Ground", items = listOf(PlanItem(kind = Kind.ROOM, label = "Bed", x = 0.0, y = 0.0, w = 12.0, h = 10.0)))),
            r.copy(cement = 600.0))
        val back = AllData.fromJson(JSONObject(d.toJson().toString()))
        assertTrue(AllData.isOurs(d.toJson()))
        assertEquals(d, back.copy(plans = back.plans.map { it.copy(updated = d.plans[0].updated) }))
        val t = Sums.totals(p, back)
        assertEquals(5600.0, t.logSpent, 0.0)
        assertEquals(400.0, t.labourDue, 0.0)
        assertEquals(6100.0, t.spent, 0.0)
    }
}
