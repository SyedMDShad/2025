package bd.shad.moving

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class MovingTest {
    @Test fun checklistCoversEveryPhase() {
        val t = Checklist.tasksFor("m1")
        assertEquals(Checklist.count(), t.size)
        assertTrue(t.size >= 40)
        Phase.entries.forEach { p -> assertTrue("phase $p empty", t.any { it.phase == p }) }
        assertEquals(t.size, t.map { it.order }.toSet().size)
        assertTrue(t.any { it.title.contains("bKash", ignoreCase = true) })
        assertTrue(t.any { it.title.contains("meter", ignoreCase = true) })
    }

    @Test fun dueFollowsMovingDay() {
        val move = Move(name = "Test", day = 20000)
        val t = Task(moveId = move.id, title = "Book truck", phase = Phase.WEEK1)
        assertEquals(19993L, t.due(move))
        assertTrue(t.late(move, 19994))
        assertFalse(t.copy(done = true).late(move, 19994))
        assertEquals(19000L, t.copy(dueOverride = 19000).due(move))
        assertNull(t.due(Move(name = "No day")))
    }

    @Test fun progressCounts() {
        val move = Move(name = "M", day = 20000, budget = 1000_00)
        val tasks = listOf(Task(moveId = move.id, title = "a", done = true), Task(moveId = move.id, title = "b"), Task(moveId = "other", title = "c"))
        val boxes = listOf(Box(moveId = move.id, number = 1, status = BoxStatus.PACKED, fragile = true), Box(moveId = move.id, number = 2))
        val ex = listOf(Expense(moveId = move.id, title = "Truck", amount = 500_00, day = 19999))
        val p = Plan.progress(move, tasks, boxes, ex, 19000)
        assertEquals(1, p.tasksDone); assertEquals(2, p.tasksTotal)
        assertEquals(2, p.boxes); assertEquals(1, p.boxesPacked); assertEquals(1, p.fragile)
        assertEquals(500_00L, p.spent); assertEquals(0.5f, p.budgetShare, 0.001f)
        assertEquals(3, Plan.nextBoxNumber(move.id, boxes))
    }

    @Test fun money() {
        assertEquals("1,23,456", Fmt.amount(123456_00))
        assertEquals("Tk 5,000.50", Fmt.tk(5000_50))
        assertEquals(500000L, Fmt.parse("5,000"))
        assertEquals(500000L, Fmt.parse("৫০০০"))
        assertEquals(500050L, Fmt.parse("Tk 5000.5"))
        assertNull(Fmt.parse("abc"))
        assertEquals("5000", Fmt.plain(500000))
    }

    @Test fun search() {
        val b = Box(moveId = "m", number = 12, room = "Kitchen", contents = "Rice cooker, plates", fragile = true)
        assertTrue(Plan.boxMatches("rice", b))
        assertTrue(Plan.boxMatches("kitchen fragile", b))
        assertTrue(Plan.boxMatches("box 12", b))
        assertFalse(Plan.boxMatches("bedroom", b))
        assertFalse(Plan.matches("  ", "anything"))
    }

    @Test fun jsonRoundTrip() {
        val m = Move(name = "Dhaka to village", from = "Dhaka home", to = "Village home", day = 20500, budget = 25000_00, note = "n")
        assertEquals(m, Move.fromJson(JSONObject(m.toJson().toString())))
        val t = Task(moveId = m.id, title = "Gas", phase = Phase.DAY_BEFORE, dueOverride = 20499, remindAt = 123, custom = true, order = 3)
        assertEquals(t, Task.fromJson(JSONObject(t.toJson().toString())))
        val b = Box(moveId = m.id, number = 4, room = "Bedroom", contents = "Quilts", photos = listOf("a.jpg"), fragile = true, destination = "Village home", status = BoxStatus.LOADED)
        assertEquals(b, Box.fromJson(JSONObject(b.toJson().toString())))
        val e = Expense(moveId = m.id, title = "Truck", kind = "Truck / pickup", amount = 8000_00, day = 20500)
        assertEquals(e, Expense.fromJson(JSONObject(e.toJson().toString())))
        val c = Contact(name = "Karim", role = "Labour", phone = "01700000000")
        assertEquals(c, Contact.fromJson(JSONObject(c.toJson().toString())))
    }
}
