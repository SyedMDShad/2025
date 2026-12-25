package bd.shad.kitchen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LogicTest {
    @Before fun english() { L.bn = false }

    // ---------- ingredient amounts ----------

    @Test fun parsesAmounts() {
        val a = Ingredients.parse("1 1/2 cups rice")
        assertEquals(1.5, a.qty!!, 1e-9); assertEquals("cups", a.unit); assertEquals("rice", a.rest)
        val b = Ingredients.parse("500 g chicken")
        assertEquals(500.0, b.qty!!, 1e-9); assertEquals("g", b.unit)
        val c = Ingredients.parse("2-3 green chillies")
        assertEquals(2.0, c.qty!!, 1e-9); assertEquals(3.0, c.qtyTo!!, 1e-9); assertEquals("", c.unit)
        val d = Ingredients.parse("1½ tsp salt")
        assertEquals(1.5, d.qty!!, 1e-9); assertEquals("tsp", d.unit)
        assertNull(Ingredients.parse("oil for deep frying").qty)
        assertTrue(Ingredients.parse("Marinade:").header)
    }

    @Test fun scalesAmounts() {
        assertEquals("3 cups rice", Ingredients.scale("1 1/2 cups rice", 2.0))
        assertEquals("750 g chicken", Ingredients.scale("500 g chicken", 1.5))
        assertEquals("1 kg chicken, cut", Ingredients.scale("1 kg chicken, cut", 1.0))
        assertEquals("½ tsp turmeric powder", Ingredients.scale("1 tsp turmeric powder", 0.5))
        assertEquals("4-6 green chillies", Ingredients.scale("2-3 green chillies", 2.0))
        assertEquals("oil for deep frying", Ingredients.scale("oil for deep frying", 3.0))
        assertEquals("1¼ cups milk", Ingredients.scale("1 1/4 cups milk", 1.000001))
    }

    @Test fun findsMinutesInSteps() {
        assertEquals(10, Ingredients.minutesIn("Cook for 8-10 minutes until golden."))
        assertEquals(60, Ingredients.minutesIn("Cover and cook for 1 hour."))
        assertNull(Ingredients.minutesIn("Serve hot."))
        assertNull(Ingredients.minutesIn("Heat the oven to 180°C"))
    }

    // ---------- halal check ----------

    @Test fun eNumbers() {
        assertEquals(HalalStatus.HARAM, HalalDb.findCode("E120")!!.status)
        assertEquals(HalalStatus.HARAM, HalalDb.findCode("e120")!!.status)
        assertEquals(HalalStatus.DOUBTFUL, HalalDb.findCode("E471")!!.status)
        assertEquals(HalalStatus.DOUBTFUL, HalalDb.findCode("INS 471")!!.status)
        assertEquals(HalalStatus.HALAL, HalalDb.findCode("E330")!!.status)
        assertTrue(HalalDb.eNumbers.size > 200)
    }

    @Test fun ingredientLists() {
        val pork = HalalCheck.analyze("Wheat flour, sugar, pork gelatine, salt")
        assertEquals(HalalStatus.HARAM, pork.status)

        val fish = HalalCheck.analyze("Sugar, glucose syrup, fish gelatin, citric acid (E330)")
        assertEquals(HalalStatus.HALAL, fish.status)

        val e471 = HalalCheck.analyze("Flour, palm oil, emulsifier (E471), salt")
        assertEquals(HalalStatus.DOUBTFUL, e471.status)

        val labelled = HalalCheck.analyze("Flour, emulsifier E471, Halal certified")
        assertEquals(HalalStatus.HALAL, labelled.status)
        assertTrue(labelled.labelledHalal)

        val carmine = HalalCheck.analyze("Sugar, colour: E120")
        assertEquals(HalalStatus.HARAM, carmine.status)

        val plain = HalalCheck.analyze("Rice, water, salt, turmeric")
        assertEquals(HalalStatus.HALAL, plain.status)
        assertEquals("Looks halal", plain.headline)

        val unknown = HalalCheck.analyze("Sugar, E9999")
        assertEquals(HalalStatus.UNKNOWN, unknown.status)

        val vegGly = HalalCheck.analyze("Water, vegetable glycerine, flavour")
        assertFalse(vegGly.findings.any { it.status == HalalStatus.DOUBTFUL })

        val wine = HalalCheck.analyze("Pasta, tomato, red wine, basil")
        assertEquals(HalalStatus.HARAM, wine.status)

        val vinegar = HalalCheck.analyze("Water, wine vinegar, salt")
        assertTrue(vinegar.status != HalalStatus.HARAM)

        // "E330 citric" must not be read as E330c.
        val f = HalalCheck.analyze("acidity regulator E330 citric acid").findings
        assertTrue(f.any { it.key == "E330" })

        val offTags = HalalCheck.analyze("", listOf("en:e471", "en:e330"), emptyList())
        assertEquals(HalalStatus.DOUBTFUL, offTags.status)

        assertEquals("Nothing to check", HalalCheck.analyze("").headline)
    }

    @Test fun lookups() {
        assertEquals(HalalStatus.HARAM, HalalCheck.lookup("E120").first().status)
        assertEquals(HalalStatus.DOUBTFUL, HalalCheck.lookup("471").first().status)
        assertTrue(HalalCheck.lookup("gelatin").isNotEmpty())
        assertTrue(HalalCheck.lookup("x").isEmpty())
    }

    // ---------- recipes and data ----------

    @Test fun startersAreSound() {
        val all = Starters.all
        assertTrue(all.size >= 30)
        assertEquals(all.size, all.map { it.id }.toSet().size)
        all.forEach { r ->
            assertTrue(r.title, r.ingredients.isNotEmpty())
            assertTrue(r.title, r.steps.isNotEmpty())
            assertTrue(r.title, r.category in Categories)
            assertTrue(r.title, r.cuisine in Cuisines)
            // Built-in recipes must themselves pass the halal check (nothing haram written into them).
            val v = HalalCheck.analyze(r.ingredients.joinToString(", "))
            assertTrue("${r.title}: ${v.findings}", v.status != HalalStatus.HARAM)
        }
    }

    @Test fun recipeJsonRoundTrip() {
        val r = Starters.all.first().copy(id = "x1", builtIn = false, baseId = "s-murgir-jhol", photo = "p.jpg", createdAt = 5, updatedAt = 6)
        val back = Recipe.fromJson(org.json.JSONObject(r.toJson().toString()))
        assertEquals(r.copy(builtIn = false), back)
        val noPhoto = Recipe.fromJson(org.json.JSONObject(r.copy(photo = null).toJson().toString()))
        assertNull(noPhoto.photo)
        assertTrue(r.asText(2.0, 8).contains("Serves 8"))
    }

    @Test fun foodFactsParsing() {
        val body = """{"code":"3017620422003","product":{"product_name":"Nutella","brands":"Ferrero, Nutella","ingredients_text_en":"Sugar, palm oil, hazelnuts 13%, skimmed milk powder 8.7%, fat-reduced cocoa 7.4%, emulsifier: lecithins (soya), vanillin","additives_tags":["en:e322","en:e322i"],"labels_tags":["en:no-gluten"]},"status":1,"status_verbose":"product found"}"""
        val r = FoodFacts.parse("3017620422003", body)
        assertTrue(r is FoodFacts.Result.Found)
        val p = (r as FoodFacts.Result.Found).product
        assertEquals("Nutella", p.name); assertEquals("Ferrero", p.brand)
        assertNotNull(p.ingredients)
        assertEquals(HalalStatus.HALAL, HalalCheck.analyze(p.ingredients, p.additives, p.labels).status)
        assertTrue(FoodFacts.parse("1", """{"status":0,"status_verbose":"product not found"}""") is FoodFacts.Result.NotFound)
        assertTrue(FoodFacts.isBarcode("8941100500019")); assertFalse(FoodFacts.isBarcode("E471"))
    }

    @Test fun banglaTitlesForEveryStarter() {
        Starters.all.forEach { assertNotNull(it.id, L.bnTitle(it.id)) }
    }

    @Test fun banglaRecipeContentMatches() {
        Starters.all.forEach { r ->
            val b = Bn.recipes[r.id.removePrefix("s-")]
            assertNotNull(r.id, b)
            assertEquals(r.id, r.ingredients.size, b!!.ing.size)
            assertEquals(r.id, r.steps.size, b.steps.size)
            r.ingredients.zip(b.ing).forEach { (e, x) -> assertEquals("${r.id}: $x", Ingredients.parse(e).qty != null, Ingredients.parse(x).qty != null) }
        }
    }

    @Test fun banglaScaling() {
        assertEquals("⅓ কেজি গরুর মাংস", Ingredients.scale("1 কেজি গরুর মাংস", 2.0 / 6))
        assertEquals("1টি বড় পেঁয়াজ", Ingredients.scale("3টি বড় পেঁয়াজ", 2.0 / 6))
        assertEquals("250 গ্রাম চাল", Ingredients.scale("৫০০ গ্রাম চাল", 0.5))
        assertEquals(10, Ingredients.minutesIn("8-10 মিনিট ভেজে সোনালি করুন।"))
        assertEquals(60, Ingredients.minutesIn("১ ঘণ্টা রাখুন।"))
    }
}
