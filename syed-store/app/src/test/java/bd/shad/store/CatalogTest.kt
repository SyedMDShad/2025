package bd.shad.store

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class CatalogTest {
    private val catalog = CatalogParser.parseCatalog(File("src/main/assets/catalog.json").readText())

    private fun rel(tag: String, apk: String?, draft: Boolean = false, size: Long = 100) =
        """{"tag_name":"$tag","draft":$draft,"prerelease":false,"published_at":"2026-12-16T20:00:00Z","body":null,
        "target_commitish":"abc","assets":[${if (apk == null) "" else """{"name":"$apk","size":$size,"state":"uploaded","browser_download_url":"https://x/$apk"}"""}]}"""

    @Test fun catalogLoads() {
        assertTrue(catalog.apps.size >= 20)
        assertEquals(catalog.apps.size, catalog.apps.map { it.id }.toSet().size)
        assertEquals(catalog.apps.size, catalog.apps.map { it.pkg }.toSet().size)
        assertTrue(catalog.apps.any { it.id == SELF_ID && it.pkg == "bd.shad.store" })
    }

    @Test fun picksNewestBuildAndSkipsDrafts() {
        val page = "[" + listOf(
            rel("seba-build-9", "syed-seba.apk"), rel("seba-build-12", "syed-seba.apk"), rel("seba-build-10", "syed-seba.apk"),
            rel("seba-signing-key", "x.apk", draft = true), rel("gold-build-99", "g.apk", draft = true), rel("gold-build-6", "syed-gold.apk")
        ).joinToString(",") + "]"
        val out = CatalogParser.group(catalog, listOf(page)).associateBy { it.app.id }
        assertEquals(12, out["seba"]!!.latest!!.build)
        assertEquals(6, out["gold"]!!.latest!!.build)
        assertNull(out["tax"]!!.latest)
    }

    @Test fun prefixesDoNotMixUp() {
        val page = "[" + listOf(
            rel("build-build-2", "syed-build.apk"), rel("v1.0.5", "NetPulse.apk"), rel("photosearch-v1.0.6", "SyedGallery.apk"),
            rel("apps-v1.0.7", "ai.apk"), rel("map-data", null), rel("hotspot-relay-build-6", "hotspot-relay.apk")
        ).joinToString(",") + "]"
        val out = CatalogParser.group(catalog, listOf(page)).associateBy { it.app.id }
        assertEquals(2, out["build"]!!.latest!!.build)
        assertEquals(6, out["gallery"]!!.latest!!.build)
        // NetPulse and Hotspot were taken off the store: their tags are ignored now.
        assertNull(out["netpulse"]!!.latest)
        assertNull(out["hotspot"]!!.latest)
        assertFalse(out.keys.contains("apps"))
        assertFalse(out.values.any { it.app.discovered })
    }

    @Test fun findsNewAppsNotInList() {
        val out = CatalogParser.group(catalog, listOf("[" + rel("quiz-build-3", "syed-quiz.apk") + "]"))
        val q = out.first { it.app.id == "quiz" }
        assertTrue(q.app.discovered)
        assertEquals("bd.shad.quiz", q.app.pkg)
        assertEquals("SYED Quiz", q.app.name)
        assertEquals(3, q.latest!!.build)
    }

    @Test fun actions() {
        val r = Release(5, "x-build-5", "u", "a.apk", 1, "", "", "")
        assertEquals(Action.INSTALL, actionFor(r, null))
        assertEquals(Action.UPDATE, actionFor(r, 4))
        assertEquals(Action.OPEN, actionFor(r, 5))
        assertEquals(Action.OPEN, actionFor(null, 5))
        assertEquals(Action.NONE, actionFor(null, null))
    }

    @Test fun badPagesAreSkipped() {
        val out = CatalogParser.group(catalog, listOf("not json", "[]"))
        assertTrue(out.all { it.latest == null })
    }

    @Test fun indexGivesWhatsNewAndMergesWithOldPages() {
        val idx = """[{"tag_name":"gold-build-7","draft":false,"prerelease":false,"published_at":"2026-12-17T01:00:00Z","body":"",
            "target_commitish":"abc","whats_new":"Faster rates","assets":[{"name":"syed-gold.apk","size":5,"state":"uploaded","browser_download_url":"https://x/g"}]}]"""
        val old = "[" + rel("gold-build-6", "syed-gold.apk") + "," + rel("seba-build-12", "syed-seba.apk") + "]"
        val out = CatalogParser.group(catalog, listOf(old, idx)).associateBy { it.app.id }
        assertEquals(7, out["gold"]!!.latest!!.build)
        assertEquals("Faster rates", out["gold"]!!.latest!!.notes)
        assertEquals(12, out["seba"]!!.latest!!.build)
    }
}
