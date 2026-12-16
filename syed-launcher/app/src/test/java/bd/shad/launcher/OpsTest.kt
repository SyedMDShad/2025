package bd.shad.launcher

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpsTest {
    private fun page(vararg items: Placed) = Page("p", items.toList())

    @Test fun fitsAndFree() {
        val p = page(Placed(ClockItem("c"), Cell(0, 0, 4, 2)), Placed(AppItem("a", "x"), Cell(0, 2)))
        assertFalse(Ops.fits(p, Cell(1, 1), 4, 6))
        assertTrue(Ops.fits(p, Cell(1, 2), 4, 6))
        assertFalse(Ops.fits(p, Cell(3, 5, 2, 1), 4, 6))
        assertEquals(Cell(1, 2), Ops.findFree(p, 1, 1, 4, 6))
        assertNull(Ops.findFree(p, 5, 1, 4, 6))
        assertTrue(Ops.fits(p, Cell(0, 0, 4, 2), 4, 6, exceptId = "c"))
    }

    @Test fun folderShrinksToApp() {
        val l = HomeLayout(listOf(Page("p", listOf(Placed(FolderItem("f", "F", listOf("a", "b")), Cell(0, 0))))), emptyList())
        val out = Ops.removeAppFromFolders(l, "a")
        val i = out.pages[0].items[0].item
        assertTrue(i is AppItem && i.app == "b" && i.id == "f")
    }

    @Test fun addAppMakesNewPageWhenFull() {
        val items = (0 until 4).flatMap { y -> (0 until 4).map { x -> Placed(AppItem("$x$y", "k$x$y"), Cell(x, y)) } }
        val l = HomeLayout(listOf(Page("p", items)), emptyList())
        val out = Ops.addApp(l, "new", 4, 4)
        assertEquals(2, out.pages.size)
        assertEquals("new", (out.pages[1].items[0].item as AppItem).app)
    }

    @Test fun reflowKeepsEverything() {
        val items = (0 until 6).flatMap { y -> (0 until 5).map { x -> Placed(AppItem("$x$y", "k$x$y"), Cell(x, y)) } }
        val l = HomeLayout(listOf(Page("p", items + Placed(WidgetItem("w", 3, "a/b", 0), Cell(0, 0, 5, 2)))), emptyList())
        val out = Ops.reflow(l, 4, 5)
        val ids = out.pages.flatMap { it.items.map { pl -> pl.item.id } }.toSet()
        assertEquals(31, ids.size)
        out.pages.forEach { p ->
            p.items.forEach { pl -> assertTrue(pl.cell.x + pl.cell.w <= 4 && pl.cell.y + pl.cell.h <= 5) }
            for (a in p.items) for (b in p.items) if (a !== b) assertFalse(a.cell.overlaps(b.cell))
        }
    }

    @Test fun jsonRoundTrip() {
        val l = HomeLayout(
            listOf(Page("p1", listOf(Placed(ClockItem("c"), Cell(0, 0, 4, 2)), Placed(FolderItem("f", "Social", listOf("a#0", "b#0")), Cell(1, 3)),
                Placed(WidgetItem("w", 7, "com.x/.W", 10), Cell(0, 4, 2, 2))))),
            listOf(AppItem("d", "dial#0"))
        )
        val back = LayoutJson.fromJson(JSONObject(LayoutJson.toJson(l).toString()))
        assertEquals(l, back)
        assertNotNull(LayoutJson.fromJson(JSONObject("{}")).pages.firstOrNull())
    }

    @Test fun dropEmptyPagesKeepsOne() {
        val l = HomeLayout(listOf(Page("a", emptyList()), Page("b", emptyList())), emptyList())
        assertEquals(1, Ops.dropEmptyPages(l).pages.size)
    }
}
