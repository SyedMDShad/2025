package com.shad.photosearch

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Random

@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], application = android.app.Application::class)
class PeopleTest {
    private val c = ApplicationProvider.getApplicationContext<android.app.Application>(); private val r = Random(5)
    private fun someone() = FaceMath.unit(FloatArray(128) { r.nextGaussian().toFloat() })
    /** the same person again, as different as in real pictures (about 0.7 alike) */
    private fun again(v: FloatArray): FaceReader.Got { val o = someone(); return FaceReader.Got(FaceAt(0.2f, 0.2f, 0.2f, 0.3f, 0.9f, FloatArray(10)), FaceMath.unit(FloatArray(128) { v[it] + 0.65f * o[it] })) }
    private fun groups(d: FaceDb): Map<Long, List<String>> { val m = HashMap<Long, ArrayList<String>>(); d.all { p, s, _ -> m.getOrPut(p) { ArrayList() } += s.uri.substringAfterLast('/') }; return m.mapValues { it.value.sorted() } }

    @Test fun everyoneFindsTheirOwn() { val d = FaceDb(c, "t1.db"); val a = someone(); val b = someone(); val x = someone(); for (i in 0..9) d.put("m/a$i", "a$i.jpg", 100L + i, listOf(again(a))); for (i in 0..5) d.put("m/b$i", "b$i.jpg", 200L + i, listOf(again(b), again(x))); d.gather()
        val g = groups(d).values.map { it.size }.sorted(); assertEquals(listOf(6, 6, 10), g); assertEquals(3, d.who.size)
        val ia = groups(d).entries.first { it.value.size == 10 }.key; val ib = groups(d).entries.first { it.value.size == 6 }.key; d.name(ia, "Abba"); d.close()
        val e = FaceDb(c, "t1.db").open(); assertEquals("Abba", e.who[ia]!!.name); assertEquals(10, e.who[ia]!!.n)
        e.put("m/a99", "a99.jpg", 5, listOf(again(a))); assertEquals(11, groups(e)[ia]!!.size)
        // taken out by the owner: it goes to somebody else and does not come back
        e.out(ia, listOf("m/a3")); assertFalse("a3" in groups(e)[ia]!!); e.gather(); e.gather(); assertEquals(10, groups(e)[ia]!!.size)
        // joined by the owner: all pictures stay, the name too
        e.join(ib, ia); assertEquals(16, groups(e)[ia]!!.size); assertEquals("Abba", e.who[ia]!!.name); assertEquals(16, e.who[ia]!!.n); assertNull(e.who[ib]); e.wipe(); assertEquals(0, groups(e).size); e.close() }

    @Test fun movedPicturesKeepTheirPeople() { val d = FaceDb(c, "t2.db"); val a = someone(); for (i in 0..3) d.put("m/$i", "$i.jpg", 100L + i, listOf(again(a))); fun pic(u: String, n: String, s: Long): FaceDb.Pic { return FaceDb.Pic(u, n, s) }
        val l = (0..3).map { pic("m/$it", "$it.jpg", 100L + it) }; assertEquals(0, d.left(l).size); assertEquals(listOf("m/9"), d.left(l + pic("m/9", "9.jpg", 7)).map { it.uri })
        d.left(l.drop(1)); assertEquals(0, d.left(l.drop(1) + pic("m/50", "0.jpg", 100)).size); assertTrue("50" in groups(d).values.first()); assertEquals(1, d.left(l.drop(2) + pic("m/1", "1.jpg", 999) + pic("m/50", "0.jpg", 100)).size)
        d.left(listOf(pic("m/2", "2.jpg", 102)), 1000); d.left(listOf(pic("m/2", "2.jpg", 102)), 1000 + 61L * 86400); assertEquals(listOf("2"), groups(d).values.first()); assertEquals(1, d.who.values.first().n); d.close() }

