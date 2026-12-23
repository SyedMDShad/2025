package bd.shad.store

import org.junit.Assert.assertEquals
import org.junit.Test

class FinderTest {
    private fun e(
        no: Int, name: String, cat: String = "Tools", about: String = "", words: String = "",
        at: String = "2026-12-01", installed: Boolean = false, update: Boolean = false
    ) = Entry(name, no, name, about, cat, words, at, installed, update)

    private val all = listOf(
        e(0, "SYED Extra", at = "2026-12-09"),
        e(16, "SYED Gold", "Money", words = "price সোনা", at = "2026-12-05", installed = true, update = true),
        e(1, "SYED Photo Gallery", at = "2026-12-02"),
        e(28, "Gallery", "Media", about = "photos and videos", at = "2026-12-20", installed = true),
        e(160, "SYED Clock"),
        e(6, "SYED Map", about = "gold shops nearby")
    )

    private fun ids(q: String = "", sort: Sort = Sort.NUMBER, show: Show = Show.ALL, cat: String? = null) =
        Finder.find(all, q, sort, show, cat).map { it.no }

    @Test fun foldsText() {
        assertEquals("no 16", Finder.fold("  No.  ১৬ "))
        assertEquals("সোনা", Finder.fold("সোনা"))
    }

    @Test fun numberComesFirst() {
        for (q in listOf("16", "১৬", "no 16", "#16")) assertEquals(q, listOf(16, 160), ids(q))
        assertEquals(listOf(1, 16, 160), ids("1"))
        assertEquals(listOf(16, 160), ids("16", Sort.NAME).sorted())
        assertEquals(16, ids("16", Sort.NAME).first())
    }

    @Test fun ranksNameBeforeAbout() {
        assertEquals(listOf(28, 1), ids("gallery"))
        assertEquals(listOf(16, 6), ids("gold"))
        assertEquals(listOf(16), ids("সোনা"))
        assertEquals(1, ids("syed photo gal").first())
        assertEquals(emptyList<Int>(), ids("gold zebra"))
    }

    @Test fun allowsOneMistake() {
        assertEquals(listOf(1, 28), ids("galery"))
        assertEquals(listOf(160), ids("clocj"))
        assertEquals(emptyList<Int>(), ids("mqp"))
    }

    @Test fun filters() {
        assertEquals(listOf(16), ids(show = Show.UPDATES))
        assertEquals(listOf(16, 28), ids(show = Show.ON_PHONE))
        assertEquals(listOf(1, 6, 160, 0), ids(show = Show.NOT_YET))
        assertEquals(listOf(28), ids(cat = "Media"))
        assertEquals(listOf(1), ids("gallery", show = Show.NOT_YET))
    }

    @Test fun sorts() {
        assertEquals(listOf(1, 6, 16, 28, 160, 0), ids())
        assertEquals(listOf(28, 0, 16, 1), ids(sort = Sort.NEWEST).take(4))
        assertEquals(listOf(160, 0, 28, 16, 6, 1), ids(sort = Sort.NAME))
    }
}
