package bd.shad.floorplan

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelTest {
    private fun near(a: Double, b: Double?, eps: Double = 0.01) {
        assertNotNull(b); assertEquals(a, b!!, eps)
    }

    @Test fun parseFeet() {
        val u = Units.FEET
        near(150.0, Fmt.parseLen("12'6\"", u))
        near(150.0, Fmt.parseLen("12' 6", u))
        near(150.0, Fmt.parseLen("12 6", u))
        near(150.0, Fmt.parseLen("12.5", u))
        near(150.0, Fmt.parseLen("150\"", u))
        near(144.0, Fmt.parseLen("12'", u))
        near(150.0, Fmt.parseLen("12 ft 6 in", u))
        near(3.0 * IN_PER_M, Fmt.parseLen("3 m", u))
        near(1.2 * IN_PER_M, Fmt.parseLen("120 cm", u))
        assertNull(Fmt.parseLen("", u))
        assertNull(Fmt.parseLen("abc", u))
        assertNull(Fmt.parseLen("0", u))
        assertNull(Fmt.parseLen("-5", u))
    }

    @Test fun parseMetres() {
        val u = Units.METRES
        near(3.2 * IN_PER_M, Fmt.parseLen("3.2", u))
        near(3.2 * IN_PER_M, Fmt.parseLen("3,2", u))
        near(3.2 * IN_PER_M, Fmt.parseLen("320 cm", u))
        near(3.2 * IN_PER_M, Fmt.parseLen("3200mm", u))
        near(150.0, Fmt.parseLen("12'6\"", u))
    }

    @Test fun formatting() {
        assertEquals("12'6\"", Fmt.ftIn(150.0))
        assertEquals("10'0\"", Fmt.ftIn(119.7))
        assertEquals("144 sq ft", Fmt.area(144.0 * 144.0, Units.FEET))
        assertEquals("3.00 m", Fmt.metres(3 * IN_PER_M))
        assertEquals("12'0\" × 10'0\"", Fmt.size(144.0, 120.0, Units.FEET))
        // what edit() writes can be read back
        for (u in Units.entries) for (v in listOf(37.0, 150.0, 222.5)) {
            near(v, Fmt.parseLen(Fmt.edit(v, u), u), 0.6)
        }
    }

    @Test fun templateAreas() {
        val p = Templates.make(1, "House", Units.FEET, 5.0)
        val f = p.floors.single()
        assertEquals(7, f.rooms.size)
        // 34 ft x 30 ft footprint, fully covered by rooms
        assertEquals(34.0 * 30.0, f.area / 144.0, 0.01)
        assertTrue(f.items.any { it.kind == "stairs" })
        assertEquals(2, f.rooms.count { it.name.startsWith("W") })
        // every door and window sits on some wall
        val segs = Geo.wallSegs(f)
        for (o in f.openings) assertTrue("opening off wall at ${o.x},${o.y}", segs.any { Geo.dist(it, o.x, o.y) < 0.5 })
        assertTrue(Templates.make(0, "Blank", Units.METRES, 5.0).floors.single().isEmpty())
        assertEquals(5, Templates.make(2, "Flat", Units.FEET, 5.0).floors.single().rooms.size)
    }

    @Test fun placeOnWallSnapsToNearestWall() {
        val f = Floor(rooms = listOf(Room(x = 0.0, y = 0.0, w = 120.0, h = 96.0)))
        val o = Geo.placeOnWall(f, 61.0, 3.0, 20.0, 6.0)
        assertNotNull(o)
        assertEquals(0.0, o!!.y, 0.001)
        assertEquals(60.0, o.x, 0.001)
        assertEquals(0.0, o.angle, 0.001)
        val side = Geo.placeOnWall(f, 118.0, 50.0, 20.0, 6.0)!!
        assertEquals(120.0, side.x, 0.001)
        assertEquals(90.0, side.angle, 0.001)
        assertNull(Geo.placeOnWall(f, 60.0, 48.0, 10.0, 6.0))
    }

    @Test fun roomAtPicksSmallest() {
        val big = Room(name = "Big", x = 0.0, y = 0.0, w = 200.0, h = 200.0)
        val small = Room(name = "Small", x = 10.0, y = 10.0, w = 50.0, h = 50.0)
        val f = Floor(rooms = listOf(big, small))
        assertEquals("Small", Geo.roomAt(f, 20.0, 20.0)?.name)
        assertEquals("Big", Geo.roomAt(f, 150.0, 150.0)?.name)
        assertNull(Geo.roomAt(f, 300.0, 300.0))
    }

    @Test fun electricSummary() {
        val r1 = Room(name = "R1", x = 0.0, y = 0.0, w = 120.0, h = 120.0)
        val a = Elec(kind = "board", x = 10.0, y = 10.0, label = "SB1", ways = 4)
        val b = Elec(kind = "light", x = 60.0, y = 60.0)
        val c = Elec(kind = "socket", x = 300.0, y = 10.0)
        val f = Floor(rooms = listOf(r1), elecs = listOf(a, b, c), wires = listOf(Wire(a = a.id, b = b.id)))
        val by = Summary.elecByRoom(f, 2.0)
        assertEquals(listOf("R1", "Outside rooms"), by.map { it.room })
        assertEquals(1, by[0].counts["board"]); assertEquals(1, by[0].counts["light"])
        assertEquals(100.0, Summary.wireTotal(f), 0.001)
        assertEquals("1 switch board, 1 socket, 1 light", Summary.countsText(Summary.elecTotals(f)))
    }

    @Test fun jsonRoundTrip() {
        val p = Templates.make(1, "House", Units.FEET, 5.0).let { p ->
            val f = p.floors[0]
            val e1 = Elec(kind = "board", x = 1.0, y = 2.0, label = "SB1", rot = 1, ways = 6)
            val e2 = Elec(kind = "fan", x = 50.0, y = 50.0)
            p.copy(floors = listOf(
                f.copy(elecs = listOf(e1, e2), wires = listOf(Wire(a = e1.id, b = e2.id)),
                    labels = listOf(Label(text = "North", x = 5.0, y = 5.0, size = 2)),
                    dims = listOf(Dim(x1 = 0.0, y1 = 0.0, x2 = 100.0, y2 = 0.0)),
                    walls = listOf(Wall(x1 = 0.0, y1 = 0.0, x2 = 0.0, y2 = 50.0, thick = 10.0))),
                Floor(name = "First floor")
            ))
        }
        val text = Json.all(listOf(p)).toString()
        val o = JSONObject(text)
        assertTrue(Json.isOurs(o))
        val back = Json.plans(o).single()
        assertEquals(p, back)
        assertFalse(Json.isOurs(JSONObject("{\"app\":\"other\",\"plans\":[]}")))
    }

    @Test fun badJsonStillLoads() {
        val o = JSONObject("{\"app\":\"syed-floorplan\",\"plans\":[{\"name\":\"X\",\"floors\":[]}]}")
        val p = Json.plans(o).single()
        assertEquals("X", p.name)
        assertEquals(1, p.floors.size)
        assertEquals(Units.FEET, p.units)
    }
}