    /** a face that was turned aside found nobody; still the picture stands in the album of each of the three */
    @Test fun threeInOnePictureAreInThreeAlbums() { val d = FaceDb(c, "t4.db"); val l = List(3) { someone() }; for ((k, p) in l.withIndex()) for (i in 0..5) d.put("m/$k$i", "$k$i.jpg", 100L + i, listOf(again(p)))
        d.gather(); assertEquals(3, d.who.values.count { it.n > 0 }); fun aside(v: FloatArray): FaceReader.Got { val o = someone(); return FaceReader.Got(FaceAt(0.5f, 0.2f, 0.1f, 0.1f, 0.8f, FloatArray(10)), FaceMath.unit(FloatArray(128) { v[it] * 0.62f + 0.785f * o[it] })) }
        d.put("m/all", "all.jpg", 900, l.map { aside(it) }); d.spread(3); val g = groups(d); assertEquals("each of the three has it", 3, g.values.count { "all" in it && it.size > 3 }); d.close() }
    @Test fun twoInOnePictureAreTwo() { val d = FaceDb(c, "t3.db"); val a = someone(); d.put("m/1", "1.jpg", 1, listOf(again(a), again(a))); d.gather(); assertEquals(2, d.who.size); d.close() }

    @Test fun faceMaths() { val at = floatArrayOf(38.2946f, 51.6963f, 73.5318f, 51.5014f, 56.0252f, 71.7366f, 41.5493f, 92.3655f, 70.7299f, 92.2041f); val p = FloatArray(10); for (i in 0..4) { p[2 * i] = 300 - 2.5f * at[2 * i + 1]; p[2 * i + 1] = 40 + 2.5f * at[2 * i] }; val m = FaceMath.fit(p)
        for (i in 0..4) { assertEquals(at[2 * i], m[0] * p[2 * i] - m[1] * p[2 * i + 1] + m[2], 0.05f); assertEquals(at[2 * i + 1], m[1] * p[2 * i] + m[0] * p[2 * i + 1] + m[3], 0.05f) }
        fun z(k: Int): Array<FloatArray> { return Array(3) { l -> val n = 640 / (8 shl l); FloatArray(n * n * k) } }
        val cls = z(1); val obj = z(1); val box = z(4); val pts = z(10); for (i in intArrayOf(41, 42)) { cls[1][i] = 0.9f; obj[1][i] = if (i == 41) 0.95f else 0.9f; box[1][i * 4 + 2] = 1.6f; box[1][i * 4 + 3] = 1.6f }; val f = FaceMath.read(cls, obj, box, pts); assertEquals(1, f.size); assertEquals(16f, f[0].p[0], 0.01f); assertEquals(16f, f[0].x + f[0].w / 2, 0.01f); assertEquals(16f * Math.exp(1.6).toFloat(), f[0].w, 0.1f)
        val v = someone(); assertArrayEquals(v, FaceMath.unpack(FaceMath.pack(v)), 0f) }

    /** "two people" was said once: it holds, also after one of the two became one with somebody else */
    @Test fun aNoStays() { val d = FaceDb(c, "t9.db"); fun like(v: FloatArray, w: FloatArray, k: Float): FloatArray { return FaceMath.unit(FloatArray(v.size) { v[it] * k + w[it] * (1 - k) }) }
        val r = java.util.Random(5); fun any(): FloatArray { return FaceMath.unit(FloatArray(FaceMath.LEN) { r.nextGaussian().toFloat() }) }
        val a = any(); val w = any(); val dot = FaceMath.like(a, w); val x = FaceMath.unit(FloatArray(w.size) { w[it] - dot * a[it] }); val b = like(a, x, 0.355f); val z = any(); fun put(n: String, v: FloatArray) { for (i in 0..3) d.put("m/$n$i", "$n$i.jpg", 1L + i, listOf(FaceReader.Got(FaceAt(.2f, .2f, .3f, .3f, .9f, FloatArray(10)), v))) }
        put("a", a); put("b", b); put("z", z); assertEquals(3, d.who.size); val q = d.maybe(3); assertNotNull(q); d.different(q!!.first, q.second); assertNull(d.maybe(3))
        val other = d.who.keys.first { it != q.first && it != q.second }; d.join(q.first, other); assertNull(d.maybe(3)); d.saved { s -> s.rawQuery("SELECT a,b FROM apart", null).use { assertEquals(1, it.count); it.moveToFirst(); assertEquals(setOf(other, q.second), setOf(it.getLong(0), it.getLong(1))) } }; d.close(); val e = FaceDb(c, "t9.db").open(); assertNull(e.maybe(3)); e.close() }
    @Test fun thePictureOfAPersonChanges() { val l = (1..30).map { FaceDb.Shot(it.toLong(), "m/$it", android.graphics.RectF()) to it.toFloat() }; val got = (0..200L).map { People.pick(l, it).first.id }.toSet(); assertTrue(got.size > 5); assertTrue(got.all { it > 18 }); assertEquals(1L, People.pick(l.take(1), 7).first.id) }
}
