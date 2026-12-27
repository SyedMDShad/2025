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
            rel("islam-build-9", "syed-islam.apk"), rel("islam-build-12", "syed-islam.apk"), rel("islam-build-10", "syed-islam.apk"),
            rel("islam-signing-key", "x.apk", draft = true), rel("health-build-99", "g.apk", draft = true), rel("health-build-6", "syed-health.apk")
        ).joinToString(",") + "]"
        val out = CatalogParser.group(catalog, listOf(page)).associateBy { it.app.id }
        assertEquals(12, out["islam"]!!.latest!!.build)
        assertEquals(6, out["health"]!!.latest!!.build)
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
        val r = Release(5, "x-build-5", "u", "a.apk", 1, "", "")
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

    @Test fun numbersComeFromTheListAndAreNeverUsedTwice() {
        val live = catalog.apps.filter { !it.pkg.startsWith("removed.") }
        assertTrue(live.filter { it.no == 0 }.toString(), live.all { it.no > 0 && it.cat.isNotEmpty() })
        assertEquals(live.size, live.map { it.no }.toSet().size)
        assertEquals(1, live.first { it.id == SELF_ID }.no)
        assertEquals(10, live.first { it.id == "health" }.no)
    }

    /** A list without the newer fields, and one with things in it that this version does not know. */
    @Test fun otherListsStillRead() {
        val c = CatalogParser.parseCatalog("""{"version":9,"later":{"a":1},"apps":[{"id":"a","pkg":"p.a","tag":"a-build-","x":[1]},7,{"id":"b"}]}""")
        assertEquals(1, c.apps.size); assertEquals(0, c.apps[0].no); assertEquals("a", c.apps[0].name)
    }

    @Test fun roundedSizeGivesWayToTheTrueOne() {
        val web = """[{"tag_name":"health-build-7","published_at":"2026-12-17T01:00:00Z","body":"","assets":[{"name":"g.apk","size":1048576,"exact":false,"browser_download_url":"https://x/g"}]}]"""
        val api = """[{"tag_name":"health-build-7","name":"Health 1.0.7 · 17 Dec 2026","published_at":"2026-12-17T01:00:00Z","body":"","assets":[{"name":"g.apk","size":1050001,"digest":"sha256:ab","browser_download_url":"https://x/g"}]}]"""
        for (p in listOf(listOf(web, api), listOf(api, web))) {
            val r = CatalogParser.group(catalog, p).first { it.app.id == "health" }.latest!!
            assertTrue(r.exact); assertEquals(1050001L, r.size); assertEquals("ab", r.sha256); assertEquals("1.0.7", r.version)
        }
    }

    @Test fun notesAreOnlyWordsForPeople() {
        assertEquals("• New look\n• Faster", Notes.clean("**SyedPlus 11.0**\n\n- New look\n- Faster\n\nDeveloped by Syed MD Shad / x", "SyedPlus").replace("\n\n", "\n"))
        assertEquals("", Notes.clean("Android app. Developed by Syed MD Shad.", "System Tools"))
        assertEquals("11.0", Notes.version("SyedPlus 11.0 · 23 Dec 2026", "", 29966288))
        assertEquals("1.0.16", Notes.version("SYED Store 16", "Something is 2 times better", 16))
    }

    @Test fun indexMergesWithOldPagesAndCommitTextIsNotShown() {
        val idx = """[{"tag_name":"health-build-7","draft":false,"prerelease":false,"published_at":"2026-12-17T01:00:00Z","body":"",
            "target_commitish":"abc","whats_new":"Faster rates","assets":[{"name":"syed-health.apk","size":5,"state":"uploaded","browser_download_url":"https://x/g"}]}]"""
        val old = "[" + rel("health-build-6", "syed-health.apk") + "," + rel("islam-build-12", "syed-islam.apk") + "]"
        val out = CatalogParser.group(catalog, listOf(old, idx)).associateBy { it.app.id }
        assertEquals(7, out["health"]!!.latest!!.build)
        assertEquals("", out["health"]!!.latest!!.notes)
        assertEquals(12, out["islam"]!!.latest!!.build)
    }

    @Test fun theShortVersionIsShown() {
        val page = """[{"tag_name":"photosearch-v1.0.167","name":"Gallery 2.3 · 27 Dec 2026","published_at":"2026-12-27T16:59:54Z","body":"New things","assets":[{"name":"SyedGallery.apk","size":5,"browser_download_url":"https://x/g"}]}]"""
        val r = CatalogParser.group(catalog, listOf(page)).first { it.app.id == "gallery" }.latest!!
        assertEquals("2.3", Fmt.ver(r)); assertEquals(167, r.build)
        assertEquals("1.0.5", Fmt.ver(r.copy(build = 5, version = "")))
    }

    @Test fun theListTellsItsAge() {
        assertEquals(0L, CatalogParser.parseCatalog("""{"apps":[]}""").rev)
        assertEquals(29970001L, CatalogParser.parseCatalog("""{"rev":29970001,"apps":[]}""").rev)
        assertTrue("the list in the app has its number", catalog.rev > 0)
    }
}
