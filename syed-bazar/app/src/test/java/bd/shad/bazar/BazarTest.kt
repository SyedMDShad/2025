package bd.shad.bazar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate

class BazarTest {
    companion object {
        @BeforeClass @JvmStatic fun load() { Catalog.loadJson(File("src/main/assets/items.json").readText()) }
    }

    @Test fun eggSearchBringsAllEggs() {
        val bn = Catalog.search("ডিম").map { it.id }
        val en = Catalog.search("eggs").map { it.id }
        for (id in listOf("duck-egg", "chicken-egg-farm-brown", "chicken-egg-deshi", "quail-egg")) {
            assertTrue("$id in ডিম", id in bn); assertTrue("$id in eggs", id in en)
        }
        assertTrue(Catalog.search("dim").any { it.id == "duck-egg" })
    }

    @Test fun oilSearchBringsAllOils() {
        val r = Catalog.search("তেল").map { it.id }
        assertTrue("soybean-oil-bottle" in r && "mustard-oil" in r && "olive-oil" in r)
        assertTrue(Catalog.search("oil").any { it.id == "olive-oil" })
        assertTrue(Catalog.search("olive").first().id.startsWith("olive-oil"))
    }

    @Test fun plurals() {
        assertEquals("potato", Catalog.plainWord("potatoes"))
        assertEquals("glass", Catalog.plainWord("glasses"))
        assertEquals("glass", Catalog.plainWord("glass"))
        assertEquals("egg", Catalog.plainWord("eggs"))
    }

    @Test fun everyItemHasACategory() {
        val cats = Catalog.categories.map { it.id }.toSet()
        assertTrue(Catalog.items.size > 400)
        Catalog.items.forEach { assertTrue(it.id, it.cat in cats); assertTrue(it.id, it.unit in Units.ALL) }
        assertEquals(Catalog.items.size, Catalog.items.map { it.id }.toSet().size)
    }

    @Test fun weekStartsSaturday() {
        val s = Spend.span(Period.WEEK, LocalDate.of(2026, 12, 20))
        assertEquals(DayOfWeek.SATURDAY, s.from.dayOfWeek)
        assertEquals(s.from.plusDays(6), s.to)
    }

    @Test fun spendingCountsOnlySavedListsAndProfiles() {
        val d = LocalDate.of(2026, 12, 20)
        val a = ShopList(profileId = "home", areaId = "dhaka", date = d, status = "done",
            items = listOf(ListItem(itemId = "duck-egg", qty = 2.0, bought = true, paid = 120.0), ListItem(text = "x", qty = 1.0)))
        val b = ShopList(profileId = "madrasa", areaId = "dhaka", date = d, status = "planned", items = listOf(ListItem(text = "y", paid = 50.0, bought = true)))
        val cart = ShopList(profileId = "home", areaId = "dhaka", date = d, status = "draft", items = listOf(ListItem(text = "z", paid = 999.0)))
        val span = Spend.span(Period.DAY, d)
        assertEquals(170.0, Spend.total(Spend.lines(listOf(a, b, cart), span, null)), 0.001)
        assertEquals(120.0, Spend.total(Spend.lines(listOf(a, b, cart), span, "home")), 0.001)
        assertEquals(0.0, Spend.total(Spend.lines(listOf(a, b), Spend.span(Period.DAY, d.minusDays(1)), null)), 0.001)
    }

    @Test fun listSurvivesJson() {
        val l = ShopList(profileId = "home", areaId = "chilahati", date = LocalDate.of(2026, 1, 2), status = "done",
            items = listOf(ListItem(itemId = "duck-egg", unit = "hali", qty = 1.5, bought = true, paid = 99.5)))
        val back = ShopList.fromJson(org.json.JSONObject(l.toJson().toString()))
        assertEquals(l, back)
    }
}
